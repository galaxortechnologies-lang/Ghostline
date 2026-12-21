const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const MALLORY_UID = "mallory_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function sampleProfile(uid, username, discoverable = true) {
  const ts = new Date(Date.now() - 1000);
  return {
    userId: uid,
    username,
    displayName: username,
    bio: "Privacy first",
    privateAccount: true,
    discoverable,
    onlineStatusVisible: false,
    readReceiptsEnabled: true,
    typingIndicatorsEnabled: true,
    allowCallsFrom: "FOLLOWERS",
    publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEFakeKeyForRuleTestingOnly123456==",
    safetyFingerprint: "ABCD 1234 EF56 7890",
    followersCount: 0,
    followingCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write profiles or conversations", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(sampleProfile(ALICE_UID, "alice")));
  await assertFails(unauth.collection("posts").where("visibility", "==", "PUBLIC").get());
});

test("Username reservation enforces atomic uniqueness and blocks listing", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.collection("usernames").doc("alice").set({ userId: ALICE_UID, username: "alice", createdAt: ts })
  );
  // Duplicate claim by Bob fails
  await assertFails(
    bob.collection("usernames").doc("alice").set({ userId: BOB_UID, username: "alice", createdAt: ts })
  );
  // Listing usernames is denied
  await assertFails(alice.collection("usernames").get());
});

test("Profile ownership, discoverable list query alignment, and future timestamp rejection", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).set(sampleProfile(ALICE_UID, "alice", true)));
  // Bob cannot overwrite Alice's profile
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ bio: "hijacked" }));
  // Future timestamp rejected
  const futureProfile = sampleProfile(BOB_UID, "bob", true);
  futureProfile.createdAt = new Date(Date.now() + 60000);
  await assertFails(bob.collection("users").doc(BOB_UID).set(futureProfile));
  // Filtered discoverable query succeeds; unfiltered query fails
  await assertSucceeds(bob.collection("users").where("discoverable", "==", true).get());
  await assertFails(bob.collection("users").get());
});

test("E2EE conversations & messages isolate strictly to the two participants", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const mallory = testEnv.authenticatedContext(MALLORY_UID).firestore();
  const ts = new Date(Date.now() - 1000);
  const convId = `${ALICE_UID}__${BOB_UID}`;

  await assertSucceeds(
    alice.collection("conversations").doc(convId).set({
      participantUids: [ALICE_UID, BOB_UID],
      peerUsernames: { [ALICE_UID]: "alice", [BOB_UID]: "bob" },
      disappearingSeconds: 3600,
      lastSenderId: ALICE_UID,
      lastActivityAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("conversations").doc(convId).collection("messages").doc("msg_1").set({
      senderId: ALICE_UID,
      recipientId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      ciphertextBase64: "ZW5jcnlwdGVkX3BheWxvYWQ=",
      ivBase64: "MTIzNDU2Nzg5MDEy",
      cryptoVersion: "ECDH-P256-HKDF-AES256GCM-v1",
      messageType: "TEXT",
      status: "SENT",
      edited: false,
      deletedForAll: false,
      expiresAtEpochMs: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can list with participantUids filter
  await assertSucceeds(
    bob.collection("conversations").doc(convId).collection("messages")
      .where("participantUids", "array-contains", BOB_UID).get()
  );

  // Mallory cannot read or inject into Alice & Bob's chat
  await assertFails(mallory.collection("conversations").doc(convId).get());
  await assertFails(
    mallory.collection("conversations").doc(convId).collection("messages").doc("msg_1").get()
  );
  // Shadow field rejected
  await assertFails(
    alice.collection("conversations").doc(convId).collection("messages").doc("msg_2").set({
      senderId: ALICE_UID,
      recipientId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      plaintext: "LEAKED",
      ciphertextBase64: "ZW5jcnlwdGVkX3BheWxvYWQ=",
      ivBase64: "MTIzNDU2Nzg5MDEy",
      cryptoVersion: "ECDH-P256-HKDF-AES256GCM-v1",
      messageType: "TEXT",
      status: "SENT",
      edited: false,
      deletedForAll: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Devices subcollection is strictly owner-isolated", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("devices").doc("dev_1").set({
      userId: ALICE_UID,
      deviceName: "Pixel 9 Pro",
      platform: "Android 15",
      status: "ACTIVE",
      lastActiveAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("devices").doc("dev_1").update({
      status: "REVOKED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

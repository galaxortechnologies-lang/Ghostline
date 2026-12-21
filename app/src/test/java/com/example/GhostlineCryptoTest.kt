package com.example

import com.example.core.crypto.BackupCipher
import com.example.core.crypto.CryptoVault
import com.example.core.crypto.E2eeEngine
import com.example.data.remote.GhostlineRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GhostlineCryptoTest {

    @Test
    fun appLockCredential_roundTripAndPanicLockZeroesKey() {
        val cred = CryptoVault.createCredential("482917", CryptoVault.LockMethod.PIN_6)
        assertTrue(CryptoVault.isVaultUnlocked())
        CryptoVault.lockAndZeroKeys()
        assertFalse(CryptoVault.isVaultUnlocked())

        // Wrong passcode must fail
        assertFalse(CryptoVault.verifyAndUnlock("111111", cred))
        assertFalse(CryptoVault.isVaultUnlocked())

        // Correct passcode unwraps DEK
        assertTrue(CryptoVault.verifyAndUnlock("482917", cred))
        assertTrue(CryptoVault.isVaultUnlocked())
        CryptoVault.lockAndZeroKeys()
    }

    @Test
    fun escalatingLockout_matchesSecurityPolicy() {
        assertEquals(0L, CryptoVault.lockoutDurationMs(0))
        assertEquals(0L, CryptoVault.lockoutDurationMs(2))
        assertEquals(5_000L, CryptoVault.lockoutDurationMs(3))
        assertEquals(30_000L, CryptoVault.lockoutDurationMs(5))
        assertEquals(120_000L, CryptoVault.lockoutDurationMs(7))
        assertEquals(900_000L, CryptoVault.lockoutDurationMs(10))
    }

    @Test
    fun e2eeEngine_ecdhEncryptDecryptAndSafetyNumberSymmetry() {
        val alice = E2eeEngine.generateIdentityKeyPair()
        val bob = E2eeEngine.generateIdentityKeyPair()
        val convId = GhostlineRepository.deterministicConversationId("alice_uid", "bob_uid")

        val secretMessage = "Meet at 21:00 UTC — verify safety number first."
        val envelope = E2eeEngine.encryptMessage(
            plaintext = secretMessage,
            myPrivateKeyBase64 = alice.privateKeyBase64,
            peerPublicKeyBase64 = bob.publicKeyBase64,
            conversationId = convId
        )

        // Ciphertext must never equal plaintext
        assertNotEquals(secretMessage, envelope.ciphertextBase64)

        // Bob decrypts with his private key and Alice's public key
        val decrypted = E2eeEngine.decryptMessage(
            ciphertextBase64 = envelope.ciphertextBase64,
            ivBase64 = envelope.ivBase64,
            myPrivateKeyBase64 = bob.privateKeyBase64,
            peerPublicKeyBase64 = alice.publicKeyBase64,
            conversationId = convId
        )
        assertTrue(decrypted.isSuccess)
        assertEquals(secretMessage, decrypted.getOrNull())

        // Tampering with AAD (conversationId) must fail GCM authentication
        val wrongConv = E2eeEngine.decryptMessage(
            ciphertextBase64 = envelope.ciphertextBase64,
            ivBase64 = envelope.ivBase64,
            myPrivateKeyBase64 = bob.privateKeyBase64,
            peerPublicKeyBase64 = alice.publicKeyBase64,
            conversationId = "wrong_conversation_id"
        )
        assertTrue(wrongConv.isFailure)

        // Safety numbers are strictly symmetric
        assertEquals(
            E2eeEngine.computeSafetyNumber(alice.publicKeyBase64, bob.publicKeyBase64),
            E2eeEngine.computeSafetyNumber(bob.publicKeyBase64, alice.publicKeyBase64)
        )
    }

    @Test
    fun zeroKnowledgeBackup_encryptDecryptAndWrongPassphraseRejected() {
        val payload = """{"username":"ghost_alice","theme":"AMOLED"}"""
        val sealed = BackupCipher.encryptBackup(payload, "CorrectHorseBattery99!")
        assertFalse(sealed.contains("ghost_alice"))

        val wrong = BackupCipher.decryptBackup(sealed, "WrongPassphrase99!")
        assertTrue(wrong.isFailure)

        val ok = BackupCipher.decryptBackup(sealed, "CorrectHorseBattery99!")
        assertTrue(ok.isSuccess)
        assertEquals(payload, ok.getOrNull())
    }

    @Test
    fun usernameNormalization_stripsInvalidChars() {
        assertEquals("ghost_42", GhostlineRepository.normalizeUsername("  Ghost_42!@# "))
        assertEquals("alice", GhostlineRepository.normalizeUsername("ALICE"))
    }
}

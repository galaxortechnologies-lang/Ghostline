package com.example.data.remote

import android.content.Context
import android.os.Build
import com.example.R
import com.example.core.crypto.E2eeEngine
import com.example.data.model.BlockedUser
import com.example.data.model.CallSession
import com.example.data.model.Conversation
import com.example.data.model.DeviceSession
import com.example.data.model.EncryptedMessage
import com.example.data.model.FollowRequest
import com.example.data.model.FollowerEdge
import com.example.data.model.FollowingEdge
import com.example.data.model.Post
import com.example.data.model.Story
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class GhostlineRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        val RESERVED_USERNAMES = setOf(
            "admin", "administrator", "root", "system", "support",
            "ghostline", "security", "moderator", "mod", "official", "help"
        )

        fun normalizeUsername(raw: String): String =
            raw.trim().lowercase().replace(Regex("[^a-z0-9_]"), "")

        fun deterministicConversationId(uidA: String, uidB: String): String {
            val sorted = listOf(uidA, uidB).sorted()
            return "${sorted[0]}__${sorted[1]}".take(120)
        }
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Ghostline.")

    // --- Profile & Username Registry ---

    fun observeMyProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun getUserProfile(uid: String): Result<UserProfile?> = runFirestore(OperationType.GET, "users/$uid") {
        val snap = db.collection("users").document(uid).get().await()
        if (!snap.exists()) null
        else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }

    suspend fun isUsernameAvailable(rawUsername: String): Result<Boolean> {
        val username = normalizeUsername(rawUsername)
        if (username.length !in 3..24) return Result.success(false)
        if (username in RESERVED_USERNAMES) return Result.success(false)
        return runFirestore(OperationType.GET, "usernames/$username") {
            val snap = db.collection("usernames").document(username).get().await()
            !snap.exists()
        }
    }

    suspend fun registerProfile(
        rawUsername: String,
        displayName: String,
        bio: String,
        photoBase64: String,
        privateAccount: Boolean,
        discoverable: Boolean,
        keyPair: E2eeEngine.IdentityKeyPair
    ): Result<UserProfile> {
        val username = normalizeUsername(rawUsername)
        val cleanDisplay = displayName.trim().ifBlank { username }.take(50)
        val cleanBio = bio.trim().take(220)
        if (username.length !in 3..24) return Result.failure(IllegalArgumentException("Username must be 3-24 characters (a-z, 0-9, _)."))
        if (username in RESERVED_USERNAMES) return Result.failure(IllegalArgumentException("That username is reserved."))

        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        return runFirestore(OperationType.CREATE, "users/$uid") {
            val usernameRef = db.collection("usernames").document(username)
            val userRef = db.collection("users").document(uid)

            val batch = db.batch()
            val usernameData = mapOf(
                "userId" to uid,
                "username" to username,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val profileData = mutableMapOf<String, Any>(
                "userId" to uid,
                "username" to username,
                "displayName" to cleanDisplay,
                "bio" to cleanBio,
                "privateAccount" to privateAccount,
                "discoverable" to discoverable,
                "onlineStatusVisible" to false,
                "readReceiptsEnabled" to true,
                "typingIndicatorsEnabled" to true,
                "allowCallsFrom" to "FOLLOWERS",
                "publicKeyBase64" to keyPair.publicKeyBase64,
                "safetyFingerprint" to keyPair.safetyFingerprint,
                "followersCount" to 0L,
                "followingCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (photoBase64.isNotBlank()) profileData["photoBase64"] = photoBase64

            batch.set(usernameRef, usernameData)
            batch.set(userRef, profileData)
            batch.commit().await()

            registerCurrentDevice(uid, keyPair.publicKeyBase64)

            UserProfile(
                id = uid,
                userId = uid,
                username = username,
                displayName = cleanDisplay,
                bio = cleanBio,
                photoBase64 = photoBase64,
                privateAccount = privateAccount,
                discoverable = discoverable,
                publicKeyBase64 = keyPair.publicKeyBase64,
                safetyFingerprint = keyPair.safetyFingerprint
            )
        }
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        website: String,
        photoBase64: String? = null
    ): Result<Unit> = runFirestore(OperationType.UPDATE, "users") {
        val uid = requireUserId()
        val updates = mutableMapOf<String, Any>(
            "displayName" to displayName.trim().ifBlank { "Ghost" }.take(50),
            "bio" to bio.trim().take(220),
            "website" to website.trim().take(120),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!photoBase64.isNullOrBlank()) {
            updates["photoBase64"] = photoBase64
        }
        db.collection("users").document(uid).update(updates).await()
    }

    suspend fun updatePrivacySettings(
        privateAccount: Boolean? = null,
        discoverable: Boolean? = null,
        onlineStatusVisible: Boolean? = null,
        readReceiptsEnabled: Boolean? = null,
        typingIndicatorsEnabled: Boolean? = null,
        allowCallsFrom: String? = null
    ): Result<Unit> = runFirestore(OperationType.UPDATE, "users") {
        val uid = requireUserId()
        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        privateAccount?.let { updates["privateAccount"] = it }
        discoverable?.let { updates["discoverable"] = it }
        onlineStatusVisible?.let { updates["onlineStatusVisible"] = it }
        readReceiptsEnabled?.let { updates["readReceiptsEnabled"] = it }
        typingIndicatorsEnabled?.let { updates["typingIndicatorsEnabled"] = it }
        allowCallsFrom?.let { updates["allowCallsFrom"] = it }
        db.collection("users").document(uid).update(updates).await()
    }

    // --- Device Session Control ---

    fun observeDevices(uid: String): Flow<List<DeviceSession>> =
        db.collection("users").document(uid).collection("devices")
            .snapshots()
            .map { snap ->
                snap.toObjects(DeviceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.lastActiveAt ?: Timestamp(0, 0) }
            }

    suspend fun registerCurrentDevice(uid: String, publicKeyBase64: String): Result<Unit> {
        val deviceId = "dev_${Build.MODEL.replace(Regex("[^a-zA-Z0-9]"), "").take(16)}_${uid.take(6)}"
        return runFirestore(OperationType.CREATE, "users/$uid/devices/$deviceId") {
            val docRef = db.collection("users").document(uid).collection("devices").document(deviceId)
            val existing = docRef.get().await()
            val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(80)
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "deviceName" to deviceName,
                        "publicKeyBase64" to publicKeyBase64,
                        "status" to "ACTIVE",
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to deviceName,
                        "platform" to "Android ${Build.VERSION.RELEASE}",
                        "publicKeyBase64" to publicKeyBase64,
                        "status" to "ACTIVE",
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun revokeDevice(deviceId: String): Result<Unit> =
        runFirestore(OperationType.UPDATE, "users/devices/$deviceId") {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("devices").document(deviceId)
                .update(mapOf("status" to "REVOKED", "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    // --- Discovery & Social Graph ---

    fun observeDiscoverableUsers(): Flow<List<UserProfile>> =
        db.collection("users")
            .whereEqualTo("discoverable", true)
            .snapshots()
            .map { snap ->
                snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeFollowRequests(uid: String): Flow<List<FollowRequest>> =
        db.collection("users").document(uid).collection("follow_requests")
            .snapshots()
            .map { snap ->
                snap.toObjects(FollowRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status == "PENDING" }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }

    fun observeFollowing(uid: String): Flow<List<FollowingEdge>> =
        db.collection("users").document(uid).collection("following")
            .snapshots()
            .map { snap ->
                snap.toObjects(FollowingEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeFollowers(uid: String): Flow<List<FollowerEdge>> =
        db.collection("users").document(uid).collection("followers")
            .snapshots()
            .map { snap ->
                snap.toObjects(FollowerEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeBlocked(uid: String): Flow<List<BlockedUser>> =
        db.collection("users").document(uid).collection("blocked")
            .snapshots()
            .map { snap ->
                snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun sendFollowOrRequest(me: UserProfile, target: UserProfile): Result<String> =
        runFirestore(OperationType.WRITE, "users/${target.userId}") {
            val uid = requireUserId()
            if (target.userId == uid) error("You cannot follow yourself.")
            if (target.privateAccount) {
                db.collection("users").document(target.userId)
                    .collection("follow_requests").document(uid)
                    .set(
                        mapOf(
                            "requesterId" to uid,
                            "requesterUsername" to me.username,
                            "requesterDisplayName" to me.displayName,
                            "targetUserId" to target.userId,
                            "status" to "PENDING",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                "REQUESTED"
            } else {
                val batch = db.batch()
                batch.set(
                    db.collection("users").document(target.userId).collection("followers").document(uid),
                    mapOf(
                        "followerId" to uid,
                        "followerUsername" to me.username,
                        "followerDisplayName" to me.displayName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("users").document(uid).collection("following").document(target.userId),
                    mapOf(
                        "targetId" to target.userId,
                        "targetUsername" to target.username,
                        "targetDisplayName" to target.displayName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                "FOLLOWING"
            }
        }

    suspend fun respondToFollowRequest(request: FollowRequest, accept: Boolean): Result<Unit> =
        runFirestore(OperationType.UPDATE, "users/${request.targetUserId}/follow_requests/${request.requesterId}") {
            val uid = requireUserId()
            val batch = db.batch()
            val reqRef = db.collection("users").document(uid)
                .collection("follow_requests").document(request.requesterId)
            batch.update(
                reqRef,
                mapOf(
                    "status" to if (accept) "ACCEPTED" else "REJECTED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (accept) {
                batch.set(
                    db.collection("users").document(uid).collection("followers").document(request.requesterId),
                    mapOf(
                        "followerId" to request.requesterId,
                        "followerUsername" to request.requesterUsername,
                        "followerDisplayName" to request.requesterDisplayName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }

    suspend fun unfollowUser(targetId: String): Result<Unit> =
        runFirestore(OperationType.DELETE, "users/following/$targetId") {
            val uid = requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("users").document(uid).collection("following").document(targetId))
            batch.delete(db.collection("users").document(targetId).collection("followers").document(uid))
            batch.commit().await()
        }

    suspend fun blockUser(target: UserProfile): Result<Unit> =
        runFirestore(OperationType.CREATE, "users/blocked/${target.userId}") {
            val uid = requireUserId()
            val batch = db.batch()
            batch.set(
                db.collection("users").document(uid).collection("blocked").document(target.userId),
                mapOf(
                    "blockedId" to target.userId,
                    "blockedUsername" to target.username,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(db.collection("users").document(uid).collection("following").document(target.userId))
            batch.commit().await()
        }

    suspend fun unblockUser(blockedId: String): Result<Unit> =
        runFirestore(OperationType.DELETE, "users/blocked/$blockedId") {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("blocked").document(blockedId).delete().await()
        }

    // --- Social Feed Posts & 24h Stories ---

    fun observeFeedPosts(uid: String): Flow<List<Post>> {
        val publicFlow = db.collection("posts")
            .whereEqualTo("visibility", "PUBLIC")
            .snapshots()
            .map { it.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        val mineFlow = db.collection("posts")
            .whereEqualTo("authorId", uid)
            .snapshots()
            .map { it.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

        return combine(publicFlow, mineFlow) { pub, mine ->
            (pub + mine)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    suspend fun createPost(
        me: UserProfile,
        caption: String,
        imageBase64: String?,
        visibility: String
    ): Result<Unit> = runFirestore(OperationType.CREATE, "posts") {
        val uid = requireUserId()
        require(caption.isNotBlank() || !imageBase64.isNullOrBlank()) { "Add text or an image." }
        val payload = mutableMapOf<String, Any>(
            "authorId" to uid,
            "authorUsername" to me.username,
            "authorDisplayName" to me.displayName,
            "caption" to caption.trim().take(1000),
            "visibility" to if (visibility == "FOLLOWERS") "FOLLOWERS" else "PUBLIC",
            "likesCount" to 0L,
            "commentsCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!imageBase64.isNullOrBlank()) payload["imageBase64"] = imageBase64
        db.collection("posts").document().set(payload).await()
    }

    suspend fun likePost(postId: String): Result<Unit> =
        runFirestore(OperationType.UPDATE, "posts/$postId") {
            db.collection("posts").document(postId)
                .update(mapOf("likesCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    suspend fun deletePost(postId: String): Result<Unit> =
        runFirestore(OperationType.DELETE, "posts/$postId") {
            db.collection("posts").document(postId).delete().await()
        }

    fun observeActiveStories(uid: String): Flow<List<Story>> {
        val everyoneFlow = db.collection("stories")
            .whereEqualTo("visibility", "EVERYONE")
            .snapshots()
            .map { it.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        val mineFlow = db.collection("stories")
            .whereEqualTo("authorId", uid)
            .snapshots()
            .map { it.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        val now = System.currentTimeMillis()
        return combine(everyoneFlow, mineFlow) { pub, mine ->
            (pub + mine)
                .distinctBy { it.id }
                .filter { it.expiresAtEpochMs > now }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    suspend fun createStory(
        me: UserProfile,
        textContent: String,
        bgColorHex: String,
        imageBase64: String?,
        visibility: String
    ): Result<Unit> = runFirestore(OperationType.CREATE, "stories") {
        val uid = requireUserId()
        val expiresAt = System.currentTimeMillis() + 24 * 60 * 60 * 1000L
        val payload = mutableMapOf<String, Any>(
            "authorId" to uid,
            "authorUsername" to me.username,
            "authorDisplayName" to me.displayName,
            "textContent" to textContent.trim().take(300),
            "bgColorHex" to bgColorHex,
            "visibility" to visibility,
            "viewersCount" to 0L,
            "expiresAtEpochMs" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!imageBase64.isNullOrBlank()) payload["imageBase64"] = imageBase64
        db.collection("stories").document().set(payload).await()
    }

    suspend fun incrementStoryView(storyId: String): Result<Unit> =
        runFirestore(OperationType.UPDATE, "stories/$storyId") {
            db.collection("stories").document(storyId)
                .update(mapOf("viewersCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    // --- E2EE Conversations & Encrypted Envelopes ---

    fun observeConversations(uid: String): Flow<List<Conversation>> =
        db.collection("conversations")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.lastActivityAt ?: it.updatedAt ?: Timestamp(0, 0) }
            }

    fun observeMessages(conversationId: String, uid: String): Flow<List<EncryptedMessage>> =
        db.collection("conversations").document(conversationId)
            .collection("messages")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(EncryptedMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }

    suspend fun ensureConversation(me: UserProfile, peer: UserProfile): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val convId = deterministicConversationId(uid, peer.userId)
        return runFirestore(OperationType.CREATE, "conversations/$convId") {
            val docRef = db.collection("conversations").document(convId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "participantUids" to listOf(uid, peer.userId).sorted(),
                        "peerUsernames" to mapOf(uid to me.username, peer.userId to peer.username),
                        "disappearingSeconds" to 0L,
                        "lastSenderId" to uid,
                        "lastActivityAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            convId
        }
    }

    suspend fun updateDisappearingTimer(conversationId: String, seconds: Long): Result<Unit> =
        runFirestore(OperationType.UPDATE, "conversations/$conversationId") {
            db.collection("conversations").document(conversationId)
                .update(mapOf("disappearingSeconds" to seconds, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    suspend fun sendEncryptedMessage(
        conversationId: String,
        recipientId: String,
        encryptedPayload: E2eeEngine.EncryptedPayload,
        disappearingSeconds: Long,
        replyToId: String? = null,
        messageId: String = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    ): Result<String> = runFirestore(OperationType.CREATE, "conversations/$conversationId/messages/$messageId") {
        val uid = requireUserId()
        val expiresAt = if (disappearingSeconds > 0) System.currentTimeMillis() + disappearingSeconds * 1000L else 0L
        val msgPayload = mutableMapOf<String, Any>(
            "senderId" to uid,
            "recipientId" to recipientId,
            "participantUids" to listOf(uid, recipientId).sorted(),
            "ciphertextBase64" to encryptedPayload.ciphertextBase64,
            "ivBase64" to encryptedPayload.ivBase64,
            "cryptoVersion" to encryptedPayload.cryptoVersion,
            "messageType" to "TEXT",
            "status" to "SENT",
            "edited" to false,
            "deletedForAll" to false,
            "expiresAtEpochMs" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!replyToId.isNullOrBlank()) msgPayload["replyToId"] = replyToId

        val batch = db.batch()
        batch.set(
            db.collection("conversations").document(conversationId).collection("messages").document(messageId),
            msgPayload
        )
        batch.update(
            db.collection("conversations").document(conversationId),
            mapOf(
                "lastSenderId" to uid,
                "lastActivityAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        messageId
    }

    suspend fun editEncryptedMessage(
        conversationId: String,
        messageId: String,
        newEncryptedPayload: E2eeEngine.EncryptedPayload
    ): Result<Unit> = runFirestore(OperationType.UPDATE, "conversations/$conversationId/messages/$messageId") {
        db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)
            .update(
                mapOf(
                    "ciphertextBase64" to newEncryptedPayload.ciphertextBase64,
                    "ivBase64" to newEncryptedPayload.ivBase64,
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun deleteMessageForEveryone(
        conversationId: String,
        messageId: String,
        blankEncrypted: E2eeEngine.EncryptedPayload
    ): Result<Unit> = runFirestore(OperationType.UPDATE, "conversations/$conversationId/messages/$messageId") {
        db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)
            .update(
                mapOf(
                    "ciphertextBase64" to blankEncrypted.ciphertextBase64,
                    "ivBase64" to blankEncrypted.ivBase64,
                    "deletedForAll" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun reactToMessage(conversationId: String, messageId: String, emoji: String): Result<Unit> =
        runFirestore(OperationType.UPDATE, "conversations/$conversationId/messages/$messageId") {
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(mapOf("reactionEmoji" to emoji.take(16), "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    suspend fun markMessageRead(conversationId: String, messageId: String): Result<Unit> =
        runFirestore(OperationType.UPDATE, "conversations/$conversationId/messages/$messageId") {
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(mapOf("status" to "READ", "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    // --- WebRTC-ready Call Signaling ---

    fun observeCallSessions(uid: String): Flow<List<CallSession>> =
        db.collection("call_sessions")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }

    suspend fun startCallSignaling(me: UserProfile, peer: UserProfile, callType: String): Result<String> =
        runFirestore(OperationType.CREATE, "call_sessions") {
            val uid = requireUserId()
            val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            db.collection("call_sessions").document(callId).set(
                mapOf(
                    "callerId" to uid,
                    "calleeId" to peer.userId,
                    "participantUids" to listOf(uid, peer.userId).sorted(),
                    "callerUsername" to me.username,
                    "calleeUsername" to peer.username,
                    "callType" to if (callType == "VIDEO") "VIDEO" else "AUDIO",
                    "status" to "RINGING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            callId
        }

    suspend fun updateCallStatus(callId: String, status: String): Result<Unit> =
        runFirestore(OperationType.UPDATE, "call_sessions/$callId") {
            db.collection("call_sessions").document(callId)
                .update(mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    // --- Abuse Reports ---

    suspend fun submitReport(targetId: String, targetType: String, reason: String, details: String): Result<Unit> =
        runFirestore(OperationType.CREATE, "reports") {
            val uid = requireUserId()
            val data = mutableMapOf<String, Any>(
                "reporterId" to uid,
                "targetId" to targetId,
                "targetType" to targetType,
                "reason" to reason.take(80),
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (details.isNotBlank()) data["details"] = details.trim().take(500)
            db.collection("reports").document().set(data).await()
        }

    private suspend inline fun <T> runFirestore(
        op: OperationType,
        path: String,
        crossinline block: suspend () -> T
    ): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }
}

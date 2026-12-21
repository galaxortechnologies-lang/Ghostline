package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val website: String = "",
    val photoBase64: String = "",
    val privateAccount: Boolean = true,
    val discoverable: Boolean = true,
    val onlineStatusVisible: Boolean = false,
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorsEnabled: Boolean = true,
    val allowCallsFrom: String = "FOLLOWERS",
    val publicKeyBase64: String = "",
    val safetyFingerprint: String = "",
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeviceSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val platform: String = "Android",
    val publicKeyBase64: String = "",
    val status: String = "ACTIVE",
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowRequest(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterUsername: String = "",
    val requesterDisplayName: String = "",
    val targetUserId: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowerEdge(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val followerUsername: String = "",
    val followerDisplayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowingEdge(
    @DocumentId val id: String = "",
    val targetId: String = "",
    val targetUsername: String = "",
    val targetDisplayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val blockedId: String = "",
    val blockedUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val peerUsernames: Map<String, String> = emptyMap(),
    val disappearingSeconds: Long = 0L,
    val lastSenderId: String = "",
    @ServerTimestamp val lastActivityAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val recipientId: String = "",
    val participantUids: List<String> = emptyList(),
    val ciphertextBase64: String = "",
    val ivBase64: String = "",
    val cryptoVersion: String = "",
    val messageType: String = "TEXT",
    val replyToId: String = "",
    val reactionEmoji: String = "",
    val status: String = "SENT",
    val edited: Boolean = false,
    val deletedForAll: Boolean = false,
    val expiresAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val caption: String = "",
    val imageBase64: String = "",
    val visibility: String = "PUBLIC",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val textContent: String = "",
    val bgColorHex: String = "#093A28",
    val imageBase64: String = "",
    val visibility: String = "EVERYONE",
    val viewersCount: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val calleeId: String = "",
    val participantUids: List<String> = emptyList(),
    val callerUsername: String = "",
    val calleeUsername: String = "",
    val callType: String = "AUDIO",
    val status: String = "RINGING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DecryptedMessageItem(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val recipientId: String,
    val plaintext: String,
    val decryptionOk: Boolean,
    val status: String,
    val edited: Boolean,
    val deletedForAll: Boolean,
    val reactionEmoji: String?,
    val replyToId: String?,
    val expiresAtEpochMs: Long,
    val createdAtEpochMs: Long,
    val isQueuedOffline: Boolean = false
)

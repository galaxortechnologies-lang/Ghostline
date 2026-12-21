package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.CryptoVault
import com.example.core.crypto.E2eeEngine
import com.example.data.local.ChatLockEntity
import com.example.data.local.ConversationPrefEntity
import com.example.data.local.GhostlineDatabase
import com.example.data.local.IdentityKeyManager
import com.example.data.local.LocalMessageEntity
import com.example.data.local.OutboundQueueEntity
import com.example.data.model.BlockedUser
import com.example.data.model.CallSession
import com.example.data.model.Conversation
import com.example.data.model.DecryptedMessageItem
import com.example.data.model.DeviceSession
import com.example.data.model.FollowRequest
import com.example.data.model.FollowerEdge
import com.example.data.model.FollowingEdge
import com.example.data.model.Post
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.remote.GhostlineRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class SocialViewModel(
    private val repository: GhostlineRepository,
    private val identityKeyManager: IdentityKeyManager,
    private val localDb: GhostlineDatabase,
    val currentUserId: String
) : ViewModel() {

    val identityKeyPair: E2eeEngine.IdentityKeyPair =
        identityKeyManager.getOrCreateKeyPair(currentUserId)

    val myProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeMyProfile(currentUserId)
            .toUiState("profile")

    val discoverableUsers: StateFlow<List<UserProfile>> =
        repository.observeDiscoverableUsers()
            .catchFirestore("users")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followRequests: StateFlow<List<FollowRequest>> =
        repository.observeFollowRequests(currentUserId)
            .catchFirestore("follow_requests")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followers: StateFlow<List<FollowerEdge>> =
        repository.observeFollowers(currentUserId)
            .catchFirestore("followers")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val following: StateFlow<List<FollowingEdge>> =
        repository.observeFollowing(currentUserId)
            .catchFirestore("following")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val blockedUsers: StateFlow<List<BlockedUser>> =
        repository.observeBlocked(currentUserId)
            .catchFirestore("blocked")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val devices: StateFlow<List<DeviceSession>> =
        repository.observeDevices(currentUserId)
            .catchFirestore("devices")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val feedPostsState: StateFlow<UiState<List<Post>>> =
        repository.observeFeedPosts(currentUserId)
            .toUiState("posts")

    val activeStories: StateFlow<List<Story>> =
        repository.observeActiveStories(currentUserId)
            .catchFirestore("stories")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .toUiState("conversations")

    val callSessions: StateFlow<List<CallSession>> =
        repository.observeCallSessions(currentUserId)
            .catchFirestore("call_sessions")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val chatLocks: StateFlow<List<ChatLockEntity>> =
        localDb.dao().observeChatLocks()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val conversationPrefs: StateFlow<List<ConversationPrefEntity>> =
        localDb.dao().observeConversationPrefs()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val outboundQueue: StateFlow<List<OutboundQueueEntity>> =
        localDb.dao().observeOutboundQueue()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _activePeerProfile = MutableStateFlow<UserProfile?>(null)
    val activePeerProfile: StateFlow<UserProfile?> = _activePeerProfile.asStateFlow()

    private val _unlockedChatIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedChatIds: StateFlow<Set<String>> = _unlockedChatIds.asStateFlow()

    private val _usernameAvailable = MutableStateFlow<Boolean?>(null)
    val usernameAvailable: StateFlow<Boolean?> = _usernameAvailable.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<DecryptedMessageItem>> =
        combine(_activeConversationId, _activePeerProfile, outboundQueue, conversationPrefs) { convId, peer, queue, prefs ->
            Triple(convId, peer, Pair(queue, prefs))
        }.flatMapLatest { (convId, peer, qp) ->
            if (convId == null || peer == null) {
                flowOf(emptyList())
            } else {
                val (queue, prefs) = qp
                val clearedBefore = prefs.firstOrNull { it.conversationId == convId }?.clearedBeforeEpochMs ?: 0L
                val now = System.currentTimeMillis()
                repository.observeMessages(convId, currentUserId)
                    .catchFirestore("messages")
                    .map { envelopes ->
                        // Cache encrypted envelopes locally in Room (zero plaintext stored in SQLite/Firestore!)
                        withContext(Dispatchers.IO) {
                            localDb.dao().upsertMessages(
                                envelopes.map { env ->
                                    LocalMessageEntity(
                                        id = env.id,
                                        conversationId = convId,
                                        senderId = env.senderId,
                                        recipientId = env.recipientId,
                                        ciphertextBase64 = env.ciphertextBase64,
                                        ivBase64 = env.ivBase64,
                                        messageType = env.messageType,
                                        status = env.status,
                                        edited = env.edited,
                                        deletedForAll = env.deletedForAll,
                                        reactionEmoji = env.reactionEmoji.ifBlank { null },
                                        replyToId = env.replyToId.ifBlank { null },
                                        expiresAtEpochMs = env.expiresAtEpochMs,
                                        createdAtEpochMs = env.createdAt?.toDate()?.time ?: now
                                    )
                                }
                            )
                        }

                        val remoteDecrypted = envelopes
                            .filter { env ->
                                val createdMs = env.createdAt?.toDate()?.time ?: now
                                createdMs >= clearedBefore &&
                                    (env.expiresAtEpochMs == 0L || env.expiresAtEpochMs > now)
                            }
                            .map { env ->
                                val res = E2eeEngine.decryptMessage(
                                    ciphertextBase64 = env.ciphertextBase64,
                                    ivBase64 = env.ivBase64,
                                    myPrivateKeyBase64 = identityKeyPair.privateKeyBase64,
                                    peerPublicKeyBase64 = peer.publicKeyBase64,
                                    conversationId = convId
                                )
                                DecryptedMessageItem(
                                    id = env.id,
                                    conversationId = convId,
                                    senderId = env.senderId,
                                    recipientId = env.recipientId,
                                    plaintext = if (env.deletedForAll) "Message deleted" else res.getOrElse { "Encrypted message (key mismatch)" },
                                    decryptionOk = res.isSuccess || env.deletedForAll,
                                    status = env.status,
                                    edited = env.edited,
                                    deletedForAll = env.deletedForAll,
                                    reactionEmoji = env.reactionEmoji.ifBlank { null },
                                    replyToId = env.replyToId.ifBlank { null },
                                    expiresAtEpochMs = env.expiresAtEpochMs,
                                    createdAtEpochMs = env.createdAt?.toDate()?.time ?: now
                                )
                            }

                        val queuedDecrypted = queue
                            .filter { it.conversationId == convId }
                            .map { q ->
                                val res = E2eeEngine.decryptMessage(
                                    ciphertextBase64 = q.ciphertextBase64,
                                    ivBase64 = q.ivBase64,
                                    myPrivateKeyBase64 = identityKeyPair.privateKeyBase64,
                                    peerPublicKeyBase64 = q.peerPublicKeyBase64,
                                    conversationId = convId
                                )
                                DecryptedMessageItem(
                                    id = q.localId,
                                    conversationId = convId,
                                    senderId = currentUserId,
                                    recipientId = q.recipientId,
                                    plaintext = res.getOrElse { "Queued encrypted message" },
                                    decryptionOk = res.isSuccess,
                                    status = "QUEUED",
                                    edited = false,
                                    deletedForAll = false,
                                    reactionEmoji = null,
                                    replyToId = q.replyToId,
                                    expiresAtEpochMs = 0L,
                                    createdAtEpochMs = q.createdAtEpochMs,
                                    isQueuedOffline = true
                                )
                            }

                        (remoteDecrypted + queuedDecrypted).sortedBy { it.createdAtEpochMs }
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun checkUsernameAvailability(raw: String) {
        viewModelScope.launch {
            val clean = GhostlineRepository.normalizeUsername(raw)
            if (clean.length < 3 || clean in GhostlineRepository.RESERVED_USERNAMES) {
                _usernameAvailable.value = false
                return@launch
            }
            val result = repository.isUsernameAvailable(clean)
            _usernameAvailable.value = result.getOrNull()
        }
    }

    fun registerProfile(
        username: String,
        displayName: String,
        bio: String,
        photoBase64: String,
        privateAccount: Boolean,
        discoverable: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.registerProfile(
                rawUsername = username,
                displayName = displayName,
                bio = bio,
                photoBase64 = photoBase64,
                privateAccount = privateAccount,
                discoverable = discoverable,
                keyPair = identityKeyPair
            )
            _isBusy.value = false
            res.onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to create profile" }
                .onSuccess { _actionMessage.value = "Account @${it.username} ready." }
        }
    }

    fun updateProfile(displayName: String, bio: String, website: String, photoBase64: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateProfile(displayName, bio, website, photoBase64)
            _isBusy.value = false
            _actionMessage.value = if (res.isSuccess) "Profile updated" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updatePrivacy(
        privateAccount: Boolean? = null,
        discoverable: Boolean? = null,
        onlineStatusVisible: Boolean? = null,
        readReceiptsEnabled: Boolean? = null,
        typingIndicatorsEnabled: Boolean? = null,
        allowCallsFrom: String? = null
    ) {
        viewModelScope.launch {
            val res = repository.updatePrivacySettings(
                privateAccount, discoverable, onlineStatusVisible,
                readReceiptsEnabled, typingIndicatorsEnabled, allowCallsFrom
            )
            if (res.isFailure) _actionMessage.value = res.exceptionOrNull()?.localizedMessage
        }
    }

    fun revokeDevice(deviceId: String) {
        viewModelScope.launch {
            val res = repository.revokeDevice(deviceId)
            _actionMessage.value = if (res.isSuccess) "Device session revoked." else "Failed to revoke device."
        }
    }

    fun followOrRequest(me: UserProfile, target: UserProfile) {
        viewModelScope.launch {
            val res = repository.sendFollowOrRequest(me, target)
            _actionMessage.value = when (res.getOrNull()) {
                "REQUESTED" -> "Follow request sent to @${target.username}"
                "FOLLOWING" -> "Now following @${target.username}"
                else -> res.exceptionOrNull()?.localizedMessage ?: "Action failed"
            }
        }
    }

    fun respondToFollowRequest(request: FollowRequest, accept: Boolean) {
        viewModelScope.launch {
            val res = repository.respondToFollowRequest(request, accept)
            _actionMessage.value = if (res.isSuccess) {
                if (accept) "Accepted @${request.requesterUsername}" else "Declined request"
            } else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun unfollow(targetId: String) {
        viewModelScope.launch {
            repository.unfollowUser(targetId)
        }
    }

    fun blockUser(target: UserProfile) {
        viewModelScope.launch {
            val res = repository.blockUser(target)
            _actionMessage.value = if (res.isSuccess) "Blocked @${target.username}" else "Block failed"
        }
    }

    fun unblockUser(blockedId: String) {
        viewModelScope.launch {
            repository.unblockUser(blockedId)
        }
    }

    fun createPost(me: UserProfile, caption: String, imageBase64: String?, visibility: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createPost(me, caption, imageBase64, visibility)
            _isBusy.value = false
            if (res.isSuccess) {
                _actionMessage.value = "Post published"
                onDone()
            } else {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Post failed"
            }
        }
    }

    fun likePost(postId: String) {
        viewModelScope.launch { repository.likePost(postId) }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch { repository.deletePost(postId) }
    }

    fun createStory(me: UserProfile, text: String, bgHex: String, imageBase64: String?, visibility: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createStory(me, text, bgHex, imageBase64, visibility)
            _isBusy.value = false
            if (res.isSuccess) {
                _actionMessage.value = "24-hour story shared"
                onDone()
            } else {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Story failed"
            }
        }
    }

    fun markStoryViewed(storyId: String) {
        viewModelScope.launch { repository.incrementStoryView(storyId) }
    }

    fun openConversationWithPeer(me: UserProfile, peer: UserProfile, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            val convId = repository.ensureConversation(me, peer)
                .getOrElse { GhostlineRepository.deterministicConversationId(currentUserId, peer.userId) }
            _activePeerProfile.value = peer
            _activeConversationId.value = convId
            onOpened(convId)
        }
    }

    fun openExistingConversation(conversation: Conversation, onOpened: () -> Unit) {
        val peerId = conversation.participantUids.firstOrNull { it != currentUserId } ?: return
        viewModelScope.launch {
            val peer = repository.getUserProfile(peerId).getOrNull()
                ?: discoverableUsers.value.firstOrNull { it.userId == peerId }
            if (peer == null) {
                _actionMessage.value = "Could not load recipient public key."
                return@launch
            }
            _activePeerProfile.value = peer
            _activeConversationId.value = conversation.id
            onOpened()
        }
    }

    fun closeActiveConversation() {
        _activeConversationId.value = null
        _activePeerProfile.value = null
    }

    fun clearUnlockedChats() {
        _unlockedChatIds.value = emptySet()
    }

    fun unlockChatWithPasscode(conversationId: String, passcode: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val lock = withContext(Dispatchers.IO) { localDb.dao().getChatLock(conversationId) }
            if (lock == null) {
                _unlockedChatIds.value += conversationId
                onResult(true)
                return@launch
            }
            val ok = withContext(Dispatchers.Default) {
                CryptoVault.verifyOnly(passcode, lock.saltBase64, lock.verifierBase64)
            }
            if (ok) _unlockedChatIds.value += conversationId
            onResult(ok)
        }
    }

    fun setChatLock(conversationId: String, passcode: String, hideFromList: Boolean = false) {
        viewModelScope.launch {
            val (salt, verifier) = withContext(Dispatchers.Default) {
                CryptoVault.createVerifierOnly(passcode)
            }
            withContext(Dispatchers.IO) {
                localDb.dao().upsertChatLock(
                    ChatLockEntity(conversationId, salt, verifier, hideFromList)
                )
            }
            _unlockedChatIds.value -= conversationId
            _actionMessage.value = "Independent chat lock enabled."
        }
    }

    fun removeChatLock(conversationId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            localDb.dao().deleteChatLock(conversationId)
            _actionMessage.value = "Chat lock removed."
        }
    }

    fun sendEncryptedMessage(
        plaintext: String,
        disappearingSeconds: Long,
        replyToId: String? = null
    ) {
        val convId = _activeConversationId.value ?: return
        val peer = _activePeerProfile.value ?: return
        val body = plaintext.trim()
        if (body.isEmpty()) return

        viewModelScope.launch {
            val encrypted = withContext(Dispatchers.Default) {
                E2eeEngine.encryptMessage(
                    plaintext = body,
                    myPrivateKeyBase64 = identityKeyPair.privateKeyBase64,
                    peerPublicKeyBase64 = peer.publicKeyBase64,
                    conversationId = convId
                )
            }
            val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val res = repository.sendEncryptedMessage(
                conversationId = convId,
                recipientId = peer.userId,
                encryptedPayload = encrypted,
                disappearingSeconds = disappearingSeconds,
                replyToId = replyToId,
                messageId = msgId
            )
            if (res.isFailure) {
                // Save encrypted envelope to offline queue — never lose a user message!
                withContext(Dispatchers.IO) {
                    localDb.dao().enqueueMessage(
                        OutboundQueueEntity(
                            localId = msgId,
                            conversationId = convId,
                            recipientId = peer.userId,
                            peerPublicKeyBase64 = peer.publicKeyBase64,
                            ciphertextBase64 = encrypted.ciphertextBase64,
                            ivBase64 = encrypted.ivBase64,
                            disappearingSeconds = disappearingSeconds.toInt(),
                            replyToId = replyToId,
                            createdAtEpochMs = System.currentTimeMillis()
                        )
                    )
                }
                _actionMessage.value = "Offline: encrypted message queued locally for retry."
            }
        }
    }

    fun retryQueuedMessages() {
        viewModelScope.launch {
            val pending = outboundQueue.value
            for (item in pending) {
                val res = repository.sendEncryptedMessage(
                    conversationId = item.conversationId,
                    recipientId = item.recipientId,
                    encryptedPayload = E2eeEngine.EncryptedPayload(item.ciphertextBase64, item.ivBase64),
                    disappearingSeconds = item.disappearingSeconds.toLong(),
                    replyToId = item.replyToId,
                    messageId = item.localId
                )
                if (res.isSuccess) {
                    withContext(Dispatchers.IO) { localDb.dao().removeQueuedMessage(item.localId) }
                }
            }
        }
    }

    fun editMessage(messageId: String, newPlaintext: String) {
        val convId = _activeConversationId.value ?: return
        val peer = _activePeerProfile.value ?: return
        viewModelScope.launch {
            val enc = withContext(Dispatchers.Default) {
                E2eeEngine.encryptMessage(
                    newPlaintext.trim(),
                    identityKeyPair.privateKeyBase64,
                    peer.publicKeyBase64,
                    convId
                )
            }
            repository.editEncryptedMessage(convId, messageId, enc)
        }
    }

    fun deleteMessageForEveryone(messageId: String) {
        val convId = _activeConversationId.value ?: return
        val peer = _activePeerProfile.value ?: return
        viewModelScope.launch {
            val blank = withContext(Dispatchers.Default) {
                E2eeEngine.encryptMessage("", identityKeyPair.privateKeyBase64, peer.publicKeyBase64, convId)
            }
            repository.deleteMessageForEveryone(convId, messageId, blank)
        }
    }

    fun reactToMessage(messageId: String, emoji: String) {
        val convId = _activeConversationId.value ?: return
        viewModelScope.launch { repository.reactToMessage(convId, messageId, emoji) }
    }

    fun setDisappearingTimer(conversationId: String, seconds: Long) {
        viewModelScope.launch {
            repository.updateDisappearingTimer(conversationId, seconds)
            _actionMessage.value = if (seconds == 0L) "Disappearing messages turned off" else "Disappearing timer updated"
        }
    }

    fun clearLocalChatHistory(conversationId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            localDb.dao().clearConversationMessages(conversationId)
            val existing = conversationPrefs.value.firstOrNull { it.conversationId == conversationId }
                ?: ConversationPrefEntity(conversationId = conversationId)
            localDb.dao().upsertConversationPref(existing.copy(clearedBeforeEpochMs = System.currentTimeMillis()))
            _actionMessage.value = "Local encrypted history cleared for this device."
        }
    }

    fun updateConversationPref(conversationId: String, transform: (ConversationPrefEntity) -> ConversationPrefEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = conversationPrefs.value.firstOrNull { it.conversationId == conversationId }
                ?: ConversationPrefEntity(conversationId = conversationId)
            localDb.dao().upsertConversationPref(transform(existing))
        }
    }

    fun startCall(me: UserProfile, peer: UserProfile, callType: String, onStarted: (String) -> Unit) {
        viewModelScope.launch {
            val res = repository.startCallSignaling(me, peer, callType)
            res.onSuccess { onStarted(it) }
                .onFailure { _actionMessage.value = "Call signaling failed: ${it.localizedMessage}" }
        }
    }

    fun updateCallStatus(callId: String, status: String) {
        viewModelScope.launch { repository.updateCallStatus(callId, status) }
    }

    fun submitReport(targetId: String, targetType: String, reason: String, details: String) {
        viewModelScope.launch {
            val res = repository.submitReport(targetId, targetType, reason, details)
            _actionMessage.value = if (res.isSuccess) {
                "Report submitted (no E2EE keys or private messages shared)."
            } else "Failed to submit report."
        }
    }

    fun wipeLocalCacheOnly() {
        viewModelScope.launch(Dispatchers.IO) {
            localDb.dao().wipeAllMessages()
            _actionMessage.value = "Local encrypted message cache wiped."
        }
    }

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("SocialVM", "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private fun <T> Flow<T>.catchFirestore(label: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w("SocialVM", "Stream warning on $label: ${firestoreError?.message ?: error.message}")
        }
}

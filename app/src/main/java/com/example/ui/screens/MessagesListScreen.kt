package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.ChatLockEntity
import com.example.data.local.ConversationPrefEntity
import com.example.data.local.OutboundQueueEntity
import com.example.data.model.Conversation
import com.example.data.model.UiState
import com.example.ui.components.CryptoBadge
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.GhostAvatar
import com.example.ui.components.GlassCard
import com.example.ui.components.formatDuration
import com.example.ui.components.formatRelativeTime

@Composable
fun MessagesListScreen(
    currentUserId: String,
    conversationsState: UiState<List<Conversation>>,
    chatLocks: List<ChatLockEntity>,
    conversationPrefs: List<ConversationPrefEntity>,
    unlockedChatIds: Set<String>,
    outboundQueue: List<OutboundQueueEntity>,
    onRetryQueue: () -> Unit,
    onUnlockChat: (conversationId: String, passcode: String, onResult: (Boolean) -> Unit) -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onStartNewChat: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var pendingUnlockConv by remember { mutableStateOf<Conversation?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    val lockMap = remember(chatLocks) { chatLocks.associateBy { it.conversationId } }
    val prefMap = remember(conversationPrefs) { conversationPrefs.associateBy { it.conversationId } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter conversations by @handle") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (outboundQueue.isNotEmpty()) {
            item {
                GlassCard(borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("${outboundQueue.size} encrypted message(s) queued", style = MaterialTheme.typography.titleSmall)
                                Text("Will send once online", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        TextButton(onClick = onRetryQueue) { Text("Retry") }
                    }
                }
            }
        }

        when (conversationsState) {
            is UiState.Loading -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalArrangement = Arrangement.Center
                    ) { CircularProgressIndicator() }
                }
            }
            is UiState.Error -> {
                item {
                    GlassCard {
                        Text("Unable to load messages", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
                        Text(conversationsState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            is UiState.Success -> {
                val sorted = conversationsState.data
                    .filter { conv ->
                        val peerId = conv.participantUids.firstOrNull { it != currentUserId } ?: ""
                        val peerName = conv.peerUsernames[peerId] ?: ""
                        val q = search.trim().lowercase().removePrefix("@")
                        q.isEmpty() || peerName.lowercase().contains(q)
                    }
                    .sortedByDescending { prefMap[it.id]?.pinned == true }

                if (sorted.isEmpty()) {
                    item {
                        EmptyVaultState(
                            icon = Icons.Filled.Message,
                            title = "Zero plaintext conversations",
                            description = "Start a private chat to exchange ECDH P-256 + AES-256-GCM encrypted messages. Servers never hold decryption keys.",
                            actionLabel = "Start Encrypted Chat",
                            onAction = onStartNewChat
                        )
                    }
                } else {
                    items(sorted, key = { it.id }) { conv ->
                        val peerId = conv.participantUids.firstOrNull { it != currentUserId } ?: ""
                        val peerUsername = conv.peerUsernames[peerId] ?: "ghost_user"
                        val isLocked = lockMap.containsKey(conv.id) && conv.id !in unlockedChatIds
                        val pref = prefMap[conv.id]

                        GlassCard(
                            onClick = {
                                if (isLocked) {
                                    pinInput = ""
                                    pinError = null
                                    pendingUnlockConv = conv
                                } else {
                                    onOpenConversation(conv)
                                }
                            },
                            modifier = Modifier.testTag("conv_card_$peerUsername")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    GhostAvatar(peerUsername, size = 48.dp, highlightRing = !isLocked)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("@$peerUsername", style = MaterialTheme.typography.titleMedium)
                                            if (pref?.pinned == true) {
                                                Icon(Icons.Filled.PushPin, contentDescription = "Pinned", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                            }
                                            if (pref?.muted == true) {
                                                Icon(Icons.Filled.NotificationsOff, contentDescription = "Muted", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = if (isLocked) "Locked conversation · PIN required"
                                            else "E2EE envelope · Tap to decrypt locally",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isLocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        formatRelativeTime(conv.lastActivityAt?.toDate()?.time ?: 0L),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isLocked) {
                                        CryptoBadge("LOCKED", Icons.Filled.Lock, MaterialTheme.colorScheme.tertiary)
                                    } else if (conv.disappearingSeconds > 0) {
                                        CryptoBadge(formatDuration(conv.disappearingSeconds), Icons.Filled.Timer)
                                    } else {
                                        CryptoBadge("E2EE", Icons.Filled.EnhancedEncryption)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingUnlockConv?.let { conv ->
        AlertDialog(
            onDismissRequest = { pendingUnlockConv = null },
            title = { Text("Unlock Conversation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter this chat's independent PIN/passcode to decrypt messages locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it; pinError = null },
                        label = { Text("Chat PIN / Passcode") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUnlockChat(conv.id, pinInput) { ok ->
                        if (ok) {
                            pendingUnlockConv = null
                            onOpenConversation(conv)
                        } else {
                            pinError = "Incorrect chat passcode."
                        }
                    }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnlockConv = null }) { Text("Cancel") }
            }
        )
    }
}

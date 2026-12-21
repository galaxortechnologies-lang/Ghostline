package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.crypto.E2eeEngine
import com.example.data.model.DecryptedMessageItem
import com.example.data.model.UserProfile
import com.example.ui.components.CryptoBadge
import com.example.ui.components.GhostAvatar
import com.example.ui.components.formatClockTime
import com.example.ui.components.formatDuration

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    conversationId: String,
    currentUserId: String,
    myPublicKeyBase64: String,
    peer: UserProfile,
    messages: List<DecryptedMessageItem>,
    disappearingSeconds: Long,
    isChatLocked: Boolean,
    isMuted: Boolean,
    isPinned: Boolean,
    wallpaperId: String,
    textSizeSp: Int,
    initialDraft: String,
    onBack: () -> Unit,
    onSaveDraft: (String) -> Unit,
    onSendMessage: (String, String?) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onDeleteForEveryone: (String) -> Unit,
    onReact: (String, String) -> Unit,
    onSetDisappearing: (Long) -> Unit,
    onSetChatLock: (String) -> Unit,
    onRemoveChatLock: () -> Unit,
    onClearLocalHistory: () -> Unit,
    onToggleMute: () -> Unit,
    onTogglePin: () -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit
) {
    BackHandler { onBack() }

    var draft by remember(conversationId) { mutableStateOf(initialDraft) }
    var replyTarget by remember { mutableStateOf<DecryptedMessageItem?>(null) }
    var editingMsg by remember { mutableStateOf<DecryptedMessageItem?>(null) }
    var actionMsg by remember { mutableStateOf<DecryptedMessageItem?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showSafetyDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showSetLockDialog by remember { mutableStateOf(false) }
    var newChatPin by remember { mutableStateOf("") }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    val safetyNumber = remember(myPublicKeyBase64, peer.publicKeyBase64) {
        E2eeEngine.computeSafetyNumber(myPublicKeyBase64, peer.publicKeyBase64)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                when (wallpaperId) {
                    "PURE_DARK" -> Color.Black
                    "EMERALD_MIST" -> Color(0xFF061613)
                    else -> MaterialTheme.colorScheme.background
                }
            )
    ) {
        if (wallpaperId == "OBSIDIAN_GRID") {
            Image(
                painter = painterResource(id = R.drawable.img_wallpaper_obsidian),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.45f,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
        ) {
            // Header
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    GhostAvatar(peer.displayName, peer.photoBase64, size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f).clickable { showSafetyDialog = true }) {
                        Text(peer.displayName, style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "@${peer.username}" + if (disappearingSeconds > 0) " · ${formatDuration(disappearingSeconds)}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onStartAudioCall) {
                        Icon(Icons.Filled.Call, contentDescription = "Audio call")
                    }
                    IconButton(onClick = onStartVideoCall) {
                        Icon(Icons.Filled.Videocam, contentDescription = "Video call")
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Chat options")
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Verify Safety Number") },
                                leadingIcon = { Icon(Icons.Filled.VerifiedUser, null) },
                                onClick = { menuExpanded = false; showSafetyDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Disappearing Messages (${formatDuration(disappearingSeconds)})") },
                                leadingIcon = { Icon(Icons.Filled.Timer, null) },
                                onClick = { menuExpanded = false; showTimerDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isChatLocked) "Remove Chat PIN Lock" else "Lock This Chat (PIN)") },
                                leadingIcon = { Icon(Icons.Filled.Lock, null) },
                                onClick = {
                                    menuExpanded = false
                                    if (isChatLocked) onRemoveChatLock() else { newChatPin = ""; showSetLockDialog = true }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isPinned) "Unpin Chat" else "Pin Chat") },
                                onClick = { menuExpanded = false; onTogglePin() }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isMuted) "Unmute Notifications" else "Mute Notifications") },
                                onClick = { menuExpanded = false; onToggleMute() }
                            )
                            DropdownMenuItem(
                                text = { Text("Clear Local History") },
                                leadingIcon = { Icon(Icons.Filled.DeleteSweep, null) },
                                onClick = { menuExpanded = false; onClearLocalHistory() }
                            )
                        }
                    }
                }
            }

            // Messages list
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                        CryptoBadge("ECDH P-256 · AES-256-GCM ENCRYPTED", Icons.Filled.Security)
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    val mine = msg.senderId == currentUserId
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { if (!msg.deletedForAll) actionMsg = msg }
                                ),
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (mine) 18.dp else 4.dp,
                                bottomEnd = if (mine) 4.dp else 18.dp
                            ),
                            color = if (mine) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                                if (!msg.replyToId.isNullOrBlank()) {
                                    Text(
                                        "Replying to encrypted message",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.height(3.dp))
                                }
                                Text(
                                    text = msg.plaintext,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = textSizeSp.sp,
                                        fontStyle = if (msg.deletedForAll) FontStyle.Italic else FontStyle.Normal
                                    ),
                                    color = if (msg.deletedForAll) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatClockTime(msg.createdAtEpochMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (msg.edited) {
                                        Text("edited", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (msg.isQueuedOffline) {
                                        Icon(Icons.Filled.Schedule, contentDescription = "Queued offline", modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.tertiary)
                                    }
                                    if (!msg.reactionEmoji.isNullOrBlank()) {
                                        Text(msg.reactionEmoji, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Reply / Edit banner
            if (replyTarget != null || editingMsg != null) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (editingMsg != null) "Editing encrypted message" else "Replying to: ${replyTarget?.plaintext?.take(40)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { replyTarget = null; editingMsg = null }) { Text("Cancel") }
                    }
                }
            }

            // Composer
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            onSaveDraft(it)
                        },
                        placeholder = { Text("Encrypted message…") },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f).testTag("chat_message_input")
                    )
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_send_button")
                            .clickable(enabled = draft.isNotBlank()) {
                                val text = draft.trim()
                                draft = ""
                                onSaveDraft("")
                                val editing = editingMsg
                                if (editing != null) {
                                    onEditMessage(editing.id, text)
                                    editingMsg = null
                                } else {
                                    onSendMessage(text, replyTarget?.id)
                                    replyTarget = null
                                }
                            },
                        shape = CircleShape,
                        color = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send encrypted message",
                                tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Message Action Dialog
    actionMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = { actionMsg = null },
            title = { Text("Message Options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("👍", "❤️", "🔒", "🔥", "😂").forEach { emoji ->
                            Surface(
                                modifier = Modifier.size(48.dp).clickable {
                                    onReact(msg.id, emoji)
                                    actionMsg = null
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Box(contentAlignment = Alignment.Center) { Text(emoji, fontSize = 20.sp) }
                            }
                        }
                    }
                    TextButton(onClick = { replyTarget = msg; actionMsg = null }) { Text("Reply") }
                    if (msg.senderId == currentUserId) {
                        TextButton(onClick = { editingMsg = msg; draft = msg.plaintext; actionMsg = null }) { Text("Edit Message") }
                        TextButton(onClick = { onDeleteForEveryone(msg.id); actionMsg = null }) {
                            Text("Delete for Everyone", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { actionMsg = null }) { Text("Close") } }
        )
    }

    // Safety Number Dialog
    if (showSafetyDialog) {
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            title = { Text("Verify Safety Number") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Compare this 60-digit code with @${peer.username} on a trusted channel to confirm no key substitution occurred.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = safetyNumber,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 15.sp, lineHeight = 24.sp),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    Text(
                        "Algorithm: ${E2eeEngine.CRYPTO_VERSION}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { Button(onClick = { showSafetyDialog = false }) { Text("Done") } }
        )
    }

    // Disappearing Messages Dialog
    if (showTimerDialog) {
        val options = listOf(
            0L to "Off",
            30L to "30 seconds",
            60L to "1 minute",
            300L to "5 minutes",
            3600L to "1 hour",
            86_400L to "24 hours",
            604_800L to "7 days",
            2_592_000L to "30 days"
        )
        AlertDialog(
            onDismissRequest = { showTimerDialog = false },
            title = { Text("Disappearing Messages") },
            text = {
                Column {
                    Text(
                        "Note: Disappearing timers cannot prevent a recipient from taking a photo or recording their screen.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    options.forEach { (secs, label) ->
                        TextButton(
                            onClick = { onSetDisappearing(secs); showTimerDialog = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                label,
                                color = if (disappearingSeconds == secs) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTimerDialog = false }) { Text("Close") } }
        )
    }

    // Set Independent Chat Lock Dialog
    if (showSetLockDialog) {
        AlertDialog(
            onDismissRequest = { showSetLockDialog = false },
            title = { Text("Set Independent Chat Lock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Protected by its own salted PBKDF2-HMAC-SHA256 verifier. Previews are hidden in the chat list.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newChatPin,
                        onValueChange = { newChatPin = it },
                        label = { Text("PIN or passcode (4+ chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newChatPin.length >= 4,
                    onClick = { onSetChatLock(newChatPin); showSetLockDialog = false }
                ) { Text("Enable Lock") }
            },
            dismissButton = { TextButton(onClick = { showSetLockDialog = false }) { Text("Cancel") } }
        )
    }
}

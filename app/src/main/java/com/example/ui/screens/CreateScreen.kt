package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.example.core.media.MediaSanitizer
import com.example.data.model.UserProfile
import com.example.ui.components.CryptoBadge
import com.example.ui.components.GhostAvatar
import com.example.ui.components.GlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CreateScreen(
    initialTab: Int = 0,
    me: UserProfile,
    users: List<UserProfile>,
    isBusy: Boolean,
    onCreatePost: (caption: String, imageBase64: String?, visibility: String) -> Unit,
    onCreateStory: (text: String, bgHex: String, imageBase64: String?, visibility: String) -> Unit,
    onStartChat: (UserProfile) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) } // 0: Post, 1: Story, 2: Encrypted Chat

    var postCaption by remember { mutableStateOf("") }
    var postImage by remember { mutableStateOf<String?>(null) }
    var postVisibility by remember { mutableStateOf("PUBLIC") }

    var storyText by remember { mutableStateOf("") }
    var storyImage by remember { mutableStateOf<String?>(null) }
    var storyBgHex by remember { mutableStateOf("#093A28") }
    var storyVisibility by remember { mutableStateOf("EVERYONE") }

    val postPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { MediaSanitizer.uriToStrippedBase64(context, uri) }
                res.onSuccess { postImage = it }
            }
        }
    }
    val storyPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { MediaSanitizer.uriToStrippedBase64(context, uri) }
                res.onSuccess { storyImage = it }
            }
        }
    }

    val storyColors = listOf("#093A28", "#0A3248", "#2C1D56", "#4C1120", "#1E293B", "#3E2904")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Create", style = MaterialTheme.typography.headlineLarge)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Post", "24h Story", "E2EE Chat").forEachIndexed { idx, label ->
                val selected = tab == idx
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("create_tab_$idx")
                        .clickable { tab = idx },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        when (tab) {
            0 -> {
                GlassCard {
                    CryptoBadge("EXIF & GPS AUTOMATICALLY STRIPPED", Icons.Filled.Security)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = postCaption,
                        onValueChange = { postCaption = it.take(1000) },
                        label = { Text("Share an update…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("post_caption_input")
                    )
                    Spacer(Modifier.height(12.dp))

                    val postBmp = remember(postImage) { MediaSanitizer.decodeBase64Bitmap(postImage) }
                    if (postBmp != null) {
                        Image(
                            bitmap = postBmp.asImageBitmap(),
                            contentDescription = "Selected post image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { postPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (postImage == null) "Add Image" else "Swap Image")
                        }
                        if (postImage != null) {
                            OutlinedButton(onClick = { postImage = null }) { Text("Remove") }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Visibility", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PUBLIC" to "Public", "FOLLOWERS" to "Only Me / Private").forEach { (key, label) ->
                            val selected = postVisibility == key
                            Surface(
                                modifier = Modifier.weight(1f).height(48.dp).clickable { postVisibility = key },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        if (key == "PUBLIC") Icons.Filled.Public else Icons.Filled.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            onCreatePost(postCaption, postImage, postVisibility)
                            postCaption = ""
                            postImage = null
                        },
                        enabled = !isBusy && (postCaption.isNotBlank() || postImage != null),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("publish_post_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Text("Publish Post")
                    }
                }
            }

            1 -> {
                val previewColor = remember(storyBgHex) { Color(storyBgHex.toColorInt()) }
                val storyBmp = remember(storyImage) { MediaSanitizer.decodeBase64Bitmap(storyImage) }
                GlassCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(previewColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (storyBmp != null) {
                            Image(
                                bitmap = storyBmp.asImageBitmap(),
                                contentDescription = "Story preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                        }
                        Text(
                            text = storyText.ifBlank { "Expires automatically in 24h" },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        storyColors.forEach { hex ->
                            Surface(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable { storyBgHex = hex },
                                shape = CircleShape,
                                color = Color(hex.toColorInt()),
                                border = BorderStroke(
                                    width = if (storyBgHex == hex) 2.5.dp else 1.dp,
                                    color = if (storyBgHex == hex) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f)
                                )
                            ) {}
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = storyText,
                        onValueChange = { storyText = it.take(300) },
                        label = { Text("Story text overlay") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("story_text_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { storyPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (storyImage == null) "Attach Background Image" else "Change Image")
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            onCreateStory(storyText, storyBgHex, storyImage, storyVisibility)
                            storyText = ""
                            storyImage = null
                        },
                        enabled = !isBusy && (storyText.isNotBlank() || storyImage != null),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("publish_story_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Share 24h Story")
                    }
                }
            }

            else -> {
                val peers = remember(users, me.userId) { users.filter { it.userId != me.userId } }
                if (peers.isEmpty()) {
                    GlassCard {
                        Text("No discoverable users available yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Sign in with a second Google account on another device to exchange live ECDH P-256 encrypted messages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    peers.forEach { peer ->
                        GlassCard(onClick = { onStartChat(peer) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    GhostAvatar(peer.displayName, peer.photoBase64, size = 44.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(peer.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text("@${peer.username} · ${peer.safetyFingerprint}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Icon(Icons.Filled.Message, contentDescription = "Start chat", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

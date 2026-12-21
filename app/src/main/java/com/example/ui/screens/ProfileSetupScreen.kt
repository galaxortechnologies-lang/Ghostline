package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.media.MediaSanitizer
import com.example.data.remote.GhostlineRepository
import com.example.ui.components.CryptoBadge
import com.example.ui.components.GhostAvatar
import com.example.ui.components.GlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileSetupScreen(
    safetyFingerprint: String,
    usernameAvailable: Boolean?,
    isBusy: Boolean,
    errorMessage: String?,
    onCheckUsername: (String) -> Unit,
    onSubmit: (username: String, displayName: String, bio: String, photoBase64: String, privateAccount: Boolean, discoverable: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var photoBase64 by remember { mutableStateOf("") }
    var privateAccount by remember { mutableStateOf(true) }
    var discoverable by remember { mutableStateOf(true) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    MediaSanitizer.uriToStrippedBase64(context, uri, maxDimensionPx = 420, quality = 70, maxBytes = 90_000)
                }
                res.onSuccess { photoBase64 = it }
            }
        }
    }

    LaunchedEffect(username) {
        if (username.length >= 3) {
            delay(350)
            onCheckUsername(username)
        }
    }

    val normalized = GhostlineRepository.normalizeUsername(username)
    val canSubmit = normalized.length in 3..24 && usernameAvailable == true && !isBusy

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Claim your private handle", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Usernames are unique and case-insensitive. Photos are automatically stripped of EXIF & GPS metadata before saving.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.clickable {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    GhostAvatar(
                        displayName = displayName.ifBlank { username.ifBlank { "G" } },
                        photoBase64 = photoBase64,
                        size = 76.dp,
                        highlightRing = true
                    )
                }
                Column {
                    Button(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (photoBase64.isEmpty()) "Add Photo" else "Change Photo")
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Uses zero-permission Photo Picker",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = GhostlineRepository.normalizeUsername(it).take(24) },
                label = { Text("Unique username") },
                prefix = { Text("@") },
                singleLine = true,
                trailingIcon = {
                    if (normalized.length >= 3 && usernameAvailable != null) {
                        Icon(
                            imageVector = if (usernameAvailable) Icons.Filled.CheckCircle else Icons.Filled.Error,
                            contentDescription = if (usernameAvailable) "Available" else "Unavailable",
                            tint = if (usernameAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                },
                supportingText = {
                    Text(
                        when {
                            normalized.length < 3 -> "3-24 chars: lowercase letters, digits, underscore."
                            usernameAvailable == true -> "@$normalized is available"
                            usernameAvailable == false -> "@$normalized is reserved or already taken"
                            else -> "Checking availability…"
                        },
                        color = when {
                            usernameAvailable == true -> MaterialTheme.colorScheme.primary
                            usernameAvailable == false -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("username_input")
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(50) },
                label = { Text("Display name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("display_name_input")
            )

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(220) },
                label = { Text("Bio (optional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Private account", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Require approval for follow requests.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = privateAccount, onCheckedChange = { privateAccount = it })
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Discoverable in search", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Allow others to find your @handle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = discoverable, onCheckedChange = { discoverable = it })
                }
            }

            GlassCard {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        CryptoBadge("EC P-256 KEY READY", Icons.Filled.Key)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Fingerprint: $safetyFingerprint",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    onSubmit(
                        normalized,
                        displayName.ifBlank { normalized },
                        bio,
                        photoBase64,
                        privateAccount,
                        discoverable
                    )
                },
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("claim_handle_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text("Activate Ghostline Account", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

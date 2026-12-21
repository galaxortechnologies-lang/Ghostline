package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.media.MediaSanitizer
import com.example.data.model.BlockedUser
import com.example.data.model.UserProfile
import com.example.ui.components.CryptoBadge
import com.example.ui.components.GhostAvatar
import com.example.ui.components.GlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SecuritySubPage {
    SECURITY_CENTER,
    PRIVACY_AUDIT,
    DEVICES,
    BACKUP,
    STORAGE,
    PRIVACY_POLICY,
    CUSTOMIZATION
}

@Composable
fun ProfileScreen(
    me: UserProfile,
    followersCount: Int,
    followingCount: Int,
    blockedUsers: List<BlockedUser>,
    auditScore: Int?,
    hasAppLock: Boolean,
    onEditProfile: (displayName: String, bio: String, website: String, photoBase64: String?) -> Unit,
    onUnblock: (String) -> Unit,
    onOpenSubPage: (SecuritySubPage) -> Unit,
    onPanicLock: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showEdit by remember { mutableStateOf(false) }
    var showBlocked by remember { mutableStateOf(false) }

    var editName by remember(me.displayName) { mutableStateOf(me.displayName) }
    var editBio by remember(me.bio) { mutableStateOf(me.bio) }
    var editSite by remember(me.website) { mutableStateOf(me.website) }
    var editPhoto by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    MediaSanitizer.uriToStrippedBase64(context, uri, maxDimensionPx = 420, quality = 70, maxBytes = 90_000)
                }
                res.onSuccess { editPhoto = it }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    GhostAvatar(me.displayName, me.photoBase64, size = 72.dp, highlightRing = true)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(me.displayName, style = MaterialTheme.typography.headlineSmall)
                        Text("@${me.username}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CryptoBadge(if (me.privateAccount) "PRIVATE" else "PUBLIC", Icons.Filled.Lock)
                            if (hasAppLock) CryptoBadge("VAULT LOCKED", Icons.Filled.Security)
                        }
                    }
                }
                if (me.bio.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(me.bio, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$followersCount", style = MaterialTheme.typography.titleLarge)
                        Text("Followers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$followingCount", style = MaterialTheme.typography.titleLarge)
                        Text("Following", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (auditScore != null) "$auditScore%" else "--", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Audit Score", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                CryptoBadge("KEY: ${me.safetyFingerprint}", Icons.Filled.Key)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showEdit = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Edit, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit Profile")
                    }
                    Button(
                        onClick = onPanicLock,
                        modifier = Modifier.weight(1f).testTag("profile_panic_lock_button")
                    ) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Panic Lock")
                    }
                }
            }
        }

        item {
            Text("Privacy & Security", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        }

        item {
            GlassCard {
                ProfileMenuRow(
                    icon = Icons.Filled.Security,
                    title = "Security Center & Privacy",
                    subtitle = "App lock, FLAG_SECURE, auto-lock, notifications",
                    onClick = { onOpenSubPage(SecuritySubPage.SECURITY_CENTER) }
                )
                ProfileMenuRow(
                    icon = Icons.Filled.FactCheck,
                    title = "Privacy Audit",
                    subtitle = "Live risk scan of permissions, keys & config",
                    onClick = { onOpenSubPage(SecuritySubPage.PRIVACY_AUDIT) }
                )
                ProfileMenuRow(
                    icon = Icons.Filled.Devices,
                    title = "Device Session Control",
                    subtitle = "Inspect and revoke active device sessions",
                    onClick = { onOpenSubPage(SecuritySubPage.DEVICES) }
                )
                ProfileMenuRow(
                    icon = Icons.Filled.Backup,
                    title = "Zero-Knowledge Backup",
                    subtitle = "Export/restore passphrase-encrypted archive",
                    onClick = { onOpenSubPage(SecuritySubPage.BACKUP) }
                )
            }
        }

        item {
            Text("App & Data", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        }

        item {
            GlassCard {
                ProfileMenuRow(
                    icon = Icons.Filled.Palette,
                    title = "Theme & Appearance",
                    subtitle = "Obsidian, AMOLED, Light, accents, wallpaper",
                    onClick = { onOpenSubPage(SecuritySubPage.CUSTOMIZATION) }
                )
                ProfileMenuRow(
                    icon = Icons.Filled.Storage,
                    title = "Local Encrypted Storage",
                    subtitle = "Sandbox directory breakdown & cache wipe",
                    onClick = { onOpenSubPage(SecuritySubPage.STORAGE) }
                )
                ProfileMenuRow(
                    icon = Icons.Filled.Block,
                    title = "Blocked Accounts (${blockedUsers.size})",
                    subtitle = "Manage restricted & blocked handles",
                    onClick = { showBlocked = true }
                )
                ProfileMenuRow(
                    icon = Icons.Filled.Policy,
                    title = "Privacy Policy & Architecture",
                    subtitle = "Transparent data & E2EE trade-off summary",
                    onClick = { onOpenSubPage(SecuritySubPage.PRIVACY_POLICY) }
                )
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("sign_out_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }

    if (showEdit) {
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (editPhoto != null) "Photo selected (EXIF stripped)" else "Change Photo (Zero-Permission)")
                    }
                    OutlinedTextField(editName, { editName = it.take(50) }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(editBio, { editBio = it.take(220) }, label = { Text("Bio") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(editSite, { editSite = it.take(120) }, label = { Text("Website") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onEditProfile(editName, editBio, editSite, editPhoto)
                    editPhoto = null
                    showEdit = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEdit = false }) { Text("Cancel") } }
        )
    }

    if (showBlocked) {
        AlertDialog(
            onDismissRequest = { showBlocked = false },
            title = { Text("Blocked Accounts") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (blockedUsers.isEmpty()) {
                        Text("No blocked accounts.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        blockedUsers.forEach { b ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("@${b.blockedUsername}", style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { onUnblock(b.blockedId) }) { Text("Unblock") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBlocked = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

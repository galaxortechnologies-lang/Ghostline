package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.crypto.CryptoVault
import com.example.core.security.AuditSeverity
import com.example.core.security.PrivacyAuditReport
import com.example.data.local.AppPreferences
import com.example.data.local.SandboxStorage
import com.example.data.local.SecurityEventEntity
import com.example.data.model.DeviceSession
import com.example.data.model.UserProfile
import com.example.ui.components.CryptoBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.formatBytes
import com.example.ui.components.formatRelativeTime

@Composable
fun SecuritySubScreen(
    page: SecuritySubPage,
    me: UserProfile,
    prefs: AppPreferences,
    auditReport: PrivacyAuditReport?,
    devices: List<DeviceSession>,
    storageBreakdown: List<SandboxStorage.StorageBreakdown>,
    securityEvents: List<SecurityEventEntity>,
    onBack: () -> Unit,
    onRunAudit: () -> Unit,
    onRefreshStorage: () -> Unit,
    onClearCache: () -> Unit,
    onWipeLocalMessages: () -> Unit,
    onRevokeDevice: (String) -> Unit,
    onToggleScreenshotProtection: (Boolean) -> Unit,
    onSetAutoLockTimeout: (Int) -> Unit,
    onSetNotificationMode: (String) -> Unit,
    onSetupLock: (String, CryptoVault.LockMethod) -> Unit,
    onDisableLock: () -> Unit,
    onPanicLock: () -> Unit,
    onUpdatePrivacy: (privateAccount: Boolean?, discoverable: Boolean?, readReceipts: Boolean?, onlineVisible: Boolean?) -> Unit,
    onExportBackup: (Uri, String) -> Unit,
    onRestoreBackup: (Uri, String) -> Unit
) {
    BackHandler { onBack() }

    LaunchedEffect(page) {
        if (page == SecuritySubPage.PRIVACY_AUDIT) onRunAudit()
        if (page == SecuritySubPage.STORAGE) onRefreshStorage()
    }

    var showChangeLockDialog by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var backupPassphrase by remember { mutableStateOf("") }
    var restorePassphrase by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && backupPassphrase.length >= 8) {
            onExportBackup(uri, backupPassphrase)
            backupPassphrase = ""
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && restorePassphrase.length >= 8) {
            onRestoreBackup(uri, restorePassphrase)
            restorePassphrase = ""
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = when (page) {
                    SecuritySubPage.SECURITY_CENTER -> "Security Center"
                    SecuritySubPage.PRIVACY_AUDIT -> "Privacy Audit"
                    SecuritySubPage.DEVICES -> "Device Session Control"
                    SecuritySubPage.BACKUP -> "Zero-Knowledge Backup"
                    SecuritySubPage.STORAGE -> "Local Encrypted Storage"
                    SecuritySubPage.PRIVACY_POLICY -> "Privacy Policy & Architecture"
                    SecuritySubPage.CUSTOMIZATION -> "Appearance"
                },
                style = MaterialTheme.typography.titleLarge
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (page) {
                SecuritySubPage.SECURITY_CENTER -> {
                    item {
                        GlassCard(borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Panic Lock", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                                    Text(
                                        "Immediately zero in-memory decryption keys and snap to the neutral locked screen.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Button(onClick = onPanicLock) { Text("Lock Now") }
                            }
                        }
                    }

                    item {
                        GlassCard {
                            Text("Application Lock", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (prefs.hasAppLock) "Active: ${prefs.lockMethod.label} · PBKDF2-HMAC-SHA256 (${CryptoVault.KDF_ITERATIONS} iterations)"
                                else "Disabled — recommended to enable a 6-digit PIN or password.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { newPin = ""; showChangeLockDialog = true }, modifier = Modifier.weight(1f)) {
                                    Text(if (prefs.hasAppLock) "Change Lock" else "Enable Lock")
                                }
                                if (prefs.hasAppLock) {
                                    OutlinedButton(onClick = onDisableLock, modifier = Modifier.weight(1f)) {
                                        Text("Disable")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        GlassCard {
                            Text("Device Privacy Controls", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            ToggleRow(
                                title = "Screenshot & Recents Protection",
                                subtitle = "Enables Android FLAG_SECURE (note: external cameras cannot be blocked).",
                                checked = prefs.screenshotProtectionEnabled,
                                onChecked = onToggleScreenshotProtection
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("Auto-lock timeout", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0 to "Immediate", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (secs, label) ->
                                    val selected = prefs.autoLockTimeoutSeconds == secs
                                    if (selected) {
                                        Button(onClick = { onSetAutoLockTimeout(secs) }, modifier = Modifier.weight(1f)) { Text(label) }
                                    } else {
                                        OutlinedButton(onClick = { onSetAutoLockTimeout(secs) }, modifier = Modifier.weight(1f)) { Text(label) }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("Notification Privacy", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            listOf("GENERIC" to "Generic 'New message'", "USERNAME" to "Username only", "SILENT" to "Silent", "NONE" to "Off").forEach { (code, label) ->
                                TextButton(onClick = { onSetNotificationMode(code) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(label, color = if (prefs.notificationMode == code) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }

                    item {
                        GlassCard {
                            Text("Account Privacy", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            ToggleRow("Private account", "Require follow request approval.", me.privateAccount) {
                                onUpdatePrivacy(it, null, null, null)
                            }
                            ToggleRow("Discoverable in search", "Allow finding your @handle.", me.discoverable) {
                                onUpdatePrivacy(null, it, null, null)
                            }
                            ToggleRow("Read receipts", "Notify senders when decrypted messages are opened.", me.readReceiptsEnabled) {
                                onUpdatePrivacy(null, null, it, null)
                            }
                            ToggleRow("Online status", "Share active status indicator.", me.onlineStatusVisible) {
                                onUpdatePrivacy(null, null, null, it)
                            }
                        }
                    }

                    item {
                        Text("Recent Security Events (Local Only)", style = MaterialTheme.typography.titleSmall)
                    }
                    items(securityEvents.take(10), key = { it.id }) { ev ->
                        GlassCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ev.eventType, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(formatRelativeTime(ev.timestampEpochMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(ev.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                SecuritySubPage.PRIVACY_AUDIT -> {
                    item {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Privacy Score", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "${auditReport?.score ?: 0}%",
                                        style = MaterialTheme.typography.displaySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "${auditReport?.passedCount ?: 0} passed · ${auditReport?.warnCount ?: 0} warnings · ${auditReport?.riskCount ?: 0} risks",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(onClick = onRunAudit) { Text("Re-scan") }
                            }
                        }
                    }
                    items(auditReport?.items.orEmpty(), key = { it.id }) { item ->
                        val color = when (item.severity) {
                            AuditSeverity.PASS -> MaterialTheme.colorScheme.primary
                            AuditSeverity.WARN -> MaterialTheme.colorScheme.tertiary
                            AuditSeverity.RISK -> MaterialTheme.colorScheme.error
                        }
                        GlassCard(borderColor = color.copy(alpha = 0.4f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = when (item.severity) {
                                        AuditSeverity.PASS -> Icons.Filled.CheckCircle
                                        AuditSeverity.WARN -> Icons.Filled.Warning
                                        AuditSeverity.RISK -> Icons.Filled.Error
                                    },
                                    contentDescription = item.severity.name,
                                    tint = color,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    item.recommendation?.let {
                                        Spacer(Modifier.height(4.dp))
                                        Text("Tip: $it", style = MaterialTheme.typography.labelSmall, color = color)
                                    }
                                }
                            }
                        }
                    }
                }

                SecuritySubPage.DEVICES -> {
                    item {
                        GlassCard {
                            Text(
                                "Each linked device maintains its own session record. Revoking marks a session as untrusted immediately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (devices.isEmpty()) {
                        item {
                            GlassCard { Text("No devices registered yet.", style = MaterialTheme.typography.bodyMedium) }
                        }
                    } else {
                        items(devices, key = { it.id }) { dev ->
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Filled.Devices, null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(dev.deviceName, style = MaterialTheme.typography.titleSmall)
                                            Text("${dev.platform} · ${formatRelativeTime(dev.lastActiveAt?.toDate()?.time ?: 0L)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (dev.status == "ACTIVE") {
                                        OutlinedButton(onClick = { onRevokeDevice(dev.id) }) { Text("Revoke") }
                                    } else {
                                        CryptoBadge("REVOKED", Icons.Filled.Error, MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                SecuritySubPage.BACKUP -> {
                    item {
                        GlassCard {
                            CryptoBadge("ZERO-KNOWLEDGE · PBKDF2 + AES-256-GCM", Icons.Filled.Lock)
                            Spacer(Modifier.height(10.dp))
                            Text("Export Encrypted Backup", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Encrypted strictly on your device using a passphrase you choose. Neither Ghostline nor any storage provider can read the backup key. Losing the passphrase makes recovery impossible.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = backupPassphrase,
                                onValueChange = { backupPassphrase = it },
                                label = { Text("Backup passphrase (8+ chars)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                enabled = backupPassphrase.length >= 8,
                                onClick = { exportLauncher.launch("ghostline_zk_backup_${System.currentTimeMillis()}.json") },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Export via Storage Access Framework") }
                        }
                    }

                    item {
                        GlassCard {
                            Text("Verify & Restore Backup", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = restorePassphrase,
                                onValueChange = { restorePassphrase = it },
                                label = { Text("Enter backup passphrase") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                enabled = restorePassphrase.length >= 8,
                                onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Select Backup File to Restore") }
                        }
                    }
                }

                SecuritySubPage.STORAGE -> {
                    item {
                        val total = storageBreakdown.sumOf { it.bytes }
                        GlassCard {
                            Text("Total Sandbox Usage", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatBytes(total), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Stored exclusively in app-private internal storage. Zero external storage permissions required.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onClearCache, modifier = Modifier.weight(1f)) { Text("Clear Cache") }
                                OutlinedButton(onClick = onWipeLocalMessages, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Wipe Cache DB")
                                }
                            }
                        }
                    }
                    items(storageBreakdown, key = { it.folderName }) { folder ->
                        GlassCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("ghostline/${folder.folderName}/", style = MaterialTheme.typography.labelMedium)
                                Text("${formatBytes(folder.bytes)} (${folder.fileCount} files)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                SecuritySubPage.PRIVACY_POLICY -> {
                    item {
                        GlassCard {
                            Text("What stays on your device", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "• EC P-256 private identity key (sealed with AndroidKeyStore)\n• App lock & per-chat PIN verifiers (PBKDF2-HMAC-SHA256, 120k iterations)\n• Decrypted message views, drafts, local security audit logs, and cached settings\n• Zero-knowledge backup encryption keys",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item {
                        GlassCard {
                            Text("What passes through the server", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "• Normalized @username, display name, bio, public key, and privacy flags\n• AES-256-GCM encrypted message ciphertext + IV (server cannot decrypt)\n• Participant IDs, timestamps, follow requests, public posts, 24h stories, and call signaling state\n• Google Sign-In UID used only for authentication (never displayed publicly)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item {
                        GlassCard {
                            Text("Honest Security Limitations", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "• No mobile app can guarantee absolute anonymity or resist a compromised/rooted OS.\n• FLAG_SECURE hides app switcher previews & most OS screenshots, but cannot stop external cameras.\n• Local deletion removes encrypted app records; it cannot promise forensic erasure from flash memory.\n• Audio/video calls currently perform live Firestore signaling; real media relay requires deploying a STUN/TURN (coturn) server.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                SecuritySubPage.CUSTOMIZATION -> {}
            }
        }
    }

    if (showChangeLockDialog) {
        AlertDialog(
            onDismissRequest = { showChangeLockDialog = false },
            title = { Text("Configure App Lock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter a 6-12 digit PIN or strong password (8+ chars). Protected with random 32-byte salt + PBKDF2-HMAC-SHA256.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it },
                        label = { Text("New PIN / password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newPin.length >= 6,
                    onClick = {
                        val method = if (newPin.all { it.isDigit() }) CryptoVault.LockMethod.PIN_6 else CryptoVault.LockMethod.PASSWORD
                        onSetupLock(newPin, method)
                        showChangeLockDialog = false
                    }
                ) { Text("Save Lock") }
            },
            dismissButton = { TextButton(onClick = { showChangeLockDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

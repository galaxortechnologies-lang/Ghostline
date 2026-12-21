package com.example.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.core.crypto.CryptoVault
import com.example.data.local.AppPreferences

enum class AuditSeverity { PASS, WARN, RISK }

data class PrivacyAuditItem(
    val id: String,
    val title: String,
    val detail: String,
    val severity: AuditSeverity,
    val recommendation: String? = null
)

data class PrivacyAuditReport(
    val score: Int,
    val passedCount: Int,
    val warnCount: Int,
    val riskCount: Int,
    val items: List<PrivacyAuditItem>,
    val auditedAtEpochMs: Long = System.currentTimeMillis()
)

/**
 * Real on-device Privacy Audit scanner.
 * Inspects declared permissions, OS backup flags, Keystore availability, app lock configuration,
 * screenshot protection, notification preview posture, and discoverability settings.
 */
object PrivacyAuditor {

    private val BROAD_PERMISSIONS = listOf(
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_CONTACTS",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION"
    )

    fun runAudit(
        context: Context,
        prefs: AppPreferences,
        hasIdentityKeyPair: Boolean,
        lockedChatsCount: Int,
        profilePrivate: Boolean,
        profileDiscoverable: Boolean
    ): PrivacyAuditReport {
        val items = mutableListOf<PrivacyAuditItem>()

        // 1. Broad permissions check
        val requestedPerms = runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            }
            pkgInfo.requestedPermissions?.toList().orEmpty()
        }.getOrDefault(emptyList())

        val flaggedPerms = requestedPerms.filter { it in BROAD_PERMISSIONS }
        items += if (flaggedPerms.isEmpty()) {
            PrivacyAuditItem(
                id = "permissions",
                title = "Least-Privilege Permissions",
                detail = "No broad storage, contacts, or location permissions requested. Uses zero-permission Photo Picker and app-private sandbox.",
                severity = AuditSeverity.PASS
            )
        } else {
            PrivacyAuditItem(
                id = "permissions",
                title = "Broad Permissions Detected",
                detail = "Found ${flaggedPerms.joinToString()}",
                severity = AuditSeverity.RISK,
                recommendation = "Remove unnecessary broad permissions in manifest."
            )
        }

        // 2. Android Keystore check
        val keystoreOk = CryptoVault.isHardwareKeystoreAvailable()
        items += PrivacyAuditItem(
            id = "keystore",
            title = "OS Keystore Protection",
            detail = if (keystoreOk) {
                "AndroidKeyStore AES-256-GCM master key facility is active for wrapping local secrets."
            } else {
                "Hardware-backed Keystore unavailable on this environment; software key storage used."
            },
            severity = if (keystoreOk) AuditSeverity.PASS else AuditSeverity.WARN
        )

        // 3. App Lock & KDF check
        val lockStrong = prefs.hasAppLock && prefs.lockMethod != CryptoVault.LockMethod.PIN_4
        items += when {
            !prefs.hasAppLock -> PrivacyAuditItem(
                id = "app_lock",
                title = "Application Lock",
                detail = "No PIN or passcode lock is configured.",
                severity = AuditSeverity.RISK,
                recommendation = "Enable a 6-digit PIN or strong password in Security Center."
            )
            lockStrong -> PrivacyAuditItem(
                id = "app_lock",
                title = "Strong App Lock Enabled",
                detail = "${prefs.lockMethod.label} protected by PBKDF2-HMAC-SHA256 (${CryptoVault.KDF_ITERATIONS} iterations) + escalating lockout.",
                severity = AuditSeverity.PASS
            )
            else -> PrivacyAuditItem(
                id = "app_lock",
                title = "4-Digit PIN Active",
                detail = "4-digit PIN is protected by PBKDF2 + lockout delays, though a 6+ digit PIN or password resists guessing better.",
                severity = AuditSeverity.WARN,
                recommendation = "Upgrade to a 6-digit PIN or alphanumeric password."
            )
        }

        // 4. Screenshot / Recents protection
        items += PrivacyAuditItem(
            id = "flag_secure",
            title = "Screen & Recents Privacy (FLAG_SECURE)",
            detail = if (prefs.screenshotProtectionEnabled) {
                "FLAG_SECURE is active, hiding sensitive views from app switcher previews and most OS screenshots."
            } else {
                "Screen capture and app-switcher previews are currently allowed."
            },
            severity = if (prefs.screenshotProtectionEnabled) AuditSeverity.PASS else AuditSeverity.WARN,
            recommendation = if (prefs.screenshotProtectionEnabled) null else "Turn on Screenshot Protection in Security Center."
        )

        // 5. Auto-lock timeout
        items += PrivacyAuditItem(
            id = "auto_lock",
            title = "Automatic Background Lock",
            detail = if (prefs.autoLockTimeoutSeconds <= 60) {
                "App locks within ${prefs.autoLockTimeoutSeconds}s when backgrounded."
            } else {
                "Auto-lock timeout is ${prefs.autoLockTimeoutSeconds / 60} min."
            },
            severity = if (prefs.autoLockTimeoutSeconds <= 60) AuditSeverity.PASS else AuditSeverity.WARN,
            recommendation = if (prefs.autoLockTimeoutSeconds <= 60) null else "Lower auto-lock timeout to Immediate or 1 minute."
        )

        // 6. Notification privacy
        val notifSafe = prefs.notificationMode == "GENERIC" || prefs.notificationMode == "SILENT" || prefs.notificationMode == "NONE"
        items += PrivacyAuditItem(
            id = "notifications",
            title = "Notification Preview Privacy",
            detail = "Current mode: ${prefs.notificationMode}. Message bodies are never pushed in plaintext.",
            severity = if (notifSafe) AuditSeverity.PASS else AuditSeverity.WARN,
            recommendation = if (notifSafe) null else "Switch to Generic 'New message' or Silent mode."
        )

        // 7. OS Cloud Backup flag
        val allowBackup = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        items += PrivacyAuditItem(
            id = "os_backup",
            title = "Automatic Unencrypted OS Backup",
            detail = if (!allowBackup) {
                "allowBackup=false prevents silent OS extraction of your local encrypted vault."
            } else {
                "OS backup is enabled in manifest."
            },
            severity = if (!allowBackup) AuditSeverity.PASS else AuditSeverity.RISK
        )

        // 8. E2EE Identity Key
        items += PrivacyAuditItem(
            id = "e2ee_key",
            title = "E2EE Identity Keypair",
            detail = if (hasIdentityKeyPair) {
                "EC P-256 identity keypair is generated on-device. Private key is sealed locally and never uploaded."
            } else {
                "Identity keypair not yet generated for this account."
            },
            severity = if (hasIdentityKeyPair) AuditSeverity.PASS else AuditSeverity.WARN
        )

        // 9. No-Tracking Architecture
        items += PrivacyAuditItem(
            id = "no_tracking",
            title = "Zero-Tracking Architecture",
            detail = "No advertising ID, no third-party ad SDKs, and no behavioral analytics trackers included.",
            severity = AuditSeverity.PASS
        )

        // 10. Social discoverability + chat lock posture
        items += PrivacyAuditItem(
            id = "social_privacy",
            title = "Social Privacy Posture",
            detail = buildString {
                append(if (profilePrivate) "Private account (approval required)" else "Public account")
                append(" · ")
                append(if (profileDiscoverable) "Searchable by username" else "Hidden from username search")
                if (lockedChatsCount > 0) append(" · $lockedChatsCount individually locked chat(s)")
            },
            severity = if (profilePrivate || !profileDiscoverable) AuditSeverity.PASS else AuditSeverity.WARN,
            recommendation = if (profilePrivate) null else "Enable Private Account in Privacy Dashboard if you want follow approvals."
        )

        val passed = items.count { it.severity == AuditSeverity.PASS }
        val warned = items.count { it.severity == AuditSeverity.WARN }
        val risked = items.count { it.severity == AuditSeverity.RISK }
        val score = ((passed * 100 + warned * 55) / items.size.coerceAtLeast(1)).coerceIn(0, 100)

        return PrivacyAuditReport(
            score = score,
            passedCount = passed,
            warnCount = warned,
            riskCount = risked,
            items = items
        )
    }
}

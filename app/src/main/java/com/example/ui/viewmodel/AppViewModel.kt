package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.BackupCipher
import com.example.core.crypto.CryptoVault
import com.example.core.security.PrivacyAuditReport
import com.example.core.security.PrivacyAuditor
import com.example.data.local.AppPreferences
import com.example.data.local.GhostlineDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.SandboxStorage
import com.example.data.local.SecurityEventEntity
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AppViewModel(
    private val appContext: Context,
    private val prefsRepo: PreferencesRepository,
    val sandboxStorage: SandboxStorage,
    private val localDb: GhostlineDatabase
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AppPreferences()
        )

    private val _prefsLoaded = MutableStateFlow(false)
    val prefsLoaded: StateFlow<Boolean> = _prefsLoaded.asStateFlow()

    private val _isAppLocked = MutableStateFlow(true)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _panicTriggered = MutableStateFlow(false)
    val panicTriggered: StateFlow<Boolean> = _panicTriggered.asStateFlow()

    private val _lockError = MutableStateFlow<String?>(null)
    val lockError: StateFlow<String?> = _lockError.asStateFlow()

    private val _lockoutRemainingSeconds = MutableStateFlow(0L)
    val lockoutRemainingSeconds: StateFlow<Long> = _lockoutRemainingSeconds.asStateFlow()

    private val _auditReport = MutableStateFlow<PrivacyAuditReport?>(null)
    val auditReport: StateFlow<PrivacyAuditReport?> = _auditReport.asStateFlow()

    private val _storageBreakdown = MutableStateFlow<List<SandboxStorage.StorageBreakdown>>(emptyList())
    val storageBreakdown: StateFlow<List<SandboxStorage.StorageBreakdown>> = _storageBreakdown.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val securityEvents: StateFlow<List<SecurityEventEntity>> = localDb.dao().observeSecurityEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private var lastBackgroundedAtMs: Long = 0L

    init {
        sandboxStorage.ensureDirectories()
        viewModelScope.launch {
            val initial = prefsRepo.preferencesFlow.first()
            _isAppLocked.value = initial.hasAppLock
            _prefsLoaded.value = true
            updateLockoutTicker(initial.lockoutUntilEpochMs)
            refreshStorageBreakdown()
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun logSecurityEvent(type: String, summary: String) {
        viewModelScope.launch(Dispatchers.IO) {
            localDb.dao().insertSecurityEvent(
                SecurityEventEntity(eventType = type, summary = summary)
            )
        }
    }

    fun onAppBackgrounded() {
        lastBackgroundedAtMs = System.currentTimeMillis()
    }

    fun onAppForegrounded() {
        val prefs = preferences.value
        if (!prefs.hasAppLock) return
        if (lastBackgroundedAtMs == 0L) return
        val elapsedSec = (System.currentTimeMillis() - lastBackgroundedAtMs) / 1000L
        if (elapsedSec >= prefs.autoLockTimeoutSeconds) {
            lockNow(reason = "Auto-locked after ${elapsedSec}s in background")
        }
        lastBackgroundedAtMs = 0L
    }

    /**
     * Panic Lock: immediately zeroes in-memory DEK, closes sensitive views, and snaps to locked screen.
     */
    fun triggerPanicLock() {
        CryptoVault.lockAndZeroKeys()
        _panicTriggered.value = true
        _isAppLocked.value = true
        _lockError.value = null
        logSecurityEvent("PANIC_LOCK", "Panic Lock triggered — in-memory keys zeroed and screen locked.")
    }

    fun lockNow(reason: String = "App manually locked") {
        if (!preferences.value.hasAppLock) return
        CryptoVault.lockAndZeroKeys()
        _isAppLocked.value = true
        _lockError.value = null
        logSecurityEvent("APP_LOCK", reason)
    }

    fun setupAppLock(passcode: String, method: CryptoVault.LockMethod, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val sealed = withContext(Dispatchers.Default) {
                CryptoVault.createCredential(passcode, method)
            }
            prefsRepo.saveAppLock(sealed)
            prefsRepo.setOnboardingCompleted(true)
            _isAppLocked.value = false
            _panicTriggered.value = false
            _lockError.value = null
            logSecurityEvent("LOCK_CONFIGURED", "App lock set to ${method.label} with PBKDF2-HMAC-SHA256.")
            _statusBanner.value = "App lock enabled (${method.label})"
            onComplete()
        }
    }

    fun completeOnboardingWithoutLock() {
        viewModelScope.launch {
            prefsRepo.setOnboardingCompleted(true)
            _isAppLocked.value = false
        }
    }

    fun unlockWithPasscode(passcode: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            val now = System.currentTimeMillis()
            if (prefs.lockoutUntilEpochMs > now) {
                updateLockoutTicker(prefs.lockoutUntilEpochMs)
                return@launch
            }
            val credential = prefs.toSealedCredential()
            if (credential == null) {
                _isAppLocked.value = false
                onSuccess()
                return@launch
            }
            val ok = withContext(Dispatchers.Default) {
                CryptoVault.verifyAndUnlock(passcode, credential)
            }
            if (ok) {
                prefsRepo.resetFailedAttempts()
                _lockError.value = null
                _panicTriggered.value = false
                _isAppLocked.value = false
                logSecurityEvent("UNLOCK_OK", "Vault unlocked successfully.")
                onSuccess()
            } else {
                val nextAttempts = prefs.failedUnlockAttempts + 1
                val delayMs = CryptoVault.lockoutDurationMs(nextAttempts)
                val lockoutUntil = if (delayMs > 0) now + delayMs else 0L
                prefsRepo.recordFailedAttempt(nextAttempts, lockoutUntil)
                _lockError.value = if (delayMs > 0) {
                    "Incorrect passcode ($nextAttempts attempts). Locked temporarily."
                } else {
                    "Incorrect passcode. Attempt $nextAttempts."
                }
                logSecurityEvent("UNLOCK_FAIL", "Failed unlock attempt #$nextAttempts.")
                if (lockoutUntil > now) updateLockoutTicker(lockoutUntil)
            }
        }
    }

    private fun updateLockoutTicker(lockoutUntilMs: Long) {
        viewModelScope.launch {
            while (true) {
                val remaining = ((lockoutUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                _lockoutRemainingSeconds.value = remaining
                if (remaining <= 0L) break
                delay(1000L)
            }
        }
    }

    fun verifyCurrentPasscode(passcode: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val credential = preferences.value.toSealedCredential()
            if (credential == null) {
                onResult(true)
                return@launch
            }
            val ok = withContext(Dispatchers.Default) {
                CryptoVault.verifyAndUnlock(passcode, credential)
            }
            onResult(ok)
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            prefsRepo.clearAppLock()
            CryptoVault.lockAndZeroKeys()
            _isAppLocked.value = false
            logSecurityEvent("LOCK_DISABLED", "Application lock disabled by user.")
            _statusBanner.value = "App lock disabled"
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch { prefsRepo.setAccentPreset(preset) }
    }

    fun setChatWallpaper(wallpaperId: String) {
        viewModelScope.launch { prefsRepo.setChatWallpaper(wallpaperId) }
    }

    fun setMessageTextSize(sizeSp: Int) {
        viewModelScope.launch { prefsRepo.setMessageTextSize(sizeSp) }
    }

    fun setNotificationMode(mode: String) {
        viewModelScope.launch {
            prefsRepo.setNotificationMode(mode)
            logSecurityEvent("PRIVACY_CHANGE", "Notification mode set to $mode.")
        }
    }

    fun setAutoLockTimeout(seconds: Int) {
        viewModelScope.launch { prefsRepo.setAutoLockTimeout(seconds) }
    }

    fun setScreenshotProtection(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setScreenshotProtection(enabled)
            logSecurityEvent("PRIVACY_CHANGE", "FLAG_SECURE screenshot protection ${if (enabled) "enabled" else "disabled"}.")
        }
    }

    fun setNeutralTitleMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNeutralTitleMode(enabled) }
    }

    fun runPrivacyAudit(
        hasIdentityKeyPair: Boolean,
        lockedChatsCount: Int,
        profilePrivate: Boolean,
        profileDiscoverable: Boolean
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            val report = PrivacyAuditor.runAudit(
                context = appContext,
                prefs = preferences.value,
                hasIdentityKeyPair = hasIdentityKeyPair,
                lockedChatsCount = lockedChatsCount,
                profilePrivate = profilePrivate,
                profileDiscoverable = profileDiscoverable
            )
            _auditReport.value = report
        }
    }

    fun refreshStorageBreakdown() {
        viewModelScope.launch(Dispatchers.IO) {
            _storageBreakdown.value = sandboxStorage.storageUsage()
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = sandboxStorage.clearCache()
            _storageBreakdown.value = sandboxStorage.storageUsage()
            logSecurityEvent("CACHE_CLEAR", "Cleared ${freed / 1024} KB of temporary cache files.")
            _statusBanner.value = "Cleared ${freed / 1024} KB of cache"
        }
    }

    fun exportZeroKnowledgeBackup(uri: Uri, passphrase: String, profileSummaryJson: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("exportedAtEpochMs", System.currentTimeMillis())
                    put("themeMode", preferences.value.themeMode.name)
                    put("accentPreset", preferences.value.accentPreset.name)
                    put("notificationMode", preferences.value.notificationMode)
                    put("autoLockTimeoutSeconds", preferences.value.autoLockTimeoutSeconds)
                    put("profileSummary", JSONObject(profileSummaryJson))
                }.toString()
                val encryptedEnvelope = BackupCipher.encryptBackup(payload, passphrase)
                appContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(encryptedEnvelope.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot write to selected location.")
                sandboxStorage.writeSealedFile("backups", "last_export_meta.json", "{\"at\":${System.currentTimeMillis()}}")
                logSecurityEvent("BACKUP_EXPORT", "Zero-knowledge encrypted backup exported via SAF.")
                _statusBanner.value = "Encrypted backup saved safely."
            }.onFailure { err ->
                _statusBanner.value = "Backup failed: ${err.localizedMessage}"
            }
        }
    }

    fun verifyAndRestoreBackup(uri: Uri, passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = appContext.contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                } ?: error("Cannot read selected backup file.")
                val decrypted = BackupCipher.decryptBackup(raw, passphrase).getOrThrow()
                val json = JSONObject(decrypted)
                prefsRepo.setThemeMode(ThemeMode.fromName(json.optString("themeMode")))
                prefsRepo.setAccentPreset(AccentPreset.fromName(json.optString("accentPreset")))
                prefsRepo.setNotificationMode(json.optString("notificationMode", "GENERIC"))
                prefsRepo.setAutoLockTimeout(json.optInt("autoLockTimeoutSeconds", 30))
                logSecurityEvent("BACKUP_RESTORE", "Zero-knowledge backup decrypted & settings restored.")
                _statusBanner.value = "Backup verified & settings restored."
            }.onFailure { err ->
                _statusBanner.value = "Restore failed: ${err.localizedMessage ?: "Wrong passphrase or corrupt file"}"
            }
        }
    }
}

package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.crypto.CryptoVault
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ghostlinePrefs: DataStore<Preferences> by preferencesDataStore(name = "ghostline_settings")

data class AppPreferences(
    val onboardingCompleted: Boolean = false,
    val hasAppLock: Boolean = false,
    val lockMethod: CryptoVault.LockMethod = CryptoVault.LockMethod.PIN_6,
    val lockSaltBase64: String = "",
    val lockVerifierBase64: String = "",
    val wrappedDekBase64: String = "",
    val wrappedDekIvBase64: String = "",
    val lockIterations: Int = CryptoVault.KDF_ITERATIONS,
    val failedUnlockAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L,
    val autoLockTimeoutSeconds: Int = 30,
    val screenshotProtectionEnabled: Boolean = true,
    val notificationMode: String = "GENERIC", // FULL, USERNAME, GENERIC, SILENT, NONE
    val themeMode: ThemeMode = ThemeMode.OBSIDIAN,
    val accentPreset: AccentPreset = AccentPreset.EMERALD,
    val chatWallpaperId: String = "OBSIDIAN_GRID", // DEFAULT, OBSIDIAN_GRID, EMERALD_MIST, PURE_DARK
    val messageTextScaleSp: Int = 15,
    val neutralTitleMode: Boolean = false
) {
    fun toSealedCredential(): CryptoVault.SealedCredential? {
        if (!hasAppLock || lockSaltBase64.isBlank() || lockVerifierBase64.isBlank()) return null
        return CryptoVault.SealedCredential(
            saltBase64 = lockSaltBase64,
            verifierBase64 = lockVerifierBase64,
            wrappedDekBase64 = wrappedDekBase64,
            wrappedDekIvBase64 = wrappedDekIvBase64,
            iterations = lockIterations,
            lockMethod = lockMethod
        )
    }
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val HAS_LOCK = booleanPreferencesKey("has_lock")
        val LOCK_METHOD = stringPreferencesKey("lock_method")
        val LOCK_SALT = stringPreferencesKey("lock_salt")
        val LOCK_VERIFIER = stringPreferencesKey("lock_verifier")
        val WRAPPED_DEK = stringPreferencesKey("wrapped_dek")
        val WRAPPED_DEK_IV = stringPreferencesKey("wrapped_dek_iv")
        val LOCK_ITER = intPreferencesKey("lock_iter")
        val FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
        val LOCKOUT_UNTIL = longPreferencesKey("lockout_until")
        val AUTO_LOCK_SECS = intPreferencesKey("auto_lock_secs")
        val FLAG_SECURE = booleanPreferencesKey("flag_secure")
        val NOTIF_MODE = stringPreferencesKey("notif_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CHAT_WALLPAPER = stringPreferencesKey("chat_wallpaper")
        val MSG_TEXT_SIZE = intPreferencesKey("msg_text_size")
        val NEUTRAL_TITLE = booleanPreferencesKey("neutral_title")
    }

    val preferencesFlow: Flow<AppPreferences> = context.ghostlinePrefs.data.map { p ->
        AppPreferences(
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
            hasAppLock = p[Keys.HAS_LOCK] ?: false,
            lockMethod = CryptoVault.LockMethod.fromName(p[Keys.LOCK_METHOD]),
            lockSaltBase64 = p[Keys.LOCK_SALT] ?: "",
            lockVerifierBase64 = p[Keys.LOCK_VERIFIER] ?: "",
            wrappedDekBase64 = p[Keys.WRAPPED_DEK] ?: "",
            wrappedDekIvBase64 = p[Keys.WRAPPED_DEK_IV] ?: "",
            lockIterations = p[Keys.LOCK_ITER] ?: CryptoVault.KDF_ITERATIONS,
            failedUnlockAttempts = p[Keys.FAILED_ATTEMPTS] ?: 0,
            lockoutUntilEpochMs = p[Keys.LOCKOUT_UNTIL] ?: 0L,
            autoLockTimeoutSeconds = p[Keys.AUTO_LOCK_SECS] ?: 30,
            screenshotProtectionEnabled = p[Keys.FLAG_SECURE] ?: true,
            notificationMode = p[Keys.NOTIF_MODE] ?: "GENERIC",
            themeMode = ThemeMode.fromName(p[Keys.THEME_MODE]),
            accentPreset = AccentPreset.fromName(p[Keys.ACCENT_PRESET]),
            chatWallpaperId = p[Keys.CHAT_WALLPAPER] ?: "OBSIDIAN_GRID",
            messageTextScaleSp = p[Keys.MSG_TEXT_SIZE] ?: 15,
            neutralTitleMode = p[Keys.NEUTRAL_TITLE] ?: false
        )
    }

    suspend fun saveAppLock(credential: CryptoVault.SealedCredential) {
        context.ghostlinePrefs.edit {
            it[Keys.HAS_LOCK] = true
            it[Keys.LOCK_METHOD] = credential.lockMethod.name
            it[Keys.LOCK_SALT] = credential.saltBase64
            it[Keys.LOCK_VERIFIER] = credential.verifierBase64
            it[Keys.WRAPPED_DEK] = credential.wrappedDekBase64
            it[Keys.WRAPPED_DEK_IV] = credential.wrappedDekIvBase64
            it[Keys.LOCK_ITER] = credential.iterations
            it[Keys.FAILED_ATTEMPTS] = 0
            it[Keys.LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun clearAppLock() {
        context.ghostlinePrefs.edit {
            it[Keys.HAS_LOCK] = false
            it.remove(Keys.LOCK_SALT)
            it.remove(Keys.LOCK_VERIFIER)
            it.remove(Keys.WRAPPED_DEK)
            it.remove(Keys.WRAPPED_DEK_IV)
            it[Keys.FAILED_ATTEMPTS] = 0
            it[Keys.LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.ghostlinePrefs.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun recordFailedAttempt(attempts: Int, lockoutUntilMs: Long) {
        context.ghostlinePrefs.edit {
            it[Keys.FAILED_ATTEMPTS] = attempts
            it[Keys.LOCKOUT_UNTIL] = lockoutUntilMs
        }
    }

    suspend fun resetFailedAttempts() {
        context.ghostlinePrefs.edit {
            it[Keys.FAILED_ATTEMPTS] = 0
            it[Keys.LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.ghostlinePrefs.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.ghostlinePrefs.edit { it[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun setChatWallpaper(wallpaperId: String) {
        context.ghostlinePrefs.edit { it[Keys.CHAT_WALLPAPER] = wallpaperId }
    }

    suspend fun setMessageTextSize(sizeSp: Int) {
        context.ghostlinePrefs.edit { it[Keys.MSG_TEXT_SIZE] = sizeSp.coerceIn(13, 20) }
    }

    suspend fun setNotificationMode(mode: String) {
        context.ghostlinePrefs.edit { it[Keys.NOTIF_MODE] = mode }
    }

    suspend fun setAutoLockTimeout(seconds: Int) {
        context.ghostlinePrefs.edit { it[Keys.AUTO_LOCK_SECS] = seconds }
    }

    suspend fun setScreenshotProtection(enabled: Boolean) {
        context.ghostlinePrefs.edit { it[Keys.FLAG_SECURE] = enabled }
    }

    suspend fun setNeutralTitleMode(enabled: Boolean) {
        context.ghostlinePrefs.edit { it[Keys.NEUTRAL_TITLE] = enabled }
    }
}

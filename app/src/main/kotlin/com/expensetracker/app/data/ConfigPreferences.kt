package com.expensetracker.app.data

import android.content.Context
import android.content.SharedPreferences
import com.expensetracker.core.model.UserSettings
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

interface LocalConfigStore {
    fun loadCachedUserSettings(): UserSettings
    fun saveCachedUserSettings(settings: UserSettings)
    fun isPinSet(): Boolean
    fun setPin(pin: String)
    fun verifyPin(pin: String): Boolean
    fun clearPin()
    fun isBiometricEnabled(): Boolean
    fun setBiometricEnabled(enabled: Boolean)
    fun getLastActiveTimestampMs(): Long
    fun setLastActiveTimestampMs(timestampMs: Long)
    fun getLastBackgroundTimestampMs(): Long
    fun setLastBackgroundTimestampMs(timestampMs: Long)
    fun getAutoLockTimeoutMs(): Long
    fun setAutoLockTimeoutMs(timeoutMs: Long)
    fun getLastBackupExportTimestampMs(): Long
    fun setLastBackupExportTimestampMs(timestampMs: Long)
    fun clearAllPreferences()
}

class ConfigPreferences(context: Context) : LocalConfigStore {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadCachedUserSettings(): UserSettings {
        return UserSettings(
            userName = prefs.getString(KEY_USER_NAME, "").orEmpty(),
            phoneNumber = prefs.getString(KEY_PHONE_NUMBER, "").orEmpty(),
            currencySymbol = prefs.getString(KEY_CURRENCY_SYMBOL, "₹") ?: "₹",
            profileImagePath = prefs.getString(KEY_PROFILE_IMAGE_PATH, "").orEmpty()
        )
    }

    override fun saveCachedUserSettings(settings: UserSettings) {
        prefs.edit()
            .putString(KEY_USER_NAME, settings.userName)
            .putString(KEY_PHONE_NUMBER, settings.phoneNumber)
            .putString(KEY_CURRENCY_SYMBOL, settings.currencySymbol)
            .putString(KEY_PROFILE_IMAGE_PATH, settings.profileImagePath)
            .apply()
    }

    override fun isPinSet(): Boolean {
        return !prefs.getString(KEY_PIN_HASH, null).isNullOrEmpty() &&
            !prefs.getString(KEY_PIN_SALT, null).isNullOrEmpty()
    }

    override fun setPin(pin: String) {
        val saltBytes = ByteArray(16).apply { SecureRandom().nextBytes(this) }
        val salt = Base64.getEncoder().encodeToString(saltBytes)
        val hash = hashPin(pin, saltBytes)
        prefs.edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .apply()
    }

    override fun verifyPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val saltBytes = runCatching { Base64.getDecoder().decode(salt) }.getOrNull() ?: return false
        val actualHash = hashPin(pin, saltBytes)
        return MessageDigest.isEqual(
            actualHash.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }

    override fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .apply()
    }

    override fun isBiometricEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)

    override fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
    }

    override fun getLastActiveTimestampMs(): Long = prefs.getLong(KEY_LAST_ACTIVE_MS, 0L)

    override fun setLastActiveTimestampMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_ACTIVE_MS, timestampMs).apply()
    }

    override fun getLastBackgroundTimestampMs(): Long = prefs.getLong(KEY_LAST_BACKGROUND_MS, 0L)

    override fun setLastBackgroundTimestampMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_BACKGROUND_MS, timestampMs).apply()
    }

    override fun getAutoLockTimeoutMs(): Long =
        prefs.getLong(KEY_AUTO_LOCK_TIMEOUT_MS, DEFAULT_AUTO_LOCK_TIMEOUT_MS)

    override fun setAutoLockTimeoutMs(timeoutMs: Long) {
        prefs.edit().putLong(KEY_AUTO_LOCK_TIMEOUT_MS, timeoutMs.coerceAtLeast(0L)).apply()
    }

    override fun getLastBackupExportTimestampMs(): Long = prefs.getLong(KEY_LAST_BACKUP_EXPORT_MS, 0L)

    override fun setLastBackupExportTimestampMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_BACKUP_EXPORT_MS, timestampMs).apply()
    }

    override fun clearAllPreferences() {
        prefs.edit().clear().apply()
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(digest.digest())
    }

    companion object {
        const val DEFAULT_AUTO_LOCK_TIMEOUT_MS = 60_000L

        private const val PREFS_NAME = "expense_tracker_prefs"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_PHONE_NUMBER = "phone_number"
        private const val KEY_CURRENCY_SYMBOL = "currency_symbol"
        private const val KEY_PROFILE_IMAGE_PATH = "profile_image_path"
        private const val KEY_PIN_SALT = "security_pin_salt"
        private const val KEY_PIN_HASH = "security_pin_hash"
        private const val KEY_BIOMETRIC_ENABLED = "security_biometric_enabled"
        private const val KEY_LAST_ACTIVE_MS = "security_last_active_ms"
        private const val KEY_LAST_BACKGROUND_MS = "security_last_background_ms"
        private const val KEY_AUTO_LOCK_TIMEOUT_MS = "security_auto_lock_timeout_ms"
        private const val KEY_LAST_BACKUP_EXPORT_MS = "backup_last_export_ms"
    }
}

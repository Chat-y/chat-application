package com.example.chat.data.backup

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Per-account chat backup choices and state. Keys are suffixed with the account's non-secret namespace hash.
 *
 * Choices start as the brief says: frequency off, videos off, Wi-Fi only on. The derived backup key (never the
 * password or 64-digit key itself) is kept in encrypted storage (Android Keystore) so scheduled backups can run
 * without asking; it is removed by [forgetKey].
 */
class CloudBackupSettings(context: Context) {
    private val app = context.applicationContext
    private val prefs: SharedPreferences = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val secure: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            app, SECURE_PREFS,
            MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    enum class Frequency(val id: String, val label: String, val days: Long) {
        OFF("off", "Off", 0), DAILY("daily", "Daily", 1), WEEKLY("weekly", "Weekly", 7), MONTHLY("monthly", "Monthly", 30);
        companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: OFF }
    }

    fun frequency(ns: String) = Frequency.of(prefs.getString("frequency_$ns", null))
    fun setFrequency(ns: String, f: Frequency) = prefs.edit().putString("frequency_$ns", f.id).apply()
    fun includeVideos(ns: String) = prefs.getBoolean("include_videos_$ns", false)
    fun setIncludeVideos(ns: String, on: Boolean) = prefs.edit().putBoolean("include_videos_$ns", on).apply()
    fun wifiOnly(ns: String) = prefs.getBoolean("wifi_only_$ns", true)
    fun setWifiOnly(ns: String, on: Boolean) = prefs.edit().putBoolean("wifi_only_$ns", on).apply()

    fun lastBackupAtMs(ns: String) = prefs.getLong("last_at_$ns", 0L)
    fun lastBackupBytes(ns: String) = prefs.getLong("last_bytes_$ns", 0L)
    fun lastError(ns: String): String? = prefs.getString("last_error_$ns", null)
    fun recordSuccess(ns: String, atMs: Long, bytes: Long) =
        prefs.edit().putLong("last_at_$ns", atMs).putLong("last_bytes_$ns", bytes).remove("last_error_$ns").apply()
    fun recordError(ns: String, message: String) = prefs.edit().putString("last_error_$ns", message.take(300)).apply()

    /** "password" or "key" once protection is set up on this phone, else null. */
    fun protection(ns: String): String? = prefs.getString("protection_$ns", null)

    fun saveKey(ns: String, key: CloudBackupCrypto.BackupKey, protection: String) {
        check(secure.edit().putString("key_$ns", CloudBackupCrypto.exportKey(key)).commit()) { "Could not save the backup key." }
        prefs.edit().putString("protection_$ns", protection).apply()
    }

    fun loadKey(ns: String): CloudBackupCrypto.BackupKey? =
        runCatching { secure.getString("key_$ns", null)?.let { CloudBackupCrypto.importKey(it) } }.getOrNull()

    fun forgetKey(ns: String) {
        runCatching { secure.edit().remove("key_$ns").commit() }
        prefs.edit().remove("protection_$ns").putString("frequency_$ns", Frequency.OFF.id).apply()
    }

    /** The restore offer after sign-in is shown at most once per account on this phone. */
    fun restoreOffered(ns: String) = prefs.getBoolean("restore_offered_$ns", false)
    fun markRestoreOffered(ns: String) = prefs.edit().putBoolean("restore_offered_$ns", true).apply()

    companion object {
        private const val PREFS = "chaty_cloud_backup"
        private const val SECURE_PREFS = "chaty_cloud_backup_keys"
    }
}

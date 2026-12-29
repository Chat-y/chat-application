package com.example.chat.notifications

import android.content.Context
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypted message previews in pushes (owner, 2026-12-29).
 *
 * Root cause of "Chaty / New message" and the sender's single tick while the app was closed: the push carried
 * nothing the phone could show, so the app first had to wake, renew its 15-minute sign-in and sync before it could
 * draw the real notification or confirm delivery. When that took longer than the server's wait, the server sent the
 * plain "New message" that the phone draws by itself, and the tick stayed single until the app opened.
 *
 * Like WhatsApp and Signal, a message push now carries the sender and a short preview, encrypted on the server to a
 * random AES-256 key that only this install has (sent once at device registration). The phone decrypts it in
 * onMessageReceived and shows the real notification at once, with no network. Google only sees ciphertext.
 *
 * Wire format (FCM data): v=1, message_id, room_id, enc = base64url(nonce[12] | ciphertext | tag[16]) without
 * padding, associated data "chaty-push-v1:" + account_binding. Plaintext JSON keys: m (message id), r (room id),
 * s (sender id), n (sender name), t (preview text), k (kind), g (group title or ""), ts (sent, epoch ms).
 * Pure Kotlin + javax.crypto: JVM-testable.
 */
object PushPreviewCrypto {
    const val VERSION = "1"
    private const val AAD_PREFIX = "chaty-push-v1:"
    private const val MAX_TEXT = 200

    data class Preview(
        val messageId: String, val roomId: String, val senderId: String, val senderName: String,
        val text: String, val kind: String, val groupTitle: String, val sentAtEpochMs: Long,
    ) {
        /** The notification title before the chat list is known: the group, else the sender. */
        val fallbackTitle: String get() = groupTitle.ifBlank { senderName }.ifBlank { "Chaty" }
    }

    // Base64url without padding, written out because java.util.Base64 needs API 26 and android.util.Base64 is not
    // available to JVM tests (minSdk is 24).
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    internal fun b64(value: String): ByteArray {
        val clean = value.trimEnd('=')
        require(clean.length % 4 != 1)
        val out = java.io.ByteArrayOutputStream(clean.length * 3 / 4)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            val v = ALPHABET.indexOf(ch)
            require(v >= 0)
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) { bits -= 8; out.write((buffer shr bits) and 0xFF) }
        }
        return out.toByteArray()
    }

    fun encodeKey(raw: ByteArray): String {
        val sb = StringBuilder((raw.size * 4 + 2) / 3)
        var buffer = 0
        var bits = 0
        for (b in raw) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 6) { bits -= 6; sb.append(ALPHABET[(buffer shr bits) and 0x3F]) }
        }
        if (bits > 0) sb.append(ALPHABET[(buffer shl (6 - bits)) and 0x3F])
        return sb.toString()
    }

    fun newKey(random: SecureRandom = SecureRandom()): String = encodeKey(ByteArray(32).also(random::nextBytes))

    private fun uuid(value: String) = runCatching { UUID.fromString(value).toString() == value.lowercase() }.getOrDefault(false)

    /** The preview in [data], or null when it is absent, not for this binding, tampered with or inconsistent. */
    fun open(keyB64: String?, data: Map<String, String>): Preview? = try { openOrThrow(keyB64, data) } catch (_: Exception) { null }

    private fun openOrThrow(keyB64: String?, data: Map<String, String>): Preview? {
        if (data["v"] != VERSION || keyB64.isNullOrBlank()) return null
        val binding = data["account_binding"]?.takeIf { it.isNotBlank() } ?: return null
        val enc = data["enc"]?.takeIf { it.length in 40..4096 } ?: return null
        val key = b64(keyB64).takeIf { it.size == 32 } ?: return null
        val sealed = b64(enc).takeIf { it.size > 12 + 16 } ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, sealed, 0, 12))
        cipher.updateAAD((AAD_PREFIX + binding).toByteArray(Charsets.US_ASCII))
        val plain = JSONObject(String(cipher.doFinal(sealed, 12, sealed.size - 12), Charsets.UTF_8))
        val preview = Preview(
            messageId = plain.optString("m"), roomId = plain.optString("r"), senderId = plain.optString("s"),
            senderName = plain.optString("n").trim().take(80), text = plain.optString("t").trim().take(MAX_TEXT),
            kind = plain.optString("k", "text"), groupTitle = plain.optString("g").trim().take(80),
            sentAtEpochMs = plain.optLong("ts", 0L),
        )
        // The outer keys route the push; the sealed copy must agree, so a payload cannot be moved to another chat.
        if (!uuid(preview.messageId) || !uuid(preview.roomId) || !uuid(preview.senderId)) return null
        if (preview.messageId != data["message_id"] || preview.roomId != data["room_id"]) return null
        return preview
    }
}

/** What onMessageReceived does with a message push (pure; JVM-tested). */
object PushPreviewDecision {
    enum class Action {
        /** Show the decrypted notification now, then confirm delivery and sync in the background. */
        SHOW_THEN_SYNC,
        /** Nothing to show from the push itself (old server, previews off for this install, another account):
         *  confirm delivery and sync, and let the sync draw the notification. */
        SYNC_ONLY,
    }

    /** [mappedAccountKey]: the account this phone verified for the push's binding; previews are only drawn for the
     *  open account, whose notification lane is live. Other accounts keep their own content-free notice. */
    fun decide(preview: PushPreviewCrypto.Preview?, mappedAccountKey: String?, currentAccountKey: String?): Action =
        if (preview != null && mappedAccountKey != null && mappedAccountKey == currentAccountKey) Action.SHOW_THEN_SYNC
        else Action.SYNC_ONLY
}

/** This install's push preview key, made once and kept in Keystore-encrypted preferences. */
object PushPreviewKeys {
    private const val FILE = "chaty_push_preview_v1"
    private const val KEY = "k"
    @Volatile private var cached: String? = null

    /** The key, creating it on first use; null only when secure storage is unavailable (pushes stay content-free). */
    @Synchronized
    fun get(context: Context): String? {
        cached?.let { return it }
        return runCatching {
            val app = context.applicationContext
            val prefs = androidx.security.crypto.EncryptedSharedPreferences.create(
                app, FILE,
                androidx.security.crypto.MasterKey.Builder(app).setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM).build(),
                androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
            prefs.getString(KEY, null)?.takeIf { it.length == 43 } ?: PushPreviewCrypto.newKey().also {
                check(prefs.edit().putString(KEY, it).commit())
            }
        }.getOrNull()?.also { cached = it }
    }

    /** The key only if it was already loaded in this process (never touches storage). */
    fun peek(): String? = cached
}

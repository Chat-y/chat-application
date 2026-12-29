package com.example.chat.data.backup

import android.content.Context
import com.example.chat.ServiceLocator
import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.local.AttachmentRef
import com.example.chat.data.local.StoreRead
import com.example.chat.domain.models.MessageType
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * Runs the end-to-end encrypted cloud chat backup and restore for the signed-in account (owner, 2026-12-29).
 *
 * Backup: collect the chats from the app ([com.example.chat.data.api.ApiBackendService.cloudBackupContent]) and the
 * media already on the phone, write the archive straight into the encrypting stream (a temporary file in the app's
 * cache holds ciphertext only), upload it in parts, then delete the temporary file.
 *
 * Restore: derive the key from what the user typed with the backup's own KDF settings and compare the key check
 * value first, so a wrong password fails at once without downloading anything. Then download (resumable), decrypt
 * and verify while reading, put media back into the encrypted media cache, and hand the chats to the app only after
 * the whole archive checked out. If anything fails, media placed so far is removed again.
 *
 * One job at a time. Progress is in [state] for the settings screen and the restore dialog.
 */
object CloudBackupManager {
    sealed class State {
        object Idle : State()
        data class Working(val stage: String, val done: Long = 0, val total: Long = 0) : State()
        data class Finished(val ok: Boolean, val message: String) : State()
    }

    sealed class Outcome {
        data class Ok(val message: String) : Outcome()
        object WrongKey : Outcome()
        data class Failed(val message: String, val retryable: Boolean = false) : Outcome()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state
    private val mutex = Mutex()

    /** Media larger in total than this is left out of a backup (one gigabyte). */
    const val MAX_MEDIA_BYTES = 1L * 1024 * 1024 * 1024

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    private class AccountChanged : CancellationException("The account changed. Backup stopped.")

    private fun api() = ServiceLocator.apiBackend

    /** The current account's namespace, or null when signed out or in the demo. */
    fun currentNamespace(): String? = api().cloudBackupNamespace()

    private fun clientFor(expected: ApiAccountScope, ns: String): CloudBackupClient = CloudBackupClient(
        http = http,
        baseUrl = expected.baseUrl,
        tenantId = expected.tenantId,
        // A refreshed access token is a new scope object for the same account, so follow the account, not the object.
        token = { api().authSnapshot().takeIf { api().cloudBackupNamespace(it) == ns }?.token },
        checkActive = { if (api().cloudBackupNamespace() != ns) throw AccountChanged() },
    )

    fun resetFinished() { if (_state.value is State.Finished) _state.value = State.Idle }

    /** Sets (or changes) the password or 64-digit key on this phone. The next backup uses it and replaces the one on
     *  the server. Derivation is slow on purpose and runs off the main thread. */
    suspend fun setUpProtection(context: Context, secret: CharArray, protection: String): Outcome {
        require(protection == "password" || protection == "key")
        val ns = currentNamespace() ?: return Outcome.Failed("Sign in first.")
        return try {
            val key = withContext(Dispatchers.Default) { CloudBackupCrypto.deriveKey(secret, CloudBackupCrypto.newKdfParams()) }
            if (currentNamespace() != ns) return Outcome.Failed("The account changed. Nothing was saved.")
            val settings = CloudBackupSettings(context)
            settings.saveKey(ns, key, protection)
            settings.markRestoreOffered(ns)
            Outcome.Ok(if (protection == "key") "64-digit key saved on this phone." else "Password saved on this phone.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Failed("Could not set up encryption: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            secret.fill('\u0000')
        }
    }

    /** The newest backup of the signed-in account on the server, or null when there is none. */
    suspend fun latestBackup(): CloudBackupClient.Meta? = withContext(Dispatchers.IO) {
        val expected = api().authSnapshot()
        val ns = api().cloudBackupNamespace(expected) ?: return@withContext null
        clientFor(expected, ns).latest()
    }

    suspend fun backUpNow(context: Context): Outcome = mutex.withLock { withContext(Dispatchers.IO) { runBackup(context) } }

    private suspend fun runBackup(context: Context): Outcome {
        val app = context.applicationContext
        val api = api()
        val expected = api.authSnapshot()
        val ns = api.cloudBackupNamespace(expected) ?: return Outcome.Failed("Sign in to back up your chats.")
        val settings = CloudBackupSettings(app)
        val key = settings.loadKey(ns) ?: return Outcome.Failed("Set up a password or 64-digit key first.")
        val dir = File(app.cacheDir, "cloud_backup").apply { mkdirs() }
        val file = File(dir, "upload_$ns.chbk")
        file.delete()
        return try {
            _state.value = State.Working("Preparing chats")
            val createdAt = java.time.Instant.now().toString()
            val content = api.cloudBackupContent(expected, createdAt) ?: throw AccountChanged()
            val includeVideos = settings.includeVideos(ns)
            val cache = ServiceLocator.mediaCache
            val media = content.messages.flatMap { (roomId, list) ->
                list.mapNotNull { m ->
                    val a = m.attachment ?: return@mapNotNull null
                    if (roomId.isBlank() || m.id.isBlank() || a.id.isBlank() || m.isDeletedForEveryone || m.isDeletedForMe) return@mapNotNull null
                    val isVideo = m.type == MessageType.video || a.type.startsWith("video")
                    if (isVideo && !includeVideos) return@mapNotNull null
                    val ref = AttachmentRef(roomId, m.id, a.id)
                    CloudBackupArchive.MediaItem(roomId, m.id, a.id) {
                        cache.readVerified(ref, CloudBackupArchive.MAX_MEDIA_FILE_BYTES.toInt()).let { r -> if (r is StoreRead.Hit<*>) r.value as? ByteArray else null }
                    }
                }
            }
            val checkActive = { if (api.cloudBackupNamespace() != ns) throw AccountChanged() }
            _state.value = State.Working("Encrypting")
            val summary = FileOutputStream(file).use { raw ->
                CloudBackupArchive.write(CloudBackupCrypto.encryptingStream(raw, key), content, media, MAX_MEDIA_BYTES, checkActive)
            }
            checkActive()
            val size = file.length()
            _state.value = State.Working("Uploading", 0, size)
            val meta = clientFor(expected, ns).upload(file, CloudBackupClient.UploadInfo(
                kdf = key.kdf,
                keyCheck = key.keyCheck,
                protection = settings.protection(ns) ?: "password",
                includesMedia = summary.mediaFiles > 0,
                chatCount = summary.chats,
                messageCount = summary.messages,
                appVersion = appVersion(app),
            )) { done, total -> _state.value = State.Working("Uploading", done, total) }
            settings.recordSuccess(ns, System.currentTimeMillis(), meta.sizeBytes)
            val msg = "Backed up ${summary.messages} messages in ${summary.chats} chats" +
                (if (summary.mediaFiles > 0) " and ${summary.mediaFiles} media files" else "") + "."
            _state.value = State.Finished(true, msg)
            Outcome.Ok(msg)
        } catch (e: AccountChanged) {
            _state.value = State.Finished(false, e.message ?: "Stopped.")
            Outcome.Failed(e.message ?: "Stopped.")
        } catch (e: CancellationException) {
            _state.value = State.Idle
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            settings.recordError(ns, msg)
            _state.value = State.Finished(false, "Backup failed: $msg")
            Outcome.Failed("Backup failed: $msg", retryable = e is java.io.IOException)
        } finally {
            file.delete()
        }
    }

    /** Restores [meta] with what the user typed ([secret]: the password, or the 64-digit key). */
    suspend fun restore(context: Context, meta: CloudBackupClient.Meta, secret: CharArray): Outcome = mutex.withLock {
        withContext(Dispatchers.IO) { runRestore(context.applicationContext, meta, secret) }
    }

    private suspend fun runRestore(app: Context, meta: CloudBackupClient.Meta, secret: CharArray): Outcome {
        val api = api()
        val expected = api.authSnapshot()
        val ns = api.cloudBackupNamespace(expected) ?: return Outcome.Failed("Sign in to restore your chats.")
        val dir = File(app.cacheDir, "cloud_backup").apply { mkdirs() }
        val file = File(dir, "restore_${meta.backupId}.chbk")
        val placed = mutableListOf<AttachmentRef>()
        val cache = ServiceLocator.mediaCache
        try {
            _state.value = State.Working("Checking the ${if (meta.protection == "key") "key" else "password"}")
            val typed = if (meta.protection == "key") (CloudBackupCrypto.normalizeRecoveryKey(String(secret))?.toCharArray() ?: secret) else secret
            val key = withContext(Dispatchers.Default) { CloudBackupCrypto.deriveKey(typed, meta.kdf) }
            if (!key.matches(meta.keyCheck)) {
                _state.value = State.Idle
                return Outcome.WrongKey
            }
            val client = clientFor(expected, ns)
            _state.value = State.Working("Downloading", file.length(), meta.sizeBytes)
            client.download(meta, file) { done, total -> _state.value = State.Working("Downloading", done, total) }
            _state.value = State.Working("Restoring")
            val session = cache.session()
            val content = FileInputStream(file).use { raw ->
                CloudBackupArchive.read(CloudBackupCrypto.decryptingStream(raw, key), expected.userId) { ref, bytes ->
                    if (api.cloudBackupNamespace() != ns) throw AccountChanged()
                    if (session != null) {
                        val r = AttachmentRef(ref.conversationId, ref.messageId, ref.attachmentId)
                        if (cache.put(r, bytes.inputStream(), false, false, session) is com.example.chat.data.local.StorePut.Stored) placed += r
                    }
                }
            }
            if (!api.applyCloudRestore(content, expected)) throw AccountChanged()
            val settings = CloudBackupSettings(app)
            settings.saveKey(ns, key, meta.protection)
            settings.markRestoreOffered(ns)
            val msg = "Restored ${content.messageCount} messages in ${content.messages.size} chats" +
                (if (placed.isNotEmpty()) " and ${placed.size} media files" else "") + "."
            _state.value = State.Finished(true, msg)
            file.delete()
            return Outcome.Ok(msg)
        } catch (e: CloudBackupCrypto.WrongKeyException) {
            placed.forEach { runCatching { cache.invalidate(it) } }
            _state.value = State.Idle
            return Outcome.WrongKey
        } catch (e: AccountChanged) {
            placed.forEach { runCatching { cache.invalidate(it) } }
            _state.value = State.Finished(false, e.message ?: "Stopped.")
            return Outcome.Failed(e.message ?: "Stopped.")
        } catch (e: CancellationException) {
            placed.forEach { runCatching { cache.invalidate(it) } }
            _state.value = State.Idle
            throw e
        } catch (e: Exception) {
            placed.forEach { runCatching { cache.invalidate(it) } }
            // A damaged download is not kept for the next try; a partial one is (the download continues from it).
            if (e is CloudBackupCrypto.CorruptBackupException || e is CloudBackupArchive.InvalidArchive) file.delete()
            val msg = "Restore failed: ${e.message ?: e.javaClass.simpleName}. Nothing was changed."
            _state.value = State.Finished(false, msg)
            return Outcome.Failed(msg, retryable = e is java.io.IOException)
        } finally {
            secret.fill('\u0000')
        }
    }

    /** Deletes the account's backup from the server. */
    suspend fun deleteBackup(context: Context): Outcome = mutex.withLock {
        withContext(Dispatchers.IO) {
            val expected = api().authSnapshot()
            val ns = api().cloudBackupNamespace(expected) ?: return@withContext Outcome.Failed("Sign in first.")
            try {
                val client = clientFor(expected, ns)
                client.latest()?.let { client.delete(it.backupId) }
                CloudBackupSettings(context).recordSuccess(ns, 0L, 0L)
                Outcome.Ok("Backup deleted from the server.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Outcome.Failed("Could not delete the backup: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private fun appVersion(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        "${info.versionName} (${if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()})"
    }.getOrDefault("android")
}

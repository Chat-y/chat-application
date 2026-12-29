package com.example.chat.data.backup

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Talks to the server's chat backup routes (/e2ee/backup/chats). The server only ever receives ciphertext and public
 * decryption settings.
 *
 * Upload goes in parts, several at once, each with its SHA-256, and after each round the server is asked which parts
 * it still lacks, like the split media transfers. Download continues from the bytes already on disk with a byte range,
 * and the finished file must match the SHA-256 the server recorded when the upload finished.
 *
 * Plain blocking calls; run them on an IO thread. [checkActive] is called between steps and throws to stop.
 */
class CloudBackupClient(
    private val http: OkHttpClient,
    private val baseUrl: String,
    private val tenantId: String,
    private val token: () -> String?,
    private val checkActive: () -> Unit = {},
) {
    class ServerException(val code: Int, message: String) : IOException(message)

    data class Meta(
        val backupId: String,
        val sizeBytes: Long,
        val sha256: String,
        val kdf: CloudBackupCrypto.KdfParams,
        val keyCheck: String,
        val protection: String,
        val includesMedia: Boolean,
        val chatCount: Int?,
        val messageCount: Int?,
        val appVersion: String?,
        val completedAt: String?,
    ) {
        companion object {
            fun fromJson(o: JSONObject): Meta = Meta(
                backupId = o.getString("backup_id").also { require(Regex("[0-9a-f]{32}").matches(it)) { "Bad backup id." } },
                sizeBytes = o.getLong("size_bytes"),
                sha256 = o.getString("sha256"),
                kdf = CloudBackupCrypto.KdfParams.fromJson(o.getJSONObject("kdf")),
                keyCheck = o.getString("key_check"),
                protection = o.optString("protection", "password"),
                includesMedia = o.optBoolean("includes_media"),
                chatCount = if (o.isNull("chat_count")) null else o.optInt("chat_count"),
                messageCount = if (o.isNull("message_count")) null else o.optInt("message_count"),
                appVersion = o.optString("app_version").takeIf { it.isNotBlank() && it != "null" },
                completedAt = o.optString("completed_at").takeIf { it.isNotBlank() && it != "null" },
            )
        }
    }

    data class UploadInfo(
        val kdf: CloudBackupCrypto.KdfParams,
        val keyCheck: String,
        val protection: String,
        val includesMedia: Boolean,
        val chatCount: Int,
        val messageCount: Int,
        val appVersion: String,
    )

    @Volatile private var root: String? = null
    private val json = "application/json".toMediaType()
    private val octets = "application/octet-stream".toMediaType()

    private class Answer(val code: Int, val body: String)

    private fun call(method: String, url: String, body: RequestBody? = null, headers: Map<String, String> = emptyMap()): Answer {
        val bearer = token()?.takeIf { it.isNotBlank() } ?: throw ServerException(401, "Sign in again to use chat backup.")
        val builder = Request.Builder().url(url).header("Authorization", "Bearer $bearer").header("x-tenant-id", tenantId)
        headers.forEach { (k, v) -> builder.header(k, v) }
        builder.method(method, body ?: if (method == "POST" || method == "PUT") ByteArray(0).toRequestBody(null) else null)
        http.newCall(builder.build()).execute().use { r -> return Answer(r.code, r.body?.string().orEmpty()) }
    }

    private fun data(a: Answer): JSONObject = runCatching { JSONObject(a.body).let { it.optJSONObject("data") ?: it } }
        .getOrElse { throw ServerException(a.code, "The server answered something unexpected.") }

    private fun fail(a: Answer, what: String): Nothing {
        val detail = runCatching { JSONObject(a.body).opt("detail")?.let { if (it is String) it else null } }.getOrNull()
        throw ServerException(a.code, detail ?: "$what failed (HTTP ${a.code}).")
    }

    /** Finds the routes: at the server root, or under /api/v1 behind a proxy that only forwards that prefix. */
    private fun root(): String {
        root?.let { return it }
        val base = baseUrl.trimEnd('/')
        for (candidate in listOf("$base/e2ee/backup/chats", "$base/api/v1/e2ee/backup/chats")) {
            val a = call("GET", "$candidate/config")
            if (a.code in 200..299) { root = candidate; return candidate }
            if (a.code != 404) fail(a, "Reaching chat backup")
        }
        throw ServerException(404, "This server does not support chat backup yet.")
    }

    /** The newest finished backup, or null when there is none. */
    fun latest(): Meta? {
        val a = call("GET", "${root()}/latest")
        if (a.code == 404) return null
        if (a.code !in 200..299) fail(a, "Checking for a backup")
        return Meta.fromJson(data(a))
    }

    fun delete(backupId: String) {
        require(Regex("[0-9a-f]{32}").matches(backupId))
        val a = call("DELETE", "${root()}/$backupId")
        if (a.code !in 200..299 && a.code != 404) fail(a, "Deleting the backup")
    }

    /** Uploads the encrypted [file] and returns the finished backup's metadata. */
    fun upload(file: File, info: UploadInfo, onProgress: (Long, Long) -> Unit = { _, _ -> }): Meta {
        val r = root()
        val cfg = call("GET", "$r/config").let { if (it.code in 200..299) data(it) else fail(it, "Reaching chat backup") }
        val size = file.length()
        if (size > cfg.optLong("max_backup_bytes", Long.MAX_VALUE)) {
            throw ServerException(413, "The backup is larger than the server allows. Turn off \"Include videos\" and try again.")
        }
        val parallel = cfg.optInt("max_parallel_parts", 3).coerceIn(1, 4)
        val partBytes = cfg.optInt("part_bytes", 1 shl 20).toLong()
        checkActive()
        val start = JSONObject()
            .put("size", size)
            .put("sha256", sha256Hex(file))
            .put("part_bytes", partBytes)
            .put("format_version", CloudBackupCrypto.FORMAT_VERSION)
            .put("app_version", info.appVersion.take(50))
            .put("kdf", info.kdf.toJson())
            .put("key_check", info.keyCheck)
            .put("protection", info.protection)
            .put("includes_media", info.includesMedia)
            .put("chat_count", info.chatCount)
            .put("message_count", info.messageCount)
        val started = call("POST", r, start.toString().toRequestBody(json))
        if (started.code !in 200..299) fail(started, "Starting the backup")
        val st = data(started)
        val id = st.getString("backup_id").also { require(Regex("[0-9a-f]{32}").matches(it)) }
        val pb = st.optLong("part_bytes", partBytes)
        val count = st.optInt("part_count", 0)
        if (pb <= 0 || count <= 0) throw ServerException(500, "The server answered something unexpected.")

        val sent = AtomicLong(0)
        val pool = Executors.newFixedThreadPool(parallel)
        try {
            var missing = (0 until count).toList()
            for (round in 0 until 4) {
                checkActive()
                val jobs = missing.map { index ->
                    Callable {
                        val offset = index * pb
                        val length = minOf(pb, size - offset).toInt()
                        val bytes = ByteArray(length)
                        RandomAccessFile(file, "r").use { raf -> raf.seek(offset); raf.readFully(bytes) }
                        val digest = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
                        for (attempt in 0 until 3) {
                            val a = runCatching {
                                call("PUT", "$r/$id/parts/$index", bytes.toRequestBody(octets), mapOf("X-Part-SHA256" to digest))
                            }.getOrNull()
                            if (a != null && a.code in 200..299) { onProgress(sent.addAndGet(length.toLong()).coerceAtMost(size), size); return@Callable true }
                            if (a != null && a.code in 400..499 && a.code != 408 && a.code != 429 && a.code != 422) return@Callable false
                            Thread.sleep(500L shl attempt)
                        }
                        false
                    }
                }
                pool.invokeAll(jobs)
                checkActive()
                val status = call("GET", "$r/$id")
                if (status.code !in 200..299) fail(status, "Checking the upload")
                val left = data(status).optJSONArray("missing_parts")
                missing = if (left == null) emptyList() else (0 until left.length()).map { left.getInt(it) }
                if (missing.isEmpty()) break
            }
            if (missing.isNotEmpty()) {
                runCatching { call("DELETE", "$r/$id") }
                throw ServerException(503, "The upload kept failing. Check the connection and try again.")
            }
            checkActive()
            val done = call("POST", "$r/$id/complete")
            if (done.code !in 200..299) fail(done, "Finishing the backup")
            return Meta.fromJson(data(done))
        } finally {
            pool.shutdownNow()
            pool.awaitTermination(2, TimeUnit.SECONDS)
        }
    }

    /** Downloads [meta]'s file to [dest], continuing what is already there, and checks it. */
    fun download(meta: Meta, dest: File, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        val url = "${root()}/${meta.backupId}/download"
        if (dest.length() > meta.sizeBytes) dest.delete()
        var failures = 0
        while (dest.length() < meta.sizeBytes) {
            checkActive()
            val have = dest.length()
            try {
                val bearer = token()?.takeIf { it.isNotBlank() } ?: throw ServerException(401, "Sign in again to restore.")
                val request = Request.Builder().url(url).header("Authorization", "Bearer $bearer").header("x-tenant-id", tenantId)
                    .apply { if (have > 0) header("Range", "bytes=$have-") }.get().build()
                http.newCall(request).execute().use { resp ->
                    if (resp.code == 404) throw ServerException(404, "The backup is no longer on the server.")
                    if (resp.code !in 200..299) throw ServerException(resp.code, "Downloading the backup failed (HTTP ${resp.code}).")
                    val append = have > 0 && resp.code == 206
                    val body = resp.body ?: throw IOException("Empty answer.")
                    java.io.FileOutputStream(dest, append).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var total = if (append) have else 0L
                        body.byteStream().use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                total += n
                                if (total > meta.sizeBytes) throw ServerException(500, "The backup is larger than expected.")
                                onProgress(total, meta.sizeBytes)
                            }
                        }
                    }
                }
                failures = 0
            } catch (e: ServerException) {
                throw e
            } catch (e: IOException) {
                if (++failures >= 5) throw IOException("The download kept failing. Check the connection and try again.", e)
                Thread.sleep(1000L * failures)
            }
        }
        if (sha256Hex(dest) != meta.sha256) {
            dest.delete()
            throw ServerException(500, "The downloaded backup does not match. Try again.")
        }
    }

    companion object {
        fun sha256Hex(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            return hex(md.digest())
        }

        private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    }
}

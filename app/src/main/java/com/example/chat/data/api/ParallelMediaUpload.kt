package com.example.chat.data.api

import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Split, parallel, resumable media upload. Owner, 2026-12-29 (faster sending on slow and dropping networks).
 *
 * A file over [MIN_FILE_BYTES] goes up in parts (512 KB unless the server says otherwise), several at once, the way
 * Telegram sends files. Each part carries its SHA-256 and is retried on its own, so a drop costs one part instead of
 * the whole file, and after the parts are sent the server is asked which ones are missing. The server's answer on
 * completion is the same as the one-request upload at /chat/upload, so the attachment is built exactly as before.
 *
 * Returns null when the server has no /transfers routes (an older server) or anything fails before the file is
 * whole; the caller then falls back to the one-request upload, so sending never gets worse than before.
 */
internal class ParallelMediaUpload(private val transport: PartTransport) {

    interface PartTransport {
        fun call(
            method: String,
            url: String,
            authorization: String,
            tenantId: String,
            body: ByteArray?,
            contentType: String?,
            headers: Map<String, String> = emptyMap(),
        ): ApiMediaUploadClient.Response
    }

    fun upload(
        file: File,
        filename: String,
        contentType: String,
        base: String,
        bearer: String,
        tenant: String,
        onProgress: (Long, Long) -> Unit,
        checkScope: () -> Unit,
    ): ApiMediaUploadClient.Response? {
        val size = file.length()
        if (size < MIN_FILE_BYTES) return null
        val auth = "Bearer $bearer"
        checkScope()
        var root = "$base/transfers"
        var cfg = call("GET", "$root/config", auth, tenant) ?: return null
        if (cfg.statusCode == 404) {
            root = "$base/api/v1/transfers"
            cfg = call("GET", "$root/config", auth, tenant) ?: return null
        }
        if (cfg.statusCode !in 200..299) return null
        val config = data(cfg.body) ?: return null
        if (size > config.optLong("max_file_bytes", 0L)) return null
        val parallel = config.optInt("max_parallel_parts", 3).coerceIn(1, 4)
        val partBytes = config.optInt("part_bytes", DEFAULT_PART_BYTES)

        checkScope()
        val start = JSONObject()
            .put("filename", filename)
            .put("size", size)
            .put("content_type", contentType)
            .put("part_bytes", partBytes)
            .put("sha256", sha256(file))
        val started = call("POST", "$root/media", auth, tenant, start.toString().toByteArray(), "application/json")
            ?: return null
        if (started.statusCode !in 200..299) return null
        val info = data(started.body) ?: return null
        val id = info.optString("transfer_id").takeIf { Regex("[0-9a-f]{32}").matches(it) } ?: return null
        val pb = info.optLong("part_bytes", partBytes.toLong())
        val count = info.optInt("part_count", 0)
        if (pb <= 0 || count <= 0) return null

        val sent = AtomicLong(0)
        val pool = Executors.newFixedThreadPool(parallel)
        try {
            var missing = (0 until count).toList()
            // Up to 3 rounds: send what is missing, then ask the server what it still lacks.
            for (round in 0 until 3) {
                checkScope()
                val jobs = missing.map { index ->
                    Callable {
                        val offset = index * pb
                        val length = minOf(pb, size - offset).toInt()
                        val bytes = ByteArray(length)
                        RandomAccessFile(file, "r").use { raf -> raf.seek(offset); raf.readFully(bytes) }
                        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                        var ok = false
                        for (attempt in 0 until 3) {
                            val r = call("PUT", "$root/media/$id/parts/$index", auth, tenant, bytes,
                                "application/octet-stream", mapOf("X-Part-SHA256" to digest))
                            if (r != null && r.statusCode in 200..299) { ok = true; break }
                            if (r != null && r.statusCode in 400..499 && r.statusCode != 408 && r.statusCode != 429) break
                            Thread.sleep(400L shl attempt)
                        }
                        if (ok) onProgress(sent.addAndGet(length.toLong()).coerceAtMost(size), size)
                        ok
                    }
                }
                pool.invokeAll(jobs)
                checkScope()
                val status = call("GET", "$root/media/$id", auth, tenant) ?: continue
                val st = data(status.body) ?: continue
                val left = st.optJSONArray("missing_parts") ?: continue
                missing = (0 until left.length()).map { left.getInt(it) }
                if (missing.isEmpty()) break
            }
            if (missing.isNotEmpty()) {
                call("DELETE", "$root/media/$id", auth, tenant)
                return null
            }
            checkScope()
            val done = call("POST", "$root/media/$id/complete", auth, tenant, ByteArray(0), "application/json")
            return done?.takeIf { it.statusCode in 200..299 }
        } finally {
            pool.shutdownNow()
            pool.awaitTermination(2, TimeUnit.SECONDS)
        }
    }

    private fun call(method: String, url: String, auth: String, tenant: String, body: ByteArray? = null,
                     type: String? = null, headers: Map<String, String> = emptyMap()): ApiMediaUploadClient.Response? =
        try {
            transport.call(method, url, auth, tenant, body, type, headers)
        } catch (e: ApiScopeChangedException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private fun data(body: String): JSONObject? = runCatching {
        val root = JSONObject(body)
        root.optJSONObject("data") ?: root
    }.getOrNull()

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MIN_FILE_BYTES = 1L * 1024 * 1024
        const val DEFAULT_PART_BYTES = 512 * 1024
    }
}

package com.example.chat.data.media

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Plain GET of an already authorized media URL with a hard byte bound. Rejects an oversized
 * Content-Length up front and counts bytes while streaming (a lying/absent length cannot exceed
 * [maxBytes]). The returned stream owns the response and closes it. No retries, no logging of the
 * URL, no cookies; only the caller's per-host headers. Call from an IO dispatcher.
 */
class BoundedMediaDownloader(
    private val client: OkHttpClient = com.example.chat.data.api.ChatyOkHttp.shared,
    private val maxBytes: Long,
    /** Headers for one URL. The caller returns sign-in headers for Chaty's own host only, nothing for other hosts. */
    private val headersFor: (String) -> Map<String, String> = { emptyMap() },
    /** Parallel byte-range engine for files of 1 MB or more ([openParallel]); null keeps the single stream. */
    private val parallel: ParallelRangeDownloader? = null,
    /** Account-private folder for the temporary file and saved parts; null when signed out. */
    private val workDir: () -> java.io.File? = { null },
) {
    fun open(url: String, onProgress: ((transferred: Long, total: Long?) -> Unit)? = null): InputStream {
        val parsed = url.toHttpUrlOrNull()
        // https only, no redirects (a redirect could send the request, and its headers, to an untrusted host).
        if (parsed == null || !parsed.isHttps) throw IOException("unsupported url")
        val response = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
            .newCall(Request.Builder().url(parsed).get().apply { headersFor(url).forEach { (k, v) -> header(k, v) } }.build()).execute()
        try {
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("empty body")
            val len = body.contentLength()
            if (len > maxBytes) throw IOException("too large")
            return Limited(body.byteStream(), maxBytes, len.takeIf { it >= 0 }, onProgress) { response.close() }
        } catch (e: Throwable) {
            response.close(); throw e
        }
    }

    /**
     * Same answer as [open], but a file of 1 MB or more comes down in parallel byte ranges into a temporary file first
     * (resumable after a drop or a kill), and the stream reads that finished file, deleting it on close. Anything the
     * range path cannot do falls back to [open]. [onProgress] gets the bytes of all parts together.
     */
    suspend fun openParallel(url: String, onProgress: ((transferred: Long, total: Long?) -> Unit)? = null): InputStream {
        val engine = parallel ?: return open(url, onProgress)
        val dir = workDir() ?: return open(url, onProgress)
        if (!dir.isDirectory && !dir.mkdirs()) return open(url, onProgress)
        ParallelRangeDownloader.sweepStale(dir)
        val dest = java.io.File(dir, ParallelRangeDownloader.keyOf(url) + ".media")
        val outcome = try {
            engine.download(url, dest, maxBytes, headersFor(url),
                onProgress = { done, total, _ -> onProgress?.invoke(done, total) },
                onParts = { done, total -> SegmentedDownloadParts.publish(dest.path, done, total) })
        } finally { SegmentedDownloadParts.clear(dest.path) }
        return when (outcome) {
            is ParallelRangeDownloader.Outcome.Done -> object : java.io.FileInputStream(outcome.file) {
                private var closed = false
                override fun close() { if (closed) return; closed = true; try { super.close() } finally { outcome.file.delete() } }
            }
            is ParallelRangeDownloader.Outcome.Fallback -> open(url, onProgress)
        }
    }

    private class Limited(
        src: InputStream,
        private val max: Long,
        private val total: Long?,
        private val onProgress: ((Long, Long?) -> Unit)?,
        private val onClose: () -> Unit,
    ) : FilterInputStream(src) {
        private var count = 0L
        override fun read(): Int = super.read().also { if (it >= 0) bump(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) bump(it) }
        private fun bump(n: Int) {
            count += n
            if (count > max) throw IOException("too large")
            onProgress?.invoke(count, total)
        }
        override fun close() { try { super.close() } finally { onClose() } }
    }
}

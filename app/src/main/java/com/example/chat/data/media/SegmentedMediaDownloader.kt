package com.example.chat.data.media

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Splits a large download into up to [segments] byte ranges fetched at the same time on the receiving phone, then
 * joins them into one part file in order (owner, 2026-12-25). Nothing changes on the server: it only needs to answer
 * ordinary Range requests, which it already does for resume.
 *
 * Safety is the same as [ResumableMediaDownloader]: https only, no redirects, a hard size limit, and parts are kept
 * only while the server proves the same bytes with one strong ETag (If-Range on every range). Files smaller than
 * [minBytes], servers without a strong ETag or without Range support, and any probe surprise fall back to the
 * single-stream [fallback], so the old path stays the safety net. Each segment resumes from its own length.
 */
class SegmentedMediaDownloader(
    private val client: OkHttpClient,
    private val maxBytes: Long,
    private val fallback: PartDownloader,
    private val segments: Int = com.example.chat.data.api.RemoteFeatures.parallelDownloadParts,
    private val minBytes: Long = 8L * 1024 * 1024,
    /** Size of one part; the part count is the file size divided by this. */
    private val partBytes: Long = 4L * 1024 * 1024,
    /** Parts fetched at the same time. */
    private val parallel: Int = 6,
    private val headers: suspend () -> Map<String, String> = { emptyMap() },
) : PartDownloader {

    private val http by lazy { client.newBuilder().followRedirects(false).followSslRedirects(false).build() }

    override suspend fun download(
        url: String, part: File, isCurrent: () -> Boolean,
        onProgress: (done: Long, total: Long?, bytesPerSecond: Long) -> Unit,
    ): ResumableMediaDownloader.Result {
        val parsed = url.toHttpUrlOrNull() ?: return fallback.download(url, part, isCurrent, onProgress)
        if (!parsed.isHttps) return fallback.download(url, part, isCurrent, onProgress)
        val extra = headers()
        // Probe: one byte, to learn the size and the validator.
        val probe = withContext(Dispatchers.IO) {
            runCatching {
                http.newCall(Request.Builder().url(parsed).get().apply { extra.forEach { (k, v) -> header(k, v) }; header("Range", "bytes=0-0") }.build())
                    .execute().use { r ->
                        val total = r.header("Content-Range")?.substringAfter('/')?.trim()?.toLongOrNull()
                        val etag = r.header("ETag")
                        if (r.code == 206 && total != null && ResumePlan.isStrong(etag)) total to etag!! else null
                    }
            }.getOrNull()
        }
        if (probe == null || probe.first < minBytes || part.exists() && part.length() > 0) {
            return fallback.download(url, part, isCurrent, onProgress)
        }
        val (total, etag) = probe
        if (total > maxBytes) throw ResumableMediaDownloader.DownloadFailure(MediaDownloadState.FailReason.TOO_LARGE)
        val dir = File(part.path + ".segs").apply { mkdirs() }
        val tag = File(dir, "etag")
        // The number of parts follows the size of the file (owner, 2026-12-25: not always 10): one part per
        // [partBytes], fetched [parallel] at a time, so a 100 MB file is 25 parts and a 1 GB file is 250.
        // Previous: val n = segments.coerceIn(2, 16)
        val n = ((total + partBytes - 1) / partBytes).toInt().coerceIn(2, 4096)
        val geometry = "$etag|$n"
        if (tag.exists() && tag.readText().trim() != geometry) dir.listFiles()?.forEach { it.delete() }
        tag.writeText(geometry)
        val size = (total + n - 1) / n
        val gate = kotlinx.coroutines.sync.Semaphore(parallel.coerceIn(1, 16))
        val finishedParts = java.util.concurrent.atomic.AtomicInteger(0)
        SegmentedDownloadParts.publish(part.path, 0, n)
        val ranges = (0 until n).map { i -> i * size to minOf(total, (i + 1) * size) - 1 }.filter { it.first <= it.second }
        val done = AtomicLong(ranges.indices.sumOf { i -> File(dir, "s$i").takeIf { it.exists() }?.length() ?: 0L })
        val startDone = done.get(); val startNs = System.nanoTime(); val lastEmit = AtomicLong(0)
        fun emit() {
            val now = System.nanoTime()
            if (now - lastEmit.get() >= 100_000_000L) {
                lastEmit.set(now)
                onProgress(done.get(), total, (done.get() - startDone) * 1_000_000_000L / (now - startNs).coerceAtLeast(1L))
            }
        }
        try {
            withContext(Dispatchers.IO) {
                coroutineScope {
                    ranges.mapIndexed { i, (from, to) ->
                        async { gate.acquire(); try {
                            val seg = File(dir, "s$i")
                            val want = to - from + 1
                            var attempt = 0
                            while (seg.length() < want) {
                                ensureActive()
                                val have = seg.length()
                                val req = Request.Builder().url(parsed).get().apply {
                                    extra.forEach { (k, v) -> header(k, v) }
                                    header("Range", "bytes=${from + have}-$to"); header("If-Range", etag)
                                }.build()
                                val ok = runCatching {
                                    http.newCall(req).execute().use { r ->
                                        // Anything but the exact range of the same bytes: give up on segments.
                                        val cr = r.header("Content-Range")
                                        if (r.code != 206 || cr?.startsWith("bytes ${from + have}-") != true || r.header("ETag") != etag) throw SegmentMismatch()
                                        RandomAccessFile(seg, "rw").use { raf ->
                                            raf.seek(have)
                                            val buf = ByteArray(32 * 1024)
                                            r.body!!.byteStream().use { input ->
                                                while (true) {
                                                    ensureActive()
                                                    if (!isCurrent()) throw CancellationException("session changed")
                                                    val k = input.read(buf); if (k < 0) break
                                                    if (raf.filePointer + k > want) throw SegmentMismatch()
                                                    raf.write(buf, 0, k); done.addAndGet(k.toLong()); emit()
                                                }
                                            }
                                        }
                                    }
                                }
                                ok.exceptionOrNull()?.let { e -> if (e is CancellationException || e is SegmentMismatch) throw e; if (++attempt >= 3) throw e }
                            }
                            SegmentedDownloadParts.publish(part.path, finishedParts.incrementAndGet(), n)
                        } finally { gate.release() } }
                    }.awaitAll()
                }
                // Join the parts in order into the one part file the caller expects.
                part.parentFile?.mkdirs()
                part.outputStream().use { out -> ranges.indices.forEach { i -> File(dir, "s$i").inputStream().use { it.copyTo(out, 64 * 1024) } } }
                if (part.length() != total) { part.delete(); throw IOException("joined size differs") }
                File(part.path + ".etag").writeText(etag)
                dir.listFiles()?.forEach { it.delete() }; dir.delete()
            }
        } catch (e: SegmentMismatch) {
            dir.listFiles()?.forEach { it.delete() }; dir.delete()
            return fallback.download(url, part, isCurrent, onProgress)
        } catch (e: CancellationException) {
            if (!isCurrent()) discard(part)
            throw e
        }
        onProgress(total, total, 0)
        SegmentedDownloadParts.clear(part.path)
        return ResumableMediaDownloader.Result(part, total, etag)
    }

    override fun discard(part: File) {
        File(part.path + ".segs").let { d -> d.listFiles()?.forEach { it.delete() }; d.delete() }
        fallback.discard(part)
    }

    private class SegmentMismatch : IOException("segment mismatch")
}


/** How many parts of a split download have arrived, by part file, for the progress line ("Part 12 of 25"). */
object SegmentedDownloadParts {
    val state = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Pair<Int, Int>>>(emptyMap())
    fun publish(path: String, done: Int, total: Int) { state.value = state.value + (path to (done to total)) }
    fun clear(path: String) { state.value = state.value - path }
}

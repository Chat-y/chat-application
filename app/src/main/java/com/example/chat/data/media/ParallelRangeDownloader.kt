package com.example.chat.data.media

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Parallel, resumable download of one media file in byte ranges (owner, 2026-12-29).
 *
 * Every media download of 1 MB or more on this phone goes through here: the tap-to-download tiles, opening a photo or
 * video that is not saved yet, and encrypted attachments. Uploads already go up in parts; this is the same idea down.
 *
 *  - The first request asks for the first 512 KB as a byte range. Its answer must be 206 with the exact Content-Range
 *    and a strong ETag, or nothing is kept and the caller's existing single download runs ([Outcome.Fallback]).
 *  - The file is then cut into parts of 512 KB (files up to 8 MB) or 1 MB (bigger files), fetched about 4 at a time.
 *    Each part is written straight into one temporary file at its own offset, so nothing is joined or copied later.
 *  - Every part asks with If-Range and must come back as 206 with exactly the range asked, the same total and the
 *    same ETag. A different ETag, a 200 or a 412 means the file changed on the server: everything is thrown away
 *    and the single download runs. A wrong range or a body longer than asked is a corrupt part: its bytes are not
 *    counted and only that part is asked again (a few tries).
 *  - How far each part got is saved beside the temporary file, after the bytes are synced to disk, whenever a request
 *    ends. After the app is killed or the network drops, the next call asks only for what is missing, and only when
 *    the server still proves the same bytes (If-Range with the saved ETag).
 *  - At the end the size is checked (and a SHA-256, when the caller knows one), then the file is moved into [dest],
 *    where the caller's existing code expects it.
 *
 * Safety matches [ResumableMediaDownloader]: no redirects (an Authorization header must never follow one), https only
 * unless the caller turns that off for its own API base, a hard byte bound, and nothing here logs a URL.
 */
class ParallelRangeDownloader(
    client: OkHttpClient,
    private val parallel: Int = DEFAULT_PARALLEL,
    private val minBytes: Long = MIN_BYTES,
    private val partBytesFor: (Long) -> Long = ::defaultPartBytes,
    private val requireHttps: Boolean = true,
    private val maxTriesPerPart: Int = 4,
    private val retryDelayMs: Long = 400,
) {
    private val http = client.newBuilder().followRedirects(false).followSslRedirects(false).build()

    sealed class Outcome {
        /** The whole file is in [file] (the caller's destination), checked. */
        data class Done(val file: File, val totalBytes: Long, val etag: String?) : Outcome()
        /** Ranges cannot be used for this file. Nothing was kept; run the existing single download. */
        data class Fallback(val reason: String) : Outcome()
    }

    /** The server's size is over the caller's limit. Nothing was kept. */
    class TooLarge(val total: Long) : IOException("too large")

    /** The caller's [isCurrent] turned false (account or policy changed). Everything was thrown away. */
    class SessionChanged : CancellationException("session changed")

    private class Changed : IOException("file changed on the server")
    /** Thrown inside the part workers (a CancellationException there would only cancel one part). */
    private class Stale : IOException("session changed")
    private class CorruptPart(why: String) : IOException(why)

    /** How far each part got. One writer per destination is the caller's job. */
    internal class State(val total: Long, val partBytes: Long, val etag: String, val key: String, val done: LongArray) {
        val count get() = done.size
        fun start(i: Int) = i * partBytes
        fun end(i: Int) = minOf(total, (i + 1) * partBytes) - 1
        fun size(i: Int) = end(i) - start(i) + 1
        fun complete(i: Int) = done[i] >= size(i)
        fun encode() = listOf("pdl1", total, partBytes, etag, key, done.joinToString(",")).joinToString("\n")

        companion object {
            fun decode(text: String): State? = runCatching {
                val l = text.split('\n')
                if (l.size != 6 || l[0] != "pdl1") return null
                val total = l[1].toLong(); val pb = l[2].toLong()
                val done = l[5].split(',').map { it.toLong() }.toLongArray()
                val s = State(total, pb, l[3], l[4], done)
                if (total <= 0 || pb !in MIN_PART_BYTES..MAX_PART_BYTES || done.size != partCount(total, pb) ||
                    !ResumePlan.isStrong(s.etag) || (0 until s.count).any { done[it] !in 0..s.size(it) }) null else s
            }.getOrNull()
        }
    }

    internal data class ContentRange(val start: Long, val end: Long, val total: Long)

    companion object {
        const val MIN_BYTES = 1L shl 20
        const val MIN_PART_BYTES = 512L * 1024
        const val MAX_PART_BYTES = 1L shl 20
        const val DEFAULT_PARALLEL = 4
        private const val BIG_FILE = 8L shl 20
        private val CONTENT_RANGE = Regex("""bytes (\d+)-(\d+)/(\d+)""")

        /** 512 KB parts up to 8 MB (a 1 MB photo is 2 parts, an 8 MB video 16), 1 MB parts above that. */
        fun defaultPartBytes(total: Long): Long = if (total <= BIG_FILE) MIN_PART_BYTES else MAX_PART_BYTES

        fun partCount(total: Long, partBytes: Long): Int = ((total + partBytes - 1) / partBytes).toInt()

        /** The inclusive byte ranges of every part, in order. */
        fun plan(total: Long, partBytes: Long): List<LongRange> =
            (0 until partCount(total, partBytes)).map { i -> (i * partBytes)..(minOf(total, (i + 1) * partBytes) - 1) }

        fun tempFile(dest: File) = File(dest.path + ".pdl")
        fun stateFile(dest: File) = File(dest.path + ".pdl.state")
        fun hasState(dest: File) = stateFile(dest).isFile

        /** Removes the temporary file and the saved parts for [dest] (cancel, sign-out, changed file). */
        fun clear(dest: File) { tempFile(dest).delete(); stateFile(dest).delete(); File(stateFile(dest).path + ".tmp").delete() }

        /** The same folder [MediaDownloadManager] keeps an account's parts in, so its purge removes ours too. */
        fun sessionDir(root: File, session: String): File =
            File(root, MessageDigest.getInstance("SHA-256").digest(session.toByteArray()).joinToString("") { "%02x".format(it) }.take(24))

        /** A stable name for a URL, without its query (a query may carry a token). */
        fun keyOf(url: String): String = url.toHttpUrlOrNull()?.let { keyOf(it) } ?: sha256Hex(url.toByteArray()).take(32)

        internal fun keyOf(url: HttpUrl): String = sha256Hex("${url.scheme}://${url.host}:${url.port}${url.encodedPath}".toByteArray()).take(32)

        /** Deletes leftovers (temporary files, saved parts, finished copies nobody read) older than [maxAgeMs]. */
        fun sweepStale(dir: File, prefix: String = "", maxAgeMs: Long = 3L * 24 * 3600 * 1000) {
            val cutoff = System.currentTimeMillis() - maxAgeMs
            dir.listFiles()?.filter { it.isFile && it.name.startsWith(prefix) && it.name.contains(".pdl") && it.lastModified() < cutoff }
                ?.forEach { it.delete() }
        }

        internal fun parseContentRange(header: String?): ContentRange? {
            val m = header?.trim()?.let { CONTENT_RANGE.matchEntire(it) } ?: return null
            val c = ContentRange(m.groupValues[1].toLongOrNull() ?: return null, m.groupValues[2].toLongOrNull() ?: return null,
                m.groupValues[3].toLongOrNull() ?: return null)
            return if (c.start <= c.end && c.end < c.total) c else null
        }

        private fun sha256Hex(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        internal fun sha256Hex(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input -> val buf = ByteArray(64 * 1024); while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }

    /**
     * Downloads [url] into [dest]. [sizeHint] (from message metadata, may be rough) skips the range probe for files
     * clearly under 1 MB. [expectedSha256] is checked on the finished file when given. Throws IOException on a network
     * failure (the parts so far are kept for the next call), [TooLarge], or [SessionChanged].
     */
    suspend fun download(
        url: String,
        dest: File,
        maxBytes: Long,
        headers: Map<String, String> = emptyMap(),
        sizeHint: Long? = null,
        expectedSha256: String? = null,
        isCurrent: () -> Boolean = { true },
        onProgress: (done: Long, total: Long, bytesPerSecond: Long) -> Unit = { _, _, _ -> },
        onParts: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Outcome {
        if (sizeHint != null && sizeHint in 0 until minBytes) return Outcome.Fallback("small")
        val parsed = url.toHttpUrlOrNull() ?: return Outcome.Fallback("url")
        if (requireHttps && !parsed.isHttps) return Outcome.Fallback("url")
        return withContext(Dispatchers.IO) {
            try {
                runDownload(parsed, dest, maxBytes, headers, expectedSha256, isCurrent, onProgress, onParts)
            } catch (e: Changed) {
                clear(dest); Outcome.Fallback("changed")
            } catch (e: Stale) {
                clear(dest); throw SessionChanged()
            }
        }
    }

    private suspend fun runDownload(
        url: HttpUrl, dest: File, maxBytes: Long, headers: Map<String, String>, expectedSha256: String?,
        isCurrent: () -> Boolean, onProgress: (Long, Long, Long) -> Unit, onParts: (Int, Int) -> Unit,
    ): Outcome {
        val key = keyOf(url)
        val tmp = tempFile(dest)
        val stFile = stateFile(dest)
        var state = stFile.takeIf { it.isFile }?.let { runCatching { State.decode(it.readText()) }.getOrNull() }
            ?.takeIf { it.key == key && tmp.length() == it.total }
        if (state == null) clear(dest)
        if (!isCurrent()) throw Stale()

        var probe: Response? = null
        var probeFrom = 0L
        var probeEnd = 0L
        for (round in 0..1) {
            val s = state
            val gap = s?.let { st -> (0 until st.count).firstOrNull { !st.complete(it) }?.let { i -> (st.start(i) + st.done[i]) to st.end(i) } }
            if (s != null && gap == null) break                      // every part is already on disk
            val (from, to) = gap ?: (0L to MIN_PART_BYTES - 1)
            val r = execute(url, headers, from, to, s?.etag)
            if (r.code == 200 && s != null) {        // If-Range said the saved parts are of other bytes: start over
                r.close(); clear(dest); state = null; continue
            }
            if (r.code != 206) {
                r.close()
                if (r.code == 408 || r.code == 429 || r.code >= 500) throw IOException("HTTP ${r.code}")   // parts kept
                clear(dest); return Outcome.Fallback("http ${r.code}")
            }
            val cr = parseContentRange(r.header("Content-Range"))
            val etag = r.header("ETag")
            if (cr == null || cr.start != from || cr.end > to || (cr.end != to && cr.end != cr.total - 1) || !ResumePlan.isStrong(etag)) {
                r.close(); clear(dest); return Outcome.Fallback("no exact ranges")
            }
            if (s != null && (cr.total != s.total || etag != s.etag)) {     // the saved parts are of other bytes
                r.close(); clear(dest); state = null; continue
            }
            if (s == null) {
                if (cr.total > maxBytes) { r.close(); clear(dest); throw TooLarge(cr.total) }
                val pb = partBytesFor(cr.total).coerceIn(MIN_PART_BYTES, MAX_PART_BYTES)
                val fresh = State(cr.total, pb, etag!!, key, LongArray(partCount(cr.total, pb)))
                dest.parentFile?.mkdirs()
                RandomAccessFile(tmp, "rw").use { it.setLength(cr.total) }
                stFile.writeText(fresh.encode())
                state = fresh
            }
            probe = r; probeFrom = from; probeEnd = cr.end
            break
        }
        val s = state ?: run { probe?.close(); return Outcome.Fallback("changed twice") }

        val doneBytes = AtomicLong(s.done.sum())
        val doneParts = AtomicInteger((0 until s.count).count { s.complete(it) })
        val startDone = doneBytes.get(); val startNs = System.nanoTime(); val lastEmit = AtomicLong(0)
        val lock = Any()
        // What is synced to disk per part; only this is saved, so a crash never claims bytes still in a buffer.
        val durable = s.done.copyOf()
        fun persist() = synchronized(lock) {
            val t = File(stFile.path + ".tmp"); t.writeText(State(s.total, s.partBytes, s.etag, s.key, durable.copyOf()).encode())
            if (!t.renameTo(stFile)) { stFile.delete(); t.renameTo(stFile) }
        }
        fun emit(force: Boolean = false) {
            val now = System.nanoTime(); val last = lastEmit.get()
            if (force || (now - last >= 100_000_000L && lastEmit.compareAndSet(last, now))) {
                val d = doneBytes.get()
                onProgress(d, s.total, (d - startDone) * 1_000_000_000L / (now - startNs).coerceAtLeast(1L))
            }
        }
        onParts(doneParts.get(), s.count)
        emit(force = true)

        /** Streams one 206 body into the temporary file at [from]..[to]; counts bytes as they land. */
        fun write(i: Int, r: Response, from: Long, to: Long) {
            val want = to - from + 1
            var got = 0L
            RandomAccessFile(tmp, "rw").use { raf ->
                try {
                    raf.seek(from)
                    val buf = ByteArray(32 * 1024)
                    val input = r.body?.byteStream() ?: throw IOException("empty body")
                    input.use {
                        while (true) {
                            if (!isCurrent()) throw Stale()
                            val n = it.read(buf); if (n < 0) break
                            if (got + n > want) throw CorruptPart("longer than asked")
                            raf.write(buf, 0, n); got += n
                            synchronized(lock) { s.done[i] += n }
                            doneBytes.addAndGet(n.toLong()); emit()
                        }
                    }
                } finally {
                    // Bytes on disk before the saved state says so; a failed sync saves nothing new for this part.
                    if (runCatching { raf.fd.sync() }.isSuccess) synchronized(lock) { durable[i] = s.done[i] }
                }
            }
        }

        suspend fun fetchPart(i: Int, first: Response?, firstEnd: Long?) {
            var pending = first; var pendingEnd = firstEnd
            var tries = 0
            while (!s.complete(i)) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (!isCurrent()) { pending?.close(); throw Stale() }
                val from = s.start(i) + s.done[i]
                val to = pendingEnd ?: s.end(i)
                val before = s.done[i]
                try {
                    val r = pending ?: execute(url, headers, from, to, s.etag)
                    pending = null; pendingEnd = null
                    r.use {
                        if (it.code == 200 || it.code == 412 || it.code == 416) throw Changed()   // If-Range said no
                        if (it.code != 206) throw IOException("HTTP ${it.code}")
                        val cr = parseContentRange(it.header("Content-Range"))
                        if (it.header("ETag") != s.etag || (cr != null && cr.total != s.total)) throw Changed()
                        if (cr == null || cr.start != from || cr.end != to) throw CorruptPart("wrong range")
                        write(i, it, from, to)
                    }
                    if (s.done[i] - before >= 64 * 1024) tries = 0
                    if (s.start(i) + s.done[i] <= to) { if (++tries >= maxTriesPerPart) throw IOException("part $i incomplete"); delay(retryDelayMs * tries) }
                } catch (e: CorruptPart) {
                    synchronized(lock) { doneBytes.addAndGet(before - s.done[i]); s.done[i] = before; durable[i] = before }
                    if (++tries >= maxTriesPerPart) throw IOException("part $i kept arriving corrupt")
                    delay(retryDelayMs * tries)
                } catch (e: Changed) { throw e
                } catch (e: Stale) { throw e
                } catch (e: CancellationException) { throw e
                } catch (e: IOException) {
                    if (++tries >= maxTriesPerPart) throw e
                    delay(retryDelayMs * tries)
                } finally { pending?.close(); persist() }
            }
            onParts(doneParts.incrementAndGet(), s.count)
        }

        try {
            coroutineScope {
                val gate = Semaphore(parallel.coerceIn(1, 8))
                val jobs = ArrayList<Deferred<Unit>>()
                val probeIndex = probe?.let { (probeFrom / s.partBytes).toInt() }
                if (probeIndex != null) {
                    gate.acquire()
                    val p = probe
                    jobs += async { try { fetchPart(probeIndex, p, probeEnd) } finally { gate.release() } }
                }
                for (i in 0 until s.count) if (i != probeIndex && !s.complete(i)) jobs += async { gate.withPermit { fetchPart(i, null, null) } }
                jobs.awaitAll()
            }
        } finally { probe?.close() }

        if (tmp.length() != s.total || (0 until s.count).any { !s.complete(it) }) throw IOException("incomplete")
        if (expectedSha256 != null && !sha256Hex(tmp).equals(expectedSha256, ignoreCase = true)) {
            clear(dest); return Outcome.Fallback("digest mismatch")
        }
        if (dest.exists() && !dest.delete()) throw IOException("destination busy")
        if (!tmp.renameTo(dest)) throw IOException("move failed")
        stFile.delete()
        emit(force = true)
        return Outcome.Done(dest, s.total, s.etag)
    }

    private fun execute(url: HttpUrl, headers: Map<String, String>, from: Long, to: Long, etag: String?): Response {
        val req = Request.Builder().url(url).get().apply {
            headers.forEach { (k, v) -> header(k, v) }
            header("Range", "bytes=$from-$to")
            if (etag != null) header("If-Range", etag)
        }.build()
        return http.newCall(req).execute()
    }
}

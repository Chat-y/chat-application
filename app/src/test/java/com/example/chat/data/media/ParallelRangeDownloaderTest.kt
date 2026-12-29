package com.example.chat.data.media

import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.api.ApiEncryptedAttachmentClient
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Parallel, resumable byte-range downloads against a local server that answers ranges like the Chaty backend. */
class ParallelRangeDownloaderTest {
    private lateinit var server: MockWebServer
    private lateinit var dir: File
    private val client = OkHttpClient()

    /** Serves [blob] with byte ranges, a strong ETag and If-Range, like Starlette's FileResponse. Hooks inject faults. */
    private inner class RangeServer(@Volatile var blob: ByteArray, @Volatile var etag: String = "\"v1\"") : Dispatcher() {
        val ranges: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val active = AtomicInteger(0)
        val peak = AtomicInteger(0)
        @Volatile var ignoreRange = false
        @Volatile var delayMs = 0L
        /** Called with the requested start offset; return a response to override the normal answer. */
        @Volatile var fault: (start: Long, count: Int) -> MockResponse? = { _, _ -> null }
        val seen = AtomicInteger(0)
        val authHeaders: MutableList<String?> = Collections.synchronizedList(mutableListOf())

        override fun dispatch(request: RecordedRequest): MockResponse {
            val now = active.incrementAndGet(); peak.accumulateAndGet(now) { a, b -> maxOf(a, b) }
            try {
                if (delayMs > 0) Thread.sleep(delayMs)
                authHeaders += request.getHeader("Authorization")
                val range = request.getHeader("Range")
                val ifRange = request.getHeader("If-Range")
                val full = MockResponse().setResponseCode(200).setHeader("ETag", etag).setHeader("Accept-Ranges", "bytes").setBody(Buffer().write(blob))
                if (range == null || ignoreRange || (ifRange != null && ifRange != etag)) return full
                ranges += range
                val (a, b) = range.removePrefix("bytes=").split("-").let { it[0].toLong() to (it[1].toLongOrNull() ?: (blob.size - 1L)) }
                fault(a, seen.incrementAndGet())?.let { return it }
                val end = minOf(b, blob.size - 1L)
                return MockResponse().setResponseCode(206).setHeader("ETag", etag)
                    .setHeader("Content-Range", "bytes $a-$end/${blob.size}")
                    .setBody(Buffer().write(blob, a.toInt(), (end - a + 1).toInt()))
            } finally { active.decrementAndGet() }
        }
    }

    @Before fun setUp() {
        server = MockWebServer(); server.start()
        dir = java.nio.file.Files.createTempDirectory("pdl-test").toFile()
    }

    @After fun tearDown() { server.shutdown(); dir.deleteRecursively() }

    private fun blob(size: Int) = ByteArray(size).also { java.util.Random(size.toLong()).nextBytes(it) }
    private fun engine(parallel: Int = 4, tries: Int = 4) =
        ParallelRangeDownloader(client, parallel = parallel, requireHttps = false, maxTriesPerPart = tries, retryDelayMs = 1)
    private fun url() = server.url("/uploads/clip.mp4").toString()
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun planCoversTheFileWithExactPartSizes() {
        assertEquals(512L * 1024, ParallelRangeDownloader.defaultPartBytes(1L shl 20))
        assertEquals(512L * 1024, ParallelRangeDownloader.defaultPartBytes(8L shl 20))
        assertEquals(1L shl 20, ParallelRangeDownloader.defaultPartBytes((8L shl 20) + 1))
        val total = 2L * 1024 * 1024 + 77
        val plan = ParallelRangeDownloader.plan(total, 512L * 1024)
        assertEquals(5, plan.size)
        assertEquals(0L, plan.first().first); assertEquals(total - 1, plan.last().last)
        plan.zipWithNext().forEach { (x, y) -> assertEquals(x.last + 1, y.first) }
        assertEquals(total, plan.sumOf { it.last - it.first + 1 })
        assertEquals(77L, plan.last().last - plan.last().first + 1)
        assertEquals(null, ParallelRangeDownloader.parseContentRange("bytes 5-4/10"))
        assertEquals(null, ParallelRangeDownloader.parseContentRange("bytes 0-10/10"))
        assertEquals(ParallelRangeDownloader.ContentRange(0, 9, 10), ParallelRangeDownloader.parseContentRange("bytes 0-9/10"))
    }

    @Test fun largeFileComesDownInParallelRangesAndCombinedProgress() = runBlocking {
        val data = blob(3 * 1024 * 1024 + 4321)
        val rs = RangeServer(data).also { it.delayMs = 40 }; server.dispatcher = rs
        val dest = File(dir, "out.part")
        val progress = Collections.synchronizedList(mutableListOf<Pair<Long, Long>>())
        var lastParts = 0 to 0
        val out = engine().download(url(), dest, 100L shl 20, mapOf("Authorization" to "Bearer t"),
            onProgress = { d, t, _ -> progress += d to t }, onParts = { d, n -> lastParts = d to n })
        assertTrue(out is ParallelRangeDownloader.Outcome.Done)
        assertArrayEquals(data, dest.readBytes())
        assertEquals(7, rs.ranges.size)                                // 6 full 512 KB parts + 1 tail, probe included
        assertTrue("parts overlap in time: ${rs.peak.get()}", rs.peak.get() in 2..4)
        assertTrue(rs.authHeaders.all { it == "Bearer t" })
        assertEquals(7 to 7, lastParts)
        assertEquals(data.size.toLong() to data.size.toLong(), progress.last())
        assertFalse(ParallelRangeDownloader.tempFile(dest).exists()); assertFalse(ParallelRangeDownloader.hasState(dest))
    }

    @Test fun serverThatIgnoresRangesFallsBackAndKeepsNothing() = runBlocking {
        val rs = RangeServer(blob(2 * 1024 * 1024)).also { it.ignoreRange = true }; server.dispatcher = rs
        val dest = File(dir, "out.part")
        val out = engine().download(url(), dest, 100L shl 20)
        assertTrue(out is ParallelRangeDownloader.Outcome.Fallback)
        assertEquals(1, server.requestCount)
        assertFalse(dest.exists() || ParallelRangeDownloader.tempFile(dest).exists() || ParallelRangeDownloader.hasState(dest))
    }

    @Test fun weakOrMissingEtagFallsBack() = runBlocking {
        server.dispatcher = RangeServer(blob(2 * 1024 * 1024), etag = "W/\"weak\"")
        assertTrue(engine().download(url(), File(dir, "a"), 100L shl 20) is ParallelRangeDownloader.Outcome.Fallback)
    }

    @Test fun smallSizeHintSkipsTheProbeEntirely() = runBlocking {
        server.dispatcher = RangeServer(blob(1000))
        assertTrue(engine().download(url(), File(dir, "a"), 100L shl 20, sizeHint = 200_000) is ParallelRangeDownloader.Outcome.Fallback)
        assertEquals(0, server.requestCount)
    }

    @Test fun httpsIsRequiredByDefault() = runBlocking {
        server.dispatcher = RangeServer(blob(2 * 1024 * 1024))
        val out = ParallelRangeDownloader(client).download(url(), File(dir, "a"), 100L shl 20)
        assertTrue(out is ParallelRangeDownloader.Outcome.Fallback); assertEquals(0, server.requestCount)
    }

    @Test fun overTheLimitIsRefusedBeforeAnyPart() = runBlocking {
        server.dispatcher = RangeServer(blob(2 * 1024 * 1024))
        val dest = File(dir, "a")
        try { engine().download(url(), dest, 1L shl 20); fail("must refuse") } catch (e: ParallelRangeDownloader.TooLarge) { assertEquals(2L * 1024 * 1024, e.total) }
        assertEquals(1, server.requestCount); assertFalse(ParallelRangeDownloader.tempFile(dest).exists())
    }

    @Test fun droppedNetworkResumesOnlyTheMissingPartsAfterARestart() = runBlocking {
        val data = blob(4 * 1024 * 1024 + 10)
        val rs = RangeServer(data); server.dispatcher = rs
        // The part at 2 MB loses the connection mid-body every time, so the first run fails once its tries are used.
        val cut = 2L * 1024 * 1024
        rs.fault = { start, _ -> if (start in cut until cut + 512 * 1024) MockResponse().setResponseCode(206).setHeader("ETag", rs.etag)
            .setHeader("Content-Range", "bytes $start-${cut + 512 * 1024 - 1}/${data.size}")
            .setBody(Buffer().write(data, start.toInt(), 1000)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY) else null }
        val dest = File(dir, "out.part")
        try { engine(parallel = 2, tries = 2).download(url(), dest, 100L shl 20); fail("must fail") } catch (_: IOException) {}
        val saved = ParallelRangeDownloader.State.decode(ParallelRangeDownloader.stateFile(dest).readText())!!
        assertTrue("some of the cut part was kept", saved.done[4] > 0)
        // A new instance stands in for the app after it was killed: it reads the saved parts.
        rs.fault = { _, _ -> null }; rs.ranges.clear()
        val out = engine().download(url(), dest, 100L shl 20)
        assertTrue(out is ParallelRangeDownloader.Outcome.Done)
        assertArrayEquals(data, dest.readBytes())
        val starts = rs.ranges.map { it.removePrefix("bytes=").substringBefore('-').toLong() }.sorted()
        val expected = (0 until saved.count).filter { !saved.complete(it) }.map { saved.start(it) + saved.done[it] }.sorted()
        assertEquals("only the missing bytes are asked for", expected, starts)
    }

    @Test fun resumeIsRefusedWhenTheServerHasDifferentBytes() = runBlocking {
        val first = blob(2 * 1024 * 1024)
        val rs = RangeServer(first); server.dispatcher = rs
        rs.fault = { start, _ -> if (start >= 1024 * 1024) MockResponse().setResponseCode(503) else null }
        val dest = File(dir, "out.part")
        try { engine(parallel = 1, tries = 1).download(url(), dest, 100L shl 20); fail() } catch (_: IOException) {}
        val second = blob(2 * 1024 * 1024 + 1)
        rs.blob = second; rs.etag = "\"v2\""; rs.fault = { _, _ -> null }
        val out = engine().download(url(), dest, 100L shl 20)
        assertTrue(out is ParallelRangeDownloader.Outcome.Done)
        assertArrayEquals(second, dest.readBytes())
    }

    @Test fun corruptPartIsAskedAgainAndNotCounted() = runBlocking {
        val data = blob(2 * 1024 * 1024)
        val rs = RangeServer(data); server.dispatcher = rs
        val wrongRange = AtomicInteger(0); val tooLong = AtomicInteger(0)
        rs.fault = { start, _ ->
            when {
                // Wrong range for the part at 1 MB, once.
                start == 1024L * 1024 && wrongRange.getAndIncrement() == 0 -> MockResponse().setResponseCode(206).setHeader("ETag", rs.etag)
                    .setHeader("Content-Range", "bytes 0-${512 * 1024 - 1}/${data.size}").setBody(Buffer().write(ByteArray(512 * 1024)))
                // A body longer than asked for the part at 512 KB, once.
                start == 512L * 1024 && tooLong.getAndIncrement() == 0 -> MockResponse().setResponseCode(206).setHeader("ETag", rs.etag)
                    .setHeader("Content-Range", "bytes $start-${start + 512 * 1024 - 1}/${data.size}").setBody(Buffer().write(ByteArray(600 * 1024)))
                else -> null
            }
        }
        val dest = File(dir, "out.part")
        val out = engine(parallel = 1).download(url(), dest, 100L shl 20)
        assertTrue(out is ParallelRangeDownloader.Outcome.Done)
        assertArrayEquals(data, dest.readBytes())
        assertEquals(2, wrongRange.get()); assertEquals(2, tooLong.get())
    }

    @Test fun partThatKeepsArrivingCorruptFailsWithoutFinishing() = runBlocking {
        val data = blob(2 * 1024 * 1024)
        val rs = RangeServer(data); server.dispatcher = rs
        rs.fault = { start, _ -> if (start == 1024L * 1024) MockResponse().setResponseCode(206).setHeader("ETag", rs.etag)
            .setHeader("Content-Range", "bytes 7-8/${data.size}").setBody("xx") else null }
        val dest = File(dir, "out.part")
        try { engine(parallel = 2, tries = 3).download(url(), dest, 100L shl 20); fail() } catch (_: IOException) {}
        assertFalse(dest.exists())
    }

    @Test fun fileChangedMidDownloadFallsBackAndClears() = runBlocking {
        val data = blob(2 * 1024 * 1024)
        val rs = RangeServer(data); server.dispatcher = rs
        rs.fault = { start, _ -> if (start >= 1024 * 1024) MockResponse().setResponseCode(206).setHeader("ETag", "\"other\"")
            .setHeader("Content-Range", "bytes $start-${start + 512 * 1024 - 1}/${data.size}").setBody(Buffer().write(data, start.toInt(), 512 * 1024)) else null }
        val dest = File(dir, "out.part")
        assertTrue(engine(parallel = 1).download(url(), dest, 100L shl 20) is ParallelRangeDownloader.Outcome.Fallback)
        assertFalse(ParallelRangeDownloader.tempFile(dest).exists() || ParallelRangeDownloader.hasState(dest))
    }

    @Test fun digestIsCheckedAtTheEnd() = runBlocking {
        val data = blob(1536 * 1024)
        server.dispatcher = RangeServer(data)
        val good = File(dir, "good")
        assertTrue(engine().download(url(), good, 100L shl 20, expectedSha256 = sha(data)) is ParallelRangeDownloader.Outcome.Done)
        val bad = File(dir, "bad")
        assertTrue(engine().download(url(), bad, 100L shl 20, expectedSha256 = "0".repeat(64)) is ParallelRangeDownloader.Outcome.Fallback)
        assertFalse(bad.exists() || ParallelRangeDownloader.tempFile(bad).exists())
    }

    @Test fun sessionChangeStopsAndDiscards() = runBlocking {
        val rs = RangeServer(blob(3 * 1024 * 1024)).also { it.delayMs = 20 }; server.dispatcher = rs
        val dest = File(dir, "out.part")
        val calls = AtomicInteger(0)
        try { engine().download(url(), dest, 100L shl 20, isCurrent = { calls.incrementAndGet() < 40 }); fail() }
        catch (_: ParallelRangeDownloader.SessionChanged) {}
        assertFalse(ParallelRangeDownloader.tempFile(dest).exists() || ParallelRangeDownloader.hasState(dest))
    }

    // --- The three places the app plugs in. ---

    private class FakeFallback : PartDownloader {
        var calls = 0
        override suspend fun download(url: String, part: File, isCurrent: () -> Boolean, onProgress: (Long, Long?, Long) -> Unit): ResumableMediaDownloader.Result {
            calls++; part.writeText("single"); return ResumableMediaDownloader.Result(part, 6, null)
        }
        override fun discard(part: File) { part.delete() }
    }

    @Test fun tapToDownloadUsesRangesAndFallsBackToTheSingleStream() = runBlocking {
        val data = blob(1200 * 1024)
        val rs = RangeServer(data); server.dispatcher = rs
        val fb = FakeFallback()
        val seg = SegmentedMediaDownloader(client, 100L shl 20, fb, headersFor = { mapOf("Authorization" to "Bearer z") }, requireHttps = false)
        val part = File(dir, "a.part")
        var total: Long? = null
        val res = seg.download(url(), part, { true }) { _, t, _ -> total = t }
        assertArrayEquals(data, res.file.readBytes()); assertEquals(0, fb.calls); assertEquals(data.size.toLong(), total)
        assertEquals(rs.etag, File(part.path + ".etag").readText())
        assertTrue(rs.authHeaders.all { it == "Bearer z" })
        assertTrue(SegmentedDownloadParts.state.value[part.path] == null)
        seg.discard(part); assertFalse(part.exists())
        rs.ignoreRange = true
        val res2 = seg.download(url(), File(dir, "b.part"), { true }) { _, _, _ -> }
        assertEquals("single", res2.file.readText()); assertEquals(1, fb.calls)
    }

    @Test fun openingUnsavedMediaReadsTheParallelFileAndDeletesItOnClose() = runBlocking {
        val data = blob(1100 * 1024)
        server.dispatcher = RangeServer(data)
        val work = File(dir, "direct")
        // The bounded downloader insists on https for its single stream; the engine here is told http is fine.
        val bounded = BoundedMediaDownloader(client, 100L shl 20, parallel = engine(), workDir = { work })
        var seen = 0L
        val bytes = bounded.openParallel(url()) { d, _ -> seen = d }.use { it.readBytes() }
        assertArrayEquals(data, bytes); assertEquals(data.size.toLong(), seen)
        assertTrue(work.listFiles()!!.isEmpty())
    }

    @Test fun encryptedAttachmentOfAMegabyteOrMoreUsesRangesAndLeavesNoParts() = runBlocking {
        val cipher = blob(1300 * 1024)
        val rs = RangeServer(cipher); server.dispatcher = rs
        val api = ApiEncryptedAttachmentClient(baseUrl = { error("ambient") }, tenantId = { error("ambient") }, token = { error("ambient") }, client = client)
        val owner = ApiAccountScope("a", "token-a", "tenant-a", server.url("/").toString(), "", 1)
        val out = api.forScope(owner) { true }.download("blob-id", dir, cipher.size.toLong())
        assertArrayEquals(cipher, out.readBytes())
        assertTrue(rs.ranges.size >= 3)
        assertTrue(rs.authHeaders.all { it == "Bearer token-a" })
        assertEquals(listOf(out.name), dir.listFiles()!!.map { it.name })
        // A small one keeps the single request with no Range header.
        rs.ranges.clear(); server.dispatcher = RangeServer(byteArrayOf(1, 2, 3))
        val small = api.forScope(owner) { true }.download("blob-2", dir, 3)
        assertArrayEquals(byteArrayOf(1, 2, 3), small.readBytes())
    }
}

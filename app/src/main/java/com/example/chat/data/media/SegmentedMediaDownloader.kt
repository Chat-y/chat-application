package com.example.chat.data.media

import java.io.File
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient

/**
 * Tap-to-download entry point for [MediaDownloadManager] (owner, 2026-12-25, reworked 2026-12-29). Files of 1 MB or
 * more come down as byte ranges, about 4 at a time, written straight into one temporary file at their offsets and
 * resumed part by part after a kill or a dropped network: see [ParallelRangeDownloader]. Smaller files, servers that do
 * not answer exact ranges with a strong ETag, a file that changed on the server, and a single-stream part already in
 * progress all use [fallback], so the old path stays the safety net.
 *
 * Previous: probed with "bytes=0-0", only split files of 8 MB or more into 4 MB parts (6 at a time), saved every part
 * in its own file and joined them at the end; no request carried the sign-in headers, so media on Chaty's own server
 * answered 401. [headersFor] now adds them, for Chaty's own host only (the caller decides).
 */
class SegmentedMediaDownloader(
    private val client: OkHttpClient,
    private val maxBytes: Long,
    private val fallback: PartDownloader,
    @Suppress("UNUSED_PARAMETER") segments: Int = com.example.chat.data.api.RemoteFeatures.parallelDownloadParts,
    private val minBytes: Long = ParallelRangeDownloader.MIN_BYTES,
    /** Size of one part; 0 = by file size (512 KB up to 8 MB, then 1 MB). */
    private val partBytes: Long = 0L,
    /** Parts fetched at the same time. */
    private val parallel: Int = ParallelRangeDownloader.DEFAULT_PARALLEL,
    private val headers: suspend () -> Map<String, String> = { emptyMap() },
    /** Headers for one URL (sign-in for Chaty's own host); wins over [headers] when set. */
    private val headersFor: (suspend (String) -> Map<String, String>)? = null,
    private val requireHttps: Boolean = true,
) : PartDownloader {

    private val engine by lazy {
        ParallelRangeDownloader(client, parallel = parallel, minBytes = minBytes, requireHttps = requireHttps,
            partBytesFor = if (partBytes > 0) { _ -> partBytes } else ParallelRangeDownloader::defaultPartBytes)
    }

    override suspend fun download(
        url: String, part: File, isCurrent: () -> Boolean,
        onProgress: (done: Long, total: Long?, bytesPerSecond: Long) -> Unit,
    ): ResumableMediaDownloader.Result {
        // A single-stream part already on disk keeps resuming the way it started.
        if (part.exists() && part.length() > 0 && !ParallelRangeDownloader.hasState(part)) {
            return fallback.download(url, part, isCurrent, onProgress)
        }
        val extra = headersFor?.invoke(url) ?: headers()
        val outcome = try {
            engine.download(url, part, maxBytes, extra, isCurrent = isCurrent,
                onProgress = { done, total, bps -> onProgress(done, total, bps) },
                onParts = { done, total -> SegmentedDownloadParts.publish(part.path, done, total) })
        } catch (e: ParallelRangeDownloader.TooLarge) {
            throw ResumableMediaDownloader.DownloadFailure(MediaDownloadState.FailReason.TOO_LARGE)
        } finally {
            SegmentedDownloadParts.clear(part.path)
        }
        return when (outcome) {
            is ParallelRangeDownloader.Outcome.Done -> {
                // Same validator file the single-stream path keeps, so a crash before ingest resumes as "complete".
                outcome.etag?.let { File(part.path + ".etag").writeText(it) }
                ResumableMediaDownloader.Result(outcome.file, outcome.totalBytes, outcome.etag)
            }
            is ParallelRangeDownloader.Outcome.Fallback -> fallback.download(url, part, isCurrent, onProgress)
        }
    }

    override fun discard(part: File) {
        ParallelRangeDownloader.clear(part)
        File(part.path + ".segs").let { d -> d.listFiles()?.forEach { it.delete() }; d.delete() }   // previous layout
        fallback.discard(part)
    }
}


/** How many parts of a split download have arrived, by part file, for the progress line ("Part 12 of 25"). */
object SegmentedDownloadParts {
    val state = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Pair<Int, Int>>>(emptyMap())
    // Parts finish on several threads at once, so each change is an atomic update (a plain read-then-write lost some).
    fun publish(path: String, done: Int, total: Int) { state.update { it + (path to (done to total)) } }
    fun clear(path: String) { state.update { it - path } }
}

package com.example.chat.ui.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Shrinks a video picked as media before it is uploaded. Returns the smaller MP4, or null to send the
 * original: when the policy says it is already small enough, when this device lacks a fitting codec,
 * when the encode fails, or when the result would not be smaller. Cancelling the calling coroutine
 * stops the encode between buffers and deletes the partial file.
 *
 * Output stays under context.cacheDir with a random chaty-outgoing- name, and the caller deletes it
 * after the upload. Failures are logged without paths or names.
 */
internal object VideoSendPreparer {
    data class Prepared(val file: File, val plan: VideoSendPlan.Encode)

    suspend fun prepare(
        context: Context,
        source: File,
        onProgress: (Float) -> Unit = {},
        startUs: Long = 0L,
        endUs: Long = Long.MAX_VALUE,
    ): Prepared? = withContext(Dispatchers.IO) {
        val job = coroutineContext.job
        val output = File(context.cacheDir, "chaty-outgoing-encoded-${java.util.UUID.randomUUID()}.mp4")
        try {
            val info = probe(source) ?: return@withContext null
            val plan = when (val decided = VideoSendPolicy.plan(info, Build.VERSION.SDK_INT)) {
                is VideoSendPlan.Keep -> return@withContext null
                is VideoSendPlan.Encode -> decided
            }
            val (_, width, height) = VideoSendEncoder.pickVideoEncoder(plan) ?: return@withContext null
            val sized = plan.copy(width = width, height = height)
            // Runs on this one IO thread without suspending, so the GL context never changes threads.
            val file = VideoSendEncoder(source, output, sized, hdrSource = info.hdr, startUs = startUs, endUs = endUs)
                .encodeBlocking(isCancelled = { !job.isActive }, onProgress = onProgress)
            if (!validOutput(file, info.durationUs, startUs, endUs) || file.length() >= source.length()) {
                file.delete()
                return@withContext null
            }
            Prepared(file, sized)
        } catch (cancelled: VideoSendEncoder.EncodeCancelled) {
            output.delete()
            throw CancellationException("Video preparation cancelled")
        } catch (cancelled: CancellationException) {
            output.delete()
            throw cancelled
        } catch (failure: Throwable) {
            output.delete()
            if (failure is VirtualMachineError && failure !is OutOfMemoryError) throw failure
            android.util.Log.w("VideoSend", "Sending the original video; shrink failed: ${failure.javaClass.simpleName}")
            null
        }
    }

    /** Reads what the policy needs. Null when the file has no readable video track. */
    internal fun probe(source: File): VideoSourceInfo? {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        try {
            extractor.setDataSource(source.absolutePath)
            var video: MediaFormat? = null
            var audio: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (video == null && mime.startsWith("video/")) video = format
                if (audio == null && mime.startsWith("audio/")) audio = format
            }
            val v = video ?: return null
            runCatching { retriever.setDataSource(source.absolutePath) }
            fun meta(key: Int) = runCatching { retriever.extractMetadata(key) }.getOrNull()
            val rotation = v.int(MediaFormat.KEY_ROTATION) ?: meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val durationUs = v.long(MediaFormat.KEY_DURATION)?.takeIf { it > 0 }
                ?: meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.times(1000) ?: 0L
            val frameRate = v.number(MediaFormat.KEY_FRAME_RATE)
                ?: meta(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
                ?: frameCountRate(meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT), durationUs)
            val transfer = v.int(MediaFormat.KEY_COLOR_TRANSFER)
            val hdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG
            return VideoSourceInfo(
                width = v.int(MediaFormat.KEY_WIDTH) ?: 0,
                height = v.int(MediaFormat.KEY_HEIGHT) ?: 0,
                rotationDegrees = rotation,
                durationUs = durationUs,
                fileBytes = source.length(),
                videoMime = v.getString(MediaFormat.KEY_MIME),
                frameRate = frameRate,
                hasAudio = audio != null,
                audioMime = audio?.getString(MediaFormat.KEY_MIME),
                audioBitrate = audio?.int(MediaFormat.KEY_BIT_RATE),
                audioChannels = audio?.int(MediaFormat.KEY_CHANNEL_COUNT),
                audioSampleRate = audio?.int(MediaFormat.KEY_SAMPLE_RATE),
                hdr = hdr,
            )
        } catch (_: Exception) {
            return null
        } finally {
            extractor.release()
            runCatching { retriever.release() }
        }
    }

    private fun frameCountRate(count: String?, durationUs: Long): Float? {
        val frames = count?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        if (durationUs <= 0) return null
        return (frames * 1_000_000.0 / durationUs).toFloat()
    }

    /** The output must be a playable MP4 that runs about as long as the part that was asked for. */
    private fun validOutput(file: File, sourceDurationUs: Long, startUs: Long, endUs: Long): Boolean {
        if (!file.isFile || file.length() <= 0L) return false
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val outMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return false
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val expectedMs = (minOf(endUs, sourceDurationUs) - startUs) / 1000
            hasVideo && outMs > 0 && (expectedMs <= 0 || outMs >= expectedMs * 8 / 10)
        } catch (_: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun MediaFormat.int(key: String): Int? =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

    private fun MediaFormat.long(key: String): Long? =
        if (containsKey(key)) runCatching { getLong(key) }.getOrNull() else null

    /** Frame rate is stored as an int by some extractors and a float by others. */
    private fun MediaFormat.number(key: String): Float? {
        if (!containsKey(key)) return null
        return runCatching { getInteger(key).toFloat() }.getOrNull() ?: runCatching { getFloat(key) }.getOrNull()
    }
}

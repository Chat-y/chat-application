package com.example.chat.ui.media

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** What the probe read from a picked video. Sizes are the coded (unrotated) frame; rotation stays a
 *  container hint and is copied to the output, so the encoder never has to turn pixels. */
internal data class VideoSourceInfo(
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val durationUs: Long,
    val fileBytes: Long,
    val videoMime: String?,
    /** Null when the container does not say. */
    val frameRate: Float? = null,
    val hasAudio: Boolean = false,
    val audioMime: String? = null,
    /** Null when the container does not say. */
    val audioBitrate: Int? = null,
    val audioChannels: Int? = null,
    val audioSampleRate: Int? = null,
    /** PQ or HLG transfer: needs the decoder to tone-map to SDR before an 8-bit H.264 encode. */
    val hdr: Boolean = false,
)

internal sealed interface VideoAudioPlan {
    /** The source has no sound (or the sender muted it). */
    data object None : VideoAudioPlan
    /** AAC that is already lean enough: copied sample by sample, no quality loss. */
    data object Copy : VideoAudioPlan
    /** Decoded and encoded again as AAC-LC. Channel count is at most 2 (the encoder downmixes). */
    data class Encode(val bitrate: Int, val channels: Int) : VideoAudioPlan
}

internal sealed interface VideoSendPlan {
    /** Send the picked file unchanged. [reason] is for tests and logs only, never shown with a path. */
    data class Keep(val reason: String) : VideoSendPlan
    data class Encode(
        val width: Int,
        val height: Int,
        val rotationDegrees: Int,
        val videoBitrate: Int,
        val frameRate: Int,
        val keyFrameIntervalSeconds: Int,
        val audio: VideoAudioPlan,
        val estimatedBytes: Long,
    ) : VideoSendPlan
}

/**
 * Decides whether a video picked as media is shrunk before upload, and to what. Pure JVM so the rules
 * are unit tested; the codec work lives in VideoSendEncoder.
 *
 * Target, as chat apps send media video: H.264 + AAC in MP4, long edge [TARGET_LONG_EDGE_PX] (never
 * upscaled, aspect kept), video 1.2-1.8 Mbps by frame area, audio 96-128 kbps, at most 30 fps. The
 * original is kept when re-encoding would save little, or when the source cannot be read safely.
 */
internal object VideoSendPolicy {
    const val TARGET_LONG_EDGE_PX = 720
    const val MAX_FRAME_RATE = 30
    const val MIN_VIDEO_BITRATE = 1_200_000
    const val MAX_VIDEO_BITRATE = 1_800_000
    /** Bits per pixel per frame. 720x404 at 30 fps lands near the floor, 720x720 at the ceiling. */
    const val BITS_PER_PIXEL = 0.14
    const val AUDIO_BITRATE_HIGH = 128_000
    const val AUDIO_BITRATE_LOW = 96_000
    /** AAC at or under this is copied, not re-encoded. Phone cameras record 96-320 kbps. */
    const val AUDIO_COPY_MAX_BITRATE = 160_000
    const val KEY_FRAME_INTERVAL_SECONDS = 2
    /** Files under this are sent as they are: the saving cannot pay for the wait. */
    const val MIN_SOURCE_BYTES = 512L * 1024
    /** Re-encode only when the result should be at most this share of the original (saves >= 20%). */
    const val MAX_OUTPUT_SHARE = 0.80
    /** MP4 boxes and the encoder's overshoot on top of the bitrate budget. */
    const val CONTAINER_OVERHEAD = 1.03
    const val CONTAINER_FIXED_BYTES = 16L * 1024
    /** Android API level where the decoder can be asked to tone-map HDR to SDR. */
    const val TONE_MAP_MIN_SDK = 31
    const val AAC_MAX_SAMPLE_RATE = 48_000

    fun plan(source: VideoSourceInfo, sdkInt: Int): VideoSendPlan {
        if (source.width <= 0 || source.height <= 0) return VideoSendPlan.Keep("no video size")
        if (source.durationUs <= 0L) return VideoSendPlan.Keep("unknown duration")
        if (source.fileBytes <= 0L) return VideoSendPlan.Keep("empty file")
        if (source.videoMime == null || !source.videoMime.startsWith("video/")) return VideoSendPlan.Keep("no video track")
        if (source.hdr && sdkInt < TONE_MAP_MIN_SDK) return VideoSendPlan.Keep("HDR without tone-mapping")
        if (source.fileBytes < MIN_SOURCE_BYTES) return VideoSendPlan.Keep("already small")

        val audio = audioPlan(source) ?: return VideoSendPlan.Keep("sound cannot be converted")
        val (width, height) = targetSize(source.width, source.height)
        val frameRate = targetFrameRate(source.frameRate)
        val seconds = source.durationUs / 1_000_000.0
        val audioBps = when (audio) {
            VideoAudioPlan.None -> 0
            VideoAudioPlan.Copy -> source.audioBitrate ?: AUDIO_BITRATE_HIGH
            is VideoAudioPlan.Encode -> audio.bitrate
        }
        val sourceTotalBps = source.fileBytes * 8.0 / seconds
        // Never spend more on the picture than the source itself carries.
        val sourceVideoBps = (sourceTotalBps - (source.audioBitrate ?: if (source.hasAudio) AUDIO_BITRATE_HIGH else 0)).coerceAtLeast(0.0)
        val videoBitrate = min(videoBitrateFor(width, height, frameRate).toDouble(), sourceVideoBps * 0.9).roundToInt()
        if (videoBitrate <= 0) return VideoSendPlan.Keep("already small")
        val estimated = estimateBytes(videoBitrate, audioBps, source.durationUs)
        if (estimated > source.fileBytes * MAX_OUTPUT_SHARE) return VideoSendPlan.Keep("already small")
        return VideoSendPlan.Encode(
            width = width,
            height = height,
            rotationDegrees = normalizedRotation(source.rotationDegrees),
            videoBitrate = videoBitrate,
            frameRate = frameRate,
            keyFrameIntervalSeconds = KEY_FRAME_INTERVAL_SECONDS,
            audio = audio,
            estimatedBytes = estimated,
        )
    }

    /** Null when the sound can neither be copied nor converted here (the original is sent instead). */
    fun audioPlan(source: VideoSourceInfo): VideoAudioPlan? {
        if (!source.hasAudio) return VideoAudioPlan.None
        val bitrate = source.audioBitrate
        if (source.audioMime == "audio/mp4a-latm" && (bitrate == null || bitrate <= AUDIO_COPY_MAX_BITRATE)) return VideoAudioPlan.Copy
        val sampleRate = source.audioSampleRate
        if (sampleRate != null && sampleRate > AAC_MAX_SAMPLE_RATE) return null
        val channels = (source.audioChannels ?: 2).coerceIn(1, 2)
        val target = if (bitrate != null && bitrate < AUDIO_BITRATE_HIGH) AUDIO_BITRATE_LOW else AUDIO_BITRATE_HIGH
        return VideoAudioPlan.Encode(target, channels)
    }

    /** Long edge scaled to [TARGET_LONG_EDGE_PX], never up; both sides even and at least 2. */
    fun targetSize(width: Int, height: Int): Pair<Int, Int> {
        val longEdge = max(width, height)
        val scale = if (longEdge > TARGET_LONG_EDGE_PX) TARGET_LONG_EDGE_PX.toDouble() / longEdge else 1.0
        return even(width * scale) to even(height * scale)
    }

    /** Rounds both sides to a multiple of [alignment] (encoders that reject odd sizes), keeping the
     *  long edge within the target. */
    fun alignedSize(width: Int, height: Int, alignment: Int): Pair<Int, Int> {
        require(alignment >= 1)
        fun align(value: Int): Int = max(alignment, (value.toDouble() / alignment).roundToInt() * alignment)
        return align(width) to align(height)
    }

    fun targetFrameRate(sourceFrameRate: Float?): Int {
        val fps = sourceFrameRate?.takeIf { it.isFinite() && it > 0f } ?: return MAX_FRAME_RATE
        return fps.roundToInt().coerceIn(1, MAX_FRAME_RATE)
    }

    fun videoBitrateFor(width: Int, height: Int, frameRate: Int): Int {
        val raw = width.toDouble() * height * frameRate.coerceAtLeast(1) * BITS_PER_PIXEL
        return raw.roundToInt().coerceIn(MIN_VIDEO_BITRATE, MAX_VIDEO_BITRATE)
    }

    fun estimateBytes(videoBitrate: Int, audioBitrate: Int, durationUs: Long): Long {
        val payload = (videoBitrate.toLong() + audioBitrate) * (durationUs / 1_000_000.0) / 8.0
        return (payload * CONTAINER_OVERHEAD).roundToLong() + CONTAINER_FIXED_BYTES
    }

    fun normalizedRotation(degrees: Int): Int = ((degrees % 360) + 360) % 360 / 90 * 90

    private fun even(value: Double): Int = max(2, (value / 2.0).roundToInt() * 2)
}

/**
 * Drops frames so the output runs at no more than [maxFps], from timestamps alone, so it works for
 * variable frame rate phone video as well as for 60/120 fps clips. A 30 fps source keeps every frame.
 */
internal class FrameRateLimiter(maxFps: Int = VideoSendPolicy.MAX_FRAME_RATE) {
    private val intervalUs = 1_000_000.0 / maxFps.coerceAtLeast(1)
    /** Timestamp jitter a kept frame may arrive early by. */
    private val toleranceUs = intervalUs * 0.15
    private var nextUs = Double.NaN

    fun accept(presentationUs: Long): Boolean {
        val pts = presentationUs.toDouble()
        if (nextUs.isNaN()) { nextUs = pts + intervalUs; return true }
        if (pts < nextUs - toleranceUs) return false
        nextUs += intervalUs
        // After a gap (a pause in a VFR clip) restart the grid from this frame instead of bursting.
        if (nextUs < pts) nextUs = pts + intervalUs
        return true
    }
}

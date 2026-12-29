package com.example.chat

import com.example.chat.ui.media.FrameRateLimiter
import com.example.chat.ui.media.VideoAudioPlan
import com.example.chat.ui.media.VideoSendPlan
import com.example.chat.ui.media.VideoSendPolicy
import com.example.chat.ui.media.VideoSourceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSendPolicyTest {
    private val minute = 60_000_000L

    /** A typical phone clip: 1080p at ~17 Mbps with 256 kbps AAC. */
    private fun phoneClip(
        width: Int = 1920, height: Int = 1080, rotation: Int = 90, durationUs: Long = minute,
        bytes: Long = 130L * 1024 * 1024, fps: Float? = 30f, audioMime: String? = "audio/mp4a-latm",
        audioBitrate: Int? = 256_000, channels: Int? = 2, sampleRate: Int? = 48_000, hdr: Boolean = false,
    ) = VideoSourceInfo(width, height, rotation, durationUs, bytes, "video/avc", fps,
        hasAudio = audioMime != null, audioMime = audioMime, audioBitrate = audioBitrate,
        audioChannels = channels, audioSampleRate = sampleRate, hdr = hdr)

    private fun encode(info: VideoSourceInfo, sdk: Int = 34): VideoSendPlan.Encode {
        val plan = VideoSendPolicy.plan(info, sdk)
        assertTrue("expected an encode plan, got $plan", plan is VideoSendPlan.Encode)
        return plan as VideoSendPlan.Encode
    }

    @Test fun `1080p landscape shrinks to 720 long edge keeping aspect and rotation`() {
        val plan = encode(phoneClip())
        assertEquals(720, plan.width)
        assertEquals(406, plan.height) // 1080 * 720 / 1920 = 405, rounded to an even 406
        assertEquals(90, plan.rotationDegrees)
        assertEquals(30, plan.frameRate)
        assertEquals(2, plan.keyFrameIntervalSeconds)
    }

    @Test fun `portrait coded frame keeps its orientation`() {
        val plan = encode(phoneClip(width = 1080, height = 1920, rotation = 0))
        assertEquals(406, plan.width)
        assertEquals(720, plan.height)
    }

    @Test fun `4k is scaled down and sizes stay even`() {
        val plan = encode(phoneClip(width = 3840, height = 2160, bytes = 400L * 1024 * 1024))
        assertEquals(720, plan.width)
        assertEquals(0, plan.height % 2)
    }

    @Test fun `video bitrate stays between 1_2 and 1_8 Mbps`() {
        assertEquals(1_200_000, VideoSendPolicy.videoBitrateFor(640, 360, 30))
        assertTrue(VideoSendPolicy.videoBitrateFor(720, 406, 30) in 1_200_000..1_300_000)
        assertEquals(1_800_000, VideoSendPolicy.videoBitrateFor(720, 720, 30))
        val fourByThree = VideoSendPolicy.videoBitrateFor(720, 540, 30)
        assertTrue(fourByThree in 1_200_001 until 1_800_000)
        val plan = encode(phoneClip())
        assertTrue(plan.videoBitrate in VideoSendPolicy.MIN_VIDEO_BITRATE..VideoSendPolicy.MAX_VIDEO_BITRATE)
    }

    @Test fun `frame rate is capped at 30 and never raised`() {
        assertEquals(30, encode(phoneClip(fps = 60f)).frameRate)
        assertEquals(30, encode(phoneClip(fps = 120f)).frameRate)
        assertEquals(24, encode(phoneClip(fps = 23.976f)).frameRate)
        assertEquals(30, encode(phoneClip(fps = null)).frameRate)
    }

    @Test fun `smaller sources are never upscaled`() {
        assertEquals(640 to 360, VideoSendPolicy.targetSize(640, 360))
        assertEquals(720 to 720, VideoSendPolicy.targetSize(1080, 1080))
        assertEquals(2 to 2, VideoSendPolicy.targetSize(1, 1))
    }

    @Test fun `already lean video is sent as it is`() {
        // 720p-ish at 1.4 Mbps total: re-encoding would save well under 20%.
        val lean = phoneClip(width = 1280, height = 720, bytes = 1_400_000L / 8 * 60, audioBitrate = 128_000)
        val plan = VideoSendPolicy.plan(lean, 34)
        assertTrue(plan is VideoSendPlan.Keep)
    }

    @Test fun `tiny files are sent as they are`() {
        val tiny = phoneClip(durationUs = 2_000_000, bytes = 400L * 1024)
        assertEquals(VideoSendPlan.Keep("already small"), VideoSendPolicy.plan(tiny, 34))
    }

    @Test fun `unknown duration or size keeps the original`() {
        assertTrue(VideoSendPolicy.plan(phoneClip(durationUs = 0), 34) is VideoSendPlan.Keep)
        assertTrue(VideoSendPolicy.plan(phoneClip(width = 0), 34) is VideoSendPlan.Keep)
        assertTrue(VideoSendPolicy.plan(phoneClip().copy(videoMime = null), 34) is VideoSendPlan.Keep)
    }

    @Test fun `HDR is only converted where the decoder can tone-map`() {
        assertTrue(VideoSendPolicy.plan(phoneClip(hdr = true), 30) is VideoSendPlan.Keep)
        assertTrue(VideoSendPolicy.plan(phoneClip(hdr = true), 31) is VideoSendPlan.Encode)
    }

    @Test fun `estimate is close to the bitrate budget and well under the source`() {
        val plan = encode(phoneClip())
        val budget = (plan.videoBitrate + 128_000L) * 60 / 8
        assertTrue(plan.estimatedBytes in budget..(budget * 11 / 10))
        assertTrue(plan.estimatedBytes < 130L * 1024 * 1024 * VideoSendPolicy.MAX_OUTPUT_SHARE)
    }

    @Test fun `picture bitrate never exceeds what the source carries`() {
        // 1080p but only 1.3 Mbps: the target is capped below the source, and then it is not worth it.
        val starved = phoneClip(bytes = 1_300_000L / 8 * 60 + 1_000_000, audioBitrate = 96_000)
        assertTrue(VideoSendPolicy.plan(starved, 34) is VideoSendPlan.Keep)
    }

    @Test fun `lean AAC is copied, heavy or other sound is re-encoded`() {
        assertEquals(VideoAudioPlan.Copy, encode(phoneClip(audioBitrate = 128_000)).audio)
        assertEquals(VideoAudioPlan.Copy, encode(phoneClip(audioBitrate = null)).audio)
        assertEquals(VideoAudioPlan.Encode(128_000, 2), encode(phoneClip(audioBitrate = 256_000)).audio)
        assertEquals(VideoAudioPlan.Encode(96_000, 1), encode(phoneClip(audioMime = "audio/opus", audioBitrate = 64_000, channels = 1)).audio)
        assertEquals(VideoAudioPlan.Encode(128_000, 2), encode(phoneClip(audioMime = "audio/ac3", audioBitrate = 384_000, channels = 6)).audio)
        assertEquals(VideoAudioPlan.None, encode(phoneClip(audioMime = null)).audio)
    }

    @Test fun `sound above 48 kHz that is not lean AAC keeps the original`() {
        val plan = VideoSendPolicy.plan(phoneClip(audioMime = "audio/raw", audioBitrate = 1_536_000, sampleRate = 96_000), 34)
        assertEquals(VideoSendPlan.Keep("sound cannot be converted"), plan)
    }

    @Test fun `rotation is normalised to quarter turns`() {
        assertEquals(270, VideoSendPolicy.normalizedRotation(-90))
        assertEquals(0, VideoSendPolicy.normalizedRotation(360))
        assertEquals(180, VideoSendPolicy.normalizedRotation(180))
    }

    @Test fun `aligned size rounds to the encoder alignment`() {
        assertEquals(720 to 400, VideoSendPolicy.alignedSize(720, 406, 16))
        assertEquals(720 to 406, VideoSendPolicy.alignedSize(720, 406, 2))
        assertEquals(16 to 16, VideoSendPolicy.alignedSize(3, 5, 16))
    }

    private fun kept(fps: Double, seconds: Double = 2.0, jitterUs: Long = 0): Int {
        val limiter = FrameRateLimiter(30)
        val count = (fps * seconds).toInt()
        return (0 until count).count { i ->
            val jitter = if (i % 2 == 0) jitterUs else -jitterUs
            limiter.accept((i * 1_000_000.0 / fps).toLong() + if (i == 0) 0 else jitter)
        }
    }

    @Test fun `frame limiter keeps every frame at 30 fps or less`() {
        assertEquals(60, kept(30.0))
        assertEquals(60, kept(30.0, jitterUs = 3_000))
        assertEquals(48, kept(24.0))
    }

    @Test fun `frame limiter halves 60 fps and caps 120 fps`() {
        assertEquals(60, kept(60.0))
        assertTrue(kept(120.0) in 59..61)
        assertTrue(kept(48.0) in 52..60)
    }

    @Test fun `frame limiter restarts after a pause instead of bursting`() {
        val limiter = FrameRateLimiter(30)
        assertTrue(limiter.accept(0))
        assertTrue(limiter.accept(5_000_000)) // after a 5 s gap
        assertEquals(false, limiter.accept(5_010_000))
        assertTrue(limiter.accept(5_033_333))
    }
}

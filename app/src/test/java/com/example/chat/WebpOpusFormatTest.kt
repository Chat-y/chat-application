package com.example.chat

import com.example.chat.data.api.ApiMediaUploadClient
import com.example.chat.domain.models.MessageAttachment
import com.example.chat.ui.chats.detail.*
import com.example.chat.ui.media.ImageSendFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Decision logic for WebP photos and Opus voice notes; no Bitmap, MediaCodec or network. */
class WebpOpusFormatTest {

    // ---------------------------------------------------------------- photos

    @Test fun webpEncoderIsLossyFromApi30AndLegacyBelow() {
        assertEquals(ImageSendFormat.Encoder.WEBP_LEGACY, ImageSendFormat.webpEncoder(24))
        assertEquals(ImageSendFormat.Encoder.WEBP_LEGACY, ImageSendFormat.webpEncoder(29))
        assertEquals(ImageSendFormat.Encoder.WEBP_LOSSY, ImageSendFormat.webpEncoder(30))
        assertEquals(ImageSendFormat.Encoder.WEBP_LOSSY, ImageSendFormat.webpEncoder(36))
        assertEquals(80, ImageSendFormat.WEBP_QUALITY)
        assertTrue(ImageSendFormat.MAX_LONG_EDGE_PX in 1600..2048)
    }

    @Test fun longEdgeIsCappedAspectKeptNeverUpscaled() {
        assertEquals(1920 to 1440, ImageSendFormat.targetSize(4000, 3000))
        assertEquals(1440 to 1920, ImageSendFormat.targetSize(3000, 4000))
        assertEquals(1920 to 1080, ImageSendFormat.targetSize(3840, 2160))
        assertEquals(1200 to 800, ImageSendFormat.targetSize(1200, 800))
        assertEquals(1920 to 1920, ImageSendFormat.targetSize(1920, 1920))
        assertEquals(1920 to 1, ImageSendFormat.targetSize(10000, 2)) // never a zero side
    }

    @Test fun decodeSampleKeepsLongEdgeAtOrAboveCap() {
        assertEquals(1, ImageSendFormat.sampleSize(1920, 1080))
        assertEquals(1, ImageSendFormat.sampleSize(3000, 2000))
        assertEquals(2, ImageSendFormat.sampleSize(4000, 3000))
        assertEquals(4, ImageSendFormat.sampleSize(8000, 6000))
        assertEquals(4, ImageSendFormat.sampleSize(6000, 8000))
        assertEquals(1, ImageSendFormat.sampleSize(0, 0))
        for ((w, h) in listOf(4000 to 3000, 8000 to 6000, 12000 to 9000, 2500 to 100)) {
            val s = ImageSendFormat.sampleSize(w, h)
            assertTrue("$w x $h / $s", maxOf(w, h) / s >= ImageSendFormat.MAX_LONG_EDGE_PX)
        }
    }

    private fun webpHeader(vp8x: Boolean, animated: Boolean): ByteArray {
        val b = ByteArray(32)
        "RIFF".forEachIndexed { i, c -> b[i] = c.code.toByte() }
        "WEBP".forEachIndexed { i, c -> b[8 + i] = c.code.toByte() }
        (if (vp8x) "VP8X" else "VP8 ").forEachIndexed { i, c -> b[12 + i] = c.code.toByte() }
        if (animated) b[20] = 0x02
        return b
    }

    @Test fun gifsAndAnimatedWebpKeepTheOriginal() {
        assertTrue(ImageSendFormat.mustKeepOriginal("image/gif", ByteArray(0)))
        assertTrue(ImageSendFormat.mustKeepOriginal(null, "GIF89a....".toByteArray()))
        assertTrue(ImageSendFormat.mustKeepOriginal("image/webp", webpHeader(vp8x = true, animated = true)))
        assertFalse(ImageSendFormat.mustKeepOriginal("image/webp", webpHeader(vp8x = true, animated = false)))
        assertFalse(ImageSendFormat.mustKeepOriginal("image/webp", webpHeader(vp8x = false, animated = false)))
        assertFalse(ImageSendFormat.mustKeepOriginal("image/jpeg", byteArrayOf(-1, -40, -1, -32)))
        assertFalse(ImageSendFormat.mustKeepOriginal("image/png", ByteArray(4)))
    }

    @Test fun webpIsUsedOnlyWhenSmallerOtherwiseTheJpegRulesApply() {
        assertTrue(ImageSendFormat.acceptWebp(300_000, 2_500_000))
        assertFalse(ImageSendFormat.acceptWebp(2_500_000, 2_500_000))
        assertFalse(ImageSendFormat.acceptWebp(2_600_000, 2_500_000))
        assertFalse(ImageSendFormat.acceptWebp(0, 2_500_000))
        // Older JPEG path unchanged: small already-capped originals pass through...
        assertTrue(ImageSendFormat.keepOriginalForJpeg(300 * 1024L, 1600, 1200))
        assertFalse(ImageSendFormat.keepOriginalForJpeg(300 * 1024L, 4000, 3000))
        assertFalse(ImageSendFormat.keepOriginalForJpeg(500 * 1024L, 1600, 1200))
        // ...a re-encode is kept when smaller, or always for an original over 2 MB.
        assertTrue(ImageSendFormat.acceptJpeg(900_000, 1_000_000))
        assertFalse(ImageSendFormat.acceptJpeg(1_100_000, 1_000_000))
        assertTrue(ImageSendFormat.acceptJpeg(2_200_000, 3 * 1024 * 1024L))
        assertFalse(ImageSendFormat.acceptJpeg(0, 3 * 1024 * 1024L))
    }

    @Test fun attachmentNameFollowsTheReencodedBytes() {
        assertEquals("IMG_1234.webp", ImageSendFormat.outputName("IMG_1234.jpg", "webp"))
        assertEquals("IMG_1234.jpg", ImageSendFormat.outputName("IMG_1234.HEIC", ".jpg"))
        assertEquals("shot.webp", ImageSendFormat.outputName("shot", "webp"))
        assertEquals("archive.tar.webp", ImageSendFormat.outputName("archive.tar.png", "WEBP"))
        assertEquals("photo.webp", ImageSendFormat.outputName(".png", "webp"))
        assertEquals("same.png", ImageSendFormat.outputName("same.png", ""))
    }

    @Test fun uploadContentTypesCoverWebpAndOpus() {
        assertEquals("image/webp", ApiMediaUploadClient.mimeForFilename("chaty-outgoing-compressed-x.webp"))
        assertEquals("audio/ogg", ApiMediaUploadClient.mimeForFilename("chaty_voice_1.ogg"))
        assertEquals("audio/ogg", ApiMediaUploadClient.mimeForFilename("note.OPUS"))
        assertEquals("audio/webm", ApiMediaUploadClient.mimeForFilename("note.weba"))
        assertEquals("audio/mp4", ApiMediaUploadClient.mimeForFilename("chaty_voice_1.m4a"))
        assertEquals("image/jpeg", ApiMediaUploadClient.mimeForFilename("a.jpeg"))
        assertEquals("application/octet-stream", ApiMediaUploadClient.mimeForFilename("noext"))
        // Opening or sharing a received Opus note hands other apps its real type.
        assertEquals("audio/ogg", com.example.chat.data.media.ExportRegistry.mimeFor("ogg"))
        assertEquals("image/webp", com.example.chat.data.media.ExportRegistry.mimeFor("webp"))
    }

    // ----------------------------------------------------------- voice notes

    @Test fun opusOnlyOnAndroid10WithAnEncoder() {
        assertEquals(VoiceCodec.OPUS_OGG, VoiceNoteFormat.choose(29, hasOpusEncoder = true))
        assertEquals(VoiceCodec.OPUS_OGG, VoiceNoteFormat.choose(36, hasOpusEncoder = true))
        assertEquals(VoiceCodec.AAC_M4A, VoiceNoteFormat.choose(29, hasOpusEncoder = false))
        assertEquals(VoiceCodec.AAC_M4A, VoiceNoteFormat.choose(28, hasOpusEncoder = true))
        assertEquals(VoiceCodec.AAC_M4A, VoiceNoteFormat.choose(24, hasOpusEncoder = true))
    }

    @Test fun opusBitrateStaysInTheSpeechRange() {
        assertEquals(24_000, VoiceNoteFormat.opusBitrate(32_000))
        assertEquals(32_000, VoiceNoteFormat.opusBitrate(48_000))
        assertEquals(32_000, VoiceNoteFormat.opusBitrate(64_000))
        assertEquals(32_000, VoiceNoteFormat.opusBitrate(96_000))
        for (aac in listOf(16_000, 32_000, 48_000, 64_000, 96_000, 128_000)) {
            assertTrue(VoiceNoteFormat.opusBitrate(aac) in 24_000..32_000)
        }
        val cfg = VoiceNoteFormat.opusConfig(VoiceRecordConfig(bitRate = 96_000, sampleRate = 44_100, numChannels = 2,
            autoGain = false))
        assertEquals(32_000, cfg.bitRate); assertEquals(48_000, cfg.sampleRate); assertEquals(1, cfg.numChannels)
        assertFalse(cfg.autoGain); assertTrue(cfg.echoCancel); assertTrue(cfg.noiseSuppress)
    }

    @Test fun pathExtensionCarriesTheCodec() {
        assertEquals(VoiceCodec.OPUS_OGG, VoiceNoteFormat.codecForPath("/cache/chaty_voice_1.ogg"))
        assertEquals(VoiceCodec.OPUS_OGG, VoiceNoteFormat.codecForPath("voice.OPUS"))
        assertEquals(VoiceCodec.AAC_M4A, VoiceNoteFormat.codecForPath("/cache/chaty_voice_1.m4a"))
        assertEquals(VoiceCodec.AAC_M4A, VoiceNoteFormat.codecForPath(""))
        assertEquals("/c/chaty_voice_1.m4a", VoiceNoteFormat.withCodec("/c/chaty_voice_1.ogg", VoiceCodec.AAC_M4A))
        assertEquals("/c.d/voice.ogg", VoiceNoteFormat.withCodec("/c.d/voice", VoiceCodec.OPUS_OGG))
        assertEquals("chaty_voice_5.ogg", VoiceNoteFormat.stagingFileName(5, VoiceCodec.OPUS_OGG))
        assertEquals("chaty_voice_5.m4a", VoiceNoteFormat.stagingFileName(5, VoiceCodec.AAC_M4A))
        assertEquals("voice_note_9.ogg", VoiceNoteFormat.displayName(9, "/c/chaty_voice_1.ogg"))
        assertEquals("voice_note_9.m4a", VoiceNoteFormat.displayName(9, "/c/chaty_voice_1.m4a"))
        assertEquals("voice_note_9.m4a", VoiceNoteFormat.displayName(9, null))
        assertEquals("audio/ogg", VoiceNoteFormat.mimeForName("voice_note_9.ogg"))
        assertEquals("audio/mp4", VoiceNoteFormat.mimeForName("voice_note_9.m4a"))
    }

    @Test fun packetDurationPerCodec() {
        assertEquals(20_000L, VoiceNoteFormat.frameUs("audio/opus", 48_000))
        assertEquals(AacSegmentJoiner.frameUs(44_100), VoiceNoteFormat.frameUs("audio/mp4a-latm", 44_100))
    }

    private class Src(override val format: AudioTrackFormat, private val times: List<Long>) : AudioSegmentSource {
        override fun samples() = times.asSequence().map { AudioSample(byteArrayOf(1), it, 0) }
    }
    private class Sink : AudioSegmentSink {
        val written = mutableListOf<Long>(); var aborted = false
        override fun start(format: AudioTrackFormat) {}
        override fun write(sample: AudioSample) { written += sample.timeUs }
        override fun finish() {}
        override fun abort() { aborted = true }
    }

    @Test fun opusPartsJoinBackToBackWith20msPackets() {
        val head = byteArrayOf(79, 112, 117, 115, 72, 101, 97, 100) // "OpusHead"
        val opus = AudioTrackFormat("audio/opus", 48_000, 1, csd0 = head)
        val sink = Sink()
        val end = AacSegmentJoiner.join(listOf(Src(opus, listOf(0, 20_000, 40_000)), Src(opus, listOf(0, 20_000))), sink)
        assertEquals(listOf(0L, 20_000L, 40_000L, 60_000L, 80_000L), sink.written)
        assertEquals(100_000L, end)
        val aac = AudioTrackFormat("audio/mp4a-latm", 48_000, 1)
        val mixed = Sink()
        assertTrue(runCatching { AacSegmentJoiner.join(listOf(Src(opus, listOf(0)), Src(aac, listOf(0))), mixed) }.isFailure)
        assertTrue(mixed.written.isEmpty())
    }

    private class Harness(private val stagingExt: String, private val recordedPath: (String) -> String?) {
        var now = 0L
        val uploads = mutableListOf<Pair<String, String>>()
        var startedPath: String? = null
        val controller = VoiceNoteController("synthetic", object : VoiceRecorderPort {
            override suspend fun hasPermission() = true
            override suspend fun start(config: VoiceRecordConfig, path: String) { startedPath = path }
            override suspend fun stop(): String? = recordedPath(checkNotNull(startedPath))
            override suspend fun currentAmplitudeDbfs() = -20.0
            override suspend fun dispose() {}
        }, object : VoiceStagingPort {
            override fun newStagingPath(epochMs: Long) = "/tmp/chaty_voice_$epochMs$stagingExt"
            override suspend fun deleteQuietly(path: String) {}
        }, uploadAudio = { path, name, _ -> uploads += path to name; MessageAttachment("a", "audio", name, "1 KB") },
            sendAudioMessage = {}, now = { now })
    }

    @Test fun opusNoteIsNamedOgg() = runBlocking {
        val h = Harness(".ogg") { null }
        h.controller.start(); h.now = 3_000
        assertTrue(h.controller.stopAndSend())
        assertEquals("/tmp/chaty_voice_0.ogg" to "voice_note_3000.ogg", h.uploads.single())
    }

    @Test fun recorderFallbackToAacRenamesTheNote() = runBlocking {
        // A device whose Opus encoder could not be used records AAC and returns the .m4a path.
        val h = Harness(".ogg") { VoiceNoteFormat.withCodec(it, VoiceCodec.AAC_M4A) }
        h.controller.start(); h.now = 2_500
        assertTrue(h.controller.stopAndSend())
        assertEquals("/tmp/chaty_voice_0.m4a" to "voice_note_2500.m4a", h.uploads.single())
    }

    @Test fun aacNoteKeepsItsOldName() = runBlocking {
        val h = Harness(".m4a") { null }
        h.controller.start(); h.now = 1_500
        assertTrue(h.controller.stopAndSend())
        assertEquals("voice_note_1500.m4a", h.uploads.single().second)
    }

    @Test fun pausedOpusReviewClipIsNamedOgg() = runBlocking {
        val h = Harness(".ogg") { null }
        h.controller.start(); h.now = 2_000
        val clip = h.controller.pauseForReview()!!
        assertEquals("voice_note_2000.ogg", clip.displayName)
        assertTrue(clip.path.endsWith(".ogg"))
    }
}

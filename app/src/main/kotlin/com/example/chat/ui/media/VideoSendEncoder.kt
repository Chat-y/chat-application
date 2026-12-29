package com.example.chat.ui.media

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Send-time video shrink with the platform codecs only (MediaExtractor -> MediaCodec decode -> GL
 * scale -> MediaCodec H.264 encode -> MediaMuxer), plus AAC copy or AAC re-encode for the sound.
 *
 * [encodeBlocking] never suspends, so the EGL context stays on the one thread that calls it. It stops
 * between buffers once [isCancelled] turns true and throws [EncodeCancelled]; any other failure throws
 * too, and the partly written output is deleted, so the caller can always fall back to the original.
 * Optional [startUs]/[endUs] cut the clip in the same pass (frame exact on the decoded side).
 */
internal class VideoSendEncoder(
    private val source: File,
    private val output: File,
    private val plan: VideoSendPlan.Encode,
    private val hdrSource: Boolean = false,
    private val startUs: Long = 0L,
    private val endUs: Long = Long.MAX_VALUE,
) {
    class EncodeCancelled : RuntimeException("Video encode cancelled")

    fun encodeBlocking(isCancelled: () -> Boolean, onProgress: (Float) -> Unit): File {
        require(startUs >= 0 && endUs > startUs)
        var completed = false
        val resources = ArrayList<() -> Unit>()
        try {
            run(resources, isCancelled, onProgress)
            completed = true
            return output
        } finally {
            // Release in reverse creation order; one failing release must not leak the rest.
            for (release in resources.asReversed()) runCatching { release() }
            if (!completed) output.delete()
        }
    }

    private fun run(resources: MutableList<() -> Unit>, isCancelled: () -> Boolean, onProgress: (Float) -> Unit) {
        val videoExtractor = MediaExtractor().also { resources += { it.release() } }
        videoExtractor.setDataSource(source.absolutePath)
        val videoTrack = (0 until videoExtractor.trackCount).firstOrNull {
            videoExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")
        } ?: error("No video track")
        val videoInput = videoExtractor.getTrackFormat(videoTrack)
        val durationUs = if (videoInput.containsKey(MediaFormat.KEY_DURATION)) videoInput.getLong(MediaFormat.KEY_DURATION) else 0L
        val spanUs = (minOf(endUs, if (durationUs > 0) durationUs else endUs) - startUs).coerceAtLeast(1L)
        videoExtractor.selectTrack(videoTrack)
        videoExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

        // ----- video encoder + GL bridge + decoder
        val encoder = createVideoEncoder().also { resources += { it.release() } }
        val inputSurface = EncoderInputSurface(encoder.createInputSurface()).also { resources += { it.release() } }
        inputSurface.makeCurrent()
        val callbackThread = HandlerThread("chaty-video-frames").apply { start() }
        resources += { callbackThread.quitSafely() }
        val outputSurface = DecoderOutputSurface(Handler(callbackThread.looper)).also { resources += { it.release() } }
        val decoderName = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(videoInput) }.getOrNull()
        // The track format is our own copy from the extractor, so the decoder request goes straight on it.
        val decoderFormat = videoInput
        if (hdrSource) {
            check(Build.VERSION.SDK_INT >= VideoSendPolicy.TONE_MAP_MIN_SDK) { "HDR needs tone-mapping" }
            if (Build.VERSION.SDK_INT >= VideoSendPolicy.TONE_MAP_MIN_SDK) {
                decoderFormat.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }
        }
        val decoder = (decoderName?.let { MediaCodec.createByCodecName(it) }
            ?: MediaCodec.createDecoderByType(videoInput.getString(MediaFormat.KEY_MIME).orEmpty())).also { resources += { it.release() } }
        decoder.configure(decoderFormat, outputSurface.surface, null, 0)
        encoder.start(); resources += { runCatching { encoder.stop() } }
        decoder.start(); resources += { runCatching { decoder.stop() } }

        // ----- muxer
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        resources += { if (muxerStarted) runCatching { muxer.stop() }; muxer.release() }
        if (plan.rotationDegrees != 0) muxer.setOrientationHint(plan.rotationDegrees)
        val pending = ArrayList<PendingSample>()
        var videoMuxTrack = -1
        var audioMuxTrack = -1

        // ----- audio side
        val audio = AudioSide(plan.audio, resources)
        if (audio.copyFormat != null) audioMuxTrack = muxer.addTrack(audio.copyFormat!!)
        val expectAudio = audio.active

        fun maybeStartMuxer() {
            if (muxerStarted || videoMuxTrack < 0 || (expectAudio && audioMuxTrack < 0)) return
            muxer.start(); muxerStarted = true
            for (sample in pending) {
                val track = if (sample.video) videoMuxTrack else audioMuxTrack
                muxer.writeSampleData(track, sample.data, sample.info)
            }
            pending.clear()
        }
        fun write(video: Boolean, buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
            if (info.size <= 0) return
            buffer.position(info.offset); buffer.limit(info.offset + info.size)
            if (muxerStarted) {
                muxer.writeSampleData(if (video) videoMuxTrack else audioMuxTrack, buffer, info)
            } else {
                check(pending.size < MAX_PENDING_SAMPLES) { "Muxer never started" }
                val copy = ByteBuffer.allocateDirect(info.size).put(buffer).also { it.flip() }
                pending += PendingSample(video, copy, MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) })
            }
        }

        val info = MediaCodec.BufferInfo()
        val limiter = FrameRateLimiter(plan.frameRate)
        var extractDone = false
        var decodeDone = false
        var encodeDone = false
        var renderedFrames = 0
        var lastVideoUs = 0L
        var lastActivity = System.nanoTime()
        var lastProgress = -1f

        while (!encodeDone || !audio.done) {
            if (isCancelled()) throw EncodeCancelled()
            var moved = false

            // 1) compressed video samples -> decoder
            if (!extractDone) {
                val index = decoder.dequeueInputBuffer(TIMEOUT_US)
                if (index >= 0) {
                    val buffer = checkNotNull(decoder.getInputBuffer(index))
                    val size = videoExtractor.readSampleData(buffer, 0)
                    val sampleUs = videoExtractor.sampleTime
                    // Feed a little past the cut so reordered (B) frames before it still decode.
                    if (size < 0 || (endUs != Long.MAX_VALUE && sampleUs > endUs + REORDER_SLACK_US)) {
                        decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        extractDone = true
                    } else {
                        decoder.queueInputBuffer(index, 0, size, sampleUs, 0)
                        videoExtractor.advance()
                    }
                    moved = true
                }
            }

            // 2) decoded frames -> GL -> encoder input surface
            if (!decodeDone) {
                val index = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (hdrSource) {
                        val out = decoder.outputFormat
                        check(out.containsKey(MediaFormat.KEY_COLOR_TRANSFER) &&
                            out.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == MediaFormat.COLOR_TRANSFER_SDR_VIDEO) { "Decoder did not tone-map HDR" }
                    }
                    moved = true
                } else if (index >= 0) {
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    val pts = info.presentationTimeUs
                    val inRange = info.size > 0 && pts >= startUs && pts < endUs
                    val render = inRange && limiter.accept(pts - startUs)
                    decoder.releaseOutputBuffer(index, render)
                    if (render) {
                        outputSurface.awaitNewImage()
                        outputSurface.drawImage(plan.width, plan.height)
                        inputSurface.setPresentationTime((pts - startUs) * 1000L)
                        check(inputSurface.swapBuffers()) { "Encoder surface swap failed" }
                        renderedFrames++
                        lastVideoUs = pts - startUs
                        val fraction = (lastVideoUs.toFloat() / spanUs).coerceIn(0f, 0.99f)
                        if (fraction - lastProgress >= 0.01f) { lastProgress = fraction; onProgress(fraction) }
                    }
                    if (eos || (info.size > 0 && pts >= endUs)) {
                        check(renderedFrames > 0) { "No frames decoded" }
                        encoder.signalEndOfInputStream()
                        decodeDone = true
                        extractDone = true
                    }
                    moved = true
                }
            }

            // 3) encoded H.264 -> muxer
            if (!encodeDone) {
                val index = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    check(videoMuxTrack < 0) { "Video format changed twice" }
                    videoMuxTrack = muxer.addTrack(encoder.outputFormat)
                    maybeStartMuxer()
                    moved = true
                } else if (index >= 0) {
                    val buffer = checkNotNull(encoder.getOutputBuffer(index))
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) write(true, buffer, info)
                    encoder.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) encodeDone = true
                    moved = true
                }
            }

            // 4) sound, kept within half a second of the picture so the file stays interleaved
            if (!audio.done) {
                val aheadLimitUs = if (decodeDone) Long.MAX_VALUE else lastVideoUs + AUDIO_LEAD_US
                if (audio.step(aheadLimitUs, ::write) { format ->
                        check(audioMuxTrack < 0) { "Audio format changed twice" }
                        audioMuxTrack = muxer.addTrack(format)
                        maybeStartMuxer()
                    }) moved = true
            }

            if (moved) lastActivity = System.nanoTime()
            else check(System.nanoTime() - lastActivity < STALL_TIMEOUT_NS) { "Video encoder stalled" }
        }
        check(muxerStarted && renderedFrames > 0) { "Nothing was encoded" }
        muxer.stop(); muxerStarted = false
        onProgress(1f)
    }

    /** Sound for the output: nothing, a sample copy of AAC, or decode + AAC encode. */
    private inner class AudioSide(private val audioPlan: VideoAudioPlan, resources: MutableList<() -> Unit>) {
        val active: Boolean
        var done: Boolean = false
            private set
        var copyFormat: MediaFormat? = null
            private set
        private var extractor: MediaExtractor? = null
        private var decoder: MediaCodec? = null
        private var encoder: MediaCodec? = null
        private val resourceList = resources
        private val info = MediaCodec.BufferInfo()
        private var copyBuffer: ByteBuffer? = null
        private var extractDone = false
        private var decodeDone = false
        private var encoderInputDone = false
        private var sampleRate = 0
        private var inChannels = 0
        private var outChannels = 0
        private var pcm: ByteBuffer? = null
        private var pcmIndex = -1
        private var framesQueued = 0L
        private var lastOutUs = 0L

        init {
            var track = -1
            if (audioPlan != VideoAudioPlan.None) {
                val ex = MediaExtractor().also { e -> resources += { e.release() } }
                ex.setDataSource(source.absolutePath)
                track = (0 until ex.trackCount).firstOrNull {
                    ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
                } ?: -1
                if (track >= 0) {
                    ex.selectTrack(track)
                    ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    extractor = ex
                    val format = ex.getTrackFormat(track)
                    when (audioPlan) {
                        VideoAudioPlan.Copy -> {
                            copyFormat = format
                            val max = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
                            copyBuffer = ByteBuffer.allocateDirect(max.coerceIn(64 * 1024, 2 * 1024 * 1024))
                        }
                        is VideoAudioPlan.Encode -> {
                            val name = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) }.getOrNull()
                            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                            format.setInteger(MediaFormat.KEY_PCM_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
                            val d = (name?.let { MediaCodec.createByCodecName(it) } ?: MediaCodec.createDecoderByType(mime))
                                .also { c -> resources += { c.release() } }
                            d.configure(format, null, null, 0)
                            d.start(); resources += { runCatching { d.stop() } }
                            decoder = d
                        }
                        VideoAudioPlan.None -> Unit
                    }
                }
            }
            active = track >= 0
            done = !active
        }

        /** One pass of work. Returns true when anything moved. */
        fun step(
            aheadLimitUs: Long,
            write: (Boolean, ByteBuffer, MediaCodec.BufferInfo) -> Unit,
            onFormat: (MediaFormat) -> Unit,
        ): Boolean = if (copyFormat != null) copyStep(aheadLimitUs, write) else encodeStep(aheadLimitUs, write, onFormat)

        private fun copyStep(aheadLimitUs: Long, write: (Boolean, ByteBuffer, MediaCodec.BufferInfo) -> Unit): Boolean {
            val ex = extractor ?: run { done = true; return true }
            val buffer = checkNotNull(copyBuffer)
            var moved = false
            repeat(16) {
                if (done) return moved
                val sampleUs = ex.sampleTime
                if (sampleUs < 0 || sampleUs >= endUs) { done = true; return true }
                if (sampleUs - startUs > aheadLimitUs) return moved
                buffer.clear()
                val size = ex.readSampleData(buffer, 0)
                if (size < 0) { done = true; return true }
                if (sampleUs >= startUs) {
                    info.set(0, size, sampleUs - startUs, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    write(false, buffer, info)
                }
                if (!ex.advance()) done = true
                moved = true
            }
            return moved
        }

        private fun encodeStep(
            aheadLimitUs: Long,
            write: (Boolean, ByteBuffer, MediaCodec.BufferInfo) -> Unit,
            onFormat: (MediaFormat) -> Unit,
        ): Boolean {
            val ex = checkNotNull(extractor)
            val dec = checkNotNull(decoder)
            var moved = false
            // compressed sound -> decoder
            if (!extractDone && (ex.sampleTime < 0 || ex.sampleTime - startUs <= aheadLimitUs)) {
                val index = dec.dequeueInputBuffer(0)
                if (index >= 0) {
                    val buffer = checkNotNull(dec.getInputBuffer(index))
                    val size = ex.readSampleData(buffer, 0)
                    val sampleUs = ex.sampleTime
                    if (size < 0 || sampleUs >= endUs) {
                        dec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        extractDone = true
                    } else {
                        dec.queueInputBuffer(index, 0, size, sampleUs, 0)
                        ex.advance()
                    }
                    moved = true
                }
            }
            // decoded PCM -> held buffer
            if (!decodeDone && pcm == null) {
                val index = dec.dequeueOutputBuffer(info, 0)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    configureEncoder(dec.outputFormat)
                    moved = true
                } else if (index >= 0) {
                    if (encoder == null) configureEncoder(dec.outputFormat)
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (info.size > 0 && info.presentationTimeUs < endUs) {
                        val buffer = checkNotNull(dec.getOutputBuffer(index))
                        buffer.position(info.offset); buffer.limit(info.offset + info.size)
                        val frameBytes = 2 * inChannels
                        // Drop the part of the first buffers that lies before the cut.
                        val skipFrames = if (info.presentationTimeUs < startUs)
                            ((startUs - info.presentationTimeUs) * sampleRate / 1_000_000L).coerceAtMost((info.size / frameBytes).toLong()).toInt() else 0
                        buffer.position(info.offset + skipFrames * frameBytes)
                        if (buffer.remaining() >= frameBytes) {
                            pcm = buffer.slice().order(ByteOrder.nativeOrder())
                            pcmIndex = index
                        } else dec.releaseOutputBuffer(index, false)
                    } else dec.releaseOutputBuffer(index, false)
                    if (eos || info.presentationTimeUs >= endUs) { decodeDone = true; extractDone = true }
                    moved = true
                }
            }
            val enc = encoder
            // held PCM (downmixed to <= 2 channels) -> encoder
            if (enc != null && !encoderInputDone) {
                val held = pcm
                if (held != null) {
                    val index = enc.dequeueInputBuffer(0)
                    if (index >= 0) {
                        val input = checkNotNull(enc.getInputBuffer(index)).order(ByteOrder.nativeOrder())
                        input.clear()
                        val frames = minOf(held.remaining() / (2 * inChannels), input.remaining() / (2 * outChannels))
                        if (inChannels == outChannels) {
                            val chunk = held.duplicate()
                            chunk.limit(chunk.position() + frames * 2 * inChannels)
                            input.put(chunk)
                            held.position(held.position() + frames * 2 * inChannels)
                        } else for (frame in 0 until frames) {
                            run {
                                val samples = ShortArray(inChannels) { held.short }
                                if (outChannels == 1) input.putShort(samples[0])
                                else {
                                    val centre = if (inChannels >= 3) samples[2] * 0.707f else 0f
                                    input.putShort((samples[0] + centre).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                                    input.putShort((samples[1] + centre).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                                }
                            }
                        }
                        val ptsUs = framesQueued * 1_000_000L / sampleRate
                        enc.queueInputBuffer(index, 0, frames * 2 * outChannels, ptsUs, 0)
                        framesQueued += frames
                        if (held.remaining() < 2 * inChannels) {
                            dec.releaseOutputBuffer(pcmIndex, false)
                            pcm = null; pcmIndex = -1
                        }
                        moved = true
                    }
                } else if (decodeDone) {
                    val index = enc.dequeueInputBuffer(0)
                    if (index >= 0) {
                        enc.queueInputBuffer(index, 0, 0, framesQueued * 1_000_000L / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        encoderInputDone = true
                        moved = true
                    }
                }
            } else if (enc == null && decodeDone) {
                // Decoder ended without a single PCM buffer: no sound to write.
                error("Sound track produced no audio")
            }
            // encoded AAC -> muxer
            if (enc != null) {
                val index = enc.dequeueOutputBuffer(info, 0)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    onFormat(enc.outputFormat)
                    moved = true
                } else if (index >= 0) {
                    val buffer = checkNotNull(enc.getOutputBuffer(index))
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                        // AAC encoders may repeat a timestamp; the muxer needs them rising.
                        if (info.presentationTimeUs < lastOutUs) info.presentationTimeUs = lastOutUs
                        lastOutUs = info.presentationTimeUs
                        write(false, buffer, info)
                    }
                    enc.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) done = true
                    moved = true
                }
            }
            return moved
        }

        private fun configureEncoder(decoded: MediaFormat) {
            if (encoder != null) return
            val plan = audioPlan as VideoAudioPlan.Encode
            if (decoded.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                check(decoded.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_16BIT) { "Unsupported PCM encoding" }
            }
            sampleRate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            inChannels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            check(sampleRate in 8_000..VideoSendPolicy.AAC_MAX_SAMPLE_RATE && inChannels >= 1) { "Unsupported sound format" }
            outChannels = minOf(plan.channels, inChannels, 2)
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, outChannels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, plan.bitrate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format) ?: error("No AAC encoder")
            val enc = MediaCodec.createByCodecName(name).also { c -> resourceList += { c.release() } }
            enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start(); resourceList += { runCatching { enc.stop() } }
            encoder = enc
        }
    }

    /** H.264 encoder at the planned size, falling back to 16-aligned sizes and to the default profile. */
    private fun createVideoEncoder(): MediaCodec {
        val (codecName, width, height) = pickVideoEncoder(plan) ?: error("No suitable H.264 encoder")
        check(width == plan.width && height == plan.height) { "Encoder size mismatch" }
        val codec = MediaCodec.createByCodecName(codecName)
        val info = codec.codecInfo
        val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val bitrate = caps.videoCapabilities.bitrateRange.clamp(plan.videoBitrate)
        fun format(highProfile: Boolean) = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, plan.frameRate)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, plan.keyFrameIntervalSeconds)
            if (highProfile) {
                val high = caps.profileLevels.filter { it.profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh }.maxByOrNull { it.level }
                if (high != null) { setInteger(MediaFormat.KEY_PROFILE, high.profile); setInteger(MediaFormat.KEY_LEVEL, high.level) }
            }
        }
        // High profile packs more picture per bit; older encoders mishandle it, so only from Android 10.
        val tryHigh = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        try {
            codec.configure(format(tryHigh), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        } catch (first: Exception) {
            if (!tryHigh) { codec.release(); throw first }
            try {
                codec.reset()
                codec.configure(format(false), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            } catch (second: Exception) {
                codec.release(); second.addSuppressed(first); throw second
            }
        }
        return codec
    }

    private data class PendingSample(val video: Boolean, val data: ByteBuffer, val info: MediaCodec.BufferInfo)

    companion object {
        private const val TIMEOUT_US = 5_000L
        private const val REORDER_SLACK_US = 500_000L
        private const val AUDIO_LEAD_US = 500_000L
        private const val STALL_TIMEOUT_NS = 15_000_000_000L
        private const val MAX_PENDING_SAMPLES = 2_000

        /** First hardware-preferred H.264 encoder that takes the planned size (or the 16-aligned one).
         *  Null means this device cannot do it and the original is sent. Returns the size it accepts. */
        fun pickVideoEncoder(plan: VideoSendPlan.Encode): Triple<String, Int, Int>? {
            val candidates = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
            }.sortedBy { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !it.isHardwareAccelerated) 1 else 0 }
            for (info in candidates) {
                val caps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC) }.getOrNull() ?: continue
                if (caps.colorFormats.none { it == MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface }) continue
                val video = caps.videoCapabilities ?: continue
                for (alignment in listOf(2, 16)) {
                    val (w, h) = if (alignment == 2) plan.width to plan.height else VideoSendPolicy.alignedSize(plan.width, plan.height, alignment)
                    if (runCatching { video.isSizeSupported(w, h) }.getOrDefault(false)) return Triple(info.name, w, h)
                }
            }
            return null
        }
    }
}

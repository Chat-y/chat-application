package com.example.chat.ui.chats.detail

/** Container + codec of a new voice note. The staging file's extension carries the choice to the recorder,
 *  the joiner, the upload (content type from the name) and the attachment name, so they can never disagree. */
enum class VoiceCodec(val extension: String, val mimeType: String) {
    /** Opus in Ogg: about a third of the AAC size at the same speech quality. Android 10+ with an Opus encoder. */
    OPUS_OGG(".ogg", "audio/ogg"),
    /** AAC-LC in MPEG-4: the older path, kept for devices without an Opus encoder. */
    AAC_M4A(".m4a", "audio/mp4"),
}

/** Pure decisions for voice-note encoding; no Android types, so the rules are JVM-testable. */
object VoiceNoteFormat {
    /** MediaMuxer can write Ogg from API 29, and the platform Opus encoder ships from Android 10. */
    const val OPUS_MIN_SDK = 29
    /** The Opus encoder takes 8/12/16/24/48 kHz; 48 kHz is the microphone's native rate on most phones. */
    const val OPUS_SAMPLE_RATE = 48_000
    const val OPUS_LOW_BITRATE = 24_000
    const val OPUS_HIGH_BITRATE = 32_000
    /** Opus packets from the platform encoder are 20 ms. */
    const val OPUS_FRAME_US = 20_000L
    const val OPUS_MIME = "audio/opus"

    fun choose(sdkInt: Int, hasOpusEncoder: Boolean): VoiceCodec =
        if (sdkInt >= OPUS_MIN_SDK && hasOpusEncoder) VoiceCodec.OPUS_OGG else VoiceCodec.AAC_M4A

    /** The adaptive AAC profile picks 32-96 kbps from the uplink; Opus needs far less for speech: 24 kbps on a
     *  weak uplink (the AAC 32 kbps step), 32 kbps otherwise. */
    fun opusBitrate(aacBitrate: Int): Int = if (aacBitrate <= 32_000) OPUS_LOW_BITRATE else OPUS_HIGH_BITRATE

    /** Recorder settings for an Opus note: mono, 48 kHz, 24-32 kbps; voice processing flags unchanged. */
    fun opusConfig(config: VoiceRecordConfig): VoiceRecordConfig =
        config.copy(bitRate = opusBitrate(config.bitRate), sampleRate = OPUS_SAMPLE_RATE, numChannels = 1)

    fun codecForPath(path: String): VoiceCodec {
        val lower = path.lowercase()
        return if (lower.endsWith(".ogg") || lower.endsWith(".opus") || lower.endsWith(".oga")) VoiceCodec.OPUS_OGG
        else VoiceCodec.AAC_M4A
    }

    /** Same path with the codec's extension (used when an Opus staging path must fall back to AAC). */
    fun withCodec(path: String, codec: VoiceCodec): String {
        val slash = path.lastIndexOf('/')
        val dot = path.lastIndexOf('.')
        val base = if (dot > slash) path.substring(0, dot) else path
        return base + codec.extension
    }

    fun stagingFileName(epochMs: Long, codec: VoiceCodec): String = "chaty_voice_$epochMs${codec.extension}"

    /** Attachment name follows the bytes actually recorded. */
    fun displayName(epochMs: Long, recordedPath: String?): String =
        "voice_note_$epochMs${codecForPath(recordedPath.orEmpty()).extension}"

    fun mimeForName(name: String): String = codecForPath(name).mimeType

    /** Duration of one compressed packet, used to place the next joined segment right after the last packet. */
    fun frameUs(mime: String, sampleRate: Int): Long =
        if (mime.equals(OPUS_MIME, ignoreCase = true)) OPUS_FRAME_US
        else 1024L * 1_000_000L / sampleRate.coerceAtLeast(1)
}

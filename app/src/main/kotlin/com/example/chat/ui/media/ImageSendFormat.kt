package com.example.chat.ui.media

/**
 * Pure decisions for photos sent as media (not as documents). No Android types, so the rules are JVM-testable.
 *
 * Order of preference: lossy WebP (quality [WEBP_QUALITY], long edge capped at [MAX_LONG_EDGE_PX], orientation baked
 * into the pixels, no EXIF block written) when it is smaller than the picked file; otherwise the older JPEG rules;
 * otherwise the original bytes. GIFs and animated WebPs always keep the original so animation is never lost.
 */
object ImageSendFormat {
    const val WEBP_QUALITY = 80
    const val MAX_LONG_EDGE_PX = 1920
    /** Bitmap.CompressFormat.WEBP_LOSSY exists from API 30; older devices use WEBP, which is lossy below quality 100. */
    const val WEBP_LOSSY_MIN_SDK = 30
    /** Older JPEG rule: a small file already within the size cap is sent as picked. */
    const val JPEG_KEEP_ORIGINAL_BYTES = 400 * 1024L
    /** Older JPEG rule: a re-encode is used when smaller, or always when the original is over this size. */
    const val JPEG_FORCE_REENCODE_BYTES = 2 * 1024 * 1024L

    enum class Encoder { WEBP_LOSSY, WEBP_LEGACY }

    fun webpEncoder(sdkInt: Int): Encoder = if (sdkInt >= WEBP_LOSSY_MIN_SDK) Encoder.WEBP_LOSSY else Encoder.WEBP_LEGACY

    /** Power-of-two decode sample that keeps the long edge at or above [maxEdge], so the final scale only shrinks. */
    fun sampleSize(width: Int, height: Int, maxEdge: Int = MAX_LONG_EDGE_PX): Int {
        val longEdge = maxOf(width, height)
        if (longEdge <= 0 || maxEdge <= 0) return 1
        var sample = 1
        while (longEdge / (sample * 2) >= maxEdge) sample *= 2
        return sample
    }

    /** Final pixel size: the long edge is capped at [maxEdge], the aspect ratio kept, never upscaled. */
    fun targetSize(width: Int, height: Int, maxEdge: Int = MAX_LONG_EDGE_PX): Pair<Int, Int> {
        val longEdge = maxOf(width, height)
        if (longEdge <= maxEdge || longEdge <= 0) return width to height
        val scale = maxEdge.toDouble() / longEdge
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }

    /** True when the picked image must go as is: GIF, or a WebP that carries animation. */
    fun mustKeepOriginal(mimeType: String?, header: ByteArray): Boolean {
        val mime = mimeType?.lowercase().orEmpty()
        return mime == "image/gif" || isGif(header) || isAnimatedWebp(header)
    }

    fun isGif(b: ByteArray): Boolean =
        b.size > 5 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte()

    /** RIFF....WEBPVP8X with the animation flag (bit 1 of the first VP8X payload byte). */
    fun isAnimatedWebp(b: ByteArray): Boolean {
        if (b.size < 21) return false
        fun at(i: Int, s: String) = s.indices.all { b[i + it] == s[it].code.toByte() }
        return at(0, "RIFF") && at(8, "WEBP") && at(12, "VP8X") && (b[20].toInt() and 0x02) != 0
    }

    /** WebP is used only when it really saves bytes. */
    fun acceptWebp(webpBytes: Long, originalBytes: Long): Boolean = webpBytes in 1 until originalBytes

    /** The older JPEG path keeps a small, already-capped original without re-encoding. */
    fun keepOriginalForJpeg(originalBytes: Long, width: Int, height: Int, maxEdge: Int = MAX_LONG_EDGE_PX): Boolean =
        originalBytes <= JPEG_KEEP_ORIGINAL_BYTES && maxOf(width, height) <= maxEdge

    /** The older JPEG acceptance rule, unchanged. */
    fun acceptJpeg(jpegBytes: Long, originalBytes: Long): Boolean =
        jpegBytes > 0L && (jpegBytes < originalBytes || originalBytes > JPEG_FORCE_REENCODE_BYTES)

    /** Name shown and sent for the attachment after re-encoding: same base name, the new extension. */
    fun outputName(originalName: String, outputExtension: String): String {
        val ext = outputExtension.trimStart('.').lowercase()
        if (ext.isEmpty()) return originalName
        val base = if (originalName.contains('.')) originalName.substringBeforeLast('.') else originalName
        return "${base.ifEmpty { "photo" }}.$ext"
    }
}

package com.example.chat.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Matches the api branch: re-encode as JPEG at the user's Img_highres_seek quality,
 * NO resize. Returns null (caller keeps the original bytes, same as api's catch)
 * when: undecodable, the result is not smaller, or the source is GIF/PNG with alpha
 * (re-encoding would lose animation/transparency). All 8 EXIF orientations are baked
 * into pixels (JPEG re-encode drops the tag), including mirrored/transposed ones.
 * Output is never written to disk. android.media.ExifInterface(InputStream) needs API 24 = minSdk.
 */
object ImageSendCompressor {
    fun compress(bytes: ByteArray, quality: Int): ByteArray? = try {
        val q = quality.coerceIn(10, 100)
        if (q >= 100 || isGif(bytes)) null else doCompress(bytes, q, requireSmaller = true)
    } catch (_: Throwable) { null } // includes OutOfMemoryError: fall back to original

    /** [requireSmaller]=false is for the orientation fixture test only. */
    internal fun doCompress(bytes: ByteArray, q: Int, requireSmaller: Boolean): ByteArray? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        var out: Bitmap = bmp
        try {
            if (bmp.hasAlpha()) return null
            val matrix = orientationMatrix(bytes) ?: return null // unreadable tag: keep original
            if (!matrix.isIdentity) {
                out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            }
            val sink = ByteArrayOutputStream(bytes.size / 2)
            if (!out.compress(Bitmap.CompressFormat.JPEG, q, sink)) return null
            val result = sink.toByteArray()
            return if (result.isNotEmpty() && (!requireSmaller || result.size < bytes.size)) result else null
        } finally {
            if (out !== bmp) out.recycle()
            bmp.recycle()
        }
    }

    /** Matrix for all 8 EXIF orientations; null if the EXIF block cannot be read at all
     *  (then the original is kept rather than risk changing the subject). A file with
     *  no tag is NORMAL and yields the identity matrix. */
    internal fun orientationMatrix(bytes: ByteArray): Matrix? {
        val o = try {
            ExifInterface(ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: Throwable) { return null }
        return orientationMatrixFromInt(o)
    }

    internal fun orientationMatrixFromInt(o: Int): Matrix {
        return Matrix().apply {
            when (o) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                else -> Unit // NORMAL/UNDEFINED
            }
        }
    }

    /**
     * File-backed image downscaling for photos sent as media.
     * Keeps memory bounded with inSampleSize, honors EXIF orientation, caps the long edge at [maxDimension] pixels,
     * and writes no EXIF block (location and camera data are dropped). Tries lossy WebP at
     * [ImageSendFormat.WEBP_QUALITY] first and keeps it only when it is smaller than [file]; otherwise the older
     * JPEG rules at [quality]% apply. Returns a new temporary File (.webp or .jpg) if re-encoded, or the original
     * [file] if bypassed/failed. GIFs and animated WebPs are never re-encoded.
     */
    fun compressFile(
        file: java.io.File,
        maxDimension: Int = ImageSendFormat.MAX_LONG_EDGE_PX,
        quality: Int = 85,
    ): java.io.File {
        if (!file.isFile || !file.canRead() || file.length() <= 0L) return file
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            if (origW <= 0 || origH <= 0) return file
            val header = ByteArray(32).let { buf ->
                val n = file.inputStream().use { it.read(buf) }
                if (n <= 0) ByteArray(0) else buf.copyOf(n)
            }
            if (ImageSendFormat.mustKeepOriginal(bounds.outMimeType, header)) return file

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = ImageSendFormat.sampleSize(origW, origH, maxDimension)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return file

            val matrix = try {
                val exif = ExifInterface(file.absolutePath)
                val o = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                orientationMatrixFromInt(o)
            } catch (_: Throwable) { null }

            var oriented = bmp
            if (matrix != null && !matrix.isIdentity) {
                oriented = try {
                    Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true).also {
                        if (it !== bmp) bmp.recycle()
                    }
                } catch (_: Throwable) { bmp }
            }

            val (targetW, targetH) = ImageSendFormat.targetSize(oriented.width, oriented.height, maxDimension)
            var scaled = oriented
            if (targetW != oriented.width || targetH != oriented.height) {
                scaled = try {
                    Bitmap.createScaledBitmap(oriented, targetW, targetH, true).also {
                        if (it !== oriented) oriented.recycle()
                    }
                } catch (_: Throwable) { oriented }
            }

            val dir = file.parentFile ?: java.io.File(".")
            try {
                // 1) Lossy WebP, kept only when it saves bytes.
                val webpFile = java.io.File(dir, "chaty-outgoing-compressed-${java.util.UUID.randomUUID()}.webp")
                val webpOk = try {
                    webpFile.outputStream().use { out -> scaled.compress(webpFormat(), ImageSendFormat.WEBP_QUALITY, out) }
                } catch (_: Throwable) { false }
                if (webpOk && ImageSendFormat.acceptWebp(webpFile.length(), file.length())) return webpFile
                webpFile.delete()

                // 2) The older JPEG path, unchanged rules.
                if (ImageSendFormat.keepOriginalForJpeg(file.length(), origW, origH, maxDimension)) return file
                val targetFile = java.io.File(dir, "chaty-outgoing-compressed-${java.util.UUID.randomUUID()}.jpg")
                targetFile.outputStream().use { out ->
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), out)) {
                        targetFile.delete()
                        return file
                    }
                }
                if (ImageSendFormat.acceptJpeg(targetFile.length(), file.length())) {
                    targetFile
                } else {
                    targetFile.delete()
                    file
                }
            } finally {
                if (scaled !== bmp && scaled !== oriented) scaled.recycle()
                if (oriented !== bmp) oriented.recycle()
                bmp.recycle()
            }
        } catch (_: Throwable) {
            file
        }
    }

    @Suppress("DEPRECATION")
    private fun webpFormat(): Bitmap.CompressFormat =
        when (ImageSendFormat.webpEncoder(android.os.Build.VERSION.SDK_INT)) {
            ImageSendFormat.Encoder.WEBP_LOSSY -> Bitmap.CompressFormat.WEBP_LOSSY
            ImageSendFormat.Encoder.WEBP_LEGACY -> Bitmap.CompressFormat.WEBP // lossy below quality 100
        }

    private fun isGif(b: ByteArray) =
        b.size > 5 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte()
}

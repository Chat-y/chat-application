package com.example.chat.ui.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
// Original busy flag used AtomicBoolean; full-operation lifecycle now uses workLock.
// import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
// Original bitmap-only dispatch imports retained. The screen dispatches the full operation.
// import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
// import kotlinx.coroutines.withContext

/** Exact port of lib/features/camera/lens/camera_face_detection_bridge.dart.
 *
 *  Low-bandwidth bridge to on-device face detection. No network service is
 *  involved. Detection runs only while a face-anchored lens is selected.
 *
 *  Two-tier structure preserved from the Dart:
 *  - PRIMARY: MediaPipe FaceLandmarker (canonical 478-landmark FaceMesh-V2
 *    model, asset face_landmarker.task) with the exact anchor math from
 *    _fromMeshResult via [MeshAnchorSolver]. A busy landmarker SKIPS the frame
 *    (empty result with rotated dims) exactly like pipeline.isBusy - the
 *    FaceAnchorSolver grace window holds the last pose.
 *  - FALLBACK: android.media.FaceDetector over the 160px RGB thumbnail from
 *    [CameraFrameSampler], ported verbatim from the Dart repo's own
 *    MainActivity.detectFacesOnDevice (chaty/camera_face_tracking channel).
 *
 *  Documented deviations from the Dart mesh pipeline:
 *  - MediaPipe FaceLandmarker in IMAGE mode has no tracking ids; faces are
 *    keyed by detection index (index+1), like the native-channel fallback.
 *    FaceAnchorSolver smoothing stays exact for the primary face.
 *  - FaceLandmarker exposes no per-face score; confidence = 1.0 (mesh.score
 *    in Dart). Consumers only compare relative presence, not thresholds.
 *  - The Dart mesh path consumed raw planes; here the full frame is converted
 *    to an ARGB bitmap via the same readers (full resolution, scale 1.0). */
class CameraFaceDetectionBridge(private val context: Context) {

    data class CameraFaceDetectionResult(
        val imageWidth: Int,
        val imageHeight: Int,
        val faces: Map<Int, RawFace>,
    )

    private var landmarker: FaceLandmarker? = null
    private val creationMutex = Mutex()
    private val workLock = Any()
    private var workActive = false
    private var disposed = false

    private fun beginWork(): Boolean = synchronized(workLock) {
        if (disposed || workActive) false else { workActive = true; true }
    }
    private fun finishWork() {
        val shouldClose = synchronized(workLock) { workActive = false; disposed }
        if (shouldClose) closeLandmarker()
    }

    /** One native operation at a time, including initialization and fallback.
     * Disposal stops new operations and defers model close until active work returns. */
    suspend fun detect(image: FrameData, sensorOrientation: Int): CameraFaceDetectionResult {
        val rotated = sensorOrientation % 180 != 0
        val empty = CameraFaceDetectionResult(if (rotated) image.height else image.width, if (rotated) image.width else image.height, emptyMap())
        if (!beginWork()) return empty
        return try {
            detectActive(image, sensorOrientation)
        } finally {
            // Native work has returned before a deferred close. Disposal never closes a model
            // concurrently with this synchronous detect call or its model initialization.
            finishWork()
        }
    }

    private suspend fun detectActive(image: FrameData, sensorOrientation: Int): CameraFaceDetectionResult {
        val rotated = sensorOrientation % 180 != 0
        val resultWidth = if (rotated) image.height else image.width
        val resultHeight = if (rotated) image.width else image.height
        return try {
            // The public entry owns one busy token across setup, native detect and fallback.
            val pipeline = ensureLandmarker()
            if (pipeline == null) {
                detectWithBuiltin(image, sensorOrientation)
            } else {
                    // Entire detect is dispatched by the screen. Original bitmap-only withContext
                    // could lose an allocated bitmap when cancellation won its return dispatch.
                    val raw = frameToBitmap(image)
                    val bitmap = try {
                        val degrees = ((sensorOrientation % 360) + 360) % 360
                        if (degrees == 0) raw else {
                            val matrix = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
                            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                                .also { if (it !== raw) raw.recycle() }
                        }
                    } catch (failure: Throwable) {
                        if (!raw.isRecycled) raw.recycle()
                        throw failure
                    }
                    var mpImage: com.google.mediapipe.framework.image.MPImage? = null
                    try {
                    val nativeImage = BitmapImageBuilder(bitmap).build()
                    mpImage = nativeImage
                    val result = pipeline.detect(nativeImage)
                    val faces = mutableMapOf<Int, RawFace>()
                    // tasks-vision: each face is a List<NormalizedLandmark>
                    // (container class), not a proto wrapper.
                    result.faceLandmarks().forEachIndexed { index, faceLandmarks ->
                        val landmarks = faceLandmarks.map {
                            MeshAnchorSolver.Landmark(it.x(), it.y())
                        }
                        MeshAnchorSolver.solve(
                            trackingId = index + 1,
                            landmarks = landmarks,
                            imageWidth = resultWidth,
                            imageHeight = resultHeight,
                            score = 1.0,
                        )?.let { faces[it.trackingId] = it }
                    }
                    CameraFaceDetectionResult(resultWidth, resultHeight, faces)
                    } finally {
                        // Synchronous IMAGE-mode detect has returned; release the wrapper reference
                        // before the pixels. Never recycle while the native task is reading them.
                        try { mpImage?.close() } finally { if (!bitmap.isRecycled) bitmap.recycle() }
                    }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            // Gracefully fall back to the platform detector if the model can't
            // initialize or this device can't run the native runtime.
            try {
                detectWithBuiltin(image, sensorOrientation)
            } catch (_: Throwable) {
                CameraFaceDetectionResult(resultWidth, resultHeight, emptyMap())
            }
        }
    }

    private suspend fun ensureLandmarker(): FaceLandmarker? = creationMutex.withLock {
        landmarker?.let { return it }
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_ASSET)
                .build()
            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumFaces(MAX_FACES)
                .build()
            FaceLandmarker.createFromOptions(context, options).also { landmarker = it }
        } catch (_: Throwable) {
            null
        }
    }

    fun dispose() {
        // Original eager close could race a worker's detect or initialization:
        // try { landmarker?.close() } catch (_: Throwable) {}; landmarker = null
        val shouldClose = synchronized(workLock) { disposed = true; !workActive }
        if (shouldClose) closeLandmarker()
    }

    @Synchronized private fun closeLandmarker() {
        val owned = landmarker
        landmarker = null
        try { owned?.close() } catch (_: Throwable) {}
    }

    /** Full-resolution frame -> ARGB bitmap via the ported readers. */
    private fun frameToBitmap(image: FrameData): Bitmap {
        // Lag fix (owner, 2026-12-25): the face model reads landmarks as fractions of the picture, so it gets a
        // half-size frame. That is a quarter of the per-pixel work and garbage, which kept lenses stuttering.
        val fullW = image.width
        val fullH = image.height
        val step = if (fullW >= 480 && fullH >= 480) 2 else 1
        val w = fullW / step
        val h = fullH / step
        val pixels = IntArray(w * h)
        val yPlane = image.planes[0]
        val uvPlane = image.planes.getOrNull(1)
        val vPlane = image.planes.getOrNull(2)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val sx = x * step; val sy = y * step
                val rgb = when (image.format) {
                    FrameFormat.bgra8888 -> CameraFrameSampler.readBgra(yPlane, sx, sy)
                    FrameFormat.nv21 -> CameraFrameSampler.readNv21(yPlane, fullW, fullH, sx, sy)
                    FrameFormat.yuv420 -> CameraFrameSampler.readYuv(yPlane, uvPlane, vPlane, sx, sy)
                }
                pixels[y * w + x] = (0xFF shl 24) or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2]
            }
        }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        return bitmap
    }

    /** Verbatim port of MainActivity.detectFacesOnDevice (Dart repo, Android
     *  fallback behind the chaty/camera_face_tracking channel). */
    private fun detectWithBuiltin(image: FrameData, sensorOrientation: Int): CameraFaceDetectionResult {
        val frame = CameraFrameSampler.toRgbThumbnail(image, sensorOrientation)
        val width = frame.width
        val height = frame.height
        val rgbBytes = frame.bytes

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        try {
            val pixels = IntArray(width * height)
            var src = 0
            for (i in pixels.indices) {
                val red = rgbBytes[src++].toInt() and 0xFF
                val green = rgbBytes[src++].toInt() and 0xFF
                val blue = rgbBytes[src++].toInt() and 0xFF
                pixels[i] = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
            }
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)

            val detector = android.media.FaceDetector(width, height, MAX_FACES)
            val nativeFaces = arrayOfNulls<android.media.FaceDetector.Face>(MAX_FACES)
            val count = detector.findFaces(bitmap, nativeFaces)
            val faces = mutableMapOf<Int, RawFace>()
            for (index in 0 until count) {
                val face = nativeFaces[index] ?: continue
                val midpoint = PointF()
                face.getMidPoint(midpoint)
                val eyeDistance = face.eyesDistance().toDouble().coerceAtLeast(4.0)
                val faceWidth = (eyeDistance * 2.35).coerceIn(eyeDistance * 1.8, width.toDouble())
                val faceHeight = (faceWidth * 1.32).coerceAtMost(height.toDouble())
                val left = (midpoint.x - faceWidth / 2).coerceAtLeast(0.0)
                val top = (midpoint.y - eyeDistance * 0.95).coerceAtLeast(0.0)
                val right = (left + faceWidth).coerceAtMost(width.toDouble())
                val bottom = (top + faceHeight).coerceAtMost(height.toDouble())
                val roll = runCatching {
                    face.pose(android.media.FaceDetector.Face.EULER_Z).toDouble()
                }.getOrDefault(0.0)
                val confidence = face.confidence().toDouble().coerceIn(0.0, 1.0)
                val id = index + 1
                faces[id] = RawFace(
                    trackingId = id,
                    headBounds = LensRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()),
                    leftEye = LensOffset((midpoint.x - eyeDistance / 2).toFloat(), midpoint.y),
                    rightEye = LensOffset((midpoint.x + eyeDistance / 2).toFloat(), midpoint.y),
                    noseBase = LensOffset(midpoint.x, (midpoint.y + eyeDistance * 0.55).coerceAtMost(height.toDouble()).toFloat()),
                    mouthCenter = LensOffset(midpoint.x, (midpoint.y + eyeDistance * 1.0).coerceAtMost(height.toDouble()).toFloat()),
                    rollRadians = Math.toRadians(roll),
                    yawRadians = 0.0,
                    pitchRadians = 0.0,
                    confidence = confidence,
                )
            }
            return CameraFaceDetectionResult(width, height, faces)
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        const val MODEL_ASSET = "face_landmarker.task"
        const val MAX_FACES = 3 // Dart: maxMeshFaces 3 / native maxFaces 3
    }
}

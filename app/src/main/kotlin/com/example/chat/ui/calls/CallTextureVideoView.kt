package com.example.chat.ui.calls

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Call video drawn into a TextureView instead of a SurfaceView. A TextureView is part of the normal view
 * drawing, so the self view can have rounded corners, a shadow, and can grow, shrink and swap places with the
 * other person's video smoothly. The picture always fills the view, cropped at the edges, never stretched.
 */
internal class CallTextureVideoView(context: Context, name: String) : TextureView(context), TextureView.SurfaceTextureListener, VideoSink {
    private val renderer = EglRenderer(name)
    private val main = Handler(Looper.getMainLooper())
    private var initialized = false
    private var released = false
    @Volatile private var frameWidth = 0
    @Volatile private var frameHeight = 0

    /** Called on the main thread when the picture's shape (after rotation) changes. */
    var onFrameShape: ((width: Int, height: Int) -> Unit)? = null

    init { surfaceTextureListener = this }

    fun init(shared: EglBase.Context) {
        if (initialized || released) return
        renderer.init(shared, EglBase.CONFIG_PLAIN, GlRectDrawer())
        initialized = true
        surfaceTexture?.let { texture ->
            renderer.createEglSurface(texture)
            if (width > 0 && height > 0) renderer.setLayoutAspectRatio(width.toFloat() / height)
        }
    }

    fun setMirror(mirror: Boolean) { renderer.setMirror(mirror) }

    override fun onFrame(frame: VideoFrame) {
        val w = frame.rotatedWidth
        val h = frame.rotatedHeight
        if (w != frameWidth || h != frameHeight) {
            frameWidth = w; frameHeight = h
            main.post { if (!released) onFrameShape?.invoke(w, h) }
        }
        renderer.onFrame(frame)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (!initialized || released) return
        renderer.createEglSurface(surface)
        if (width > 0 && height > 0) renderer.setLayoutAspectRatio(width.toFloat() / height)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (width > 0 && height > 0) renderer.setLayoutAspectRatio(width.toFloat() / height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        if (initialized && !released) {
            // The EGL surface must let go of the texture before Android frees it.
            val done = CountDownLatch(1)
            renderer.releaseEglSurface { done.countDown() }
            runCatching { done.await(500, TimeUnit.MILLISECONDS) }
        }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    fun release() {
        if (released) return
        released = true
        onFrameShape = null
        if (initialized) renderer.release()
    }
}

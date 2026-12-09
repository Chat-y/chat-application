package com.example.chat.island.engine

import android.content.Context
import android.os.Build
import java.lang.reflect.Proxy
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Omni parity (batch 19, 2026-12-09): screen-recording island (Omni "Screen
 * recording" live state). Android 15+ (API 35) exposes screen-recording
 * detection via Context.registerScreenCaptureCallback(Executor,
 * ScreenCaptureCallback). It is reached reflectively so the build does not
 * depend on the API level and the callback interface resolves at runtime.
 *
 * Semantics: the platform invokes the callback when this app's capture state
 * changes; each invocation toggles the tracked state (start -> show, stop ->
 * hide). A missed callback could leave the state stale, so this is flagged
 * for on-device verification in REGRESSION_TEST_RESULTS.md.
 */
class ScreenRecordingDetector(
    private val context: Context,
    private val onRecording: (Boolean) -> Unit,
) {
    private val recording = AtomicBoolean(false)
    private var callbackProxy: Any? = null

    fun start() {
        if (Build.VERSION.SDK_INT < 35 || callbackProxy != null) return
        val interfaceClass = listOf(
            "android.view.ScreenCaptureCallback",
            "android.hardware.display.ScreenCaptureCallback",
        ).firstNotNullOfOrNull { name -> runCatching { Class.forName(name) }.getOrNull() } ?: return
        val register = runCatching {
            Context::class.java.getMethod("registerScreenCaptureCallback", Executor::class.java, interfaceClass)
        }.getOrNull() ?: return
        val executor = Executor { command -> command.run() }
        val proxy = Proxy.newProxyInstance(interfaceClass.classLoader, arrayOf(interfaceClass)) { _, _, _ ->
            // AtomicBoolean has no getAndUpdate; toggle with a CAS loop.
            var prev = recording.get()
            while (!recording.compareAndSet(prev, !prev)) prev = recording.get()
            onRecording(!prev)
            null
        }
        runCatching { register.invoke(context, executor, proxy) }.onSuccess { callbackProxy = proxy }
    }

    fun stop() {
        val proxy = callbackProxy ?: return
        callbackProxy = null
        runCatching {
            Context::class.java.methods
                .firstOrNull { it.name == "unregisterScreenCaptureCallback" }
                ?.invoke(context, proxy)
        }
        if (recording.getAndSet(false)) onRecording(false)
    }
}

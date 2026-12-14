package com.example.chat.ui.kit

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Port of lib/ui/core/design_system/chaty_motion.dart (ChatyMotion). Curves are the Flutter control points
 * (Curves.easeInOutCubic / easeOutCubic / easeInCubic / easeOutBack / easeOutQuad verified against flutter curves.dart).
 * Callers must honour [disableAnimations] and show a static state when motion is disabled.
 */
object ChatyMotion {
    // Values live in ChatyMotionSpec; these names stay so no call site moves.
    const val instantMs = ChatyMotionSpec.INSTANT_MS
    const val fastMs = ChatyMotionSpec.FAST_MS
    const val baseMs = ChatyMotionSpec.BASE_MS
    const val emphasisMs = ChatyMotionSpec.EMPHASIS_MS
    // Small feedback transform only; never changes measured bubble/touch geometry.
    const val reactionFeedbackScale = 1.06f

    val standard: Easing = ChatyMotionSpec.standard
    val enter: Easing = ChatyMotionSpec.enter
    val exit: Easing = ChatyMotionSpec.exit
    val springSoft: Easing = ChatyMotionSpec.springSoft
    val springSnappy: Easing = ChatyMotionSpec.springSnappy
    val springGentle: Easing = ChatyMotionSpec.springGentle
    val microPress: Easing = ChatyMotionSpec.microPress

    /** Dart MediaQuery.disableAnimations on Android == "Remove animations" / animator duration scale 0. */
    fun disableAnimations(context: Context): Boolean = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Exception) { false }

    /** Dart ChatyMotion.duration(context, preferred): zero when animations are disabled. */
    fun durationMs(context: Context, preferredMs: Int = baseMs): Int = if (disableAnimations(context)) 0 else preferredMs

    fun curve(context: Context, preferred: Easing = springSnappy): Easing = if (disableAnimations(context)) LinearEasing else preferred
}

/** Testable subscription lifecycle; read after subscribing so setup cannot miss a change. */
internal fun observeChatyMotionPolicy(
    read: () -> Boolean,
    subscribe: (onChange: () -> Unit) -> (() -> Unit),
    onValue: (Boolean) -> Unit,
): () -> Unit {
    var active = true
    val refresh = { if (active) onValue(read()) }
    val unregister = subscribe(refresh)
    refresh()
    return {
        if (active) {
            active = false
            unregister()
        }
    }
}

/** Live platform reduce-motion policy; observer is removed when this composition leaves. */
@Composable
fun rememberChatyReduceMotion(): Boolean {
    val ctx = LocalContext.current.applicationContext
    var reduced by remember(ctx) { mutableStateOf(ChatyMotion.disableAnimations(ctx)) }
    DisposableEffect(ctx) {
        val stop = observeChatyMotionPolicy(
            read = { ChatyMotion.disableAnimations(ctx) },
            subscribe = { refresh ->
                val resolver = ctx.contentResolver
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) { refresh() }
                }
                resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
                val unsubscribe: () -> Unit = { resolver.unregisterContentObserver(observer) }
                unsubscribe
            },
            onValue = { reduced = it },
        )
        onDispose { stop() }
    }
    return reduced
}

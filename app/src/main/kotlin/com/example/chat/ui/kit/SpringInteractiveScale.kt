package com.example.chat.ui.kit

import androidx.compose.ui.composed
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** Flutter Curves.elasticOut (period 0.4). */
val ElasticOutEasing = Easing { t ->
    if (t <= 0f) 0f else if (t >= 1f) 1f else {
        val s = 0.4f / 4.0f
        (2.0.pow(-10.0 * t) * sin((t - s) * (PI * 2.0) / 0.4) + 1.0).toFloat()
    }
}
private val EaseOutCubic = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)

/** Pointer feedback only: nested clickables keep ownership of action semantics.
 * A press shrinks the drawing over 80 ms and one spring releases it. The scale is read in the layer
 * phase, so a press never recomposes its content, and the touch target keeps its full size.
 */
fun Modifier.springInteractiveScale(
    scaleDownFactor: Float = 0.97f,
    enableHaptic: Boolean = true,
): Modifier = composed {
    val view = androidx.compose.ui.platform.LocalView.current
    val reduceMotion = rememberChatyReduceMotion()
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val pressedScale = scaleDownFactor.coerceIn(0.8f, 1f)
    androidx.compose.runtime.LaunchedEffect(reduceMotion) {
        if (reduceMotion) scale.snapTo(1f)
    }
    this
        .pointerInput(reduceMotion, pressedScale, enableHaptic, view) {
            var animation: kotlinx.coroutines.Job? = null
            try {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (enableHaptic) ChatyHapticsPort.selection(view)
                    animation?.cancel()
                    val press = if (reduceMotion) null else scope.launch {
                        scale.animateTo(pressedScale, tween(ChatyMotion.instantMs, easing = ChatyMotion.microPress))
                    }
                    animation = press
                    val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    if (!reduceMotion) animation = scope.launch {
                        // A quick tap still shows its press. Dragging away cancels it at once.
                        if (up != null) press?.join() else press?.cancel()
                        scale.animateTo(1f, ChatySprings.release.spec(0.0005f))
                    }
                }
            } finally {
                animation?.cancel()
                scope.launch { scale.snapTo(1f) }
            }
        }
        .graphicsLayer {
            val s = if (reduceMotion) 1f else scale.value
            scaleX = s
            scaleY = s
        }
}

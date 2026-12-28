package com.example.chat.ui.kit

import androidx.compose.ui.graphics.drawscope.clipPath
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SliderColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.theme.LocalAppColors
import kotlin.math.roundToInt

/**
 * Chaty's own slider (owner, 2026-12-25: "the range component looks copied from Google's"). A soft pill track whose
 * filled part is an accent gradient, a white capsule thumb sitting inside the track, small dots for steps, a value
 * bubble that rises above the thumb while you drag, a light tick under the finger at each step, and a spring as it
 * settles. Same parameters as the stock slider, so screens can swap it in place.
 */
@Composable
fun ChatyFluidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") colors: SliderColors? = null,
    @Suppress("UNUSED_PARAMETER") interactionSource: MutableInteractionSource? = null,
    accent: Color? = null,
    label: ((Float) -> String)? = null,
) {
    val appColors = LocalAppColors.current
    val tint = accent ?: appColors.primary
    val haptics = LocalHapticFeedback.current
    val latest by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    val min = valueRange.start; val max = valueRange.endInclusive
    fun fraction(v: Float) = if (max <= min) 0f else ((v - min) / (max - min)).coerceIn(0f, 1f)
    fun snap(f: Float): Float {
        val raw = min + f.coerceIn(0f, 1f) * (max - min)
        if (steps <= 0) return raw
        val segment = (max - min) / (steps + 1)
        return (min + ((raw - min) / segment).roundToInt() * segment).coerceIn(min, max)
    }
    var dragging by remember { mutableStateOf(false) }
    val shown by animateFloatAsState(fraction(value), if (dragging) spring(1f, 10_000f) else spring(0.7f, 500f), label = "sliderFill")
    val bubble by animateFloatAsState(if (dragging) 1f else 0f, spring(0.6f, 420f), label = "sliderBubble")
    // Jelly (owner, 2026-12-25): the knob stretches in the direction you drag, squashes as you press and wobbles back
    // into a circle when you let go.
    val stretch = remember { Animatable(0f) }
    val press by animateFloatAsState(if (dragging) 1f else 0f, spring(0.45f, 380f), label = "sliderPress")
    val jellyScope = androidx.compose.runtime.rememberCoroutineScope()
    var lastX by remember { mutableFloatStateOf(Float.NaN) }
    var lastStep by remember { mutableFloatStateOf(value) }
    val describe = label ?: { v: Float -> if (max <= 1f && min >= 0f) "${(v * 100).roundToInt()}%" else if (steps > 0 || (max - min) >= 10f) "${v.roundToInt()}" else String.format(java.util.Locale.ROOT, "%.1f", v) }
    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                if (!enabled) disabled()
                setProgress { t -> if (enabled) { latest(snap(fraction(t))); finished?.invoke(); true } else false }
            }
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        contentAlignment = Alignment.CenterStart,
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val density = LocalDensity.current
        val trackH = with(density) { 22.dp.toPx() }
        val thumbW = with(density) { 6.dp.toPx() }
        fun emit(x: Float) {
            if (!lastX.isNaN()) {
                val dx = x - lastX
                val target = (dx / (widthPx * 0.04f)).coerceIn(-1f, 1f) * 0.35f
                jellyScope.launch { stretch.animateTo(target, spring(0.8f, 1200f)) }
            }
            lastX = x
            val knobPx = with(density) { 13.dp.toPx() }
            val v = snap((x - knobPx) / (widthPx - 2f * knobPx).coerceAtLeast(1f))
            if (v != lastStep && (steps > 0 || kotlin.math.abs(fraction(v) - fraction(lastStep)) > 0.05f)) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); lastStep = v
            }
            latest(v)
        }
        Canvas(
            Modifier.fillMaxWidth().height(44.dp)
                .pointerInput(enabled, min, max, steps) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(onPress = { at -> dragging = true; emit(at.x); tryAwaitRelease(); dragging = false; lastX = Float.NaN; jellyScope.launch { stretch.animateTo(0f, spring(0.28f, 260f)) }; finished?.invoke() })
                }
                .pointerInput(enabled, min, max, steps) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { at -> dragging = true; emit(at.x) },
                        onDragEnd = { dragging = false; lastX = Float.NaN; jellyScope.launch { stretch.animateTo(0f, spring(0.28f, 260f)) }; finished?.invoke() },
                        onDragCancel = { dragging = false },
                    ) { change, _ -> change.consume(); emit(change.position.x) }
                },
        ) {
            val trackHeight = 8.dp.toPx()
            val top = (size.height - trackHeight) / 2f
            val knob = 13.dp.toPx()
            val usable = size.width - knob * 2f
            val cx = knob + usable * shown
            val r = CornerRadius(trackHeight / 2f)
            drawRoundRect(tint.copy(alpha = 0.16f), Offset(knob * 0.5f, top), Size(size.width - knob, trackHeight), r)
            drawRoundRect(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.7f), tint), knob * 0.5f, cx), Offset(knob * 0.5f, top), Size((cx - knob * 0.5f).coerceAtLeast(0f), trackHeight), r)
            if (steps in 1..24) for (i in 1..steps) {
                val x = knob + usable * i / (steps + 1)
                drawCircle(if (x < cx) Color.White.copy(alpha = 0.7f) else tint.copy(alpha = 0.45f), 1.6.dp.toPx(), Offset(x, size.height / 2f))
            }
            // Liquid glass knob (owner, 2026-12-25: "the range needs to look like a liquid glass component", as on the
            // newest phones). At rest a white capsule. Held, it swells into a clear glass lens: the track shows through
            // it magnified, a bright rim and a top highlight catch the light, and it stretches the way you drag and
            // wobbles back when you let go. Previous: a white jelly circle with an accent dot and a soft glow.
            val cy = size.height / 2f
            val restW = knob * 2.6f; val restH = knob * 1.75f
            val grow = 1f + 0.42f * press
            val sx = grow * (1f + kotlin.math.abs(stretch.value) * 0.9f)
            val sy = grow * (1f - kotlin.math.abs(stretch.value) * 0.32f)
            val lean = stretch.value * knob * 0.4f
            val w = restW * sx; val h = restH * sy
            val left = (cx - w / 2f - lean).coerceIn(-w * 0.1f, size.width - w * 0.9f)
            val lensTop = cy - h / 2f
            val corner = CornerRadius(h / 2f)
            // Shadow
            drawRoundRect(Color.Black.copy(alpha = 0.10f + 0.06f * (1f - press)), Offset(left, lensTop + 2.dp.toPx()), Size(w, h), corner)
            // Body: solid white at rest, clear glass while held
            drawRoundRect(Color.White.copy(alpha = 1f - 0.86f * press), Offset(left, lensTop), Size(w, h), corner)
            if (press > 0.01f) {
                val lens = androidx.compose.ui.graphics.Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(left, lensTop, left + w, lensTop + h, corner))
                }
                clipPath(lens) {
                    // The track under the lens, magnified around the knob
                    val zoom = 1f + 0.6f * press
                    val zh = trackHeight * zoom
                    val zTop = cy - zh / 2f
                    val zr = CornerRadius(zh / 2f)
                    drawRoundRect(tint.copy(alpha = 0.22f), Offset(left, zTop), Size(w, zh), zr)
                    val fillEnd = cx // the fill ends at the knob centre
                    drawRoundRect(tint, Offset(left - w, zTop), Size((fillEnd - (left - w)).coerceAtLeast(0f), zh), zr)
                    // Refraction tint along the lower edge
                    drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.18f * press)), lensTop, lensTop + h),
                        Offset(left, lensTop), Size(w, h), corner)
                }
                // Rim light
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f * press), Color.White.copy(alpha = 0.25f * press), Color.White.copy(alpha = 0.7f * press)), lensTop, lensTop + h),
                    Offset(left, lensTop), Size(w, h), corner, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()),
                )
                // Top highlight
                drawRoundRect(Color.White.copy(alpha = 0.55f * press), Offset(left + w * 0.18f, lensTop + h * 0.14f), Size(w * 0.64f, h * 0.16f), CornerRadius(h * 0.08f))
            } else {
                drawRoundRect(Color.Black.copy(alpha = 0.06f), Offset(left, lensTop), Size(w, h), corner, style = androidx.compose.ui.graphics.drawscope.Stroke(0.8.dp.toPx()))
            }
        }
        if (bubble > 0.01f) {
            val bx = (with(density) { 13.dp.toPx() } + (widthPx - with(density) { 26.dp.toPx() }) * shown).coerceIn(with(density) { 24.dp.toPx() }, widthPx - with(density) { 24.dp.toPx() })
            Box(
                Modifier.offset { IntOffset((bx - with(density) { 24.dp.toPx() }).roundToInt(), -with(density) { (30.dp * bubble).toPx() }.roundToInt()) }
                    .graphicsLayer { scaleX = bubble; scaleY = bubble; alpha = bubble; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) }
                    .clip(RoundedCornerShape(12.dp)).background(tint).padding(horizontal = 8.dp, vertical = 3.dp)
                    .let { it },
            ) {
                Text(describe(value), color = themeGlyphColor(tint, com.example.chat.ui.theme.LocalThemeConfig.current), fontSize = 12.sp, fontWeight = FontWeight.W700)
            }
        }
    }
}

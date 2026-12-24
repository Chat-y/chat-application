package com.example.chat.ui.kit

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** Fill strength when nothing behind the glass can be sampled, so text on it stays readable. */
private const val UNSAMPLED_ALPHA = 0.82f

/**
 * Draws [backdrop] and lets every [liquidGlass] inside [content] see through to it.
 *
 * The backdrop is recorded once into a layer and replayed by reference, so an unchanged backdrop
 * costs nothing extra per frame. Glass must live in [content], never in [backdrop]: a layer cannot
 * sample itself. Glass laid over other glass sees the backdrop, not the glass below it.
 */
@Composable
fun LiquidGlassScene(
    modifier: Modifier = Modifier,
    /** False draws the backdrop directly, for screens that only sometimes hold glass. */
    sampled: Boolean = true,
    backdrop: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val layer = rememberGraphicsLayer()
    val scene = remember(layer) { ChatyBackdropState(layer) }
    Box(modifier.onGloballyPositioned { scene.hostOrigin = it.positionInWindow() }) {
        Box(
            Modifier.matchParentSize().then(
                if (sampled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.drawWithContent {
                    scene.layer.record { this@drawWithContent.drawContent() }
                    drawLayer(scene.layer)
                } else Modifier,
            ),
            content = backdrop,
        )
        CompositionLocalProvider(LocalChatyBackdrop provides scene) { content() }
    }
}

/**
 * A pane of glass in [shape], tinted by [tint]. Clips its content to the shape.
 *
 * What is drawn:
 * - Android 13+ (API 33) inside a [LiquidGlassScene]: the real backdrop pixels are sampled, lightly
 *   softened, and bent by an AGSL lens near the rim, with a directional highlight along the edge.
 * - Android 12 (API 31-32) inside a scene: the backdrop is blurred, tinted and given a lit edge.
 *   There is no bending, because runtime shaders do not exist there.
 * - Below API 31, or with no scene around it: a stronger flat tint and a lit edge.
 *
 * [pressed] is 0 at rest and 1 when held. It deepens the bend and walks the highlight round the rim.
 * It is read while drawing, so nothing recomposes and nothing runs while the value is still.
 *
 * Limits:
 * - Only content drawn by the scene's backdrop can be refracted. A video surface sits in its own
 *   window layer and cannot be sampled, so over live video provide no scene and use the flat tint.
 * - [tint] decides readability. Its alpha should be about 0.35 or more under text; the glass does
 *   not measure what is behind it.
 * - Corner bending follows the shape's top start radius, so mixed corners bend evenly but clip right.
 */
@Composable
fun Modifier.liquidGlass(shape: Shape, tint: Color, pressed: () -> Float = { 0f }): Modifier {
    val scene = LocalChatyBackdrop.current
    val lens = rememberGraphicsLayer()
    val program = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LiquidGlassProgram.createOrNull() else null
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val samples = scene != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val body = if (samples) tint else tint.copy(alpha = max(tint.alpha, UNSAMPLED_ALPHA))
    return this
        .onGloballyPositioned { origin = it.positionInWindow() }
        .clip(shape)
        .drawBehind {
            if (size.minDimension < 1f) return@drawBehind
            val press = pressed().coerceIn(0f, 1f)
            val outline = shape.createOutline(size, layoutDirection, this)
            if (scene != null && program != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val soft = 5.dp.toPx()
                val depth = min(18.dp.toPx(), size.minDimension * 0.42f)
                val margin = 3f * soft + depth
                lens.renderEffect = program.effect(size, outline.cornerRadius(size), margin, depth, soft, press, body)
                drawScene(lens, scene, origin, margin)
            } else {
                if (scene != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val soft = 14.dp.toPx()
                    lens.renderEffect = BlurEffect(soft, soft, TileMode.Clamp)
                    drawScene(lens, scene, origin, 3f * soft)
                }
                drawRect(body)
                drawEdgeLight(outline, press)
            }
        }
}

private fun Outline.cornerRadius(size: Size): Float = when (this) {
    is Outline.Rounded -> roundRect.topLeftCornerRadius.x
    is Outline.Rectangle -> 0f
    is Outline.Generic -> size.minDimension / 2f
}.coerceIn(0f, size.minDimension / 2f)

/** Replays the part of the backdrop under this element, with a [margin] of real neighbours round it. */
private fun DrawScope.drawScene(lens: GraphicsLayer, scene: ChatyBackdropState, origin: Offset, margin: Float) {
    val at = origin - scene.hostOrigin
    lens.record(size = IntSize((size.width + 2 * margin).toInt(), (size.height + 2 * margin).toInt())) {
        translate(margin - at.x, margin - at.y) { drawLayer(scene.layer) }
    }
    translate(-margin, -margin) { drawLayer(lens) }
}

/** Light from the upper left, a weaker return on the far edge. Pressing moves it along the rim. */
private fun DrawScope.drawEdgeLight(outline: Outline, press: Float) {
    val slide = size.width * 0.5f * press
    drawOutline(
        outline,
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.55f), 0.4f to Color.White.copy(alpha = 0.06f), 1f to Color.White.copy(alpha = 0.24f),
            start = Offset(slide, 0f), end = Offset(size.width, size.height),
        ),
        style = Stroke(2.dp.toPx()),
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LiquidGlassProgram private constructor(private val shader: RuntimeShader) {
    fun effect(
        size: Size, corner: Float, margin: Float, depth: Float, soft: Float, press: Float, tint: Color,
    ): RenderEffect {
        shader.setFloatUniform("paneSize", size.width, size.height)
        shader.setFloatUniform("corner", corner)
        shader.setFloatUniform("margin", margin)
        shader.setFloatUniform("depth", max(depth, 1f))
        shader.setFloatUniform("press", press)
        shader.setColorUniform("tint", tint.toArgb())
        val bend = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        val soften = android.graphics.RenderEffect.createBlurEffect(soft, soft, Shader.TileMode.CLAMP)
        return android.graphics.RenderEffect.createChainEffect(bend, soften).asComposeRenderEffect()
    }

    companion object {
        /** Null when a driver refuses the program; the blurred path is used instead. */
        fun createOrNull(): LiquidGlassProgram? =
            runCatching { LiquidGlassProgram(RuntimeShader(LENS)) }.getOrNull()

        private const val LENS = """
uniform shader content;
uniform float2 paneSize;
uniform float corner;
uniform float margin;
uniform float depth;
uniform float press;
layout(color) uniform half4 tint;

float pane(float2 p) {
    float2 q = abs(p) - paneSize * 0.5 + corner;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - corner;
}

half4 main(float2 xy) {
    float2 p = xy - float2(margin) - paneSize * 0.5;
    float d = pane(p);
    if (d > 1.0) { return half4(0.0); }
    float2 slope = float2(
        pane(p + float2(1.0, 0.0)) - pane(p - float2(1.0, 0.0)),
        pane(p + float2(0.0, 1.0)) - pane(p - float2(0.0, 1.0)));
    float2 n = slope / max(length(slope), 0.001);
    float rim = clamp(1.0 + d / depth, 0.0, 1.0);
    float bend = rim * rim * depth * (0.85 + 0.55 * press);
    half3 c;
    c.r = content.eval(xy - n * bend * 1.06).r;
    c.g = content.eval(xy - n * bend).g;
    c.b = content.eval(xy - n * bend * 0.94).b;
    c = mix(c, tint.rgb, tint.a);
    float turn = -2.2 + 1.5 * press;
    float2 light = float2(cos(turn), sin(turn));
    float edge = smoothstep(0.72, 1.0, rim);
    float lit = pow(max(dot(n, light), 0.0), 2.5);
    float back = pow(max(dot(n, -light), 0.0), 3.0);
    c += half3(edge * (0.42 * lit + 0.16 * back) + 0.05 * press);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    return half4(clamp(c, half3(0.0), half3(1.0)) * cover, cover);
}
"""
    }
}

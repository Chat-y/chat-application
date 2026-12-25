package com.example.chat.ui.kit.liquidglass

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.chat.ui.kit.ChatyBackdropState
import com.example.chat.ui.kit.LiquidGlassQuality
import com.example.chat.ui.kit.LocalChatyBackdrop
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * The universal Liquid Glass template. Every glass surface in Chaty is this modifier with a [preset]; nothing else
 * draws glass. Clips its content to [shape].
 *
 * The optical stack, bottom to top, all from [LiquidGlassTokens]:
 * 1. Backdrop sampling with light softening and a vibrancy boost (Hero and Surface tiers, inside a scene).
 * 2. Meniscus refraction: what is behind bends along the rim (AGSL, Android 13+).
 * 3. Chromatic dispersion along the curved rim only.
 * 4. A thin adaptive body tint ([tintOverride] may give it a semantic accent, never its optics).
 * 5. Fresnel: little reflection in the middle, rising toward the rim.
 * 6. Two rim highlights from the one shared key light: a crisp key rim and a soft bounce rim opposite.
 * 7. Ambient and contact shadows, an accent caustic under raised accent roles, and an inner cavity for inputs.
 * 8. A thin readability scrim under content.
 *
 * Below Android 13 the bend and dispersion are left out (Android 12 still softens what is behind); with no scene,
 * on the Inline tier, or in Performance quality nothing is sampled and the same layers are drawn over a stronger
 * tint. Reduced transparency (or the system's high-contrast text) makes the body nearly solid. Spacing, shadows and
 * tokens stay the same in every path.
 *
 * [interactive] adds the press response: a slight squeeze, the rim swelling and brightening, and a refraction ripple
 * from the touch point. It never consumes touches, so the caller's own click still works. [pressed] lets a caller
 * that already tracks a press drive the same response.
 */
@Composable
fun Modifier.liquidGlassSurface(
    preset: LiquidGlassPreset,
    shape: Shape,
    interactive: Boolean = false,
    tintOverride: Color? = null,
    pressed: (() -> Float)? = null,
): Modifier {
    val tokens = LocalLiquidGlassTokens.current
    val access = LocalLiquidGlassAccessibility.current
    val quality = LiquidGlassQuality.current
    val dark = tokens.isDark(com.example.chat.ui.theme.LocalThemeConfig.current.isDark)
    val accent = com.example.chat.ui.theme.LocalAppColors.current.primary
    val reduced = access.reducedTransparency || quality == LiquidGlassQuality.ReducedTransparency
    val samplingAllowed = preset.tier != LiquidGlassTier.Inline && quality.samples && !reduced
    val scene = LocalChatyBackdrop.current?.takeIf { samplingAllowed }
    val lens = rememberGraphicsLayer()
    val program = remember(quality) {
        if (quality == LiquidGlassQuality.High && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LiquidGlassLens.createOrNull() else null
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val samples = scene != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val body = liquidGlassBody(preset, tokens, dark, tintOverride, reduced, sampled = samples)

    // Press response, shared physics.
    val scope = rememberCoroutineScope()
    val press = remember { Animatable(0f) }
    val wave = remember { Animatable(1f) }
    var waveAt by remember { mutableStateOf(Offset.Unspecified) }
    val reduce = access.reduceMotion
    val pressNow: () -> Float = { max(press.value, pressed?.invoke() ?: 0f).coerceIn(0f, 1f) }

    val ambient = (preset.ambientDp * tokens.shadowDepth).dp
    val contact = (preset.contactDp * tokens.shadowDepth).dp
    val shadowColor = Color.Black
    var chain: Modifier = this
    if (interactive) chain = chain
        .graphicsLayer {
            val s = 1f - (1f - tokens.pressScale) * pressNow()
            scaleX = s; scaleY = s
        }
        .pointerInput(reduce) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                waveAt = down.position
                scope.launch { press.animateTo(1f, tokens.spring(reduce)) }
                if (!reduce) scope.launch {
                    wave.snapTo(0f)
                    wave.animateTo(1f, tween((tokens.shockwaveMillis / tokens.motionSpeed).toInt().coerceAtLeast(80)))
                }
                waitForUpOrCancellation()
                scope.launch { press.animateTo(0f, tokens.spring(reduce)) }
            }
        }
    if (preset.elevation >= LiquidGlassElevation.Raised && ambient.value > 0f) {
        chain = chain
            .shadow(ambient, shape, clip = false, ambientColor = shadowColor.copy(alpha = if (dark) 0.30f else 0.10f),
                spotColor = shadowColor.copy(alpha = if (dark) 0.34f else 0.12f))
            .shadow(contact, shape, clip = false, ambientColor = shadowColor.copy(alpha = if (dark) 0.26f else 0.10f),
                spotColor = shadowColor.copy(alpha = if (dark) 0.40f else 0.18f))
    }
    if (preset.caustic && !reduced) {
        val glow = if (tokens.causticTint != Color.Unspecified) tokens.causticTint else (tintOverride ?: accent)
        chain = chain.drawBehind {
            drawOval(Brush.radialGradient(
                listOf(glow.copy(alpha = 0.22f * tokens.globalIntensity.coerceIn(0f, 1.5f)), Color.Transparent),
                center = Offset(size.width / 2f, size.height * 1.02f), radius = size.width * 0.55f),
                topLeft = Offset(-size.width * 0.05f, size.height * 0.55f), size = Size(size.width * 1.1f, size.height * 0.7f))
        }
    }
    return chain
        .onGloballyPositioned { origin = it.positionInWindow() }
        .clip(shape)
        .drawBehind {
            if (size.minDimension < 1f) return@drawBehind
            val p = pressNow()
            val outline = shape.createOutline(size, layoutDirection, this)
            val meniscus = min(tokens.meniscusWidthDp.dp.toPx() * preset.meniscus * (1f + tokens.meniscusSwell * p), size.minDimension * 0.42f)
            val soft = preset.blurDp.dp.toPx() * tokens.blurScale
            if (scene != null && program != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val margin = 3f * soft + meniscus
                lens.renderEffect = program.effect(size, outline.cornerRadius(size), margin, meniscus, soft, p, body, tokens, preset)
                drawSampled(lens, scene, origin, margin)
            } else {
                if (scene != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && soft > 0f) {
                    val s = max(14.dp.toPx(), soft * 2f)
                    lens.renderEffect = BlurEffect(s, s, TileMode.Clamp)
                    drawSampled(lens, scene, origin, 3f * s)
                }
                drawRect(body)
                drawGlassOptics(outline, preset, tokens, dark, p, meniscus, reduced)
            }
            // Recessed roles sit inside the glass plane: a faint cavity shadow on the side facing the light.
            if (preset.elevation == LiquidGlassElevation.Recessed && !reduced) drawCavity(outline, tokens, dark)
            drawRect(if (dark) tokens.adaptiveScrimDark else tokens.adaptiveScrimLight)
            val w = wave.value
            if (interactive && w < 1f && waveAt != Offset.Unspecified) {
                val fade = (1f - w)
                val r = size.maxDimension * (0.15f + 0.9f * w)
                drawCircle(tokens.primaryRimColor.copy(alpha = 0.22f * fade * fade * tokens.specularOpacity), r, waveAt, style = Stroke(2.5.dp.toPx() * (1f + fade)))
                drawCircle(tokens.primaryRimColor.copy(alpha = 0.06f * fade), r * 0.9f, waveAt)
            }
        }
}

/** The body colour of a preset, honouring the tint knobs, the light or dark page and reduced transparency. */
fun liquidGlassBody(
    preset: LiquidGlassPreset, tokens: LiquidGlassTokens, dark: Boolean, tintOverride: Color?, reduced: Boolean, sampled: Boolean,
): Color {
    val base = tintOverride ?: if (dark) tokens.tintDark else tokens.tintLight
    val alpha = (if (dark) preset.bodyDark else preset.bodyLight) * tokens.tintStrength /
        tokens.globalIntensity.coerceIn(0.25f, 2f).let { if (it > 1f) it else 1f }
    val a = when {
        reduced -> 0.96f
        // With nothing behind to sample, a hero bar needs more body or text on it gets hard to read.
        !sampled && preset.tier != LiquidGlassTier.Inline -> max(alpha, 0.72f)
        else -> alpha
    }
    return base.copy(alpha = a.coerceIn(0.04f, 1f))
}

/**
 * The same optical layers for surfaces drawn inside another draw block, such as message bubbles. Inline: samples
 * nothing, so long lists stay smooth.
 */
fun DrawScope.drawLiquidGlassInline(
    preset: LiquidGlassPreset, outline: Outline, tokens: LiquidGlassTokens, dark: Boolean, tint: Color?, reduced: Boolean,
) {
    drawOutline(outline, liquidGlassBody(preset, tokens, dark, tint, reduced, sampled = true))
    val meniscus = min(tokens.meniscusWidthDp.dp.toPx() * preset.meniscus, size.minDimension * 0.42f)
    drawGlassOptics(outline, preset, tokens, dark, 0f, meniscus, reduced)
}

/** Fresnel band and the two rim highlights, all from the one key light. */
private fun DrawScope.drawGlassOptics(
    outline: Outline, preset: LiquidGlassPreset, tokens: LiquidGlassTokens, dark: Boolean, press: Float, meniscus: Float, reduced: Boolean,
) {
    val spec = tokens.specularOpacity * preset.rim * (if (reduced) 0.45f else 1f) * (1f + 0.35f * press)
    val l = tokens.lightVector
    val c = Offset(size.width / 2f, size.height / 2f)
    val reach = Offset(l.x * size.width / 2f, l.y * size.height / 2f)
    val lit = c + reach
    val far = c - reach
    // Fresnel: little reflection in the middle, more toward the rim. A wide faint band, then a narrower brighter one.
    val f = (0.10f / (tokens.fresnelPower / 2.5f).coerceAtLeast(0.3f)) * spec * (if (dark) 0.7f else 1f)
    if (meniscus > 1f && !reduced) {
        drawOutline(outline, Color.White.copy(alpha = f * 0.5f), style = Stroke(meniscus * 1.6f))
        drawOutline(outline, Color.White.copy(alpha = f), style = Stroke(meniscus * 0.6f))
    }
    // A soft sheen from the lit side across the body.
    drawRect(Brush.linearGradient(
        0f to Color.White.copy(alpha = (if (dark) 0.07f else 0.14f) * spec), 0.5f to Color.Transparent, 1f to Color.Transparent,
        start = lit, end = far,
    ))
    // Key rim, crisp, facing the light; bounce rim, softer, on the far side.
    drawOutline(outline, brush = Brush.linearGradient(
        0f to tokens.primaryRimColor.copy(alpha = (0.62f * spec).coerceIn(0f, 1f)),
        0.42f to tokens.primaryRimColor.copy(alpha = 0.05f * spec),
        0.7f to Color.Transparent,
        1f to tokens.bounceRimColor.copy(alpha = (0.26f * spec).coerceIn(0f, 1f)),
        start = lit, end = far,
    ), style = Stroke(1.dp.toPx() * 1.4f))
}

/** Inputs and tracks sit inside the plane: a soft inner shadow on the side toward the light. */
private fun DrawScope.drawCavity(outline: Outline, tokens: LiquidGlassTokens, dark: Boolean) {
    val l = tokens.lightVector
    val c = Offset(size.width / 2f, size.height / 2f)
    val lit = c + Offset(l.x * size.width / 2f, l.y * size.height / 2f)
    drawOutline(outline, brush = Brush.linearGradient(
        0f to Color.Black.copy(alpha = if (dark) 0.32f else 0.12f), 0.35f to Color.Transparent,
        start = lit, end = c,
    ), style = Stroke(6.dp.toPx()))
}

private fun Outline.cornerRadius(size: Size): Float = when (this) {
    is Outline.Rounded -> roundRect.topLeftCornerRadius.x
    is Outline.Rectangle -> 0f
    is Outline.Generic -> size.minDimension / 2f
}.coerceIn(0f, size.minDimension / 2f)

/** Replays the part of the backdrop under this surface, with a [margin] of real neighbours round it. */
private fun DrawScope.drawSampled(lens: GraphicsLayer, scene: ChatyBackdropState, origin: Offset, margin: Float) {
    val at = origin - scene.hostOrigin
    lens.record(size = IntSize((size.width + 2 * margin).toInt(), (size.height + 2 * margin).toInt())) {
        translate(margin - at.x, margin - at.y) { drawLayer(scene.layer) }
    }
    translate(-margin, -margin) { drawLayer(lens) }
}

/** The AGSL lens: meniscus refraction, rim-only dispersion, vibrancy, tint, Fresnel and both rims in one pass. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class LiquidGlassLens private constructor(private val shader: RuntimeShader) {
    fun effect(
        size: Size, corner: Float, margin: Float, meniscus: Float, soft: Float, press: Float, tint: Color,
        tokens: LiquidGlassTokens, preset: LiquidGlassPreset,
    ): RenderEffect {
        val l = tokens.lightVector
        shader.setFloatUniform("paneSize", size.width, size.height)
        shader.setFloatUniform("corner", corner)
        shader.setFloatUniform("margin", margin)
        shader.setFloatUniform("depth", max(meniscus, 1f))
        shader.setFloatUniform("press", press)
        shader.setFloatUniform("lightDir", l.x, l.y)
        shader.setFloatUniform("refraction", tokens.refractionStrength * preset.refraction * tokens.globalIntensity)
        shader.setFloatUniform("dispersion", tokens.dispersionAmount)
        shader.setFloatUniform("fresnelPower", tokens.fresnelPower)
        shader.setFloatUniform("specular", tokens.specularOpacity * preset.rim)
        shader.setFloatUniform("vibrancy", tokens.vibrancyBoost)
        shader.setColorUniform("tint", tint.toArgb())
        val bend = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        if (soft <= 0.5f) return bend.asComposeRenderEffect()
        val soften = android.graphics.RenderEffect.createBlurEffect(soft, soft, Shader.TileMode.CLAMP)
        return android.graphics.RenderEffect.createChainEffect(bend, soften).asComposeRenderEffect()
    }

    companion object {
        /** Null when a driver refuses the program; the softened path is used instead. */
        fun createOrNull(): LiquidGlassLens? = runCatching { LiquidGlassLens(RuntimeShader(LENS)) }.getOrNull()

        private const val LENS = """
uniform shader content;
uniform float2 paneSize;
uniform float corner;
uniform float margin;
uniform float depth;
uniform float press;
uniform float2 lightDir;
uniform float refraction;
uniform float dispersion;
uniform float fresnelPower;
uniform float specular;
uniform float vibrancy;
layout(color) uniform half4 tint;

float pane(float2 p) {
    float2 q = abs(p) - paneSize * 0.5 + corner;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - corner;
}

half3 vivid(half3 c) {
    half l = dot(c, half3(0.2126, 0.7152, 0.0722));
    return mix(half3(l), c, half(vibrancy));
}

half4 main(float2 xy) {
    float2 p = xy - float2(margin) - paneSize * 0.5;
    float d = pane(p);
    if (d > 1.0) { return half4(0.0); }
    float2 slope = float2(
        pane(p + float2(1.0, 0.0)) - pane(p - float2(1.0, 0.0)),
        pane(p + float2(0.0, 1.0)) - pane(p - float2(0.0, 1.0)));
    float2 n = slope / max(length(slope), 0.001);
    // 0 in the flat middle, 1 at the very edge: the meniscus.
    float rim = clamp(1.0 + d / depth, 0.0, 1.0);
    float bend = rim * rim * depth * refraction * (0.85 + 0.55 * press);
    // Dispersion only where the rim curves, never across the flat interior.
    float split = dispersion * rim * rim;
    half3 c;
    c.r = content.eval(xy - n * bend * (1.0 + split)).r;
    c.g = content.eval(xy - n * bend).g;
    c.b = content.eval(xy - n * bend * (1.0 - split)).b;
    c = vivid(c);
    c = mix(c, tint.rgb, tint.a);
    // Fresnel: little reflection in the centre, rising toward grazing angles at the rim.
    float fres = pow(rim, fresnelPower) * 0.18 * specular;
    float key = pow(max(dot(n, lightDir), 0.0), 2.5);
    float bounce = pow(max(dot(n, -lightDir), 0.0), 3.0);
    float edge = smoothstep(0.72, 1.0, rim);
    c += half3(fres + edge * specular * (0.42 * key + 0.16 * bounce) + 0.05 * press);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    return half4(clamp(c, half3(0.0), half3(1.0)) * cover, cover);
}
"""
    }
}

/** Switch colours on glass, from the tokens. */
@Composable
fun liquidGlassSwitchColors(checkedTrack: Color): androidx.compose.material3.SwitchColors {
    val tokens = LocalLiquidGlassTokens.current
    val dark = tokens.isDark(com.example.chat.ui.theme.LocalThemeConfig.current.isDark)
    val offTrack = liquidGlassBody(LiquidGlassPreset.Track, tokens, dark, null, LocalLiquidGlassAccessibility.current.reducedTransparency, sampled = true)
    val border = tokens.primaryRimColor.copy(alpha = (if (dark) 0.28f else 0.7f) * tokens.specularOpacity.coerceIn(0f, 1.4f))
    return androidx.compose.material3.SwitchDefaults.colors(
        checkedThumbColor = tokens.tintLight, checkedTrackColor = checkedTrack.copy(alpha = 0.92f), checkedBorderColor = border,
        uncheckedThumbColor = tokens.tintLight.copy(alpha = if (dark) 0.9f else 1f), uncheckedTrackColor = offTrack, uncheckedBorderColor = border,
        disabledCheckedThumbColor = tokens.tintLight.copy(alpha = 0.6f), disabledCheckedTrackColor = checkedTrack.copy(alpha = 0.4f),
        disabledCheckedBorderColor = border, disabledUncheckedThumbColor = tokens.tintLight.copy(alpha = 0.6f),
        disabledUncheckedTrackColor = offTrack, disabledUncheckedBorderColor = border,
    )
}

/** Text colours readable on glass in the current mode. */
@Composable
fun liquidGlassText(secondary: Boolean = false): Color {
    val tokens = LocalLiquidGlassTokens.current
    val dark = tokens.isDark(com.example.chat.ui.theme.LocalThemeConfig.current.isDark)
    return when {
        secondary && dark -> tokens.textOnGlassSecondaryDark
        secondary -> tokens.textOnGlassSecondaryLight
        dark -> tokens.textOnGlassPrimaryDark
        else -> tokens.textOnGlassPrimaryLight
    }
}

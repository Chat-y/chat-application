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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.chat.ui.kit.liquidglass.liquidGlassSurface
import kotlin.math.max
import kotlin.math.min

/** Fill strength when nothing behind the glass can be sampled, so text on it stays readable. */
private const val UNSAMPLED_ALPHA = 0.82f

/** Fill strength for Reduced transparency: nearly solid, so nothing behind competes with text. */
private const val REDUCED_ALPHA = 0.96f

/**
 * How much work Liquid Glass does. High bends and blurs what is behind (Android 13+), Balanced only blurs
 * (Android 12+), Performance draws a flat tint and samples nothing, Reduced transparency draws a nearly solid
 * surface. The saved value lives under its own key; no other preference changes.
 */
enum class LiquidGlassQuality(val label: String, val detail: String) {
    High("High", "Bends and blurs what is behind the glass."),
    Balanced("Balanced", "Blurs what is behind, without bending it."),
    Performance("Performance", "A flat tint. Uses the least battery."),
    ReducedTransparency("Reduced transparency", "Nearly solid, for easier reading."),
    ;

    val samples: Boolean get() = this == High || this == Balanced

    companion object {
        private const val KEY = "liquid_glass_quality"
        var current by mutableStateOf(High)
            private set

        fun load(context: android.content.Context) {
            val saved = context.getSharedPreferences("chaty_prefs", android.content.Context.MODE_PRIVATE).getString(KEY, null)
            current = entries.firstOrNull { it.name == saved } ?: High
        }

        fun set(context: android.content.Context, value: LiquidGlassQuality) {
            current = value
            context.getSharedPreferences("chaty_prefs", android.content.Context.MODE_PRIVATE).edit().putString(KEY, value.name).apply()
        }
    }
}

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
    // Performance and Reduced transparency never sample, so the backdrop is not recorded at all.
    val recording = sampled && LiquidGlassQuality.current.samples
    Box(modifier.onGloballyPositioned { scene.hostOrigin = it.positionInWindow() }) {
        Box(
            Modifier.matchParentSize().then(
                if (recording && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.drawWithContent {
                    scene.layer.record { this@drawWithContent.drawContent() }
                    drawLayer(scene.layer)
                } else Modifier,
            ),
            content = backdrop,
        )
        CompositionLocalProvider(LocalChatyBackdrop provides scene.takeIf { recording }) { content() }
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
@Deprecated("Use liquidGlassSurface with a role preset; all glass math lives in ui/kit/liquidglass.")
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    tint: Color,
    @Suppress("UNUSED_PARAMETER") blur: Dp = 5.dp,
    pressed: () -> Float = { 0f },
): Modifier = liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.Card, shape, tintOverride = tint.copy(alpha = 1f), pressed = pressed)

/** True while the Liquid Glass Home style is chosen: every surface in the app turns to glass. */
@Composable
fun chatyGlassOn(): Boolean = CHATY_APP_WIDE_GLASS &&
    com.example.chat.ui.theme.LocalChatyForm.current.id == com.example.chat.ui.theme.ChatyFormId.Glass

/** App-wide glass (chat header, composer, bubbles, settings tiles, switches, choice tiles, app bar) shows only once
 * the person picks the Liquid Glass Home style or theme themselves. Out of the box the app keeps Chaty's own look,
 * and only the call screen defaults to Liquid Glass. */
const val CHATY_APP_WIDE_GLASS = true

/**
 * Frosted glass for surfaces that sit in the page itself and so cannot see through to a scene, such as
 * message bubbles, settings tiles and selectors: a see-through fill, a soft sheen from the top and a
 * lit rim. It samples nothing, so it costs no more than a plain fill. Reduced transparency makes it
 * nearly solid.
 */
@Deprecated("Use liquidGlassSurface with an Inline preset such as ListSurface or Pill.")
@Composable
fun Modifier.chatyFrost(shape: Shape, tint: Color, pressed: () -> Float = { 0f }): Modifier =
    liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.ListSurface, shape, tintOverride = tint.copy(alpha = 1f), pressed = pressed)

/**
 * The soft colour wash behind glass pages, so the glass has light to bend. Two blurred pools of the
 * accent over the page colour; nothing moves and nothing is sampled.
 */
fun Modifier.chatyGlassWash(page: Color, accent: Color, dark: Boolean): Modifier = this.drawBehind {
    drawRect(page)
    val a = if (dark) 0.30f else 0.20f
    drawRect(Brush.radialGradient(listOf(accent.copy(alpha = a), Color.Transparent),
        center = Offset(size.width * 0.08f, size.height * 0.12f), radius = size.maxDimension * 0.55f))
    drawRect(Brush.radialGradient(listOf(accent.copy(alpha = a * 0.7f), Color.Transparent),
        center = Offset(size.width * 0.95f, size.height * 0.78f), radius = size.maxDimension * 0.6f))
}

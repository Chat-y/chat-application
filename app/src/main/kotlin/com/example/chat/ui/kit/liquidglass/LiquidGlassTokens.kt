package com.example.chat.ui.kit.liquidglass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin

/*
 * THE ONE PLACE TO TUNE CHATY'S LIQUID GLASS.
 *
 * Every glass surface in the app (dock, header, composer, bubbles, settings tiles, pickers, switches, call controls,
 * answer sliders, sheets) is drawn by LiquidGlassSurface from these tokens and the role presets below. No screen
 * or component carries its own blur, opacity, rim, shadow or spring. Change a value in [LiquidGlassTokens] (or in
 * [LiquidGlassDefaults.tokens]) and every surface follows.
 *
 * Glass is applied app-wide only while the person has picked the Liquid Glass Home style (see chatyGlassOn), and on
 * the Chaty default call screen. Nothing here turns it on by itself.
 */

/** Light or dark glass, or follow the app's theme. */
enum class LiquidGlassSurfaceMode { Light, Dark, Auto }

/** How far a surface sits from the page. Drives shadows, the caustic glow and the inner cavity of inputs. */
enum class LiquidGlassElevation { Recessed, Flat, Raised, Floating, Overlay }

/**
 * How much optical work a surface gets. Hero and Surface sample and bend what is behind them where the device can
 * (Android 13+ inside a scene). Inline never samples, so long lists of bubbles and rows scroll at full frame rate.
 */
enum class LiquidGlassTier { Hero, Surface, Inline }

@Immutable
data class LiquidGlassTokens(
    // ---- Master knobs: each one rescales every surface at once. ----
    /** Overall strength of the glass look, 0 (nearly plain) to about 1.5 (very glassy). */
    val globalIntensity: Float = 1f,
    /** How far the meniscus bends what is behind it. */
    val refractionStrength: Float = 1f,
    /** Width of the curved rim (the meniscus), in dp. */
    val meniscusWidthDp: Float = 18f,
    /** Red and blue split along the curved rim only, as a share of the bend. Keep it small. */
    val dispersionAmount: Float = 0.06f,
    /** Multiplies every preset's backdrop softening. */
    val blurScale: Float = 1f,
    /** Saturation boost of what shows through, so the glass stays luminous instead of grey. */
    val vibrancyBoost: Float = 1.35f,
    /** Multiplies every preset's body tint. */
    val tintStrength: Float = 1f,
    /** Multiplies the rim highlights. */
    val specularOpacity: Float = 1f,
    /** How sharply reflection rises toward the rim (Fresnel falloff). */
    val fresnelPower: Float = 2.5f,
    /** The one key light every surface shares, in degrees. 135 is the upper left. */
    val lightAngleDeg: Float = 135f,
    /** Multiplies every shadow. */
    val shadowDepth: Float = 1f,
    /** Multiplies every spring's speed. */
    val motionSpeed: Float = 1f,
    val surfaceMode: LiquidGlassSurfaceMode = LiquidGlassSurfaceMode.Auto,

    // ---- Surface semantic tokens. ----
    /** The glass body over a light page and over a dark page. */
    val tintLight: Color = Color(0xFFFFFFFF),
    val tintDark: Color = Color(0xFF20242C),
    /** A thin readability layer under text, never enough to hide what is behind. */
    val adaptiveScrimLight: Color = Color(0x14FFFFFF),
    val adaptiveScrimDark: Color = Color(0x1F000000),
    /** The crisp rim facing the light, and the softer return on the far side. */
    val primaryRimColor: Color = Color(0xFFFFFFFF),
    val bounceRimColor: Color = Color(0xFFFFFFFF),
    /** Glow under raised accent surfaces. Unspecified uses the theme accent. */
    val causticTint: Color = Color.Unspecified,
    val dividerAlpha: Float = 0.08f,
    val textOnGlassPrimaryLight: Color = Color(0xFF111418),
    val textOnGlassPrimaryDark: Color = Color(0xFFF5F7FA),
    val textOnGlassSecondaryLight: Color = Color(0xB3111418),
    val textOnGlassSecondaryDark: Color = Color(0xB3F5F7FA),

    // ---- Motion tokens. ----
    val springStiffness: Float = 420f,
    val springDamping: Float = 0.8f,
    val springMass: Float = 1f,
    /** Scale while pressed. */
    val pressScale: Float = 0.97f,
    /** How much the rim swells (bends more) while pressed. */
    val meniscusSwell: Float = 0.35f,
    /** The refraction ripple from the touch point. */
    val shockwaveMillis: Int = 520,
    val shockwaveDecay: Float = 2.2f,
) {
    /** Direction toward the key light in screen space (y grows downward). */
    val lightVector: Offset get() {
        val r = Math.toRadians(lightAngleDeg.toDouble())
        return Offset(cos(r).toFloat(), -sin(r).toFloat())
    }

    fun isDark(themeDark: Boolean): Boolean = when (surfaceMode) {
        LiquidGlassSurfaceMode.Light -> false
        LiquidGlassSurfaceMode.Dark -> true
        LiquidGlassSurfaceMode.Auto -> themeDark
    }

    /** For the developer tuning panel. */
    fun toJson(): String = buildString {
        append("{\n")
        listOf(
            "globalIntensity" to globalIntensity, "refractionStrength" to refractionStrength, "meniscusWidthDp" to meniscusWidthDp,
            "dispersionAmount" to dispersionAmount, "blurScale" to blurScale, "vibrancyBoost" to vibrancyBoost,
            "tintStrength" to tintStrength, "specularOpacity" to specularOpacity, "fresnelPower" to fresnelPower,
            "lightAngleDeg" to lightAngleDeg, "shadowDepth" to shadowDepth, "motionSpeed" to motionSpeed,
        ).forEachIndexed { i, (k, v) -> append("  \"").append(k).append("\": ").append(v).append(if (i < 11) ",\n" else "\n") }
        append("}")
    }
}

/**
 * One role in the app. Every preset is the same material at a different thickness and height, built only from the
 * tokens: body alpha, softening, rim depth, refraction and shadow are multipliers of the master knobs.
 */
enum class LiquidGlassPreset(
    val elevation: LiquidGlassElevation,
    val tier: LiquidGlassTier,
    /** Body alpha over a light page and over a dark page, before tintStrength. */
    val bodyLight: Float,
    val bodyDark: Float,
    /** Backdrop softening in dp, before blurScale. */
    val blurDp: Float,
    /** Meniscus depth as a share of meniscusWidthDp. */
    val meniscus: Float,
    /** Refraction as a share of refractionStrength. */
    val refraction: Float,
    /** Rim highlight as a share of specularOpacity. */
    val rim: Float,
    /** Shadow elevations in dp, before shadowDepth. */
    val ambientDp: Float,
    val contactDp: Float,
    /** Draws a soft accent glow under the surface. */
    val caustic: Boolean,
) {
    Dock(LiquidGlassElevation.Floating, LiquidGlassTier.Hero, 0.42f, 0.38f, 9f, 1.0f, 1.0f, 1.0f, 18f, 4f, true),
    Sheet(LiquidGlassElevation.Overlay, LiquidGlassTier.Hero, 0.62f, 0.58f, 14f, 0.8f, 0.8f, 0.9f, 28f, 6f, false),
    Overlay(LiquidGlassElevation.Overlay, LiquidGlassTier.Hero, 0.66f, 0.62f, 14f, 0.7f, 0.7f, 0.9f, 24f, 6f, false),
    ButtonPrimary(LiquidGlassElevation.Raised, LiquidGlassTier.Hero, 0.30f, 0.26f, 5f, 1.1f, 1.15f, 1.1f, 10f, 3f, true),
    ButtonIcon(LiquidGlassElevation.Raised, LiquidGlassTier.Hero, 0.26f, 0.22f, 5f, 1.0f, 1.1f, 1.0f, 8f, 2f, false),
    HeaderBar(LiquidGlassElevation.Floating, LiquidGlassTier.Surface, 0.50f, 0.44f, 8f, 0.7f, 0.8f, 0.8f, 10f, 2f, false),
    Badge(LiquidGlassElevation.Floating, LiquidGlassTier.Inline, 0.86f, 0.80f, 0f, 0.4f, 0f, 0.8f, 3f, 1f, true),
    Pill(LiquidGlassElevation.Raised, LiquidGlassTier.Inline, 0.55f, 0.36f, 0f, 0.5f, 0f, 0.9f, 4f, 1f, false),
    Input(LiquidGlassElevation.Recessed, LiquidGlassTier.Surface, 0.45f, 0.40f, 8f, 0.6f, 0.6f, 0.6f, 0f, 0f, false),
    Card(LiquidGlassElevation.Raised, LiquidGlassTier.Surface, 0.58f, 0.50f, 8f, 0.6f, 0.6f, 0.8f, 8f, 2f, false),
    ListSurface(LiquidGlassElevation.Flat, LiquidGlassTier.Inline, 0.62f, 0.46f, 0f, 0.4f, 0f, 0.6f, 0f, 0f, false),
    BubbleIncoming(LiquidGlassElevation.Flat, LiquidGlassTier.Inline, 0.66f, 0.50f, 0f, 0.4f, 0f, 0.7f, 0f, 0f, false),
    BubbleOutgoing(LiquidGlassElevation.Raised, LiquidGlassTier.Inline, 0.86f, 0.80f, 0f, 0.4f, 0f, 0.8f, 2f, 1f, true),
    Ring(LiquidGlassElevation.Raised, LiquidGlassTier.Inline, 0.20f, 0.18f, 0f, 0.3f, 0f, 1.2f, 0f, 0f, false),
    /** The thin track an answer slider or a switch runs in. */
    Track(LiquidGlassElevation.Recessed, LiquidGlassTier.Surface, 0.38f, 0.32f, 6f, 0.5f, 0.7f, 0.7f, 0f, 0f, false),
}

/** Accessibility state the glass honours. Reduced transparency makes every surface nearly solid. */
@Immutable
data class LiquidGlassAccessibility(
    val reduceMotion: Boolean = false,
    val reducedTransparency: Boolean = false,
    val highContrast: Boolean = false,
)

/** Shared defaults, plus a live copy that the developer tuning panel can change while the app runs. */
object LiquidGlassDefaults {
    val tokens = LiquidGlassTokens()

    /** Starts as [tokens]. Only the developer tuning panel writes it; everyone else reads. */
    var live by mutableStateOf(tokens)
}

val LocalLiquidGlassTokens = staticCompositionLocalOf { LiquidGlassDefaults.tokens }
val LocalLiquidGlassAccessibility = staticCompositionLocalOf { LiquidGlassAccessibility() }

/**
 * Pushes the tokens and the person's accessibility settings down the whole app. Wraps the app root and the call
 * screens.
 */
@Composable
fun LiquidGlassProvider(
    tokens: LiquidGlassTokens = LiquidGlassDefaults.live,
    content: @Composable () -> Unit,
) {
    val reduce = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val reducedTransparency = com.example.chat.ui.kit.LiquidGlassQuality.current == com.example.chat.ui.kit.LiquidGlassQuality.ReducedTransparency
    val highContrast = rememberHighContrastText()
    CompositionLocalProvider(
        LocalLiquidGlassTokens provides tokens,
        LocalLiquidGlassAccessibility provides LiquidGlassAccessibility(reduce, reducedTransparency || highContrast, highContrast),
        content = content,
    )
}

@Composable
private fun rememberHighContrastText(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(context) {
        runCatching {
            android.provider.Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
        }.getOrDefault(false)
    }
}

/** The shared spring every glass surface moves with, from the motion tokens. */
fun <T> LiquidGlassTokens.spring(reduce: Boolean): androidx.compose.animation.core.AnimationSpec<T> =
    if (reduce) androidx.compose.animation.core.snap()
    else androidx.compose.animation.core.spring(dampingRatio = springDamping, stiffness = (springStiffness * motionSpeed / springMass).coerceAtLeast(50f))

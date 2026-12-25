package com.example.chat.ui.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.example.chat.ui.calls.bundles.CallBundleId
import com.example.chat.ui.calls.bundles.CallBundleRegistry
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.theme.AppColors
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalThemeConfig
import com.example.chat.ui.theme.chatyAvatarToneOrNull

/** Who is on the other end. [photoUrl] is null when they have no photo or it is hidden. */
@Immutable
data class CallPerson(
    val name: String,
    val initials: String,
    val colorHex: String? = null,
    val photoUrl: String? = null,
)

/**
 * [reduce] follows the system setting. [still] freezes a miniature: no loops, no timers.
 * [ownsWindow] is false for previews, which must not restyle the status bar of the page around them.
 */
internal class CallMotion(val reduce: Boolean, val still: Boolean = false, val ownsWindow: Boolean = true) {
    val loops: Boolean get() = !reduce && !still
}

internal val LocalCallMotion = compositionLocalOf<CallMotion?> { null }

@Composable
internal fun callMotion(): CallMotion {
    LocalCallMotion.current?.let { return it }
    val reduce = rememberChatyReduceMotion()
    return remember(reduce) { CallMotion(reduce) }
}

/** Every colour a call screen draws with. Inks are picked by measured contrast, never assumed. */
@Immutable
internal data class CallPalette(
    val top: Color,
    val bottom: Color,
    val ink: Color,
    val inkSoft: Color,
    /** Resting control and its glyph, then the inverted pair for a control that is on. */
    val control: Color,
    val controlOn: Color,
    val controlOnInk: Color,
    val panel: Color,
    val track: Color,
    val accent: Color,
    val onAccent: Color,
    val accept: Color,
    val onAccept: Color,
    val decline: Color,
    val onDecline: Color,
) {
    val dark: Boolean get() = bottom.luminance() < 0.3f
}

private val Night = Color(0xFF07090C)
private val Paper = Color(0xFFFFFFFF)

internal fun callContrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}

/** White where it reads, dark where it does not. */
internal fun callInkOn(fill: Color): Color = if (callContrast(Paper, fill) >= 3.2f) Paper else Night

private fun inkFor(a: Color, b: Color): Color {
    val light = minOf(callContrast(Paper, a), callContrast(Paper, b))
    val dark = minOf(callContrast(Night, a), callContrast(Night, b))
    return if (light >= dark) Paper else Night
}

/** Darkens [color] just enough for white text. */
private fun deepen(color: Color, ratio: Float): Color {
    var amount = 0f
    var out = color.copy(alpha = 1f)
    while (callContrast(Paper, out) < ratio && amount < 1f) {
        amount += 0.05f
        out = lerp(color.copy(alpha = 1f), Night, amount.coerceAtMost(1f))
    }
    return out
}

private fun paletteOf(top: Color, bottom: Color, accent: Color, colors: AppColors): CallPalette {
    val ink = inkFor(top, bottom)
    val dark = ink == Paper
    val soft = lerp(ink, bottom, 0.28f)
    val controlOnInk = if (dark) Night else Paper
    val lifted = ink.copy(alpha = if (dark) 0.09f else 0.05f).compositeOver(bottom)
    // A red or green button that would sink into the backdrop becomes an ink button with a coloured glyph.
    val declineSinks = callContrast(colors.error, bottom) < 1.5f
    val acceptSinks = callContrast(colors.success, bottom) < 1.5f
    return CallPalette(
        top = top,
        bottom = bottom,
        ink = ink,
        inkSoft = if (callContrast(soft, top) >= 4.5f && callContrast(soft, bottom) >= 4.5f) soft else ink,
        control = ink.copy(alpha = if (dark) 0.16f else 0.09f),
        controlOn = ink,
        controlOnInk = controlOnInk,
        // A plate lifts towards the ink; where that would cost contrast it sinks away from it instead.
        panel = if (callContrast(ink, lifted) >= 4.5f) lifted else controlOnInk.copy(alpha = 0.16f).compositeOver(bottom),
        track = ink.copy(alpha = if (dark) 0.18f else 0.11f),
        accent = accent,
        onAccent = callInkOn(accent),
        accept = if (acceptSinks) ink else colors.success,
        onAccept = if (acceptSinks) colors.success else callInkOn(colors.success),
        decline = if (declineSinks) ink else colors.error,
        onDecline = if (declineSinks) colors.error else callInkOn(colors.error),
    )
}

/** Over a camera picture: always dark with white ink, whatever the theme. */
internal fun callVideoPalette(colors: AppColors): CallPalette = paletteOf(Night, Night, colors.accent, colors)

/**
 * [tone] is the person's own colour. It tints the backdrop, and the palette then checks contrast
 * against the tinted result. Designs that are dark by nature stay dark in a light theme.
 */
internal fun callPalette(bundle: CallBundleId, colors: AppColors, tone: Color): CallPalette {
    val base = colors.background
    val darkTheme = base.luminance() < 0.3f
    return when (bundle) {
        CallBundleId.APPLE_IOS -> paletteOf(lerp(base, tone, if (darkTheme) 0.42f else 0.5f), base, colors.accent, colors)
        // Immersive looked the same as Chaty default (both the caller's colour, deepened). It now runs from the
        // theme's own colour into night, so the two read apart at a glance (owner, 2026-12-25).
        CallBundleId.CHATY_DEFAULT -> paletteOf(deepen(colors.accent, 4.5f), lerp(deepen(colors.accent, 7f), Night, 0.9f), lerp(tone, Color.White, 0.35f), colors)
        CallBundleId.SAMSUNG_ONE_UI -> paletteOf(base, lerp(base, tone, if (darkTheme) 0.3f else 0.4f), colors.accent, colors)
        // Set apart from Compact's plain page: a soft wash of the theme colour, stronger at the top.
        CallBundleId.GOOGLE_PHONE_LATEST -> paletteOf(lerp(base, colors.accent, if (darkTheme) 0.28f else 0.20f), lerp(base, colors.accent, 0.05f), colors.accent, colors)
        CallBundleId.GOOGLE_PHONE_CLASSIC -> paletteOf(colors.accent, colors.accent, base, colors)
        // The caller's colour into the theme's own, both deep enough for white words.
        CallBundleId.VIVO_IQOO -> paletteOf(deepen(tone, 5.5f), deepen(colors.accent, 7f), colors.accent, colors)
        CallBundleId.AZURE_RING_VERTICAL -> CallBundleRegistry.AzureRingVerticalTokens.let {
            paletteOf(it.cardBackground, it.surfaceBackground, it.primaryAccent, colors)
        }
        CallBundleId.MONO_CHEVRON_DARK -> paletteOf(Night, Night, Paper, colors)
        CallBundleId.NEXTCLOUD_TALK -> paletteOf(base, base, colors.accent, colors)
        CallBundleId.LIQUID_GLASS -> paletteOf(deepen(tone, 5.5f), lerp(tone, Night, 0.72f), colors.accent, colors)
    }
}

internal fun callPersonTone(person: CallPerson, dark: Boolean): Color {
    val saved = parseCallAvatarColor(person.colorHex)
    return chatyAvatarToneOrNull(saved, person.initials, dark)?.container ?: saved
}

@Composable
internal fun rememberCallPalette(bundle: CallBundleId, person: CallPerson): CallPalette {
    val colors = LocalAppColors.current
    val dark = LocalThemeConfig.current.isDark
    return remember(bundle, colors, person.initials, person.colorHex, dark) {
        callPalette(bundle, colors, callPersonTone(person, dark))
    }
}

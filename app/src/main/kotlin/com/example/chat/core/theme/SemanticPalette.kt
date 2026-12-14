package com.example.chat.core.theme

/**
 * WCAG contrast arithmetic and the two ways a role is made compliant.
 *
 * Every colour role that the UI draws as text or as a control outline has a contrast requirement,
 * and the app's theme engine lets a user change both the foreground and the surface, so a fixed
 * alpha (0.65, 0.70, 0.80) cannot be compliant across 23 presets and any user-made theme. These two
 * functions replace the fixed alphas:
 *
 *  - [readableBlend] keeps the colour and raises its alpha only as far as it must, which is the right
 *    move for a de-emphasised role: the hue stays, the contrast becomes legal.
 *  - [ensureRatio] moves a colour toward black or white, whichever needs the smaller change, for
 *    roles that must stay solid (a success label, a danger label, an input outline).
 *
 * Pure Kotlin over 32-bit ARGB longs, no Compose types, so the whole preset set can be checked in a
 * JVM test without a device. [argbLuminance] is the Flutter-compatible luminance the theme engine
 * already uses for [ThemeConfig.onAccentColor].
 */
object ContrastRules {

    /** WCAG 2.x text minimum for normal-size text. */
    const val TEXT_TARGET = 4.5

    /** WCAG 2.x minimum for non-text UI (icon glyphs, control outlines, indicators). */
    const val NON_TEXT_TARGET = 3.0

    /** Contrast ratio of two opaque colours, from 1.0 to 21.0. */
    fun ratio(a: Long, b: Long): Double {
        val la = argbLuminance(a)
        val lb = argbLuminance(b)
        val hi = if (la >= lb) la else lb
        val lo = if (la >= lb) lb else la
        return (hi + 0.05) / (lo + 0.05)
    }

    /** [fg] drawn at [alpha] over [bg], composited to an opaque colour. */
    fun blend(fg: Long, bg: Long, alpha: Double): Long {
        val a = alpha.coerceIn(0.0, 1.0)
        fun channel(shift: Int): Long {
            val f = ((fg shr shift) and 0xFF).toDouble()
            val b = ((bg shr shift) and 0xFF).toDouble()
            return Math.round(f * a + b * (1.0 - a))
        }
        return (0xFFL shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /**
     * [fg] over [bg] at the lowest alpha that clears [target].
     *
     * Returns [fg] unchanged when it already clears the target, and the solid [fg] when even full
     * alpha cannot (which means the caller chose a foreground too close to its surface; the contrast
     * test in the suite is what catches that, not this function).
     */
    fun readableBlend(fg: Long, bg: Long, target: Double = TEXT_TARGET): Long {
        if (ratio(fg, bg) >= target) return fg
        var alpha = 0.05
        while (alpha <= 1.0) {
            val candidate = blend(fg, bg, alpha)
            if (ratio(candidate, bg) >= target) return candidate
            alpha += 0.01
        }
        return fg
    }

    /**
     * [fg] moved the smallest distance toward black or white that clears [target] against [bg].
     *
     * The smallest move matters: a success green should stay recognisably green, and a danger red
     * should stay recognisably red, while the ratio becomes legal.
     */
    fun ensureRatio(fg: Long, bg: Long, target: Double = TEXT_TARGET): Long {
        if (ratio(fg, bg) >= target) return fg
        var best = fg
        var bestStep = Double.MAX_VALUE
        for (toward in longArrayOf(0xFF000000L, 0xFFFFFFFFL)) {
            var k = 0.0
            while (k <= 1.0) {
                val candidate = blend(toward, fg, k)
                if (ratio(candidate, bg) >= target) {
                    if (k < bestStep) {
                        bestStep = k
                        best = candidate
                    }
                    break
                }
                k += 0.01
            }
        }
        return best
    }
}

/**
 * The derived colour roles, resolved once per [ThemeConfig].
 *
 * These are the roles the components actually draw and that no preset can guarantee on its own,
 * because they are computed from two or three theme values at once. Resolving them here keeps the
 * rule in one place: a screen reads `appColors.foregroundTertiary` and cannot invent its own alpha.
 *
 * Pure longs so the whole preset set is verifiable in a JVM test (see ThemeContrastTest).
 */
class SemanticPalette(config: ThemeConfig) {

    /** De-emphasised text on the page background: timestamps, subtitles, presence. */
    val foregroundTertiary: Long =
        ContrastRules.readableBlend(config.secondaryTextColor, config.backgroundColor, ContrastRules.TEXT_TARGET)

    /** Message metadata drawn on a card or bubble surface: time, ticks' label, edited marker. */
    val messageMetadata: Long =
        ContrastRules.readableBlend(config.secondaryTextColor, config.cardColor, ContrastRules.TEXT_TARGET)

    /** Delivery tick glyph inside a bubble. Non-text, so 3:1 rather than 4.5:1. */
    val deliveryTick: Long =
        ContrastRules.readableBlend(config.secondaryTextColor, config.incomingBubbleColor, ContrastRules.NON_TEXT_TARGET)

    /** Success as text on a card (delivered, completed, online label). */
    val successText: Long =
        ContrastRules.ensureRatio(config.successColor, config.cardColor, ContrastRules.TEXT_TARGET)

    /** Danger as text on a card (destructive labels, error copy). */
    val dangerText: Long =
        ContrastRules.ensureRatio(config.dangerColor, config.cardColor, ContrastRules.TEXT_TARGET)

    /** Input and control outlines. The plain border stays decorative; this one is the affordance. */
    val controlBorder: Long = ContrastRules.ensureRatio(
        if (config.isDark) 0xFF27272AL else 0xFFE4E4E7L,
        config.backgroundColor,
        ContrastRules.NON_TEXT_TARGET,
    )
}

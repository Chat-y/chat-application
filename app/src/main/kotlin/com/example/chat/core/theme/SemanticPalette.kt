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
     * Returns [fg] unchanged when it already clears the target. When full alpha is still short, it
     * falls back to [ensureRatio] rather than returning a value that fails: that case is reachable in
     * practice, because a theme whose secondary text sits at 5.8:1 cannot reach a 7:1 high-contrast
     * target by alpha alone, and a role that silently misses its target is the bug this file exists
     * to remove.
     */
    fun readableBlend(fg: Long, bg: Long, target: Double = TEXT_TARGET): Long {
        if (ratio(fg, bg) >= target) return fg
        var alpha = 0.05
        while (alpha <= 1.0) {
            val candidate = blend(fg, bg, alpha)
            if (ratio(candidate, bg) >= target) return candidate
            alpha += 0.01
        }
        return ensureRatio(fg, bg, target)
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

    /**
     * The theme's high-contrast switch now does something.
     *
     * It was declared in ThemeConfig and read by no UI code, so the toggle was a lie. When it is on,
     * the text target rises from WCAG AA (4.5:1) to AAA (7:1) and the non-text target from 3:1 to
     * 4.5:1. The values come from the same resolver with a stricter target, so no screen changes and
     * the user's accent and surfaces are respected. With the switch off these resolve to exactly the
     * configured colours, because ensureRatio returns its input unchanged when it already passes.
     */
    private val textTarget: Double =
        if (config.highContrast) AAA_TEXT_TARGET else ContrastRules.TEXT_TARGET
    private val nonTextTarget: Double =
        if (config.highContrast) AAA_NON_TEXT_TARGET else ContrastRules.NON_TEXT_TARGET

    /** Primary text, raised to the active target. */
    val textPrimary: Long =
        ContrastRules.ensureRatio(config.primaryTextColor, config.backgroundColor, textTarget)

    /** Secondary text, raised to the active target. */
    val textSecondary: Long =
        ContrastRules.ensureRatio(config.secondaryTextColor, config.backgroundColor, textTarget)

    /** The configured outgoing text colour, the input every outgoing role resolves from. */
    private val outgoingTextBase: Long = config.outgoingTextColor

    /**
     * The outgoing bubble fill.
     *
     * Identical to the configured colour whenever the high-contrast switch is off, so nobody who
     * left the switch alone sees their bubbles change. Under the switch the fill and its text are
     * resolved together, because on 13 of the 23 presets the accent fill sits in the middle of the
     * luminance range and no text colour at all can reach 7:1 on it: white tops out between 4.70
     * (sunset, rose) and 6.70 (daylight). So the fill moves toward the opposite extreme just far
     * enough for the text to reach the target, by 4% (daylight) to 23% (sunset, rose).
     *
     * The move is a blend toward black or white, which scales the channels together, so the hue and
     * the saturation are the preset's own: the bubble is a deeper shade of that accent, not a
     * different colour. [MAX_FILL_MOVE] is the point past which a preset would stop reading as
     * itself; no current preset comes close (23% is the largest), and the contrast test fails loudly
     * rather than the palette flattening one to grey.
     */
    val outgoingBubbleFill: Long = run {
        val fill = config.outgoingBubbleColor
        if (!config.highContrast) return@run fill
        if (ContrastRules.ratio(outgoingTextBase, fill) >= textTarget) return@run fill
        val textIsLighter = argbLuminance(outgoingTextBase) >= argbLuminance(fill)
        val toward = if (textIsLighter) 0xFF000000L else 0xFFFFFFFFL
        val text = if (textIsLighter) 0xFFFFFFFFL else 0xFF000000L
        var k = 0.01
        while (k <= MAX_FILL_MOVE) {
            val candidate = ContrastRules.blend(toward, fill, k)
            if (ContrastRules.ratio(text, candidate) >= textTarget) return@run candidate
            k += 0.01
        }
        ContrastRules.blend(toward, fill, MAX_FILL_MOVE)
    }

    /** De-emphasised text on the page background: timestamps, subtitles, presence. */
    val foregroundTertiary: Long =
        ContrastRules.readableBlend(config.secondaryTextColor, config.backgroundColor, textTarget)

    /** Message metadata drawn on a card or bubble surface: time, ticks' label, edited marker. */
    val messageMetadata: Long =
        ContrastRules.readableBlend(config.secondaryTextColor, config.cardColor, textTarget)

    /** Delivery tick glyph inside a bubble. Non-text, so 3:1 rather than 4.5:1. */
    val deliveryTick: Long =
        ContrastRules.readableBlend(config.secondaryTextColor, config.incomingBubbleColor, nonTextTarget)

    /**
     * The user's own message text on an outgoing bubble.
     *
     * This is content, not chrome, so it follows the same target as the other text roles. It was the
     * one content role left out of the palette: the bubble read `config.outgoingTextColor` straight
     * from the theme, so with the high-contrast switch on, 13 of the 23 presets sat between 4.70 and
     * 6.70 against their own bubble fill while the switch promised 7:1.
     *
     * The bubble fill is a parameter because a chat can override the outgoing bubble colour, and the
     * text has to be resolved against the fill it is actually drawn on rather than the preset's.
     */
    fun outgoingText(onBubble: Long = outgoingBubbleFill): Long =
        ContrastRules.ensureRatio(outgoingTextBase, onBubble, textTarget)

    /** Success as text on a card (delivered, completed, online label). */
    val successText: Long =
        ContrastRules.ensureRatio(config.successColor, config.cardColor, textTarget)

    /** Danger as text on a card (destructive labels, error copy). */
    val dangerText: Long =
        ContrastRules.ensureRatio(config.dangerColor, config.cardColor, textTarget)

    /** Input and control outlines. The plain border stays decorative; this one is the affordance. */
    val controlBorder: Long = ContrastRules.ensureRatio(
        if (config.isDark) 0xFF27272AL else 0xFFE4E4E7L,
        config.backgroundColor,
        nonTextTarget,
    )
}

/**
 * The largest share of the way an outgoing bubble fill may move toward black or white under the
 * high-contrast switch. Past this the bubble stops reading as the preset's accent, which is a
 * different failure from the one the switch exists to fix.
 */
const val MAX_FILL_MOVE = 0.35

/** WCAG AAA for normal text, used when the theme's high-contrast switch is on. */
const val AAA_TEXT_TARGET = 7.0

/** WCAG AAA for non-text, used when the theme's high-contrast switch is on. */
const val AAA_NON_TEXT_TARGET = 4.5

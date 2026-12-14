package com.example.chat.ui.a11y

import com.example.chat.core.theme.SemanticPalette
import com.example.chat.core.theme.ThemePresets
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Independent guard for audit A-04, deliberately kept out of `core.theme` and deliberately
 * not using [com.example.chat.core.theme.ContrastRules].
 *
 * `ThemeContrastTest` checks the palette with the resolver's own arithmetic. If that arithmetic
 * ever regresses, both the resolver and its test would move together and nothing would fail.
 * This file re-derives WCAG relative luminance from the WCAG definition and asserts the values
 * the UI actually draws, so a single broken file cannot hide the regression from both guards.
 *
 * The pairs asserted are the ones the components use: de-emphasised text on the page background
 * and on a surface, metadata on a card, status text on a card, the delivery tick inside an
 * incoming bubble, and the control outline on the background.
 */
class ResolvedContrastGuardTest {

    /** WCAG 2.x relative luminance of an opaque 32-bit ARGB colour. */
    private fun channel(argb: Long, shift: Int): Double {
        val c = ((argb shr shift) and 0xFFL) / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    private fun luminance(argb: Long): Double =
        0.2126 * channel(argb, 16) + 0.7152 * channel(argb, 8) + 0.0722 * channel(argb, 0)

    private fun ratio(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun assertAtLeast(what: String, fg: Long, bg: Long, target: Double) {
        val measured = ratio(fg, bg)
        assertTrue("%s measured %.2f:1, needs %.1f:1".format(what, measured, target), measured >= target - 1e-9)
    }

    @Test
    fun deEmphasisedTextIsReadableOnEveryPreset() {
        for (theme in ThemePresets.all) {
            val palette = SemanticPalette(theme)
            assertAtLeast("${theme.id} tertiary on background", palette.foregroundTertiary, theme.backgroundColor, 4.5)
            assertAtLeast("${theme.id} tertiary on surface", palette.foregroundTertiary, theme.surfaceColor, 4.5)
        }
    }

    @Test
    fun metadataAndStatusTextAreReadableOnEveryPreset() {
        for (theme in ThemePresets.all) {
            val palette = SemanticPalette(theme)
            assertAtLeast("${theme.id} metadata on card", palette.messageMetadata, theme.cardColor, 4.5)
            assertAtLeast("${theme.id} success on card", palette.successText, theme.cardColor, 4.5)
            assertAtLeast("${theme.id} danger on card", palette.dangerText, theme.cardColor, 4.5)
        }
    }

    @Test
    fun nonTextRolesClearThreeToOneOnEveryPreset() {
        for (theme in ThemePresets.all) {
            val palette = SemanticPalette(theme)
            assertAtLeast("${theme.id} delivery tick in incoming bubble", palette.deliveryTick, theme.incomingBubbleColor, 3.0)
            assertAtLeast("${theme.id} control outline on background", palette.controlBorder, theme.backgroundColor, 3.0)
        }
    }
}

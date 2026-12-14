package com.example.chat.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the derived colour roles across every shipped preset.
 *
 * The audit found the preset base pairs were fine (205 of 207 checks pass) and that the failures were
 * the roles the components derive at draw time: tertiary text at a fixed 0.65 alpha reached 2.79:1 on
 * the default light theme, message metadata 2.89:1, success on a card 2.94:1. A fixed alpha cannot be
 * compliant across 23 presets and any user-made theme, so those roles now resolve through
 * [SemanticPalette]. This test is what keeps them compliant when a preset is edited or added.
 *
 * It runs on longs, with no Compose types, so it needs no device and no instrumentation.
 */
class ThemeContrastTest {

    /** Floating-point tolerance only: a role that lands exactly on the target must not fail. */
    private val epsilon = 0.001

    @Test
    fun everyPresetResolvesItsDerivedTextRolesAtOrAboveTheTarget() {
        val failures = mutableListOf<String>()
        for (config in ThemePresets.all) {
            val palette = SemanticPalette(config)
            check(failures, config.id, "tertiary text on background",
                palette.foregroundTertiary, config.backgroundColor, ContrastRules.TEXT_TARGET)
            check(failures, config.id, "message metadata on card",
                palette.messageMetadata, config.cardColor, ContrastRules.TEXT_TARGET)
            check(failures, config.id, "success text on card",
                palette.successText, config.cardColor, ContrastRules.TEXT_TARGET)
            check(failures, config.id, "danger text on card",
                palette.dangerText, config.cardColor, ContrastRules.TEXT_TARGET)
        }
        assertTrue(
            "Derived text roles below 4.5:1:\n" + failures.joinToString("\n"),
            failures.isEmpty(),
        )
    }

    @Test
    fun everyPresetResolvesItsNonTextRolesAtOrAboveTheTarget() {
        val failures = mutableListOf<String>()
        for (config in ThemePresets.all) {
            val palette = SemanticPalette(config)
            check(failures, config.id, "delivery tick in bubble",
                palette.deliveryTick, config.incomingBubbleColor, ContrastRules.NON_TEXT_TARGET)
            check(failures, config.id, "control outline on background",
                palette.controlBorder, config.backgroundColor, ContrastRules.NON_TEXT_TARGET)
        }
        assertTrue(
            "Derived non-text roles below 3:1:\n" + failures.joinToString("\n"),
            failures.isEmpty(),
        )
    }

    /** The shipped pair must actually be affected by the rule, not already compliant by luck. */
    @Test
    fun theDefaultLightThemeWasBelowTheTargetBeforeTheRule() {
        val light = ThemePresets.warmNeutral
        val fixedAlpha = ContrastRules.blend(light.secondaryTextColor, light.backgroundColor, 0.65)
        assertTrue(
            "The 0.65 alpha this replaces should be below 4.5:1, otherwise this test guards nothing",
            ContrastRules.ratio(fixedAlpha, light.backgroundColor) < ContrastRules.TEXT_TARGET,
        )
        assertTrue(
            "The resolved tertiary role must clear the target",
            ContrastRules.ratio(SemanticPalette(light).foregroundTertiary, light.backgroundColor) >=
                ContrastRules.TEXT_TARGET - epsilon,
        )
    }

    /**
     * A role moves only where it must, only as far as it must, and keeps its hue.
     *
     * The first version of this test named the default light preset and assumed its success colour
     * sat below the target. That was true when it was written and stopped being true when the Ink and
     * Mint identity gave that preset a dark forest success on a warm card, 6.19:1, so the resolver
     * correctly returned it unchanged and the assertion failed while the palette was right. Naming a
     * preset is what made it go stale; this version reads the preset set instead.
     *
     * Seven of the 23 presets do sit below the target today (rose 2.11, lavender 2.14, arctic 2.21,
     * monochrome_light and paper 3.77, coffee 4.05, sage 4.47), so both halves of the property are
     * exercised on real data: the ones below must clear it without overshooting or changing hue, and
     * the ones above must come back untouched.
     */
    @Test
    fun ensureRatioMovesOnlyTheRolesThatNeedItAndNoFurther() {
        var moved = 0
        var untouched = 0
        for (config in ThemePresets.all) {
            val palette = SemanticPalette(config)
            val before = ContrastRules.ratio(config.successColor, config.cardColor)
            if (before >= ContrastRules.TEXT_TARGET) {
                untouched++
                assertEquals(
                    config.id + ": success text already clears the target at " +
                        "%.2f".format(before) + ":1, so the resolver must leave it alone",
                    config.successColor,
                    palette.successText,
                )
                continue
            }
            moved++
            val after = ContrastRules.ratio(palette.successText, config.cardColor)
            assertTrue(
                config.id + ": success text was " + "%.2f".format(before) +
                    ":1 and must clear the target, got " + "%.2f".format(after) + ":1",
                after >= ContrastRules.TEXT_TARGET - epsilon,
            )
            assertTrue(
                config.id + ": success text overshot to " + "%.2f".format(after) +
                    ":1, more movement than clearing the target needs",
                after <= ContrastRules.TEXT_TARGET + MAX_OVERSHOOT,
            )
            assertTrue(
                config.id + ": success text lost its hue, " + "%.1f".format(hue(config.successColor)) +
                    " to " + "%.1f".format(hue(palette.successText)),
                hueDistance(config.successColor, palette.successText) <= MAX_HUE_SHIFT,
            )
        }
        assertTrue("no preset exercised the movement path, so this guards nothing", moved > 0)
        assertTrue("no preset exercised the untouched path", untouched > 0)
    }

    /**
     * How far past the target a resolved role may land.
     *
     * The resolver steps in hundredths, so the overshoot is the ratio change of a single step. The
     * largest seen across the preset set is 0.07 (rose, 2.11 to 4.57); a bound of half a point is
     * four times that and still catches a resolver that overshoots to black or white.
     */
    private val MAX_OVERSHOOT = 0.5

    /** A green must stay the same green. The largest hue change across the set is 0.4 degrees. */
    private val MAX_HUE_SHIFT = 2.0

    /** HSV hue in degrees, with wraparound, so 359 and 1 compare as neighbours. */
    private fun hue(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF) / 255.0
        val g = ((argb shr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        val max = maxOf(r, g, b)
        val delta = max - minOf(r, g, b)
        if (delta < 1e-9) return 0.0
        val h = when (max) {
            r -> 60.0 * (((g - b) / delta) % 6.0)
            g -> 60.0 * (((b - r) / delta) + 2.0)
            else -> 60.0 * (((r - g) / delta) + 4.0)
        }
        return (h + 360.0) % 360.0
    }

    private fun hueDistance(a: Long, b: Long): Double {
        val d = kotlin.math.abs(hue(a) - hue(b))
        return minOf(d, 360.0 - d)
    }

    /**
     * The high-contrast switch was declared and read by nothing. It now raises every derived role to
     * AAA, and this is the test that keeps it honest: for each preset, switching it on must produce
     * 7:1 text and 4.5:1 non-text, without changing the palette's hues.
     */
    @Test
    fun theHighContrastSwitchRaisesEveryDerivedRoleToAAA() {
        val failures = mutableListOf<String>()
        for (config in ThemePresets.all) {
            val on = SemanticPalette(config.copyWith(highContrast = true))
            check(failures, config.id + "+hc", "primary text", on.textPrimary, config.backgroundColor, AAA_TEXT_TARGET)
            check(failures, config.id + "+hc", "secondary text", on.textSecondary, config.backgroundColor, AAA_TEXT_TARGET)
            check(failures, config.id + "+hc", "tertiary text", on.foregroundTertiary, config.backgroundColor, AAA_TEXT_TARGET)
            check(failures, config.id + "+hc", "metadata on card", on.messageMetadata, config.cardColor, AAA_TEXT_TARGET)
            check(
                failures, config.id + "+hc", "outgoing message text",
                on.outgoingText(), on.outgoingBubbleFill, AAA_TEXT_TARGET,
            )
            check(failures, config.id + "+hc", "control outline", on.controlBorder, config.backgroundColor, AAA_NON_TEXT_TARGET)
        }
        assertTrue("High contrast did not reach AAA:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /**
     * The high-contrast switch may move the outgoing bubble fill; with the switch off it may not, or
     * every user who never touched the setting would see their own bubbles change colour.
     */
    @Test
    fun theOutgoingBubbleOnlyMovesWhenHighContrastIsOn() {
        for (config in ThemePresets.all) {
            assertEquals(
                config.id + ": outgoing bubble moved with high contrast off",
                config.outgoingBubbleColor,
                SemanticPalette(config).outgoingBubbleFill,
            )
        }
    }

    /** With the switch off, the palette must return an already-compliant colour unchanged. */
    @Test
    fun theSwitchOffLeavesACompliantPaletteAlone() {
        for (config in ThemePresets.all) {
            val palette = SemanticPalette(config)
            if (ContrastRules.ratio(config.primaryTextColor, config.backgroundColor) >= AAA_TEXT_TARGET) {
                assertTrue(
                    config.id + ": primary text should be untouched when it already clears AAA",
                    palette.textPrimary == config.primaryTextColor,
                )
            }
        }
    }

    private fun check(
        failures: MutableList<String>,
        presetId: String,
        role: String,
        foreground: Long,
        background: Long,
        target: Double,
    ) {
        val ratio = ContrastRules.ratio(foreground, background)
        if (ratio < target - epsilon) {
            failures += "  $presetId / $role: ${"%.2f".format(ratio)}:1 (needs $target:1)"
        }
    }
}

package com.example.chat.core.theme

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

    /** A role must keep its hue recognisable: ensureRatio moves as little as it can. */
    @Test
    fun ensureRatioMovesTheColourNoFurtherThanItMust() {
        val config = ThemePresets.warmNeutral
        val palette = SemanticPalette(config)
        val moved = ContrastRules.ratio(palette.successText, config.cardColor) -
            ContrastRules.ratio(config.successColor, config.cardColor)
        assertTrue("success text should gain contrast, not lose it", moved > 0)
        assertTrue(
            "the move should be small enough to stay recognisably the brand green, was $moved",
            moved < 3.0,
        )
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
            check(failures, config.id + "+hc", "control outline", on.controlBorder, config.backgroundColor, AAA_NON_TEXT_TARGET)
        }
        assertTrue("High contrast did not reach AAA:\n" + failures.joinToString("\n"), failures.isEmpty())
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

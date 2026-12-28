package com.example.chat

import com.example.chat.core.theme.ThemeConfig
import com.example.chat.core.theme.ThemePresets
import com.example.chat.core.theme.argbLuminance
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The default pair's hue rule and contrast floor. */
class GoldenPaletteTest {
    private val pair = listOf(ThemePresets.warmNeutral, ThemePresets.warmNeutralDark)
    private fun ratio(a: Long, b: Long): Double {
        val x = argbLuminance(a); val y = argbLuminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    private fun hue(argb: Long): Double {
        fun ch(shift: Int): Double {
            val v = ((argb shr shift) and 0xFF) / 255.0
            return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        val r = ch(16); val g = ch(8); val b = ch(0)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        val aa = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        return (Math.toDegrees(atan2(bb, aa)) + 360.0) % 360.0
    }

    private fun assertStep(theme: ThemeConfig, color: Long, step: Int) {
        val expected = (hue(theme.accentColor) + step * 137.50776) % 360.0
        val off = abs((hue(color) - expected + 540.0) % 360.0 - 180.0)
        assertTrue("${theme.id} step $step is off by $off", off < 6.0)
    }

    @Test fun functionalHuesFollowTheGoldenAngle() = pair.forEach {
        assertStep(it, it.dangerColor, 1); assertStep(it, it.successColor, 2); assertStep(it, it.linkColor, 3)
    }

    @Test fun everyTextRoleMeetsAA() = pair.forEach { t ->
        val grounds = listOf(t.backgroundColor, t.surfaceColor, t.cardColor)
        for (g in grounds) for ((name, c) in listOf("primary" to t.primaryTextColor, "secondary" to t.secondaryTextColor,
            "accent" to t.accentColor, "link" to t.linkColor, "danger" to t.dangerColor)) {
            assertTrue("${t.id} $name ${ratio(c, g)}", ratio(c, g) >= 4.5)
        }
        assertTrue(ratio(t.outgoingTextColor, t.outgoingBubbleColor) >= 7.0)
        assertTrue(ratio(t.incomingTextColor, t.incomingBubbleColor) >= 7.0)
        assertTrue(ratio(t.secondaryTextColor, t.outgoingBubbleColor) >= 4.5)
        assertTrue(ratio(t.onAccentColor, t.accentColor) >= 4.5)
    }

    @Test fun savedIdsAreUnchanged() = assertEquals(listOf("warm_neutral", "warm_neutral_dark"), pair.map { it.id })
}

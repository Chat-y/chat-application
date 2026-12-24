package com.example.chat.ui.calls

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.example.chat.core.theme.ThemePresets
import com.example.chat.ui.calls.bundles.CallBundleId
import com.example.chat.ui.theme.AppColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every design, over every shipped theme and a spread of person colours, keeps its words readable. */
class CallPaletteContrastTest {
    private val tones = listOf(
        Color(0xFF8B5CF6), Color(0xFFFDE047), Color(0xFF052E16), Color(0xFFFFFFFF), Color(0xFFEF4444), Color(0xFF38BDF8),
    )

    @Test fun nameStateAndControlsStayReadable() {
        val failures = mutableListOf<String>()
        for (theme in ThemePresets.all) for (bundle in CallBundleId.entries) for (tone in tones) {
            val p = callPalette(bundle, AppColors(theme), tone)
            fun check(what: String, a: Color, b: Color, need: Float) {
                val got = callContrast(a, b)
                if (got < need) failures += "${theme.id}/${bundle.id} $what %.2f".format(got)
            }
            check("name on top", p.ink, p.top, 4f)
            check("name on bottom", p.ink, p.bottom, 4f)
            check("state on top", p.inkSoft, p.top, 4f)
            check("glyph on control", p.ink, p.control.compositeOver(p.bottom), 3f)
            check("glyph on active control", p.controlOnInk, p.controlOn, 7f)
            check("label on panel", p.ink, p.panel, 4f)
            check("glyph on answer", p.onAccept, p.accept, 1.5f)
            check("glyph on decline", p.onDecline, p.decline, 1.5f)
        }
        assertTrue(failures.take(12).joinToString("\n"), failures.isEmpty())
    }
}

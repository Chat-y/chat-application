package com.example.chat

import com.example.chat.ui.core.components.auth.AuthTextFit
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source and maths guard for audit A-05: auth text follows the user's font size instead
 * of being capped at 1.15x and shrunk to 7sp. Rendered reflow still needs Android proof.
 */
class AuthTextScaleSourceContractTest {
    private fun source(name: String): String {
        val path = "app/src/main/kotlin/com/example/chat/ui/core/components/auth/$name"
        return listOf(File(path), File("../$path")).first { it.exists() }.readText()
    }

    @Test fun fontScaleCapAndSevenSpFloorAreGone() {
        val s = source("ChatyAuthComponents.kt")
        assertFalse(s.contains("compactScaleCap"))
        assertFalse(s.contains("minFittedText"))
    }

    @Test fun shrinkFloorIsLegible() {
        assertTrue(AuthTextFit.MIN_FITTED_TEXT_SP >= 12f)
    }

    @Test fun fitKeepsTheRequestedSizeWhenItFits() {
        assertEquals(22f, AuthTextFit.fit(22f, 100f) { 80f }, 0.001f)
    }

    @Test fun fitNeverGoesBelowTheFloor() {
        assertEquals(AuthTextFit.MIN_FITTED_TEXT_SP, AuthTextFit.fit(22f, 10f) { 999f }, 0.001f)
    }

    @Test fun otpCellsKeepTheSingleLineFit() {
        assertTrue(source("OtpCodeCells.kt").contains("fitSingleLine = true"))
    }
}

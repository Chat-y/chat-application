package com.example.chat.ui.calls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallGridColumnsTest {
    @Test fun oneRowWhenItFits() {
        assertEquals(3, callGridColumns(3, 3, 312))
        assertEquals(5, callGridColumns(5, 5, 328, minCell = 62))
    }
    @Test fun fourControlsBecomeTwoPairsAndFiveNeverLeaveOneAlone() {
        assertEquals(2, callGridColumns(4, 3, 312))
        assertEquals(3, callGridColumns(5, 3, 312))
        assertEquals(3, callGridColumns(6, 5, 328, minCell = 62))
    }
    @Test fun neverWiderThanTheWindow() {
        for (width in 60..800) for (count in 1..7) for (preferred in 1..5) {
            val columns = callGridColumns(count, preferred, width)
            assertTrue(columns in 1..preferred)
            assertTrue("width=$width", columns == 1 || columns * 76 <= width)
        }
    }
}

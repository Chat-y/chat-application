package com.example.chat.ui.calls

import org.junit.Assert.assertEquals
import org.junit.Test

class CallCommitSideTest {
    @Test fun onlyADeliberateDragCounts() {
        assertEquals(0, callCommitSide(0f, -100f, 100f))
        assertEquals(0, callCommitSide(71f, -100f, 100f))
        assertEquals(1, callCommitSide(72f, -100f, 100f))
        assertEquals(-1, callCommitSide(-100f, -100f, 100f))
    }
    @Test fun aOneWaySliderCannotDecline() {
        assertEquals(0, callCommitSide(0f, 0f, 200f))
        assertEquals(1, callCommitSide(200f, 0f, 200f))
        assertEquals(-1, callCommitSide(-200f, -200f, 0f))
    }
}

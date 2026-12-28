package com.example.chat.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidSearchPolicyTest {
    private fun at(p: Float) = LiquidSearchPolicy.frame(p, cellLeft = 600f, cellRight = 700f, openLeft = 24f, restGap = 16f, peakGap = 36f)
    private val steps = (0..200).map { it / 200f }

    @Test fun closedIsExactlyTheJoinedCell() {
        val f = at(0f)
        assertEquals(600f, f.dropLeft, 0f); assertEquals(700f, f.dropRight, 0f)
        assertEquals(1f, f.neck, 0f); assertEquals(1f, f.dropScaleY, 0f); assertEquals(0f, f.fieldAlpha, 0f); assertEquals(1f, f.titleAlpha, 0f)
    }

    @Test fun openIsTheFullBarBesideTheRemainingCells() {
        val f = at(1f)
        assertEquals(24f, f.dropLeft, 0.01f); assertEquals(684f, f.dropRight, 0.01f)
        assertEquals(0f, f.neck, 0f); assertEquals(0f, f.tail, 0f); assertEquals(1f, f.fieldAlpha, 0f); assertEquals(0f, f.titleAlpha, 0f)
    }

    @Test fun neckOnlyThinsAndThenLetsGo() {
        steps.zipWithNext { a, b -> assertTrue(at(b).neck <= at(a).neck + 1e-4f) }
        assertTrue(at(LiquidSearchPolicy.BREAK - 0.02f).neck in 0.0001f..0.1f)
        assertEquals(1f, at(LiquidSearchPolicy.BREAK).tail, 0.01f)
    }

    @Test fun edgesMoveWithoutJumps() {
        steps.zipWithNext { a, b ->
            assertTrue(at(a).dropLeft - at(b).dropLeft in -0.5f..12f)
            assertTrue(kotlin.math.abs(at(a).dropRight - at(b).dropRight) < 2f)
        }
    }

    @Test fun badProgressIsSafe() { assertEquals(at(0f), at(Float.NaN)); assertEquals(at(1f), at(4f)) }
}

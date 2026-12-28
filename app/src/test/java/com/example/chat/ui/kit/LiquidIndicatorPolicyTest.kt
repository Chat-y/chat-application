package com.example.chat.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidIndicatorPolicyTest {
    private val a = LiquidSpan(0f, 100f)
    private val b = LiquidSpan(100f, 200f)

    @Test fun restsExactlyOnEachDestination() {
        assertEquals(a, LiquidIndicatorPolicy.span(a, b, 0f))
        assertEquals(b, LiquidIndicatorPolicy.span(a, b, 1f))
    }

    @Test fun edgeFacingTheDestinationLeadsInBothDirections() {
        val right = LiquidIndicatorPolicy.span(a, b, 0.5f)
        assertEquals(25f, right.left, 1e-4f); assertEquals(175f, right.right, 1e-4f)
        val left = LiquidIndicatorPolicy.span(b, a, 0.5f)
        assertEquals(25f, left.left, 1e-4f); assertEquals(175f, left.right, 1e-4f)
        val early = LiquidIndicatorPolicy.span(b, a, 0.2f)
        assertTrue(100f - early.left > 200f - early.right)
    }

    @Test fun reversingADragRetracesTheSamePath() {
        for (i in 0..10) {
            val f = i / 10f
            val out = LiquidIndicatorPolicy.span(a, b, f)
            val back = LiquidIndicatorPolicy.span(b, a, 1f - f)
            assertEquals(out.left, back.left, 1e-3f); assertEquals(out.right, back.right, 1e-3f)
        }
    }

    @Test fun edgesNeverLeaveTheTwoDestinationsOrCross() {
        for (i in -5..15) {
            val s = LiquidIndicatorPolicy.span(a, b, i / 10f)
            assertTrue(s.left >= 0f && s.right <= 200f && s.width >= 100f - 1e-3f)
        }
        assertEquals(a, LiquidIndicatorPolicy.span(a, b, Float.NaN))
    }

    @Test fun thinningIsBoundedAndAbsentAtRest() {
        assertEquals(1f, LiquidIndicatorPolicy.thickness(a, 100f), 0f)
        assertEquals(1f, LiquidIndicatorPolicy.thickness(a, 0f), 0f)
        assertEquals(1f - LiquidIndicatorPolicy.MAX_THINNING, LiquidIndicatorPolicy.thickness(LiquidSpan(0f, 900f), 100f), 1e-6f)
    }

    @Test fun dragTravelsBetweenNeighbours() {
        assertEquals(LiquidTravel(1, 2, 0.25f), LiquidIndicatorPolicy.travel(1.25f, settled = 1, target = 1, count = 5))
        // The pager flips its target mid-drag. The move must not change under the finger.
        assertEquals(LiquidTravel(1, 2, 0.75f), LiquidIndicatorPolicy.travel(1.75f, settled = 1, target = 2, count = 5))
        assertEquals(LiquidTravel(0, 1, 0.75f), LiquidIndicatorPolicy.travel(0.75f, settled = 1, target = 1, count = 5))
    }

    @Test fun longTapIsOneMove() {
        assertEquals(LiquidTravel(0, 4, 0.5f), LiquidIndicatorPolicy.travel(2f, settled = 0, target = 4, count = 5))
        assertEquals(LiquidTravel(4, 0, 0.5f), LiquidIndicatorPolicy.travel(2f, settled = 4, target = 0, count = 5))
    }

    @Test fun changedCatalogAndBadInputAreSafe() {
        assertNull(LiquidIndicatorPolicy.travel(1f, 0, 0, 0))
        assertNull(LiquidIndicatorPolicy.travel(Float.NaN, 0, 0, 3))
        assertEquals(LiquidTravel(2, 2, 0f), LiquidIndicatorPolicy.travel(9f, settled = 9, target = 9, count = 3))
    }
}

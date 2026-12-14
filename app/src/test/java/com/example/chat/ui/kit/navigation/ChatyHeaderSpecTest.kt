package com.example.chat.ui.kit.navigation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Home header's measured behaviour, as pure functions. Not a UI test: it pins the numbers the
 * frame forensics produced, the three defects the rebuild corrects, and the scroll integration the
 * header depends on.
 */
class ChatyHeaderSpecTest {

    private val distance = ChatyHeaderSpec.IDENTITY_DP.toFloat()

    @Test fun measuredHeaderGeometryIsKeptAsMeasured() {
        // 317 px and 104 px at 1.1667 px per dp.
        assertEquals(272, ChatyHeaderSpec.EXPANDED_DP)
        assertEquals(89, ChatyHeaderSpec.COLLAPSED_DP)
        assertEquals(183, ChatyHeaderSpec.IDENTITY_DP)
        assertEquals(65, ChatyHeaderSpec.TOOLBAR_DP)
        assertEquals(0.5f, ChatyHeaderSpec.IDENTITY_PARALLAX, 0f)
    }

    /** On the reference device the parts add back up to the measured total. */
    @Test fun partsReconstructTheMeasuredHeaderOnTheReferenceWindow() {
        assertEquals(183, ChatyHeaderSpec.identityHeightDp(914, 1f))
        assertEquals(272, ChatyHeaderSpec.expandedHeaderDp(914, 1f))
    }

    /** D14: the reference never yields its 30 %, and on a 640 dp phone that would be 42 %. */
    @Test fun identityHeightClampsAgainstWindowHeight() {
        assertEquals(183, ChatyHeaderSpec.identityHeightDp(914, 1f))
        // 0.22 * 640 = 140.8 -> 140
        assertEquals(140, ChatyHeaderSpec.identityHeightDp(640, 1f))
        // Floor, so a very short window still gets a usable identity rather than nothing.
        assertEquals(120, ChatyHeaderSpec.identityHeightDp(400, 1f))
        // Large type buys 12 dp back.
        assertEquals(195, ChatyHeaderSpec.identityHeightDp(914, 1.5f))
        assertEquals(152, ChatyHeaderSpec.identityHeightDp(640, 1.31f))
    }

    @Test fun collapseIsLinearAndClampedWithNoOvershoot() {
        assertEquals(0f, ChatyHeaderSpec.collapseFraction(0f, distance), 0f)
        assertEquals(0.25f, ChatyHeaderSpec.collapseFraction(45.75f, distance), 0.0001f)
        assertEquals(0.5f, ChatyHeaderSpec.collapseFraction(91.5f, distance), 0.0001f)
        assertEquals(1f, ChatyHeaderSpec.collapseFraction(distance, distance), 0f)
        // Past the clamp the fraction does not keep rising: the reference holds at 104 px while
        // the content keeps scrolling.
        assertEquals(1f, ChatyHeaderSpec.collapseFraction(400f, distance), 0f)
        // And it does not go negative on the way back.
        assertEquals(0f, ChatyHeaderSpec.collapseFraction(-40f, distance), 0f)
    }

    /** Slope 1.000: a dp of scroll takes a dp off the header, at both ends of the range. */
    @Test fun onePixelOfScrollTakesOnePixelOfHeader() {
        val identity = 183
        val toolbar = 65
        val at0 = ChatyHeaderSpec.headerHeightDp(identity, toolbar, 0f)
        val atHalf = ChatyHeaderSpec.headerHeightDp(identity, toolbar, 0.5f)
        val at1 = ChatyHeaderSpec.headerHeightDp(identity, toolbar, 1f)
        assertEquals(248f, at0, 0.001f)
        // Half the collapse distance is 183/2 = 91.5 dp given back, so 248 - 91.5 = 156.5. The
        // travel is the identity block (183), not the whole 248: the toolbar lane does not
        // collapse, which is why the header still measures 65 at fraction 1. This assertion and
        // the one below it say the same thing, and 124 would contradict both.
        assertEquals(156.5f, atHalf, 0.001f)
        assertEquals(65f, at1, 0.001f)
        // Half the travel covers half the range, exactly.
        assertEquals((at0 - at1) / 2f, at0 - atHalf, 0.001f)
    }

    @Test fun identityTravelsAtHalfTheCollapseRate() {
        assertEquals(0f, ChatyHeaderSpec.identityOffsetDp(183, 0f), 0.001f)
        assertEquals(-45.75f, ChatyHeaderSpec.identityOffsetDp(183, 0.5f), 0.001f)
        assertEquals(-91.5f, ChatyHeaderSpec.identityOffsetDp(183, 1f), 0.001f)
    }

    /**
     * The 0.5 parallax is what centring in a 1:1 shrinking block already produces, which is why
     * the Home header applies no extra offset: the content centre rises by exactly half the
     * collapse. This pins that arithmetic so nobody "fixes" it by adding a translate on top.
     */
    @Test fun centringInTheShrinkingBlockIsTheMeasuredParallax() {
        val block = ChatyHeaderSpec.IDENTITY_DP.toFloat()
        val content = 40f
        fun contentTop(fraction: Float) = (block * (1f - fraction) - content) / 2f
        val travel = contentTop(0f) - contentTop(1f)
        assertEquals(block * ChatyHeaderSpec.IDENTITY_PARALLAX, travel, 0.001f)
        assertEquals(travel, -ChatyHeaderSpec.identityOffsetDp(ChatyHeaderSpec.IDENTITY_DP, 1f), 0.001f)
    }

    /** D2: one band, one function, so reversing mid-scroll cannot pop the title. */
    @Test fun identityFadeIsTheSameInBothDirections() {
        assertEquals(1f, ChatyHeaderSpec.identityAlpha(0f), 0f)
        assertEquals(1f, ChatyHeaderSpec.identityAlpha(0.45f), 0f)
        assertEquals(0f, ChatyHeaderSpec.identityAlpha(0.55f), 0f)
        assertEquals(0f, ChatyHeaderSpec.identityAlpha(1f), 0f)
        // Sampled the same way forwards and backwards, the value is identical.
        val forward = (0..100).map { ChatyHeaderSpec.identityAlpha(it / 100f) }
        val backward = (100 downTo 0).map { ChatyHeaderSpec.identityAlpha(it / 100f) }
        assertEquals(forward, backward.reversed())
    }

    /** D1 and D3: the reference leaves 55 % to 94 % with no title at all. */
    @Test fun theHeaderIsNeverUntitled() {
        for (step in 0..100) {
            val fraction = step / 100f
            val identity = ChatyHeaderSpec.identityAlpha(fraction)
            val title = ChatyHeaderSpec.titleAlpha(fraction)
            assertTrue(
                "no title at collapse $fraction",
                maxOf(identity, title) > 0f,
            )
        }
        // The two bands overlap, which is the actual fix.
        assertTrue(ChatyHeaderSpec.titleAlpha(0.55f) > 0f)
        assertTrue(ChatyHeaderSpec.identityAlpha(0.55f) == 0f)
        assertTrue(ChatyHeaderSpec.identityAlpha(0.5f) > 0f && ChatyHeaderSpec.titleAlpha(0.5f) > 0f)
    }

    @Test fun titleArrivesBeforeTheHeaderStopsMoving() {
        assertEquals(0f, ChatyHeaderSpec.titleAlpha(0.45f), 0f)
        assertEquals(1f, ChatyHeaderSpec.titleAlpha(0.65f), 0f)
        assertTrue(ChatyHeaderSpec.titleAlpha(0.6f) > 0.5f)
    }

    @Test fun layersAreSkippedWhenInvisible() {
        assertTrue(ChatyHeaderSpec.identityVisible(0f))
        assertTrue(!ChatyHeaderSpec.identityVisible(0.55f))
        assertTrue(!ChatyHeaderSpec.titleVisible(0.44f))
        assertTrue(!ChatyHeaderSpec.titleVisible(0.45f))
        assertTrue(ChatyHeaderSpec.titleVisible(0.7f))
    }

    @Test fun smoothstepIsClampedAndSymmetric() {
        assertEquals(0f, ChatyHeaderSpec.smoothstep(0f, 1f, -1f), 0f)
        assertEquals(0f, ChatyHeaderSpec.smoothstep(0f, 1f, 0f), 0f)
        assertEquals(0.5f, ChatyHeaderSpec.smoothstep(0f, 1f, 0.5f), 0.0001f)
        assertEquals(1f, ChatyHeaderSpec.smoothstep(0f, 1f, 1f), 0f)
        assertEquals(1f, ChatyHeaderSpec.smoothstep(0f, 1f, 2f), 0f)
        // A degenerate band must not divide by zero.
        assertEquals(0f, ChatyHeaderSpec.smoothstep(1f, 1f, 0.5f), 0f)
        assertEquals(1f, ChatyHeaderSpec.smoothstep(1f, 1f, 1f), 0f)
    }

    @Test fun zeroDistanceNeverCollapsesPartially() {
        assertEquals(0f, ChatyHeaderSpec.collapseFraction(0f, 0f), 0f)
        assertEquals(1f, ChatyHeaderSpec.collapseFraction(10f, 0f), 0f)
    }

    // --- scroll integration ---------------------------------------------------------------

    @Test fun scrollIntegrationMatchesTheListOneForOne() {
        val state = ChatyHeaderScrollState(distance)
        assertEquals(0f, state.fraction, 0f)
        // Scrolling down: content moves up, so the delta is negative.
        state.connection.onPostScroll(Offset(0f, -50f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(50f, state.collapsedPx, 0.001f)
        state.connection.onPostScroll(Offset(0f, -50f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(100f, state.collapsedPx, 0.001f)
        // Reversal returns exactly, no hysteresis.
        state.connection.onPostScroll(Offset(0f, 50f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(50f, state.collapsedPx, 0.001f)
    }

    @Test fun scrollIntegrationClampsAtBothEnds() {
        val state = ChatyHeaderScrollState(distance)
        state.connection.onPostScroll(Offset(0f, -9999f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(distance, state.collapsedPx, 0.001f)
        assertEquals(1f, state.fraction, 0f)
        assertTrue(state.isCollapsed)
        state.connection.onPostScroll(Offset(0f, 9999f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(0f, state.collapsedPx, 0.001f)
    }

    @Test fun scrollIntegrationNeverConsumesTheScroll() {
        val state = ChatyHeaderScrollState(distance)
        val leftover = state.connection.onPostScroll(Offset(0f, -50f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(0f, leftover.x, 0f)
        assertEquals(0f, leftover.y, 0f)
    }

    @Test fun topOfListResyncsTheFraction() {
        val state = ChatyHeaderScrollState(distance)
        state.connection.onPostScroll(Offset(0f, -120f), Offset.Zero, NestedScrollSource.UserInput)
        assertTrue(state.fraction > 0f)
        state.resyncAtTop()
        assertEquals(0f, state.fraction, 0f)
    }

    @Test fun aNewDistanceKeepsTheFraction() {
        val state = ChatyHeaderScrollState(distance)
        state.connection.onPostScroll(Offset(0f, -91.5f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(0.5f, state.fraction, 0.001f)
        state.updateDistance(distance * 2f)
        assertEquals(0.5f, state.fraction, 0.001f)
        assertEquals(distance, state.collapsedPx, 0.001f)
    }

    @Test fun snapToDrivesTheFractionDirectly() {
        val state = ChatyHeaderScrollState(distance)
        state.snapTo(0.75f)
        assertEquals(0.75f, state.fraction, 0.001f)
        state.snapTo(4f)
        assertEquals(1f, state.fraction, 0f)
        state.snapTo(-1f)
        assertEquals(0f, state.fraction, 0f)
    }
}

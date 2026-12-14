package com.example.chat.ui.kit

import androidx.compose.animation.core.CubicBezierEasing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the one motion token set: the durations did not move, and the two older token holders
 * still expose the same instances, so a screen that reads either name animates identically.
 */
class ChatyMotionSpecTest {

    @Test fun durationsKeepTheirShippedValues() {
        assertEquals(80, ChatyMotionSpec.INSTANT_MS)
        assertEquals(140, ChatyMotionSpec.FAST_MS)
        assertEquals(220, ChatyMotionSpec.BASE_MS)
        assertEquals(320, ChatyMotionSpec.EMPHASIS_MS)
    }

    @Test fun durationsAreOrderedSoAFasterTokenIsAlwaysShorter() {
        assertTrue(ChatyMotionSpec.INSTANT_MS < ChatyMotionSpec.FAST_MS)
        assertTrue(ChatyMotionSpec.FAST_MS < ChatyMotionSpec.BASE_MS)
        assertTrue(ChatyMotionSpec.BASE_MS < ChatyMotionSpec.EMPHASIS_MS)
    }

    @Test fun legacyChatyMotionNamesReadTheSameInstances() {
        assertEquals(ChatyMotionSpec.INSTANT_MS, ChatyMotion.instantMs)
        assertEquals(ChatyMotionSpec.FAST_MS, ChatyMotion.fastMs)
        assertEquals(ChatyMotionSpec.BASE_MS, ChatyMotion.baseMs)
        assertEquals(ChatyMotionSpec.EMPHASIS_MS, ChatyMotion.emphasisMs)
        assertSame(ChatyMotionSpec.standard, ChatyMotion.standard)
        assertSame(ChatyMotionSpec.enter, ChatyMotion.enter)
        assertSame(ChatyMotionSpec.exit, ChatyMotion.exit)
        assertSame(ChatyMotionSpec.springSoft, ChatyMotion.springSoft)
        assertSame(ChatyMotionSpec.springSnappy, ChatyMotion.springSnappy)
        assertSame(ChatyMotionSpec.springGentle, ChatyMotion.springGentle)
        assertSame(ChatyMotionSpec.microPress, ChatyMotion.microPress)
    }

    @Test fun legacyChatyMotionTokensReadTheSameInstances() {
        assertEquals(ChatyMotionSpec.INSTANT_MS, ChatyMotionTokens.INSTANT_MS)
        assertEquals(ChatyMotionSpec.FAST_MS, ChatyMotionTokens.FAST_MS)
        assertEquals(ChatyMotionSpec.BASE_MS, ChatyMotionTokens.BASE_MS)
        assertEquals(ChatyMotionSpec.ACTIVE_SCALE, ChatyMotionTokens.ACTIVE_SCALE, 0f)
        assertEquals(ChatyMotionSpec.ACTIVE_ICON_SCALE, ChatyMotionTokens.ACTIVE_ICON_SCALE, 0f)
        assertSame(ChatyMotionSpec.enter, ChatyMotionTokens.enter)
    }

    /** Two tokens that read the same would be a copy-paste bug the eye cannot see. */
    @Test fun everyCurveIsDistinct() {
        val curves = listOf(
            ChatyMotionSpec.standard,
            ChatyMotionSpec.enter,
            ChatyMotionSpec.exit,
            ChatyMotionSpec.springSoft,
            ChatyMotionSpec.springSnappy,
            ChatyMotionSpec.springGentle,
            ChatyMotionSpec.microPress,
        )
        for (a in curves.indices) {
            for (b in a + 1 until curves.size) {
                assertNotEquals("curve $a equals curve $b", curves[a], curves[b])
            }
        }
    }

    /** Enter starts fast, exit starts slow; a swapped pair would invert every dismissal. */
    @Test fun enterAndExitAreNotInterchangeable() {
        val enter = ChatyMotionSpec.enter as CubicBezierEasing
        val exit = ChatyMotionSpec.exit as CubicBezierEasing
        assertTrue("enter should be ahead of linear at the midpoint", enter.transform(0.25f) > 0.25f)
        assertTrue("exit should be behind linear at the midpoint", exit.transform(0.25f) < 0.25f)
    }

    @Test fun pressScalesShrinkButStayVisible() {
        assertTrue(ChatyMotionSpec.ACTIVE_SCALE < 1f)
        assertTrue(ChatyMotionSpec.ACTIVE_ICON_SCALE < 1f)
        assertTrue(ChatyMotionSpec.ACTIVE_ICON_SCALE < ChatyMotionSpec.ACTIVE_SCALE)
        assertTrue(ChatyMotionSpec.ACTIVE_SCALE > 0.9f)
    }

    @Test fun springSpecsAreSettledAndPositive() {
        assertTrue(ChatyMotionSpec.settleSpring.dampingRatio > 0.5f)
        assertTrue(ChatyMotionSpec.expressiveSpring.dampingRatio < ChatyMotionSpec.settleSpring.dampingRatio)
        assertTrue(ChatyMotionSpec.settleSpring.stiffness > 0f)
    }
}

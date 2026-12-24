package com.example.chat.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** ChatyMotion.emphasisMs, the longest duration tier the app already uses. */
private const val LONGEST_TIER_MS = 320

class ChatySpringTokensTest {
    @Test fun everyTokenStartsAtRestAndReachesItsTarget() {
        for ((name, token) in ChatySprings.all) {
            assertEquals(name, 0.0, token.valueAt(0.0), 0.0)
            assertEquals(name, 1.0, token.valueAt(2.0), 1e-6)
        }
    }

    @Test fun everyTokenSettlesWithinTheLongestDurationTier() {
        for ((name, token) in ChatySprings.all) {
            // The search drop is the one move meant to be watched: a break, then a stretch.
            val limit = if (token === ChatySprings.liquidDrop) 520 else LONGEST_TIER_MS
            assertTrue("$name took ${token.settleMs()} ms", token.settleMs() <= limit)
        }
    }

    @Test fun onlyReactionsBounceVisibly() {
        for ((name, token) in ChatySprings.all) {
            if (token === ChatySprings.reaction) assertTrue(token.overshoot() in 0.05..0.12)
            else assertTrue("$name overshoots ${token.overshoot()}", token.overshoot() < 0.025)
        }
    }

    @Test fun reportedOvershootMatchesTheCurve() {
        val token = ChatySprings.reaction
        val peak = (0..1000).maxOf { token.valueAt(it / 1000.0) }
        assertEquals(token.overshoot(), peak - 1.0, 1e-3)
    }

    @Test fun liquidLeadStaysAheadOfItsTrail() {
        for (ms in 10..200 step 10) {
            assertTrue(ChatySprings.liquidLead.valueAt(ms / 1000.0) > ChatySprings.liquidTrail.valueAt(ms / 1000.0))
        }
    }

    @Test fun criticallyAndOverDampedFormsAreContinuous() {
        val near = ChatySpringToken(0.9999f, 400f).valueAt(0.05)
        assertEquals(near, ChatySpringToken(1f, 400f).valueAt(0.05), 1e-3)
        assertEquals(near, ChatySpringToken(1.0001f, 400f).valueAt(0.05), 1e-3)
        assertEquals(0.0, ChatySpringToken(1.4f, 400f).overshoot(), 0.0)
    }

    @Test(expected = IllegalArgumentException::class) fun undampedSpringIsRejected() { ChatySpringToken(0f, 400f) }
}



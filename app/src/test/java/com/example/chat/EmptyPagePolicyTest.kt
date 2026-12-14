package com.example.chat

import com.example.chat.data.api.EmptyPagePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A 200 with no messages used to replace the visible room with nothing and
 *  persist that, which reads to a user as lost history. */
class EmptyPagePolicyTest {

    @Test
    fun aRoomWithNothingHeldMayApplyItsEmptyPage() {
        assertTrue(EmptyPagePolicy.mayApply(heldMessages = 0, consecutiveEmptyPages = 1))
    }

    @Test
    fun theFirstEmptyPageNeverWipesARoomThatStillHoldsMessages() {
        assertFalse(EmptyPagePolicy.mayApply(heldMessages = 12, consecutiveEmptyPages = 1))
    }

    @Test
    fun aSecondConsecutiveEmptyPageAppliesSoAGenuineClearLands() {
        assertTrue(EmptyPagePolicy.mayApply(heldMessages = 12, consecutiveEmptyPages = 2))
        assertTrue(EmptyPagePolicy.mayApply(heldMessages = 12, consecutiveEmptyPages = 3))
    }
}

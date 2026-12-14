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

    @Test
    fun anEmptyPageIsRefusedWhenTheLocalHistoryWasNeverRead() {
        // Nothing in memory, but this process has not read the room's snapshot: the room
        // may hold rows the count cannot see, so the first empty answer is refused.
        assertFalse(
            EmptyPagePolicy.mayApply(heldMessages = 0, consecutiveEmptyPages = 1, localHistoryKnown = false),
        )
    }

    @Test
    fun aSecondConsecutiveEmptyPageAppliesEvenWhenTheLocalHistoryWasNeverRead() {
        assertTrue(
            EmptyPagePolicy.mayApply(heldMessages = 0, consecutiveEmptyPages = 2, localHistoryKnown = false),
        )
    }

    @Test
    fun aKnownEmptyRoomStillAppliesItsFirstEmptyPage() {
        assertTrue(
            EmptyPagePolicy.mayApply(heldMessages = 0, consecutiveEmptyPages = 1, localHistoryKnown = true),
        )
    }
}

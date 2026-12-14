package com.example.chat

import com.example.chat.data.api.FallbackFetchPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The socket-down poll used to re-fetch a room's whole history every 4 s.
 *  The payload is now one page; this is the cadence around it. */
class FallbackFetchPolicyTest {

    @Test
    fun aDirtyRoomIsFetchedImmediately() {
        assertTrue(
            FallbackFetchPolicy.shouldFetch(
                isDirty = true, isOpenConversation = false, nowMs = 4_000L, lastFetchMs = 0L,
            ),
        )
    }

    @Test
    fun theOpenConversationPollsOnEveryTick() {
        assertTrue(
            FallbackFetchPolicy.shouldFetch(
                isDirty = false, isOpenConversation = true, nowMs = 4_000L, lastFetchMs = 0L,
            ),
        )
    }

    @Test
    fun aBackgroundRoomWaitsForTheFloor() {
        assertFalse(
            FallbackFetchPolicy.shouldFetch(
                isDirty = false, isOpenConversation = false, nowMs = 29_999L, lastFetchMs = 0L,
            ),
        )
        assertTrue(
            FallbackFetchPolicy.shouldFetch(
                isDirty = false, isOpenConversation = false, nowMs = 30_000L, lastFetchMs = 0L,
            ),
        )
    }

    @Test
    fun aRoomThatWasNeverFetchedIsDue() {
        assertTrue(
            FallbackFetchPolicy.shouldFetch(
                isDirty = false, isOpenConversation = false, nowMs = 1L, lastFetchMs = null,
            ),
        )
    }
}

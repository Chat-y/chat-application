package com.example.chat.conversation

import com.example.chat.ui.chats.detail.MessageArrivalMotionPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageArrivalMotionPolicyTest {
    private val none = emptySet<String>()
    private fun opened(vararg ids: String) = MessageArrivalMotionPolicy().apply {
        arrivals(ids.toList(), settled = false); arrivals(ids.toList(), settled = true)
    }

    @Test fun openingAChatMovesNothing() {
        val p = MessageArrivalMotionPolicy()
        assertEquals(none, p.arrivals(listOf("a", "b"), settled = false))
        assertEquals(none, p.arrivals(listOf("a", "b", "c"), settled = true))
    }

    @Test fun oneNewMessageMovesOnce() {
        val p = opened("a", "b")
        assertEquals(setOf("c"), p.arrivals(listOf("a", "b", "c"), true))
        assertEquals(none, p.arrivals(listOf("a", "b", "c"), true))
    }

    @Test fun olderHistoryNeverMoves() = assertEquals(none, opened("c", "d").arrivals(listOf("a", "b", "c", "d"), true))

    @Test fun serverIdReplacingALocalIdDoesNotMoveAgain() {
        val p = opened("a")
        assertEquals(setOf("local-1"), p.arrivals(listOf("a", "local-1"), true))
        assertEquals(none, p.arrivals(listOf("a", "server-9"), true))
    }

    @Test fun replacementTogetherWithANewMessageMovesOnlyTheNewOne() {
        val p = opened("a", "local-1")
        assertEquals(setOf("b"), p.arrivals(listOf("a", "server-9", "b"), true))
    }

    @Test fun burstIsOneMovement() = assertEquals(setOf("f"), opened("a").arrivals(listOf("a", "b", "c", "d", "e", "f"), true))

    @Test fun deletionMovesNothing() = assertEquals(none, opened("a", "b", "c").arrivals(listOf("a", "c"), true))
}

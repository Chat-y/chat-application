package com.example.chat

import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.DeliveryState
import com.example.chat.domain.models.MessageOrder
import com.example.chat.domain.models.MessageType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Conversation ordering by the server's sequence (14 Dec 2026).
 *
 * The bug this closes: an optimistic row carries the device clock, every fetched row carries the
 * server's, and the list was sorted on `createdAt` alone - so a phone a few minutes fast showed its
 * own message below the reply to it. These cases pin the replacement rule, including what happens to
 * rows that have no sequence (a message the server has not stored yet, and cache written before this
 * build).
 */
class MessageOrderTest {

    private val base: Instant = Instant.parse("2026-12-14T10:00:00Z")

    private fun msg(
        id: String,
        seq: Long? = null,
        at: Instant = base,
        state: DeliveryState = DeliveryState.sent,
    ) = ChatMessage(
        id = id,
        conversationId = "room1",
        senderId = if (id.startsWith("temp_")) "me" else "them",
        type = MessageType.text,
        text = id,
        createdAt = at,
        deliveryState = state,
        serverSeq = seq,
    )

    @Test
    fun theServerSequenceWinsOverTheDeviceClock() {
        // A phone three minutes fast: its own pending row is stamped later than the reply it is
        // answering. Order must follow the server, and the pending row is the newest by construction.
        val sent = msg("srv_1", seq = 11, at = base)
        val reply = msg("srv_2", seq = 12, at = base.plusSeconds(1))
        val mine = msg("temp_1", seq = null, at = base.plusSeconds(180), state = DeliveryState.sending)

        val ordered = MessageOrder.sorted(listOf(mine, reply, sent)).map { it.id }
        assertEquals(listOf("srv_1", "srv_2", "temp_1"), ordered)
    }

    @Test
    fun aSlowDeviceClockStillLeavesTheReplyAboveThePendingSend() {
        // The opposite skew: the device is behind, so the pending row's timestamp is EARLIER than the
        // reply it came after. It still belongs last, because it is the newest message.
        val sent = msg("srv_1", seq = 11, at = base)
        val reply = msg("srv_2", seq = 12, at = base.plusSeconds(1))
        val mine = msg("temp_1", seq = null, at = base.minusSeconds(180), state = DeliveryState.sending)

        assertEquals(listOf("srv_1", "srv_2", "temp_1"), MessageOrder.sorted(listOf(mine, reply, sent)).map { it.id })
    }

    @Test
    fun sequencedRowsOrderBySequenceNotByTimestamp() {
        // A server whose timestamps disagree with its own sequence: the sequence is authoritative.
        val a = msg("a", seq = 1, at = base.plusSeconds(5))
        val b = msg("b", seq = 2, at = base)
        assertEquals(listOf("a", "b"), MessageOrder.sorted(listOf(b, a)).map { it.id })
    }

    @Test
    fun cacheWrittenBeforeThisBuildKeepsItsTimeOrder() {
        // No sequence anywhere: exactly the order the old rule produced, so an upgrade does not
        // reshuffle a conversation that is already on screen.
        val older = msg("old_1", at = base)
        val newer = msg("old_2", at = base.plusSeconds(60))
        assertEquals(listOf("old_1", "old_2"), MessageOrder.sorted(listOf(newer, older)).map { it.id })
    }

    @Test
    fun legacyRowsInterleaveWithSequencedOnesInsteadOfJumpingToTheEnd() {
        val legacy = msg("legacy", at = base.plusSeconds(30))
        val first = msg("srv_1", seq = 1, at = base)
        val last = msg("srv_2", seq = 2, at = base.plusSeconds(60))
        assertEquals(listOf("srv_1", "legacy", "srv_2"), MessageOrder.sorted(listOf(last, legacy, first)).map { it.id })
    }

    @Test
    fun twoPendingRowsKeepTheirTypingOrder() {
        val first = msg("temp_1", at = base.plusSeconds(10), state = DeliveryState.sending)
        val second = msg("temp_2", at = base.plusSeconds(20), state = DeliveryState.queued)
        val server = msg("srv_1", seq = 7, at = base)
        assertEquals(listOf("srv_1", "temp_1", "temp_2"), MessageOrder.sorted(listOf(second, server, first)).map { it.id })
    }

    @Test
    fun sortingInPlaceLeavesTheSameContents() {
        val list = mutableListOf(msg("b", seq = 2, at = base), msg("a", seq = 1, at = base))
        MessageOrder.sortInPlace(list)
        assertEquals(listOf("a", "b"), list.map { it.id })
    }

    @Test
    fun pendingDetectionCoversTempIdsAndUnsentStates() {
        assertTrue(MessageOrder.isPending(msg("temp_9")))
        assertTrue(MessageOrder.isPending(msg("x", state = DeliveryState.sending)))
        assertTrue(MessageOrder.isPending(msg("y", state = DeliveryState.queued)))
        assertFalse(MessageOrder.isPending(msg("z", seq = 3)))
        assertFalse(MessageOrder.isPending(msg("w", state = DeliveryState.failed)))
    }
}

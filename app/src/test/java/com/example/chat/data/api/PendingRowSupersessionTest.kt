package com.example.chat.data.api

import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.DeliveryState
import com.example.chat.domain.models.MessageAttachment
import com.example.chat.domain.models.MessageType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A pending (unconfirmed) outgoing row must survive a reload unless the page actually carries that
 * same message back (14 Dec 2026).
 *
 * The REST merge used to keep a pending row only when no fetched message had the same text, so a
 * message still queued on the device vanished from the thread whenever the peer happened to send the
 * same words ("ok"). The realtime echo path already matched on sender, type and attachment; both paths
 * now call ApiMessageDeliveryMerge.acknowledgesPending.
 */
class PendingRowSupersessionTest {

    private val t0: Instant = Instant.parse("2026-12-14T10:00:00Z")

    private fun msg(
        id: String,
        sender: String,
        text: String,
        type: MessageType = MessageType.text,
        attachment: MessageAttachment? = null,
        state: DeliveryState = DeliveryState.sent,
        at: Instant = t0,
    ) = ChatMessage(
        id = id,
        conversationId = "room1",
        senderId = sender,
        type = type,
        text = text,
        attachment = attachment,
        createdAt = at,
        deliveryState = state,
    )

    private fun photo(name: String) = MessageAttachment(id = name, type = "image", name = name, size = "1024")

    /** Exactly the predicate both REST call sites pass to mergeRemoteMessages. */
    private fun keepPendingRule(remote: List<ChatMessage>): (ChatMessage) -> Boolean = { m ->
        (m.deliveryState == DeliveryState.sending || m.id.startsWith("temp_")) &&
            remote.none { r -> ApiMessageDeliveryMerge.acknowledgesPending(m, r) }
    }

    @Test
    fun aPeerWithTheSameTextDoesNotSupersedeAQueuedSend() {
        val pending = msg("temp_1", "me", "ok", state = DeliveryState.sending)
        val fromPeer = msg("srv_9", "them", "ok")
        assertFalse(ApiMessageDeliveryMerge.acknowledgesPending(pending, fromPeer))

        val merged = ApiMessageDeliveryMerge.mergeRemoteMessages(
            current = listOf(pending),
            remote = listOf(fromPeer),
            keepPending = keepPendingRule(listOf(fromPeer)),
        )
        assertEquals(2, merged.size)
        assertTrue(merged.any { it.id == "temp_1" })
        assertTrue(merged.any { it.id == "srv_9" })
    }

    @Test
    fun ourOwnMessageFromTheServerSupersedesThePendingRow() {
        val pending = msg("temp_1", "me", "hello", state = DeliveryState.sending)
        val confirmed = msg("srv_1", "me", "hello", at = t0.plusSeconds(1))
        assertTrue(ApiMessageDeliveryMerge.acknowledgesPending(pending, confirmed))

        val merged = ApiMessageDeliveryMerge.mergeRemoteMessages(
            current = listOf(pending),
            remote = listOf(confirmed),
            keepPending = keepPendingRule(listOf(confirmed)),
        )
        assertEquals(1, merged.size)
        assertEquals("srv_1", merged.single().id)
    }

    @Test
    fun theSameCaptionOnADifferentPhotoDoesNotSupersede() {
        val pending = msg("temp_1", "me", "look", MessageType.image, photo("a.jpg"), DeliveryState.sending)
        val other = msg("srv_2", "me", "look", MessageType.image, photo("b.jpg"))
        assertFalse(ApiMessageDeliveryMerge.acknowledgesPending(pending, other))
    }

    @Test
    fun aDifferentTypeOrABlankSenderDoesNotSupersede() {
        val pending = msg("temp_1", "me", "hi", state = DeliveryState.sending)
        assertFalse(ApiMessageDeliveryMerge.acknowledgesPending(pending, msg("srv_3", "me", "hi", MessageType.image)))
        assertFalse(ApiMessageDeliveryMerge.acknowledgesPending(pending, msg("srv_4", "", "hi")))
    }

    @Test
    fun theRealtimeEchoRuleIsTheSameRule() {
        // The realtime path calls the same helper; this pins the property it must keep.
        val pending = msg("temp_1", "me", "ok", state = DeliveryState.sending)
        assertTrue(ApiMessageDeliveryMerge.acknowledgesPending(pending, msg("srv_1", "me", "ok")))
        assertFalse(ApiMessageDeliveryMerge.acknowledgesPending(pending, msg("srv_2", "them", "ok")))
    }
}

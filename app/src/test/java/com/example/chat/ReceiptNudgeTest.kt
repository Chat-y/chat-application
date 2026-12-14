package com.example.chat

import com.example.chat.notifications.PushEnvelope
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Delivery and read ticks for the sender (14 Dec 2026).
 *
 * A tick only moves when the sender's own app fetches the room, and the server pushes nothing when a
 * receipt changes - so someone who sends a message and puts the phone down sees one tick until they
 * look again. Two client-side things close as much of that as the client can:
 *
 *  1. a receipt nudge is routed as "check in", so the day the backend starts sending one the app
 *     already reacts to it (the server half is a deploy item, not code in this repo);
 *  2. picking the phone up refetches the open conversation, because that is the moment the ticks are
 *     being looked at.
 */
class ReceiptNudgeTest {

    private val binding = "3f2b9c1e-4a5d-4c6b-8e7f-0123456789ab"

    @Test
    fun aReceiptNudgeMeansCheckIn() {
        assertEquals(
            PushEnvelope.Route.Sync(binding),
            PushEnvelope.route(mapOf("type" to "receipt", "account_binding" to binding)),
        )
    }

    @Test
    fun aReceiptNudgeStillNeedsAWellFormedBinding() {
        assertEquals(PushEnvelope.Route.Ignore, PushEnvelope.route(mapOf("type" to "receipt")))
        assertEquals(
            PushEnvelope.Route.Ignore,
            PushEnvelope.route(mapOf("type" to "receipt", "account_binding" to "not-a-uuid")),
        )
    }

    @Test
    fun anUnknownTypeIsStillIgnored() {
        assertEquals(
            PushEnvelope.Route.Ignore,
            PushEnvelope.route(mapOf("type" to "typing", "account_binding" to binding)),
        )
        assertFalse(
            PushEnvelope.route(mapOf("type" to "receipt", "account_binding" to binding)) == PushEnvelope.Route.Ignore,
        )
    }

    @Test
    fun resumeAlwaysRefetchesTheOpenConversation() {
        val source = File(if (File("app/src/main").exists()) "app/src/main" else "src/main")
            .resolve("kotlin/com/example/chat/data/api/ApiBackendService.kt").readText()
        val resume = source.substringAfter("fun onAppResumed()").substringBefore("Wipes published chat caches")
        assertTrue(resume.contains("activeConversationId?.takeIf { it.isNotEmpty() }?.let { id ->"))
        assertTrue(resume.contains("loadMessagesIfNeeded(id, force = true)"))
        // The old condition skipped the fetch whenever the socket was up and the room was already
        // synced, which is exactly the case where the ticks are stale but nothing looks wrong.
        assertFalse(resume.contains("if (!realtime.isConnected || id in dirtyRooms || !syncedRooms.containsKey(id))"))
    }
}

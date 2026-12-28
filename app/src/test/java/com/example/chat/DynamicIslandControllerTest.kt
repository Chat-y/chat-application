package com.example.chat

import com.example.chat.data.network.TransferDirection
import com.example.chat.data.network.TransferItem
import com.example.chat.data.network.TransferKind
import com.example.chat.data.network.TransferStatus
import com.example.chat.ui.island.ChatyIslandTransfers
import com.example.chat.ui.island.DynamicIslandController
import com.example.chat.ui.island.DynamicIslandPayload
import com.example.chat.ui.island.IslandNativeBridge
import com.example.chat.ui.island.IslandPayloadType
import com.example.chat.ui.island.IslandTimerHandle
import com.example.chat.ui.island.IslandTimerScheduler
import java.time.Instant
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list of Chaty's own activities, and that every change reaches the island engine. */
class DynamicIslandControllerTest {
    private class Bridge : IslandNativeBridge {
        val log = mutableListOf<String>()
        override fun show(payload: DynamicIslandPayload) { log += "show ${payload.id}" }
        override fun withdraw(id: String) { log += "withdraw $id" }
        override fun clearAll() { log += "clear" }
    }
    private val bridge = Bridge()
    private val island = DynamicIslandController(bridge, IslandTimerScheduler { _, _ -> IslandTimerHandle {} }, TestScope())
    private fun payload(id: String, type: IslandPayloadType = IslandPayloadType.chatMessage) =
        DynamicIslandPayload(id = id, type = type, title = id, timestamp = Instant.EPOCH)

    @Test fun updateKeepsOneEntry() {
        island.postPayload(payload("call_1", IslandPayloadType.ongoingCall))
        island.postPayload(payload("call_1", IslandPayloadType.ongoingCall).copy(durationSeconds = 4))
        assertEquals(4, island.queue.single().durationSeconds)
        assertEquals(listOf("show call_1", "show call_1"), bridge.log)
    }

    @Test fun removingWithdrawsOnlyWhatWasThere() {
        island.postPayload(payload("a")); island.postPayload(payload("call_1", IslandPayloadType.incomingCall))
        bridge.log.clear()
        island.removePayloadsWhere { it.id.startsWith("call_") }
        island.removePayload("unknown")
        assertEquals(listOf("withdraw call_1"), bridge.log)
        assertEquals(listOf("a"), island.queue.map { it.id })
    }

    @Test fun messagesAreBoundedAndCallsAreKept() {
        island.postPayload(payload("call_1", IslandPayloadType.ongoingCall))
        repeat(200) { island.postPayload(payload("m$it")) }
        assertEquals(DynamicIslandController.MESSAGES_KEPT + 1, island.queue.size)
        assertTrue(island.queue.any { it.id == "call_1" })
        island.clearAll()
        assertTrue(island.queue.isEmpty())
        assertEquals("clear", bridge.log.last())
    }

    private fun item(id: String, done: Long, total: Long?, kind: TransferKind = TransferKind.image, status: TransferStatus = TransferStatus.active) =
        TransferItem(id, "$id.jpg", TransferDirection.upload, kind, total, done, 0, null, null, status, 0)

    @Test fun transfersAddUpAndIgnoreCallTraffic() {
        val items = listOf(item("a", 50, 100), item("b", 100, 200), item("c", 9, null, TransferKind.call),
            item("d", 10, 10, status = TransferStatus.completed))
        assertEquals(ChatyIslandTransfers.Summary(2, "a.jpg", 50), ChatyIslandTransfers.summarise(items, TransferDirection.upload))
        assertNull(ChatyIslandTransfers.summarise(items, TransferDirection.download))
        assertEquals(-1, ChatyIslandTransfers.summarise(listOf(item("a", 5, null)), TransferDirection.upload)?.percent)
    }
}

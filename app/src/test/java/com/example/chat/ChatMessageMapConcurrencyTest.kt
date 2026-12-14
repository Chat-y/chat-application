package com.example.chat

import com.example.chat.data.messaging.ChatMessageMap
import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.DeliveryState
import java.time.Instant
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Audit D-19 regression test.
 *
 * The per-conversation message lists used to be a plain HashMap of mutable lists written
 * under two unrelated locks and read without one. A harness that mirrored that shape lost
 * 7-11% of concurrent appends and produced an ArrayIndexOutOfBoundsException from
 * ArrayList.add. [ChatMessageMap] owns its state now: one atomic update per mutation and
 * immutable snapshots for readers. These tests hold that invariant.
 */
class ChatMessageMapConcurrencyTest {

    private fun message(id: String, at: Long, conversation: String = "c1") = ChatMessage(
        id = id,
        conversationId = conversation,
        senderId = "u1",
        text = id,
        createdAt = Instant.ofEpochMilli(at),
        deliveryState = DeliveryState.sent,
    )

    @Test
    fun concurrentAppendsFromFourThreadsLoseNothing() {
        val map = ChatMessageMap()
        val writers = 4
        val perWriter = 300
        val start = CountDownLatch(1)
        val failures = Collections.synchronizedList(mutableListOf<Throwable>())
        val pool = Executors.newFixedThreadPool(writers + 1)

        // A reader with no lock at all, like the UI and ServiceLocator call sites.
        val readUntil = System.currentTimeMillis() + 2_000
        pool.submit {
            start.await()
            try {
                while (System.currentTimeMillis() < readUntil) {
                    map["c1"]?.forEach { it.id.length }
                }
            } catch (error: Throwable) {
                failures += error
            }
        }
        repeat(writers) { writer ->
            pool.submit {
                start.await()
                for (index in 0 until perWriter) {
                    try {
                        map.append("c1", message("w$writer-$index", (writer * 1000 + index).toLong()))
                    } catch (error: Throwable) {
                        failures += error
                        return@submit
                    }
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue("writers did not finish", pool.awaitTermination(60, TimeUnit.SECONDS))

        val stored = map["c1"].orEmpty()
        assertEquals("every append must survive", writers * perWriter, stored.size)
        assertEquals("no duplicate rows", stored.size, stored.map { it.id }.toSet().size)
        assertEquals("rows stay in createdAt order", stored.sortedBy { it.createdAt }, stored)
        assertTrue("no reader or writer may throw: ${failures.map { it::class.java.name }}", failures.isEmpty())
    }

    @Test
    fun appendingTheSameMessageTwiceKeepsOneRow() {
        val map = ChatMessageMap()
        val row = message("m1", 1L)
        map.append("c1", row)
        map.append("c1", row.copy(text = "edited"))
        assertEquals(1, map["c1"]?.size)
        assertEquals("an existing row is not replaced by append", "m1", map["c1"]?.first()?.text)
    }

    @Test
    fun aConversationThatWasNeverLoadedStaysAbsent() {
        val map = ChatMessageMap()
        map.append("c2", message("m1", 1L, conversation = "c2"))
        // The app treats a present-but-empty entry as "this conversation is loaded".
        map.removeWhere("c1") { true }
        map.putMessage("c1", message("m9", 9L))
        map.updateIfPresent("c1") { it }
        assertNull(map["c1"])
        assertTrue(map.containsKey("c2"))
        assertFalse(map.containsKey("c1"))
    }

    @Test
    fun updatesApplyToTheLatestSnapshotNotAStaleCopy() {
        val map = ChatMessageMap()
        map.append("c1", message("a", 1L))
        map.update("c1") { current -> current + message("b", 2L) }
        map.putMessage("c1", message("a", 1L).copy(text = "edited"))
        assertEquals(listOf("a", "b"), map["c1"]?.map { it.id })
        assertEquals("edited", map["c1"]?.first()?.text)
    }
}

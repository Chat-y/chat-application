package com.example.chat

import com.example.chat.data.api.PendingReadReceipts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A read clears the local badge immediately, so a failed acknowledgement needs a queue
 *  of its own or the sender never sees "read" at all. */
class PendingReadReceiptsTest {

    @Test
    fun aRoomIsQueuedOnceHoweverOftenItIsRead() {
        val queue = PendingReadReceipts()
        assertTrue(queue.add("room-a"))
        assertFalse(queue.add("room-a"))
        assertEquals(listOf("room-a"), queue.snapshot())
    }

    @Test
    fun aBlankRoomIsNeverQueued() {
        val queue = PendingReadReceipts()
        assertFalse(queue.add(""))
        assertFalse(queue.add("   "))
        assertEquals(0, queue.size)
    }

    @Test
    fun aSentReadLeavesTheQueueAndMarksItDirty() {
        val queue = PendingReadReceipts()
        queue.add("room-a")
        queue.markPersisted()
        assertFalse(queue.isDirty())
        queue.remove("room-a")
        assertEquals(0, queue.size)
        assertTrue("the removal has to reach the store too", queue.isDirty())
        queue.remove("room-a")
        assertEquals(0, queue.size)
    }

    @Test
    fun theQueueKeepsTheOrderRoomsWereReadAndDropsTheOldest() {
        val queue = PendingReadReceipts(capacity = 3)
        for (room in listOf("one", "two", "three", "four")) queue.add(room)
        assertEquals(listOf("two", "three", "four"), queue.snapshot())
    }

    @Test
    fun aRestoreMergesWithWhatThisSessionAlreadyQueued() {
        val queue = PendingReadReceipts()
        queue.add("read-now")
        queue.restore(listOf("from-store", "read-now"))
        assertEquals(listOf("read-now", "from-store"), queue.snapshot())
    }

    @Test
    fun clearingLeavesNothingBehindForTheNextAccount() {
        val queue = PendingReadReceipts()
        queue.add("room-a")
        queue.clear()
        assertEquals(0, queue.size)
        assertFalse(queue.isDirty())
    }
}

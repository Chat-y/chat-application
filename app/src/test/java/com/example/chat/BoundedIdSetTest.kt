package com.example.chat

import com.example.chat.core.util.BoundedIdSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bounded admission set (14 Dec 2026).
 *
 * It answers one question - "have I already posted a notification for this message?" - and used to
 * answer it with a set that grew for the life of the process. These cases pin the behaviour that has
 * to survive the bound: a duplicate is still rejected, the newest ids are still known, and the oldest
 * are the ones that go.
 */
class BoundedIdSetTest {

    @Test
    fun aRepeatedIdIsRejected() {
        val set = BoundedIdSet(4)
        assertTrue(set.add("m1"))
        assertFalse(set.add("m1"))
        assertEquals(1, set.size)
    }

    @Test
    fun theOldestIdsAreTheOnesEvicted() {
        val set = BoundedIdSet(3)
        listOf("m1", "m2", "m3").forEach { assertTrue(set.add(it)) }
        assertTrue(set.add("m4"))
        assertEquals(3, set.size)
        assertFalse(set.contains("m1"))
        assertTrue(set.contains("m2"))
        assertTrue(set.contains("m3"))
        assertTrue(set.contains("m4"))
    }

    @Test
    fun anEvictedIdCanBeAdmittedAgain() {
        // If a message really is re-fetched after eviction, admitting it again is correct: the post is
        // per-conversation tagged, so it replaces rather than stacks.
        val set = BoundedIdSet(2)
        set.add("m1"); set.add("m2"); set.add("m3")
        assertFalse(set.contains("m1"))
        assertTrue(set.add("m1"))
    }

    @Test
    fun itStaysBoundedUnderAStreamOfIds() {
        val set = BoundedIdSet(50)
        repeat(5_000) { set.add("m$it") }
        assertEquals(50, set.size)
        assertTrue(set.contains("m4999"))
        assertFalse(set.contains("m0"))
    }

    @Test
    fun itBehavesAsAReadOnlySetForCallersThatOnlyCompare() {
        val set = BoundedIdSet(4)
        set.add("a"); set.add("b")
        val asSet: Set<String> = set
        assertTrue("a" in asSet)
        assertTrue(asSet.containsAll(listOf("a", "b")))
        assertEquals(listOf("a", "b"), asSet.toList())
    }

    @Test
    fun iterationIsASnapshotSoAConcurrentAddCannotBreakIt() {
        val set = BoundedIdSet(1_000)
        set.add("before")
        val iterator = set.iterator()
        set.add("after")
        // The snapshot was taken before the second add, so the iterator still walks the first state.
        assertEquals(listOf("before"), iterator.asSequence().toList())
    }

    @Test
    fun clearEmptiesIt() {
        val set = BoundedIdSet(4)
        set.add("a")
        set.clear()
        assertEquals(0, set.size)
        assertFalse(set.contains("a"))
    }

    @Test
    fun aNonPositiveBoundIsRefused() {
        var threw = false
        try {
            BoundedIdSet(0)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }
}

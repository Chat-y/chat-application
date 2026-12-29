package com.example.chat

import com.example.chat.ui.chats.detail.ReplyThreadEditor
import com.example.chat.ui.chats.detail.ReplyThreadPolicy
import org.junit.Assert.*
import org.junit.Test

class ReplyThreadPolicyTest {
    @Test fun everyReplyFinishesVisibleIncludingLongThreads() {
        for (count in listOf(1, 8, 25, 100, 1000)) {
            for (index in 0 until count) assertEquals(1f, ReplyThreadPolicy.rise(1f, index), 0f)
        }
    }
    @Test fun motionIsBoundedMonotonicAndRespectsReducedMotion() {
        for (index in listOf(0, 7, 8, 25, 99)) {
            var last = 0f
            for (step in -10..110) {
                val actual = ReplyThreadPolicy.rise(step / 100f, index)
                assertTrue(actual in 0f..1f && actual >= last)
                assertEquals(1f, ReplyThreadPolicy.rise(step / 100f, index, true), 0f)
                last = actual
            }
        }
    }
    @Test fun oldFocusedReplyDoesNotJumpToLatest() {
        val ids = (0..99).map { "reply-$it" }
        assertEquals(2, ReplyThreadPolicy.initialIndex(ids, "reply-2"))
        assertEquals(99, ReplyThreadPolicy.initialIndex(ids, null))
        assertEquals(99, ReplyThreadPolicy.initialIndex(ids, "missing"))
        assertEquals(0, ReplyThreadPolicy.initialIndex(emptyList(), null))
    }
    @Test fun followsNewReplyOnlyAtThePreviousTailAndNotWhileDragging() {
        assertTrue(ReplyThreadPolicy.followsNewReply("a", "b", listOf("x", "a"), false))
        assertFalse(ReplyThreadPolicy.followsNewReply("a", "b", listOf("x"), false))
        assertFalse(ReplyThreadPolicy.followsNewReply("a", "b", listOf("a"), true))
        assertFalse(ReplyThreadPolicy.followsNewReply("a", "a", listOf("a"), false))
        assertFalse(ReplyThreadPolicy.followsNewReply(null, "b", listOf("b"), false))
    }
    @Test fun nestedReplyHasOriginalRootBeforeItsChronologicalReplies() {
        assertEquals(listOf("root", "first", "second", "nested"), ReplyThreadPolicy.chainIds(
            listOf("first", "root", "second", "nested", "unrelated"),
            mapOf("first" to "root", "second" to "root", "nested" to "first"), "nested"))
    }
    @Test fun omittedProtectedAncestorDoesNotPullInItsOtherBranches() {
        assertEquals(listOf("target", "child"), ReplyThreadPolicy.chainIds(listOf("target", "other", "child"),
            mapOf("target" to "not-readable", "other" to "not-readable", "child" to "target"), "target"))
        assertTrue(ReplyThreadPolicy.chainIds(listOf("target"), emptyMap(), "not-readable").isEmpty())
    }
    @Test fun longAndCyclicLinksTerminateWithUniqueIds() {
        val ids = (0..1000).map { "r$it" }
        val parent = (1..1000).associate { "r$it" to "r${it - 1}" }
        assertEquals(ids, ReplyThreadPolicy.chainIds(ids + "r500", parent, "r1000"))
        val cycle = ReplyThreadPolicy.chainIds(listOf("a", "b", "c"), mapOf("a" to "b", "b" to "a", "c" to "a"), "a")
        assertEquals(setOf("a", "b", "c"), cycle.toSet())
        assertEquals(3, cycle.size)
    }

    @Test fun blankAndDuplicateSubmitsAreBlocked() {
        assertNull(ReplyThreadEditor("m").changed("  ").begin())
        assertNull(ReplyThreadEditor("").changed("text").begin())
        val started = checkNotNull(ReplyThreadEditor("m").changed("  text\n").begin())
        assertNull(started.begin())
        assertEquals("m", started.targetId)
        assertEquals("  text\n", started.pending?.text)
    }
    @Test fun unconfirmedSendKeepsExactDraftAndTarget() {
        val started = checkNotNull(ReplyThreadEditor("m").changed("  text\n").begin())
        val failed = started.finished(checkNotNull(started.pending), false)
        assertEquals("  text\n", failed.text)
        assertEquals("m", failed.targetId)
        assertNull(failed.pending)
        assertTrue(failed.needsCheck)
        assertNotNull(failed.begin())
    }
    @Test fun confirmedSendClearsOnlyUnchangedDraft() {
        val started = checkNotNull(ReplyThreadEditor("m").changed("sent").begin())
        val submitted = checkNotNull(started.pending)
        val complete = started.finished(submitted, true)
        assertEquals("", complete.text)
        assertFalse(complete.needsCheck)
        assertEquals("new", started.changed("new").finished(submitted, true).text)
        assertEquals("sent", started.changed("new").changed("sent").finished(submitted, true).text)
    }
    @Test fun failureWhileTypingRetainsBothDraftsAndRestoresWithoutDiscarding() {
        val started = checkNotNull(ReplyThreadEditor("m").changed("original").begin())
        val failed = started.changed("new").finished(checkNotNull(started.pending), false)
        assertEquals("new", failed.text)
        assertEquals(listOf("original"), failed.recovery)
        val restored = failed.restoreEarlier()
        assertEquals("original", restored.text)
        assertEquals(listOf("new"), restored.recovery)
    }
    @Test fun inaccessibleThreadCanHandoffOneDraftWithoutDiscardingAnother() {
        val initial = ReplyThreadEditor("unavailable", text = "new", recovery = listOf("old"))
        val (text, remaining) = checkNotNull(initial.takeDraftForComposer())
        assertEquals("new", text)
        assertEquals("", remaining.text)
        assertEquals(listOf("old"), remaining.recovery)
        val (previous, final) = checkNotNull(remaining.takeDraftForComposer())
        assertEquals("old", previous)
        assertTrue(final.recovery.isEmpty())
        assertNull(checkNotNull(initial.begin()).takeDraftForComposer())
    }
    @Test fun staleCompletionCannotModifyAnotherSubmission() {
        val started = checkNotNull(ReplyThreadEditor("m").changed("first").begin())
        val other = ReplyThreadEditor.Submission("other", 99)
        assertEquals(started, started.finished(other, true))
        assertEquals(started, started.finished(other, false))
    }
}

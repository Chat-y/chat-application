package com.example.chat

import com.example.chat.notifications.PushSyncDedupe
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One sync per push (14 Dec 2026).
 *
 * A message nudge is handled twice by design: the FCM callback syncs inline so the notification
 * appears while the process is alive, and it enqueues a durable continuation for the case where the
 * OS kills the process first. The continuation carries the moment its push arrived; it may only
 * stand down when a sync started at or after that moment, because only such a sync read the state
 * the push announced.
 */
class PushSyncDedupeTest {

    @Test
    fun aSyncThatStartedAfterThePushCoversIt() {
        assertTrue(PushSyncDedupe.alreadyCovered(enqueuedAtMs = 1_000L, lastSyncStartedAt = 1_000L))
        assertTrue(PushSyncDedupe.alreadyCovered(enqueuedAtMs = 1_000L, lastSyncStartedAt = 1_001L))
        assertTrue(PushSyncDedupe.alreadyCovered(enqueuedAtMs = 1_000L, lastSyncStartedAt = 1_000L + PushSyncDedupe.MAX_GAP_MS))
    }

    @Test
    fun aSyncThatStartedEarlierDoesNotCoverALaterPush() {
        // The nudge arrived during a sync that had already read the conversations: it needs its own pass.
        assertFalse(PushSyncDedupe.alreadyCovered(enqueuedAtMs = 1_000L, lastSyncStartedAt = 999L))
        assertFalse(PushSyncDedupe.alreadyCovered(enqueuedAtMs = 1_000L, lastSyncStartedAt = 0L))
    }

    @Test
    fun aGapTooLargeToBeTheSameMomentNeverSuppresses() {
        assertFalse(
            PushSyncDedupe.alreadyCovered(
                enqueuedAtMs = 1_000L,
                lastSyncStartedAt = 1_000L + PushSyncDedupe.MAX_GAP_MS + 1L,
            ),
        )
        // A marker from a previous boot, or a clock that jumped forward.
        assertFalse(PushSyncDedupe.alreadyCovered(enqueuedAtMs = 1_000L, lastSyncStartedAt = 86_400_000L))
    }

    @Test
    fun noMarkerOrNoTokenMeansSync() {
        assertFalse(PushSyncDedupe.alreadyCovered(enqueuedAtMs = null, lastSyncStartedAt = 5_000L))
        assertFalse(PushSyncDedupe.alreadyCovered(enqueuedAtMs = 1_000L, lastSyncStartedAt = null))
        assertFalse(PushSyncDedupe.alreadyCovered(enqueuedAtMs = null, lastSyncStartedAt = null))
    }
}

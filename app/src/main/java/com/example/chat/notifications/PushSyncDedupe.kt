package com.example.chat.notifications

import android.content.Context

/**
 * One sync per push (14 Dec 2026).
 *
 * A message nudge is handled twice on purpose: the FCM callback syncs inline, so a background
 * notification appears while the process is alive, and it also enqueues a durable continuation in
 * case the OS kills the process before the sync finishes. Both used to run a full sync, so every
 * push cost two `GET /chat/rooms` passes plus up to ten room fetches.
 *
 * The continuation can tell that the callback already did the work: it carries the moment its push
 * arrived, and a sync that STARTED at or after that moment necessarily read the state that push was
 * about. A sync that started earlier does not count, which is why this compares start times rather
 * than "was there a sync recently" - a nudge that arrives during a sync must still get its own pass,
 * or the message it announced would wait for the next push.
 */
object PushSyncDedupe {
    /** Beyond this the two timestamps are not about the same moment (a clock jump, or a work item
     *  from a previous boot). Never suppress on a gap that large. */
    const val MAX_GAP_MS = 60_000L

    fun alreadyCovered(enqueuedAtMs: Long?, lastSyncStartedAt: Long?): Boolean {
        if (enqueuedAtMs == null || lastSyncStartedAt == null) return false
        if (lastSyncStartedAt < enqueuedAtMs) return false
        return lastSyncStartedAt - enqueuedAtMs <= MAX_GAP_MS
    }
}

/**
 * Persisted "a sync for this account started at" marker. Persisted because the continuation runs in
 * a fresh process after the callback's process was killed, and wall clock because it has to survive
 * that restart; the comparison above rejects the cases where a wall clock is not trustworthy.
 */
object PushSyncMarker {
    private const val PREFS = "push_sync_marker_v1"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun markStarted(context: Context, accountKey: String?, at: Long = System.currentTimeMillis()) {
        val key = accountKey ?: return
        runCatching { prefs(context).edit().putLong(key, at).apply() }
    }

    fun lastStarted(context: Context, accountKey: String?): Long? {
        val key = accountKey ?: return null
        return runCatching { prefs(context).getLong(key, 0L).takeIf { it > 0L } }.getOrNull()
    }
}

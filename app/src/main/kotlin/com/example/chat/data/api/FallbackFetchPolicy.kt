package com.example.chat.data.api

/** When the realtime socket is down the foreground loop polls instead, every
 *  4 seconds. That poll has to stay bounded.
 *
 *  The focused conversation is fetched on every tick, because a message the
 *  user is looking at should not wait: the request is one page, not the room.
 *  Every other split-active conversation waits for [DEFAULT_MIN_INTERVAL_MS],
 *  and a room that a push or a socket drop marked dirty is fetched at once. */
internal object FallbackFetchPolicy {
    const val DEFAULT_MIN_INTERVAL_MS = 30_000L

    fun shouldFetch(
        isDirty: Boolean,
        isOpenConversation: Boolean,
        nowMs: Long,
        lastFetchMs: Long?,
        minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    ): Boolean = isDirty || isOpenConversation || lastFetchMs == null || nowMs - lastFetchMs >= minIntervalMs
}

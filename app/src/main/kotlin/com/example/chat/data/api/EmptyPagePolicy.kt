package com.example.chat.data.api

/** Whether an empty page may replace a room that still holds messages.
 *
 *  A 200 that carries no messages is not proof that the room is empty: a
 *  backend hiccup, a proxy, or a room re-created under a new id can all answer
 *  empty. Applying that wipes the visible conversation and persists the empty
 *  result, which reads to the user as lost history. The first empty answer is
 *  therefore refused and counted; a second consecutive one is accepted, so a
 *  genuine remote clear still lands on the next refresh.
 *
 *  [localHistoryKnown] is the other half of "does this room hold anything". A
 *  process that has not read this room's local snapshot cannot see its rows, and
 *  an empty count then means "not loaded here", not "empty": the socket-connect
 *  refresh, a lifecycle refetch and a direct loadMessages can all run before the
 *  room is hydrated, and applying their empty page would persist it over a cache
 *  that still has the history. Unknown counts as holding until it is known. */
internal object EmptyPagePolicy {
    const val STRIKES_BEFORE_APPLYING = 2

    fun mayApply(
        heldMessages: Int,
        consecutiveEmptyPages: Int,
        localHistoryKnown: Boolean = true,
    ): Boolean = (heldMessages <= 0 && localHistoryKnown) ||
        consecutiveEmptyPages >= STRIKES_BEFORE_APPLYING
}

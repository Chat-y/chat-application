package com.example.chat.data.api

/** Whether an empty page may replace a room that still holds messages.
 *
 *  A 200 that carries no messages is not proof that the room is empty: a
 *  backend hiccup, a proxy, or a room re-created under a new id can all answer
 *  empty. Applying that wipes the visible conversation and persists the empty
 *  result, which reads to the user as lost history. The first empty answer is
 *  therefore refused and counted; a second consecutive one is accepted, so a
 *  genuine remote clear still lands on the next refresh. */
internal object EmptyPagePolicy {
    const val STRIKES_BEFORE_APPLYING = 2

    fun mayApply(heldMessages: Int, consecutiveEmptyPages: Int): Boolean =
        heldMessages <= 0 || consecutiveEmptyPages >= STRIKES_BEFORE_APPLYING
}

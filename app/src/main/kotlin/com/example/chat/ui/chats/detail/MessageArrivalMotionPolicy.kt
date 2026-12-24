package com.example.chat.ui.chats.detail

import com.example.chat.core.messages.ConversationArrivalPolicy

/**
 * Chooses which rows may move into place. Visual only: it never affects read state, unread counts,
 * scrolling or sending. Opening a chat, loading earlier history, receipts, edits and swapping a
 * local ID for the server's all return nothing.
 */
class MessageArrivalMotionPolicy {
    private var known: Set<String> = emptySet()
    private var primed = false

    /** Call once per new ID list. [settled] is false until the opening position is established. */
    fun arrivals(ids: List<String>, settled: Boolean): Set<String> {
        val previous = known
        val wasPrimed = primed
        val current = ids.toSet()
        known = current
        primed = settled
        if (!settled || !wasPrimed) return emptySet()
        val added = ConversationArrivalPolicy.appendedIds(previous, ids)
        if (added.isEmpty()) return emptySet()
        // A row that vanished as another appeared is one message changing identity.
        val replaced = previous.count { it !in current }
        val fresh = added.drop(replaced)
        // A burst reads as one movement: only its newest row animates.
        return if (fresh.size > BURST) setOf(fresh.last()) else fresh.toSet()
    }

    companion object {
        const val BURST = 2
        const val OUTGOING_RISE_DP = 8f
        const val INCOMING_RISE_DP = 5f
        const val START_SCALE = 0.98f
    }
}

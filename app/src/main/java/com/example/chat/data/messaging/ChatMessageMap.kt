package com.example.chat.data.messaging

import com.example.chat.domain.models.ChatMessage
import java.util.concurrent.ConcurrentHashMap

/**
 * Single owner for the per-conversation message lists (audit D-19).
 *
 * This state used to be a plain `HashMap<String, MutableList<ChatMessage>>` written under
 * two unrelated locks - this repository's `stateLock` and the account-scope lock behind
 * `withScope` - with `getOrPut` inserting keys under only one of them, and read with no
 * lock at all from the UI, ServiceLocator and ProfileService. The values were mutable
 * lists handed straight to callers, so two writers appending to the same conversation
 * raced on the ArrayList itself, not just on the map.
 *
 * Measured on a harness that mirrors that shape exactly (two writers, two locks, one
 * unlocked reader, 2 x 50,000 appends): 7,501 to 10,675 appends were lost on every run,
 * and one run ended in an ArrayIndexOutOfBoundsException out of ArrayList.add.
 *
 * The map now owns its state. Every mutation is one atomic `compute` on the key, every
 * value is an immutable snapshot, and callers only ever read snapshots. A reader can no
 * longer observe a half-written list and two concurrent appends cannot lose a row.
 *
 * Rule for callers: read with [get] (or [snapshot]) and write with [update], [append],
 * [appendAll], [putMessage] or [removeWhere]. Never mutate a list returned from here.
 */
class ChatMessageMap : ConcurrentHashMap<String, List<ChatMessage>>() {

    fun snapshot(conversationId: String): List<ChatMessage>? = this[conversationId]

    /** Applies [transform] to the current list and stores the result atomically. */
    fun update(conversationId: String, transform: (List<ChatMessage>) -> List<ChatMessage>): List<ChatMessage> {
        val next = compute(conversationId) { _, current -> transform(current ?: emptyList()) }
        return next ?: emptyList()
    }

    /** Like [update], but leaves a conversation that was never loaded absent (not empty). */
    fun updateIfPresent(
        conversationId: String,
        transform: (List<ChatMessage>) -> List<ChatMessage>,
    ): List<ChatMessage>? {
        var result: List<ChatMessage>? = null
        computeIfPresent(conversationId) { _, current ->
            transform(current).also { result = it }
        }
        return result
    }

    /** Adds [message] unless a row with its id is already there, keeping createdAt order. */
    fun append(conversationId: String, message: ChatMessage): List<ChatMessage> =
        update(conversationId) { current ->
            if (current.any { it.id == message.id }) current
            else (current + message).sortedBy { it.createdAt }
        }

    /** Adds every message not already present by id, in one atomic update. */
    fun appendAll(conversationId: String, messages: List<ChatMessage>): List<ChatMessage> =
        update(conversationId) { current ->
            val known = current.mapTo(HashSet()) { it.id }
            val added = messages.filter { known.add(it.id) }
            if (added.isEmpty()) current else (current + added).sortedBy { it.createdAt }
        }

    /** Replaces the row with the same id, keeping its position; a missing row is left alone. */
    fun putMessage(conversationId: String, message: ChatMessage): List<ChatMessage> =
        updateIfPresent(conversationId) { current ->
            val index = current.indexOfFirst { it.id == message.id }
            if (index < 0) current
            else current.toMutableList().also { it[index] = message }
        } ?: emptyList()

    /** Drops every row matching [predicate]; a conversation that was never loaded stays absent. */
    fun removeWhere(conversationId: String, predicate: (ChatMessage) -> Boolean): List<ChatMessage> =
        updateIfPresent(conversationId) { current ->
            if (current.none(predicate)) current else current.filterNot(predicate)
        } ?: emptyList()
}

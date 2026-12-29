package com.example.chat.ui.chats.detail

/** The thread reveal and viewport decisions are independent of Compose and testable. */
internal object ReplyThreadPolicy {
    fun rise(reveal: Float, index: Int, reducedMotion: Boolean = false): Float {
        if (reducedMotion) return 1f
        val delay = index.coerceIn(0, 7) * 0.04f
        return ((reveal.coerceIn(0f, 1f) - delay) / (1f - delay)).coerceIn(0f, 1f)
    }

    /** IDs must already be readable, conversation-scoped and in timeline order. */
    fun chainIds(orderedIds: List<String>, parents: Map<String, String?>, anchorId: String): List<String> {
        val order = orderedIds.distinct()
        val available = order.toHashSet()
        if (anchorId !in available) return emptyList()
        var root = anchorId
        val seen = mutableSetOf(root)
        while (true) {
            val parent = parents[root] ?: break
            if (parent !in available || !seen.add(parent)) break
            root = parent
        }
        val children = order.groupBy { parents[it] }
        val connected = mutableSetOf(root)
        val queue = ArrayDeque<String>().apply { add(root) }
        while (queue.isNotEmpty()) {
            for (child in children[queue.removeFirst()].orEmpty()) {
                if (connected.add(child)) queue.addLast(child)
            }
        }
        return listOf(root) + order.filter { it != root && it in connected }
    }

    fun initialIndex(ids: List<String>, focusId: String?): Int =
        ids.indexOfFirst { it == focusId }.takeIf { it >= 0 } ?: ids.lastIndex.coerceAtLeast(0)

    fun followsNewReply(previousLast: String?, nextLast: String?, visible: List<String>, scrolling: Boolean): Boolean =
        !scrolling && previousLast != null && nextLast != null && previousLast != nextLast && previousLast in visible
}

/** One local draft per opened thread/target. Sending never retargets or clears unconfirmed text. */
internal data class ReplyThreadEditor(
    val targetId: String,
    val text: String = "",
    val revision: Int = 0,
    val pending: Submission? = null,
    val recovery: List<String> = emptyList(),
    val needsCheck: Boolean = false,
) {
    data class Submission(val text: String, val revision: Int)

    fun changed(value: String): ReplyThreadEditor =
        if (value == text) this else copy(text = value, revision = revision + 1)

    fun begin(): ReplyThreadEditor? = if (pending != null || text.isBlank() || targetId.isBlank()) null
        else copy(pending = Submission(text, revision), needsCheck = false)

    fun finished(submission: Submission, confirmed: Boolean): ReplyThreadEditor {
        if (pending != submission) return this
        return if (confirmed) {
            copy(text = if (revision == submission.revision) "" else text, pending = null, needsCheck = false)
        } else {
            val keep = if (text != submission.text) (recovery + submission.text).distinct() else recovery
            copy(pending = null, recovery = keep, needsCheck = true)
        }
    }

    /** Explicit handoff to an empty main composer when the original thread is no longer readable. */
    fun takeDraftForComposer(): Pair<String, ReplyThreadEditor>? {
        if (pending != null) return null
        if (text.isNotBlank()) return text to copy(text = "", revision = revision + 1)
        val earlier = recovery.firstOrNull() ?: return null
        return earlier to copy(recovery = recovery.drop(1), revision = revision + 1)
    }

    fun restoreEarlier(): ReplyThreadEditor {
        val previous = recovery.firstOrNull() ?: return this
        val rest = recovery.drop(1) + listOf(text).filter { it.isNotBlank() && it != previous }
        return copy(text = previous, revision = revision + 1, recovery = rest.distinct())
    }
}

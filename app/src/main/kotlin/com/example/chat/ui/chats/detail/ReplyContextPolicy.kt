package com.example.chat.ui.chats.detail

import com.example.chat.core.messages.ViewOnceTextPolicy
import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.MessageType

/**
 * Local view of the messages explicitly linked to a reply target. Links are replyToMessageId only:
 * never matching text, times, names, other rooms or inferred topics. Nothing here is persisted,
 * sent or logged, and it does not decide whether a reply may be sent.
 */
data class ReplyContext(
    val targetId: String,
    /** The live target, or null once it is no longer readable. */
    val target: ChatMessage?,
    /** First available ancestor to direct parent. */
    val ancestors: List<ChatMessage>,
    /** A link points to a message that is not loaded or no longer readable. */
    val hasMissingAncestor: Boolean,
    /** Other loaded messages linked to the same branch, in timeline order. */
    val related: List<ChatMessage>,
) {
    /** Ancestors nearest the target, then the target. The target is never dropped. */
    fun compact(limit: Int = ReplyContextPolicy.COMPACT_LIMIT): List<ChatMessage> {
        val shown = target ?: return emptyList()
        return ancestors.takeLast((limit - 1).coerceAtLeast(0)) + shown
    }

    /** Linked messages the compact panel leaves out. */
    fun hiddenCount(limit: Int = ReplyContextPolicy.COMPACT_LIMIT): Int =
        if (target == null) 0 else ancestors.size + 1 + related.size - compact(limit).size
}

object ReplyContextPolicy {
    const val COMPACT_LIMIT = 3
    const val MAX_ANCESTORS = 24
    const val MAX_RELATED = 60

    /** Mirrors the existing submit check, so the panel never shows what a send would refuse. */
    fun readable(message: ChatMessage, conversationId: String): Boolean =
        message.id.isNotBlank() && message.conversationId == conversationId &&
            message.type != MessageType.system &&
            !message.isDeletedForMe && !message.isDeletedForEveryone && !message.isRevokedBySender &&
            message.metadata["view_once"].let { it == null || it == false } &&
            !ViewOnceTextPolicy.restricted(message.metadata)

    fun resolve(messages: List<ChatMessage>, conversationId: String, targetId: String): ReplyContext {
        // First occurrence wins, so a duplicate ID resolves the same way every time.
        val byId = LinkedHashMap<String, ChatMessage>(messages.size)
        for (m in messages) if (readable(m, conversationId)) byId.putIfAbsent(m.id, m)
        val target = byId[targetId]
            ?: return ReplyContext(targetId, null, emptyList(), hasMissingAncestor = false, related = emptyList())

        val visited = hashSetOf(target.id)
        val up = ArrayList<ChatMessage>()
        var missing = false
        var parentId = target.replyToMessageId?.takeIf { it.isNotBlank() }
        while (parentId != null) {
            if (parentId in visited) break // cycle: stop at the first repeat
            if (up.size >= MAX_ANCESTORS) { missing = true; break }
            val parent = byId[parentId]
            if (parent == null) { missing = true; break }
            visited += parent.id
            up += parent
            parentId = parent.replyToMessageId?.takeIf { it.isNotBlank() }
        }
        val ancestors = up.asReversed().toList()

        // Everything else hanging off the same root. Timeline order is the caller's list order.
        val children = HashMap<String, MutableList<String>>()
        for (m in byId.values) {
            val link = m.replyToMessageId?.takeIf { it.isNotBlank() } ?: continue
            children.getOrPut(link) { ArrayList() } += m.id
        }
        val branch = HashSet<String>()
        val queue = ArrayDeque(visited)
        while (queue.isNotEmpty() && branch.size < MAX_RELATED) {
            for (child in children[queue.removeFirst()].orEmpty()) {
                if (branch.size >= MAX_RELATED) break
                if (child !in visited && branch.add(child)) queue += child
            }
        }
        return ReplyContext(targetId, target, ancestors, missing, byId.values.filter { it.id in branch })
    }

    /** One plain line. Attachments are named by type and never previewed. */
    fun excerpt(message: ChatMessage): String {
        val text = message.text.removePrefix("[POLL] ").replace(WHITESPACE, " ").trim()
        val kind = when (message.type) {
            MessageType.image -> "Photo"
            MessageType.video -> "Video"
            MessageType.audio -> "Voice message"
            MessageType.document -> message.attachment?.name?.takeIf { it.isNotBlank() } ?: "Document"
            MessageType.location -> "Location"
            MessageType.contact -> "Contact"
            MessageType.taskCard -> "Task"
            MessageType.text, MessageType.system -> null
        }
        return when {
            kind == null -> text.ifEmpty { "Message" }
            text.isEmpty() -> kind
            message.type == MessageType.location || message.type == MessageType.contact -> kind
            else -> "$kind: $text"
        }
    }

    private val WHITESPACE = Regex("\\s+")
}

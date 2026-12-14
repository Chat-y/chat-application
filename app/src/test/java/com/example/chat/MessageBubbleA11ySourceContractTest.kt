package com.example.chat

import com.example.chat.ui.chats.detail.MessageBubbleActions
import com.example.chat.ui.chats.detail.MessageBubbleLabels
import com.example.chat.ui.chats.detail.messageBubbleActionLabels
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source guard for audit A-01. TalkBack traversal and pointer dispatch still need Android
 * proof; this holds the contract that a bubble publishes an action at all, and that the
 * labels stay in a stable announcement order.
 */
class MessageBubbleA11ySourceContractTest {
    private fun source(): String {
        val path = "app/src/main/kotlin/com/example/chat/ui/chats/detail/MessageBubble.kt"
        return listOf(File(path), File("../$path")).first { it.exists() }.readText()
    }

    /** Standard bubble, emoji-only bubble and the deleted placeholder each carry the contract. */
    @Test fun everyBubbleVariantPublishesActions() {
        val sites = Regex("""\n\s+\.messageBubbleSemantics\(""").findAll(source()).count()
        assertEquals(3, sites)
    }

    @Test fun touchGesturesStayOwnedByPointerInput() {
        assertTrue(source().contains("detectTapGestures("))
    }

    @Test fun labelsFollowTheAvailableActions() {
        assertEquals(emptyList<String>(), messageBubbleActionLabels(MessageBubbleActions()))
        assertEquals(
            listOf(MessageBubbleLabels.OPTIONS),
            messageBubbleActionLabels(MessageBubbleActions(options = {})),
        )
        assertEquals(
            listOf(MessageBubbleLabels.OPTIONS, MessageBubbleLabels.REPLY),
            messageBubbleActionLabels(MessageBubbleActions(options = {}, reply = {})),
        )
        assertEquals(
            listOf(MessageBubbleLabels.OPTIONS, MessageBubbleLabels.REPLY, MessageBubbleLabels.REACT),
            messageBubbleActionLabels(MessageBubbleActions(options = {}, reply = {}, react = {})),
        )
    }

    /** A bubble with no reply affordance still offers options and react. */
    @Test fun optionsSurviveWithoutReply() {
        assertEquals(
            listOf(MessageBubbleLabels.OPTIONS, MessageBubbleLabels.REACT),
            messageBubbleActionLabels(MessageBubbleActions(options = {}, react = {})),
        )
    }
}

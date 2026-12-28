package com.example.chat.conversation

import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.MessageType
import com.example.chat.ui.chats.detail.ReplyContextPolicy
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyContextPolicyTest {
    private val room = "room-a"
    private fun m(id: String, text: String, replyTo: String? = null, conversation: String = room,
                  type: MessageType = MessageType.text, metadata: Map<String, Any?> = emptyMap(),
                  revoked: Boolean = false, deleted: Boolean = false) = ChatMessage(
        id = id, conversationId = conversation, senderId = "u", type = type, text = text, metadata = metadata,
        replyToMessageId = replyTo, createdAt = Instant.EPOCH, isRevokedBySender = revoked, isDeletedForMe = deleted)

    private val m1 = m("M1", "Gate 3")
    private val m2 = m("M2", "At six?", "M1")
    private val m3 = m("M3", "Photo", type = MessageType.image)
    private val m4 = m("M4", "Yes", "M2")
    private val m5 = m("M5", "Taxi", "M1")
    private val thread = listOf(m1, m2, m3, m4, m5)
    private fun resolve(messages: List<ChatMessage>, id: String) = ReplyContextPolicy.resolve(messages, room, id)

    @Test fun replyingToYesShowsOnlyItsLinkedAncestors() {
        val c = resolve(thread, "M4")
        assertEquals(listOf("M1", "M2", "M4"), c.compact().map { it.id })
        assertEquals(listOf("M5"), c.related.map { it.id })
        assertEquals(1, c.hiddenCount())
        assertFalse(c.hasMissingAncestor)
    }

    @Test fun unlinkedMessageStandsAlone() {
        val c = resolve(thread, "M3")
        assertEquals(listOf("M3"), c.compact().map { it.id })
        assertEquals(0, c.hiddenCount())
    }

    @Test fun removedParentLeavesABoundaryAndNoExcerpt() {
        for (gone in listOf(m("M2", "At six?", "M1", revoked = true), m("M2", "At six?", "M1", deleted = true))) {
            val c = resolve(listOf(m1, gone, m3, m4, m5), "M4")
            assertEquals(listOf("M4"), c.compact().map { it.id })
            assertTrue(c.hasMissingAncestor)
            assertFalse((c.ancestors + c.related).any { it.id == "M2" })
        }
        assertTrue(resolve(listOf(m1, m3, m4, m5), "M4").hasMissingAncestor)
    }

    @Test fun revokedTargetHasNothingToShow() {
        val c = resolve(listOf(m1, m2, m("M4", "Yes", "M2", revoked = true)), "M4")
        assertNull(c.target); assertTrue(c.compact().isEmpty()); assertEquals(0, c.hiddenCount())
    }

    @Test fun cyclesAndSelfLinksEnd() {
        assertEquals(listOf("B", "A"), resolve(listOf(m("A", "a", "B"), m("B", "b", "A")), "A").compact().map { it.id })
        assertEquals(listOf("S"), resolve(listOf(m("S", "s", "S")), "S").compact().map { it.id })
    }

    @Test fun duplicateIdsResolveToTheFirst() {
        assertEquals("first", resolve(listOf(m("D", "first"), m("D", "second")), "D").target?.text)
    }

    @Test fun arrivalOrderDoesNotChangeAncestry() {
        assertEquals(listOf("M1", "M2", "M4"), resolve(listOf(m4, m2, m5, m1), "M4").compact().map { it.id })
    }

    @Test fun otherRoomsAreNeverJoined() {
        val foreign = m("M2", "secret", "M1", conversation = "room-b")
        val c = resolve(listOf(m1, foreign, m4), "M4")
        assertTrue(c.hasMissingAncestor); assertTrue(c.ancestors.isEmpty())
    }

    @Test fun viewOnceIsNeverQuoted() {
        for (flag in listOf<Any>(true, "true", "yes")) {
            assertNull(resolve(listOf(m("V", "secret", metadata = mapOf("view_once" to flag))), "V").target)
        }
    }

    @Test fun longBranchesAreBoundedAndKeepTheTarget() {
        val chain = (0..400).map { m("c$it", "t$it", if (it == 0) null else "c${it - 1}") }
        val c = resolve(chain, "c400")
        assertEquals(ReplyContextPolicy.MAX_ANCESTORS, c.ancestors.size)
        assertTrue(c.hasMissingAncestor)
        assertEquals("c400", c.compact().last().id)
        val wide = listOf(m1) + (0..400).map { m("w$it", "x", "M1") }
        assertEquals(ReplyContextPolicy.MAX_RELATED, resolve(wide, "M1").related.size)
    }

    @Test fun excerptNamesAttachmentsAndFlattensLines() {
        assertEquals("Photo: Gate 3", ReplyContextPolicy.excerpt(m("x", " Gate\n 3 ", type = MessageType.image)))
        assertEquals("Voice message", ReplyContextPolicy.excerpt(m("x", "", type = MessageType.audio)))
        assertEquals("Location", ReplyContextPolicy.excerpt(m("x", "17.68,83.21", type = MessageType.location)))
        assertEquals("Lunch?", ReplyContextPolicy.excerpt(m("x", "[POLL] Lunch?")))
        assertEquals("బండి మాయ", ReplyContextPolicy.excerpt(m("x", "బండి  మాయ")))
    }
}

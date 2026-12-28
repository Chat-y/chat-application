package com.example.chat.core.messages

import com.example.chat.domain.models.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyLinkCodecTest {
    private val uuid = "3f2b8c1e-0a4d-4c55-9f00-ffeeddccbbaa"

    @Test fun roundTripsUuidAndPlainIds() {
        for (id in listOf(uuid, "42", "msg_01HZX-abc", "a".repeat(64))) {
            val decoded = ReplyLinkCodec.decode(ReplyLinkCodec.encode("hi \uD83D\uDC4B\nthere", id))
            assertEquals("hi \uD83D\uDC4B\nthere", decoded.text)
            assertEquals(id, decoded.replyToMessageId)
        }
    }

    @Test fun ordinaryTextIsUntouched() {
        for (text in listOf("", "hi", "a\u2060", "\u2061\u2062", "trailing  "))
            assertEquals(ReplyLinkCodec.Decoded(text, null), ReplyLinkCodec.decode(text))
    }

    @Test fun unusableIdSendsPlainText() {
        assertEquals("hi", ReplyLinkCodec.encode("hi", null))
        assertEquals("hi", ReplyLinkCodec.encode("hi", "has space"))
        assertEquals("hi", ReplyLinkCodec.encode("hi", "a".repeat(65)))
    }

    @Test fun damagedLinkIsDroppedButNeverShown() {
        val sent = ReplyLinkCodec.encode("hi", uuid)
        val at = sent.length - 6
        val broken = sent.replaceRange(at, at + 1, if (sent[at] == '\u2061') "\u2062" else "\u2061")
        assertEquals(ReplyLinkCodec.Decoded("hi", null), ReplyLinkCodec.decode(broken))
    }

    @Test fun reencodingReplacesTheLink() {
        val twice = ReplyLinkCodec.encode(ReplyLinkCodec.encode("hi", "1"), "2")
        assertEquals(ReplyLinkCodec.Decoded("hi", "2"), ReplyLinkCodec.decode(twice))
    }

    @Test fun addsOnlyInvisibleCharacters() {
        assertTrue(ReplyLinkCodec.encode("hi", uuid).drop(2).all { it in '\u2060'..'\u2064' })
    }

    @Test fun serverMessageKeepsItsReplyAndCleanText() {
        val message = ChatMessage.fromApi(mapOf("uid" to "9", "room_id" to "r", "sender_id" to "u",
            "content" to ReplyLinkCodec.encode("hi", uuid)))
        assertEquals("hi", message.text)
        assertEquals(uuid, message.replyToMessageId)
        assertNull(ChatMessage.fromApi(mapOf("uid" to "9", "content" to "hi")).replyToMessageId)
    }
}

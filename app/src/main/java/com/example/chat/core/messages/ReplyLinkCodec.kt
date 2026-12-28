package com.example.chat.core.messages

/**
 * Carries the id of the message being answered inside ordinary message text.
 *
 * The room message API stores only text, so a reply has nowhere else to record what it answers. The id is
 * written after the text with Unicode's invisible math operators. App versions that do not know the format
 * show the text alone. Only an id travels: the quoted words are looked up on the reader's own device, so a
 * reply never copies a message that was later deleted.
 *
 * The link is a display hint. It grants no access and is ignored unless it points at a loaded message.
 */
object ReplyLinkCodec {
    data class Decoded(val text: String, val replyToMessageId: String?)

    private const val MARK = '\u2060'
    private const val BASE = '\u2061' // U+2061..U+2064 carry two bits each.
    private const val KIND_UUID = 1
    private const val KIND_TEXT = 2
    private const val MAX_ID = 64
    private val ID = Regex("[A-Za-z0-9_-]{1,$MAX_ID}")
    private val UUID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

    /** [text] with a link to [messageId], or [text] unchanged when the id cannot be carried. */
    fun encode(text: String, messageId: String?): String {
        if (messageId == null || !ID.matches(messageId)) return text
        val clean = decode(text).text
        val body = if (UUID.matches(messageId)) {
            val hex = messageId.replace("-", "")
            byteArrayOf(KIND_UUID.toByte()) + ByteArray(16) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        } else byteArrayOf(KIND_TEXT.toByte()) + messageId.toByteArray(Charsets.US_ASCII)
        return buildString(clean.length + body.size * 4 + 8) {
            append(clean).append(MARK).append(MARK)
            (body + checksum(body)).forEach { byte ->
                val value = byte.toInt() and 0xFF
                for (shift in intArrayOf(6, 4, 2, 0)) append(BASE + ((value shr shift) and 3))
            }
            append(MARK)
        }
    }

    /** The visible text and the link, if the text ends in a complete, undamaged one. */
    fun decode(raw: String): Decoded {
        val plain = Decoded(raw, null)
        val end = raw.trimEnd().length
        if (end < 3 || raw[end - 1] != MARK) return plain
        var start = end - 1
        while (start > 0 && raw[start - 1] in BASE..(BASE + 3)) start--
        val symbols = end - 1 - start
        if (start < 2 || raw[start - 1] != MARK || raw[start - 2] != MARK) return plain
        val text = raw.substring(0, start - 2)
        // From here the marks are ours, so they are removed even when the link itself is unusable.
        if (symbols < 12 || symbols % 4 != 0 || symbols > (MAX_ID + 2) * 4) return Decoded(text, null)
        val bytes = ByteArray(symbols / 4) { i ->
            var value = 0
            for (j in 0 until 4) value = (value shl 2) or (raw[start + i * 4 + j] - BASE)
            value.toByte()
        }
        val body = bytes.copyOf(bytes.size - 1)
        if (checksum(body) != bytes.last()) return Decoded(text, null)
        val payload = body.copyOfRange(1, body.size)
        val id = when (body[0].toInt()) {
            KIND_UUID -> if (payload.size != 16) null else {
                val hex = payload.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
                "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
            }
            KIND_TEXT -> String(payload, Charsets.US_ASCII).takeIf(ID::matches)
            else -> null
        }
        return Decoded(text, id)
    }

    private fun checksum(bytes: ByteArray): Byte {
        var value = 0x5A
        bytes.forEach { value = ((value shl 1) xor (value ushr 7) xor (it.toInt() and 0xFF)) and 0xFF }
        return value.toByte()
    }
}

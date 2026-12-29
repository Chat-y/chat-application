package com.example.chat.data.api

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.BigInteger
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Chaty compact wire format, version 1 ("cw1"), for the chat socket. Owner, 2026-12-29 (smaller messages on 2G).
 *
 * The same chat event as the JSON it replaces, packed the way SMS packs text and HTTP/2 packs headers: repeated ids,
 * names and field names cost one or two bytes after the first time, an id costs 16 bytes, a time costs its difference
 * from the previous one, encrypted bodies go as raw bytes and message text is squeezed with a preset chat dictionary.
 * A typing event drops from about 140 bytes to about 15; a text message from about 450 to about 90.
 *
 * Decoding gives back the same JSON, so the rest of the app is unchanged. Each socket has one [Encoder] for what it
 * sends and one [Decoder] for what it receives, and a new connection starts both fresh. The server twin is
 * chat-backend app/services/wire.py; the test vectors in app/src/test/resources/wire_vectors.json keep them equal.
 * Field-name and dictionary lists are append-only within cw1.
 */
object CompactWire {
    const val MAGIC: Int = 0xC1
    private const val MAX_TABLE = 4096
    private const val MAX_DEPTH = 32
    private const val MAX_FRAME = 2 * 1024 * 1024

    private const val T_NULL = 0
    private const val T_FALSE = 1
    private const val T_TRUE = 2
    private const val T_INT = 3
    private const val T_FLOAT = 4
    private const val T_STR = 5
    private const val T_STR_ADD = 6
    private const val T_REF = 7
    private const val T_UUID = 8
    private const val T_TIME = 9
    private const val T_B64 = 10
    private const val T_LIST = 11
    private const val T_MAP = 12
    private const val T_ZTEXT = 13

    val STATIC_STRINGS: List<String> = listOf(
        "type", "data", "id", "uid", "room_id", "sender_id", "sender_name", "content", "client_id", "client_message_id",
        "is_read", "is_delivered", "created_at", "updated_at", "msg_type", "message_id", "message_ids", "user_id",
        "reader_id", "seq", "encrypted", "encrypted_payload", "sender_device_id", "body", "view_once", "is_online",
        "last_seen", "status", "target_user_id", "call_id", "call_type", "signal", "sdp", "candidate", "event",
        "new_message", "typing", "stop_typing", "message_read", "messages_read", "message_delivered", "messages_delivered",
        "delivered_up_to", "presence", "user_online", "user_offline", "call_signal", "pong", "ping", "ack", "error",
        "message_edited", "message_deleted", "messages_cleared", "reaction", "reactions", "emoji", "edited_at",
        "deleted_at", "reply_to_message_id", "text", "image", "video", "audio", "voice", "file", "document", "location",
        "sticker", "true", "false", "name", "username", "display_name", "avatar_url", "url", "size", "duration",
        "mime_type", "content_type", "filename", "thumbnail", "width", "height", "is_typing", "timestamp", "ts",
        "online", "offline", "offer", "answer", "ice", "hangup", "decline", "busy", "ringing", "audio_call",
        "video_call", "group", "direct", "members", "member_ids", "tenant_id", "consumed", "expires_at", "wire",
        "v", "cw1", "receipt", "receipts", "read_at", "delivered_at", "pinned", "starred", "forwarded", "mentions",
    )

    private val TEXT_DICTIONARY: ByteArray = (
        "okay ok thanks thank you welcome please sorry yes no yeah haha lol good morning good night good afternoon " +
            "hello hi hey bro sir madam how are you fine what where when why who call me later now today tomorrow " +
            "tonight coming going reached home office meeting lunch dinner send photo video message number done wait " +
            "minute minutes hour come here there see you soon love miss happy birthday congratulations new year " +
            "sure right great nice cool work time the and for that this with have will can not are was just know " +
            "ra anna akka amma nanna bava em enti ela unnav ekkada vastha vasthunna cheppu ledu undi avunu kadu "
        ).toByteArray(Charsets.UTF_8)

    private val UUID_RE = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    private val TIME_RE = Regex("^(\\d{4})-(\\d\\d)-(\\d\\d)T(\\d\\d):(\\d\\d):(\\d\\d)(?:\\.(\\d{1,6}))?(Z|\\+00:00)?$")
    private val B64_RE = Regex("^[A-Za-z0-9+/]+={0,2}$")
    private val SUFFIXES = listOf("", "Z", "+00:00")

    class WireException(message: String) : IllegalArgumentException(message)

    /** Is this the server's answer that it switched the socket to cw1? */
    fun isWireAck(text: String): Boolean {
        if (!text.startsWith("{") || !text.contains("cw1")) return false
        return runCatching {
            val o = JSONObject(text)
            o.optString("type") == "wire" && o.optString("v") == "cw1"
        }.getOrDefault(false)
    }

    private class Table {
        val list = ArrayList<String>(STATIC_STRINGS)
        val index = HashMap<String, Int>().apply { STATIC_STRINGS.forEachIndexed { i, s -> put(s, i) } }
        var lastTime = 0L

        fun add(s: String) {
            if (list.size < MAX_TABLE && !index.containsKey(s)) {
                index[s] = list.size
                list.add(s)
            }
        }
    }

    class Encoder {
        private val table = Table()

        /** [value] is a JSONObject, JSONArray, String, Number, Boolean or JSONObject.NULL. */
        fun encode(value: Any?): ByteArray {
            val out = ByteArrayOutputStream(128)
            out.write(MAGIC)
            value(value, out, 0)
            return out.toByteArray()
        }

        fun encodeJsonText(text: String): ByteArray {
            val trimmed = text.trimStart()
            val value: Any = if (trimmed.startsWith("[")) JSONArray(text) else JSONObject(text)
            return encode(value)
        }

        private fun key(s: String, out: ByteArrayOutputStream) {
            val ref = table.index[s]
            if (ref != null) {
                varint(ref.toLong() shl 1, out)
                return
            }
            val data = s.toByteArray(Charsets.UTF_8)
            varint((data.size.toLong() shl 1) or 1L, out)
            out.write(data)
            table.add(s)
        }

        private fun string(s: String, out: ByteArrayOutputStream) {
            val ref = table.index[s]
            if (ref != null) {
                out.write(T_REF); varint(ref.toLong(), out); return
            }
            if (UUID_RE.matches(s)) {
                val u = UUID.fromString(s)
                out.write(T_UUID)
                for (shift in 56 downTo 0 step 8) out.write((u.mostSignificantBits ushr shift).toInt() and 0xFF)
                for (shift in 56 downTo 0 step 8) out.write((u.leastSignificantBits ushr shift).toInt() and 0xFF)
                table.add(s)
                return
            }
            val time = parseTime(s)
            if (time != null) {
                out.write(T_TIME)
                out.write(time.second)
                varint(zigzag(time.first - table.lastTime), out)
                table.lastTime = time.first
                return
            }
            val raw = base64Bytes(s)
            if (raw != null) {
                out.write(T_B64); varint(raw.size.toLong(), out); out.write(raw); return
            }
            val data = s.toByteArray(Charsets.UTF_8)
            if (data.size >= 12) {
                val packed = deflate(data)
                if (packed.size + 2 < data.size) {
                    out.write(T_ZTEXT)
                    varint(data.size.toLong(), out)
                    varint(packed.size.toLong(), out)
                    out.write(packed)
                    return
                }
            }
            if (data.size <= 64) {
                out.write(T_STR_ADD); table.add(s)
            } else {
                out.write(T_STR)
            }
            varint(data.size.toLong(), out)
            out.write(data)
        }

        private fun value(v: Any?, out: ByteArrayOutputStream, depth: Int) {
            if (depth > MAX_DEPTH) throw WireException("too deep")
            when (v) {
                null, JSONObject.NULL -> out.write(T_NULL)
                is Boolean -> out.write(if (v) T_TRUE else T_FALSE)
                is Int, is Long, is Short, is Byte -> { out.write(T_INT); varint(zigzag((v as Number).toLong()), out) }
                is BigInteger -> {
                    if (v.bitLength() > 63) throw WireException("integer out of range")
                    out.write(T_INT); varint(zigzag(v.toLong()), out)
                }
                is BigDecimal -> {
                    val exact = runCatching { v.toBigIntegerExact() }.getOrNull()
                    if (exact != null && exact.bitLength() <= 63 && v.scale() <= 0) {
                        out.write(T_INT); varint(zigzag(exact.toLong()), out)
                    } else double(v.toDouble(), out)
                }
                is Number -> double(v.toDouble(), out)
                is String -> string(v, out)
                is JSONArray -> {
                    out.write(T_LIST); varint(v.length().toLong(), out)
                    for (i in 0 until v.length()) value(v.opt(i), out, depth + 1)
                }
                is JSONObject -> {
                    val keys = v.keys().asSequence().toList()
                    out.write(T_MAP); varint(keys.size.toLong(), out)
                    for (k in keys) {
                        key(k, out)
                        value(v.opt(k), out, depth + 1)
                    }
                }
                else -> throw WireException("unsupported value")
            }
        }

        private fun double(d: Double, out: ByteArrayOutputStream) {
            if (d.isNaN() || d.isInfinite()) throw WireException("non-finite number")
            out.write(T_FLOAT)
            val bits = java.lang.Double.doubleToLongBits(d)
            for (shift in 56 downTo 0 step 8) out.write((bits ushr shift).toInt() and 0xFF)
        }
    }

    class Decoder {
        private val table = Table()
        private var buf = ByteArray(0)
        private var pos = 0

        /** Returns a JSONObject, JSONArray, String, Long, Double, Boolean or JSONObject.NULL. */
        fun decode(frame: ByteArray): Any {
            if (frame.isEmpty() || frame.size > MAX_FRAME || (frame[0].toInt() and 0xFF) != MAGIC) {
                throw WireException("not a cw1 frame")
            }
            buf = frame; pos = 1
            val v = value(0)
            if (pos != buf.size) throw WireException("trailing bytes")
            return v
        }

        /** The decoded event as JSON text, for code that reads text frames. */
        fun decodeToJsonText(frame: ByteArray): String = when (val v = decode(frame)) {
            is JSONObject -> v.toString()
            is JSONArray -> v.toString()
            is String -> JSONObject.quote(v)
            else -> v.toString()
        }

        private fun byte(): Int {
            if (pos >= buf.size) throw WireException("truncated")
            return buf[pos++].toInt() and 0xFF
        }

        private fun take(n: Long): ByteArray {
            if (n < 0 || pos + n > buf.size) throw WireException("truncated")
            val out = buf.copyOfRange(pos, pos + n.toInt())
            pos += n.toInt()
            return out
        }

        private fun varint(): Long {
            var n = 0L
            var shift = 0
            while (true) {
                val b = byte()
                n = n or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return n
                shift += 7
                if (shift > 63) throw WireException("varint too long")
            }
        }

        private fun key(): String {
            val n = varint()
            if (n and 1L == 1L) {
                val s = String(take(n ushr 1), Charsets.UTF_8)
                table.add(s)
                return s
            }
            val i = n ushr 1
            if (i >= table.list.size) throw WireException("bad table index")
            return table.list[i.toInt()]
        }

        private fun text(tag: Int): String = when (tag) {
            T_REF -> {
                val i = varint()
                if (i < 0 || i >= table.list.size) throw WireException("bad table index")
                table.list[i.toInt()]
            }
            T_STR, T_STR_ADD -> {
                val s = String(take(varint()), Charsets.UTF_8)
                if (tag == T_STR_ADD) table.add(s)
                s
            }
            T_UUID -> {
                val b = take(16)
                var hi = 0L; var lo = 0L
                for (i in 0 until 8) hi = (hi shl 8) or (b[i].toLong() and 0xFF)
                for (i in 8 until 16) lo = (lo shl 8) or (b[i].toLong() and 0xFF)
                val s = UUID(hi, lo).toString()
                table.add(s)
                s
            }
            T_TIME -> {
                val fmt = byte()
                if (fmt >= 21) throw WireException("bad time format")
                table.lastTime += unzig(varint())
                renderTime(table.lastTime, fmt)
            }
            T_B64 -> base64Encode(take(varint()))
            T_ZTEXT -> {
                val size = varint()
                if (size < 0 || size > MAX_FRAME) throw WireException("text too large")
                String(inflate(take(varint()), size.toInt()), Charsets.UTF_8)
            }
            else -> throw WireException("bad tag")
        }

        private fun value(depth: Int): Any {
            if (depth > MAX_DEPTH) throw WireException("too deep")
            return when (val tag = byte()) {
                T_NULL -> JSONObject.NULL
                T_TRUE -> true
                T_FALSE -> false
                T_INT -> unzig(varint())
                T_FLOAT -> {
                    var bits = 0L
                    repeat(8) { bits = (bits shl 8) or byte().toLong() }
                    java.lang.Double.longBitsToDouble(bits)
                }
                T_LIST -> {
                    val n = varint()
                    if (n < 0 || n > buf.size) throw WireException("bad length")
                    JSONArray().also { a -> repeat(n.toInt()) { a.put(value(depth + 1)) } }
                }
                T_MAP -> {
                    val n = varint()
                    if (n < 0 || n > buf.size) throw WireException("bad length")
                    JSONObject().also { o ->
                        repeat(n.toInt()) {
                            val k = key()
                            o.put(k, value(depth + 1))
                        }
                    }
                }
                else -> text(tag)
            }
        }
    }

    // --- helpers -----------------------------------------------------------------------------------------------

    private fun varint(value: Long, out: ByteArrayOutputStream) {
        var n = value
        while (true) {
            val b = (n and 0x7F).toInt()
            n = n ushr 7
            if (n != 0L) out.write(b or 0x80) else { out.write(b); return }
        }
    }

    private fun zigzag(n: Long): Long = (n shl 1) xor (n shr 63)
    private fun unzig(z: Long): Long = (z ushr 1) xor -(z and 1L)

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater(9, true)
        try {
            d.setDictionary(TEXT_DICTIONARY)
            d.setInput(data)
            d.finish()
            val out = ByteArrayOutputStream(data.size)
            val chunk = ByteArray(512)
            while (!d.finished()) {
                val n = d.deflate(chunk)
                out.write(chunk, 0, n)
            }
            return out.toByteArray()
        } finally {
            d.end()
        }
    }

    private fun inflate(packed: ByteArray, size: Int): ByteArray {
        val inf = Inflater(true)
        try {
            inf.setDictionary(TEXT_DICTIONARY)
            // A raw stream needs one extra byte of input to finish cleanly.
            inf.setInput(packed + byteArrayOf(0))
            val out = ByteArray(size)
            var got = 0
            while (got < size) {
                val n = inf.inflate(out, got, size - got)
                if (n == 0 && (inf.finished() || inf.needsInput() || inf.needsDictionary())) break
                got += n
            }
            if (got != size || inf.inflate(ByteArray(1)) != 0) throw WireException("bad text")
            return out
        } catch (e: java.util.zip.DataFormatException) {
            throw WireException("bad text")
        } finally {
            inf.end()
        }
    }

    // Days from 1970-01-01 for a civil date, and back (Howard Hinnant's algorithms), so no java.time is needed.
    private fun daysFromCivil(y0: Long, m: Long, d: Long): Long {
        val y = if (m <= 2) y0 - 1 else y0
        val era = Math.floorDiv(y, 400L)
        val yoe = y - era * 400
        val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    private fun civilFromDays(z0: Long): LongArray {
        val z = z0 + 719468
        val era = Math.floorDiv(z, 146097L)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        return longArrayOf(yoe + era * 400 + (if (m <= 2) 1 else 0), m, d)
    }

    /** micros since 1970 and a format code, or null when the text is not a time this format can rebuild exactly. */
    private fun parseTime(s: String): Pair<Long, Int>? {
        val m = TIME_RE.matchEntire(s) ?: return null
        val g = m.groupValues
        val year = g[1].toLong()
        if (year < 1970) return null
        val frac = g[7]
        val digits = frac.length
        val fracMicros = if (digits == 0) 0L else frac.toLong() * pow10(6 - digits)
        val days = daysFromCivil(year, g[2].toLong(), g[3].toLong())
        val secs = days * 86400 + g[4].toLong() * 3600 + g[5].toLong() * 60 + g[6].toLong()
        val micros = secs * 1_000_000 + fracMicros
        val fmt = digits * 3 + SUFFIXES.indexOf(g[8])
        return if (renderTime(micros, fmt) == s) micros to fmt else null
    }

    private fun renderTime(micros: Long, fmt: Int): String {
        val digits = fmt / 3
        val suffix = fmt % 3
        val secs = Math.floorDiv(micros, 1_000_000L)
        val frac = Math.floorMod(micros, 1_000_000L)
        val days = Math.floorDiv(secs, 86400L)
        val sod = Math.floorMod(secs, 86400L)
        val (y, mo, d) = civilFromDays(days).let { Triple(it[0], it[1], it[2]) }
        val sb = StringBuilder(32)
        sb.append(y.toString().padStart(4, '0')).append('-').append(two(mo)).append('-').append(two(d))
            .append('T').append(two(sod / 3600)).append(':').append(two(sod / 60 % 60)).append(':').append(two(sod % 60))
        if (digits > 0) sb.append('.').append(frac.toString().padStart(6, '0').substring(0, digits))
        return sb.append(SUFFIXES[suffix]).toString()
    }

    private fun two(n: Long) = n.toString().padStart(2, '0')
    private fun pow10(n: Int): Long { var r = 1L; repeat(n) { r *= 10 }; return r }

    private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    internal fun base64Encode(data: ByteArray): String {
        val sb = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else -1
            sb.append(B64[b0 shr 2])
            sb.append(B64[((b0 and 3) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
            sb.append(if (b1 >= 0) B64[((b1 and 15) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)] else '=')
            sb.append(if (b2 >= 0) B64[b2 and 63] else '=')
            i += 3
        }
        return sb.toString()
    }

    private fun base64Bytes(s: String): ByteArray? {
        if (s.length < 24 || s.length % 4 != 0 || !B64_RE.matches(s)) return null
        val pad = s.length - s.trimEnd('=').length
        if (pad > 2) return null
        val out = ByteArray(s.length / 4 * 3 - pad)
        var o = 0
        var i = 0
        while (i < s.length) {
            var acc = 0
            for (j in 0 until 4) {
                val c = s[i + j]
                val v = if (c == '=') 0 else B64.indexOf(c)
                if (v < 0) return null
                acc = (acc shl 6) or v
            }
            for (j in 0 until 3) if (o < out.size) out[o++] = (acc shr (16 - 8 * j)).toByte()
            i += 4
        }
        return if (base64Encode(out) == s) out else null
    }
}

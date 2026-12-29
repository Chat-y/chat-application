package com.example.chat.data.api

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class CompactWireTest {
    private fun vectors(): JSONObject {
        val text = javaClass.classLoader!!.getResourceAsStream("wire_vectors.json")!!.readBytes().toString(Charsets.UTF_8)
        return JSONObject(text)
    }

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun same(a: Any?, b: Any?): Boolean = when {
        a is JSONObject && b is JSONObject -> a.keySet() == b.keySet() && a.keySet().all { same(a.opt(it), b.opt(it)) }
        a is JSONArray && b is JSONArray -> a.length() == b.length() && (0 until a.length()).all { same(a.opt(it), b.opt(it)) }
        a is Number && b is Number -> if (a is Double || b is Double || a is java.math.BigDecimal || b is java.math.BigDecimal)
            a.toDouble() == b.toDouble() else a.toLong() == b.toLong()
        else -> a == b
    }

    @Test
    fun decodesTheServerFramesExactly() {
        val v = vectors()
        assertEquals(CompactWire.STATIC_STRINGS.size, v.getInt("static_count"))
        val dec = CompactWire.Decoder()
        val frames = v.getJSONArray("frames")
        for (i in 0 until frames.length()) {
            val item = frames.getJSONObject(i)
            val got = dec.decode(hex(item.getString("hex")))
            assertTrue("frame $i: $got vs ${item.get("value")}", same(got, item.get("value")))
        }
    }

    @Test
    fun roundTripsAndIsSmall() {
        val v = vectors()
        val enc = CompactWire.Encoder()
        val dec = CompactWire.Decoder()
        val frames = v.getJSONArray("frames")
        var json = 0
        var packed = 0
        val out = JSONArray()
        for (i in 0 until frames.length()) {
            val value = frames.getJSONObject(i).get("value")
            val frame = enc.encode(value)
            json += value.toString().length
            packed += frame.size
            assertTrue("frame $i", same(dec.decode(frame), value))
            out.put(JSONObject().put("hex", frame.joinToString("") { "%02x".format(it) }).put("value", value))
        }
        assertTrue("$packed vs $json", packed * 3 < json)
        // Frames this encoder made, for the server's decoder to check (chat-backend tests/pg-free script).
        File("build/kotlin_wire_frames.json").apply { parentFile?.mkdirs() }.writeText(JSONObject().put("frames", out).toString())
    }

    @Test
    fun refusesBadFrames() {
        val bad = listOf(byteArrayOf(), byteArrayOf(0x7B), byteArrayOf(0xC1.toByte()), byteArrayOf(0xC1.toByte(), 99),
            byteArrayOf(0xC1.toByte(), 7, 0xFF.toByte(), 0xFF.toByte(), 0x7F))
        for (frame in bad) {
            try {
                CompactWire.Decoder().decode(frame)
                fail("accepted a bad frame")
            } catch (_: CompactWire.WireException) {
            }
        }
        assertTrue(CompactWire.isWireAck("""{"type": "wire", "v": "cw1"}"""))
    }
}

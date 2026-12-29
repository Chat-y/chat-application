package com.example.chat.data.api

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class ParallelMediaUploadTest {
    /** A tiny stand-in for the server's /transfers routes, dropping the first try of part 1. */
    private class FakeServer(val old: Boolean = false) : ParallelMediaUpload.PartTransport {
        val parts = ConcurrentHashMap<Int, ByteArray>()
        var size = 0L
        var partBytes = 0L
        val drops = AtomicInteger(0)
        var completed: ByteArray? = null

        override fun call(method: String, url: String, authorization: String, tenantId: String, body: ByteArray?,
                          contentType: String?, headers: Map<String, String>): ApiMediaUploadClient.Response {
            if (old) return ApiMediaUploadClient.Response(404, """{"detail":"Not Found"}""")
            fun ok(o: JSONObject) = ApiMediaUploadClient.Response(200, JSONObject().put("data", o).toString())
            val path = url.substringAfter("/transfers")
            return when {
                path == "/config" -> ok(JSONObject().put("part_bytes", 65536).put("max_parallel_parts", 4).put("max_file_bytes", 50L shl 20))
                path == "/media" && method == "POST" -> {
                    val req = JSONObject(String(body!!))
                    size = req.getLong("size"); partBytes = req.getLong("part_bytes")
                    ok(JSONObject().put("transfer_id", "0123456789abcdef0123456789abcdef").put("part_bytes", partBytes)
                        .put("part_count", (size + partBytes - 1) / partBytes))
                }
                path.contains("/parts/") -> {
                    val index = path.substringAfterLast('/').toInt()
                    if (index == 1 && drops.getAndIncrement() == 0) throw java.io.IOException("dropped")
                    parts[index] = body!!
                    ok(JSONObject())
                }
                path.endsWith("/complete") -> {
                    val all = (0 until parts.size).flatMap { parts[it]!!.toList() }.toByteArray()
                    completed = all
                    ok(JSONObject().put("url", "https://x/uploads/chat_1.mp4").put("filename", "chat_1.mp4").put("size", all.size))
                }
                method == "GET" -> {
                    val count = ((size + partBytes - 1) / partBytes).toInt()
                    ok(JSONObject().put("missing_parts", JSONArray((0 until count).filter { it !in parts.keys })))
                }
                else -> ApiMediaUploadClient.Response(200, "{}")
            }
        }
    }

    private fun tempFile(bytes: ByteArray) = File.createTempFile("chaty", ".mp4").apply { writeBytes(bytes); deleteOnExit() }

    @Test
    fun sendsPartsInParallelAndRecoversADroppedPart() {
        val bytes = ByteArray(1_300_000) { (it * 31 % 251).toByte() }
        val server = FakeServer()
        var last = 0L
        val r = ParallelMediaUpload(server).upload(tempFile(bytes), "clip.mp4", "video/mp4", "https://api", "t", "tenant",
            { done, _ -> last = done }, {})
        assertEquals(200, r!!.statusCode)
        assertArrayEquals(bytes, server.completed)
        assertEquals(bytes.size.toLong(), last)
        assertTrue(server.drops.get() >= 1)
    }

    @Test
    fun olderServerFallsBackToOneRequest() {
        val r = ParallelMediaUpload(FakeServer(old = true)).upload(tempFile(ByteArray(1_200_000)), "a.mp4", "video/mp4",
            "https://api", "t", "tenant", { _, _ -> }, {})
        assertNull(r)
    }
}

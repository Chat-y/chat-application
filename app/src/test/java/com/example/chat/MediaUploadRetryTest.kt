package com.example.chat

import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.api.ApiMediaUploadClient
import com.example.chat.data.api.ApiScopeChangedException
import com.example.chat.data.api.UploadRetryPolicy
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** A failed upload used to end the message: one POST, no second attempt, and (before
 *  3ec03b0d) the staged file deleted. This covers the retry half. Nothing needs a device
 *  or a server: the transport is a seam. */
class MediaUploadRetryTest {

    /** Records every URL it was asked for and fails the first [failures] calls. */
    private class FakeTransport(
        private val failures: Int,
        private val failure: () -> IOException = { SocketTimeoutException("write timed out") },
        private val status: Int = 200,
        private val body: String = """{"data":{"url":"https://cdn.example/a.jpg","id":"a1"}}""",
    ) : ApiMediaUploadClient.FileProgressTransport {
        val urls = mutableListOf<String>()
        var calls = 0

        override fun upload(
            url: String,
            authorization: String,
            tenantId: String,
            filename: String,
            fileBytes: ByteArray,
        ) = throw AssertionError("the file path must not fall back to the byte upload")

        override fun uploadFileWithProgress(
            url: String,
            authorization: String,
            tenantId: String,
            filename: String,
            file: File,
            onProgress: (Long, Long) -> Unit,
        ): ApiMediaUploadClient.Response {
            calls += 1
            urls += url
            // Two steps per attempt, so the recorded sequence shows a restart rather than
            // one continuous count.
            onProgress(file.length() / 2, file.length())
            onProgress(file.length(), file.length())
            if (calls <= failures) throw failure()
            return ApiMediaUploadClient.Response(status, body)
        }
    }

    private fun mediaFile(): File = File.createTempFile("chaty-outgoing-test", ".jpg").apply {
        writeBytes(ByteArray(64) { 7 })
        deleteOnExit()
    }

    private fun client(transport: ApiMediaUploadClient.Transport, pauses: MutableList<Long>) =
        ApiMediaUploadClient(
            restApiBaseUrl = { "https://api.example" },
            tenantId = { "tenant-1" },
            token = { "bearer-token" },
            transport = transport,
            pause = { pauses += it },
        )

    private fun scope() = ApiAccountScope(
        userId = "user-1", token = "bearer-token", tenantId = "tenant-1",
        baseUrl = "https://api.example", webSocketTemplate = "wss://api.example/ws", generation = 1L,
    )

    @Test
    fun aTransportFailureIsAttemptedAgainWithTheSameUrl() {
        val transport = FakeTransport(failures = 2)
        val pauses = mutableListOf<Long>()
        val retries = mutableListOf<Pair<Int, Int>>()

        val uploaded = client(transport, pauses).uploadMedia(mediaFile(), { _, _ -> }, { attempt, max ->
            retries += attempt to max
        })

        assertEquals("the third attempt succeeded", 3, transport.calls)
        assertEquals("every attempt asks the same endpoint", 1, transport.urls.distinct().size)
        assertEquals(listOf(2 to 3, 3 to 3), retries)
        assertEquals(listOf(500L, 1_500L), pauses)
        assertEquals("https://cdn.example/a.jpg", uploaded["url"])
    }

    @Test
    fun aRetryKeepsTheConversationScopeOnEveryAttempt() {
        // The scope is built once and applied to every URL, so a retry cannot quietly send
        // an unscoped upload.
        val transport = FakeTransport(failures = 2)
        val pauses = mutableListOf<Long>()
        client(transport, pauses).uploadMedia(scope(), { true }, mediaFile(), { _, _ -> }, roomId = "room-1")

        assertEquals(3, transport.calls)
        assertEquals(
            listOf("https://api.example/chat/upload?room_id=room-1"),
            transport.urls.distinct(),
        )
    }

    @Test
    fun theFallbackKeepsTheConversationScopeToo() {
        val transport = object : ApiMediaUploadClient.FileProgressTransport {
            val urls = mutableListOf<String>()
            override fun upload(
                url: String, authorization: String, tenantId: String, filename: String, fileBytes: ByteArray,
            ) = throw AssertionError("unused")
            override fun uploadFileWithProgress(
                url: String, authorization: String, tenantId: String, filename: String, file: File,
                onProgress: (Long, Long) -> Unit,
            ): ApiMediaUploadClient.Response {
                urls += url
                return if (url.startsWith("https://api.example/chat/upload")) {
                    ApiMediaUploadClient.Response(404, "")
                } else {
                    ApiMediaUploadClient.Response(200, """{"url":"https://cdn.example/b.jpg"}""")
                }
            }
        }
        val pauses = mutableListOf<Long>()
        val uploaded = client(transport, pauses)
            .uploadMedia(scope(), { true }, mediaFile(), { _, _ -> }, roomId = "room-1")

        assertEquals(
            listOf(
                "https://api.example/chat/upload?room_id=room-1",
                "https://api.example/api/v1/chat/upload?room_id=room-1",
            ),
            transport.urls,
        )
        assertEquals("one attempt, no retry", emptyList<Long>(), pauses)
        assertEquals("https://cdn.example/b.jpg", uploaded["url"])
    }

    @Test
    fun aServerResponseIsNeverRetried() {
        val transport = FakeTransport(failures = 0, status = 500, body = """{"detail":"storage unavailable"}""")
        val pauses = mutableListOf<Long>()
        val error = assertThrows(ApiMediaUploadClient.UploadException::class.java) {
            client(transport, pauses).uploadMedia(mediaFile(), { _, _ -> })
        }
        assertEquals(1, transport.calls)
        assertTrue("the server's own sentence reaches the user", error.message!!.contains("storage unavailable"))
        assertEquals(emptyList<Long>(), pauses)
    }

    @Test
    fun theAttemptsAreBounded() {
        val transport = FakeTransport(failures = Int.MAX_VALUE)
        val pauses = mutableListOf<Long>()
        assertThrows(ApiMediaUploadClient.UploadException::class.java) {
            client(transport, pauses).uploadMedia(mediaFile(), { _, _ -> })
        }
        assertEquals(UploadRetryPolicy.MAX_ATTEMPTS, transport.calls)
    }

    @Test
    fun aMissingLocalFileIsNotRetried() {
        val transport = FakeTransport(failures = Int.MAX_VALUE, failure = { java.io.FileNotFoundException("gone") })
        val pauses = mutableListOf<Long>()
        assertThrows(ApiMediaUploadClient.UploadException::class.java) {
            client(transport, pauses).uploadMedia(mediaFile(), { _, _ -> })
        }
        assertEquals(1, transport.calls)
    }

    @Test
    fun anAccountChangeIsNotRetried() {
        val transport = FakeTransport(failures = Int.MAX_VALUE, failure = { ApiScopeChangedException() })
        val pauses = mutableListOf<Long>()
        assertThrows(ApiScopeChangedException::class.java) {
            client(transport, pauses).uploadMedia(mediaFile(), { _, _ -> })
        }
        assertEquals("a scope change is a decision, not a failure to retry", 1, transport.calls)
    }

    @Test
    fun theProgressCallbackStartsOverOnEachAttempt() {
        val transport = FakeTransport(failures = 1)
        val pauses = mutableListOf<Long>()
        val seen = mutableListOf<Long>()
        client(transport, pauses).uploadMedia(mediaFile(), { transferred, _ -> seen += transferred })
        assertEquals("the count restarts at the first step of the second attempt", listOf(32L, 64L, 32L, 64L), seen)
        assertEquals(2, transport.calls)
    }
}

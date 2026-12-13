package com.example.chat

import com.example.chat.data.api.ApiChatClient
import com.example.chat.data.api.ApiHeaderHttpTransport
import com.example.chat.data.api.ApiHeaderResponse
import com.example.chat.data.api.ApiHttpTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 13 Dec 2026: paged history and after_cursor catch-up.
 *
 * Contract (backend lane, printed from the running route):
 *  - GET /chat/rooms/{id}/messages?paged=true returns the newest page, oldest-first.
 *  - X-Next-Cursor is the cursor for the next OLDER page and is absent when there is
 *    nothing older.
 *  - X-Latest-Cursor is the position of the newest message in the page.
 *  - before_cursor takes the X-Next-Cursor value verbatim and requires paged=true.
 *  - after_cursor takes the same opaque value and returns messages newer than it,
 *    ascending, with X-Next-Cursor while more remain.
 *  - An unparseable cursor is a 422, never a silent empty page.
 */
class ApiChatHistoryPagingTest {

    private data class Call(val method: String, val url: String, val headers: Map<String, String>, val body: String?)

    private class FakeHeaderTransport(var handler: (Call) -> ApiHeaderResponse) : ApiHeaderHttpTransport {
        val calls = mutableListOf<Call>()
        override fun execute(method: String, url: String, headers: Map<String, String>, body: String?): Pair<Int, String> {
            val response = executeWithHeaders(method, url, headers, body)
            return response.code to response.body
        }
        override fun executeWithHeaders(
            method: String, url: String, headers: Map<String, String>, body: String?,
        ): ApiHeaderResponse {
            val call = Call(method, url, headers, body)
            calls.add(call)
            return handler(call)
        }
    }

    private class PlainTransport(var handler: (Call) -> Pair<Int, String>) : ApiHttpTransport {
        val calls = mutableListOf<Call>()
        override fun execute(method: String, url: String, headers: Map<String, String>, body: String?): Pair<Int, String> {
            val call = Call(method, url, headers, body)
            calls.add(call)
            return handler(call)
        }
    }

    private val room = "11111111-1111-1111-1111-111111111111"

    private fun row(id: String, at: String) =
        """{"id":"$id","room_id":"$room","sender_id":"u2","content":"hello","created_at":"$at"}"""

    private fun client(transport: ApiHttpTransport, token: String? = "tok") =
        ApiChatClient({ "https://api.example.test" }, { "chat-application" }, { token }, transport)

    @Test
    fun `newest page asks for paged history and keeps both cursors`() {
        val transport = FakeHeaderTransport {
            ApiHeaderResponse(
                code = 200,
                body = """{"success":true,"data":[${row("m2", "2026-12-13T10:01:00")},${row("m3", "2026-12-13T10:02:00")}]}""",
                etag = null,
                nextCursor = "cursor-older",
                latestCursor = "cursor-latest",
            )
        }
        val page = client(transport).listMessagesPage(room)

        assertNotNull(page)
        assertEquals(2, page!!.messages.size)
        assertEquals(listOf("m2", "m3"), page.messages.map { it.id })
        assertEquals("cursor-older", page.nextCursor)
        assertEquals("cursor-latest", page.latestCursor)

        val url = transport.calls.single().url
        assertTrue("must ask the server to page: $url", url.contains("paged=true"))
        assertTrue("must ask for a full page: $url", url.contains("limit=100"))
        assertTrue("no cursor on the newest page: $url", !url.contains("before_cursor"))
    }

    @Test
    fun `older page sends the opaque cursor verbatim with paged=true`() {
        val transport = FakeHeaderTransport {
            ApiHeaderResponse(
                code = 200,
                body = """{"success":true,"data":[${row("m1", "2026-12-13T10:00:00")}]}""",
                etag = null,
                nextCursor = null,
                latestCursor = "cursor-latest",
            )
        }
        val page = client(transport).listMessagesPage(room, beforeCursor = "cursor-older")

        assertNotNull(page)
        assertEquals(listOf("m1"), page!!.messages.map { it.id })
        assertNull("last page must not claim more history", page.nextCursor)

        val url = transport.calls.single().url
        assertTrue(url.contains("paged=true"))
        assertTrue(url.contains("before_cursor=cursor-older"))
    }

    @Test
    fun `catch-up sends after_cursor and reports more pages while the header is present`() {
        val transport = FakeHeaderTransport {
            ApiHeaderResponse(
                code = 200,
                body = """{"success":true,"data":[${row("m4", "2026-12-13T10:03:00")}]}""",
                etag = null,
                nextCursor = "cursor-next",
                latestCursor = "cursor-latest-2",
            )
        }
        val page = client(transport).listMessagesSince(room, afterCursor = "cursor-latest")

        assertNotNull(page)
        assertEquals("cursor-next", page!!.nextCursor)
        assertEquals("cursor-latest-2", page.latestCursor)

        val url = transport.calls.single().url
        assertTrue(url.contains("after_cursor=cursor-latest"))
        assertTrue("catch-up does not need paged=true: $url", !url.contains("paged=true"))
    }

    @Test
    fun `empty catch-up is an empty page with no cursors, not an error`() {
        val transport = FakeHeaderTransport {
            ApiHeaderResponse(code = 200, body = """{"success":true,"data":[]}""", etag = null)
        }
        val page = client(transport).listMessagesSince(room, afterCursor = "cursor-latest")

        assertNotNull(page)
        assertTrue(page!!.messages.isEmpty())
        assertNull(page.nextCursor)
        assertNull(page.latestCursor)
    }

    @Test
    fun `an unparseable cursor surfaces as a failure, never a silent empty page`() {
        val transport = FakeHeaderTransport {
            ApiHeaderResponse(code = 422, body = """{"detail":"Invalid cursor"}""", etag = null)
        }
        assertNull(client(transport).listMessagesPage(room, beforeCursor = "not-a-cursor"))
    }

    @Test
    fun `a transport without header support still returns the newest page`() {
        val transport = PlainTransport {
            // Previous unpaged call shape: no cursors available, page still usable.
            200 to """{"data":[${row("m9", "2026-12-13T10:09:00")}]}"""
        }
        val page = client(transport).listMessagesPage(room)

        assertNotNull(page)
        assertEquals(listOf("m9"), page!!.messages.map { it.id })
        assertNull(page.nextCursor)
        assertNull(page.latestCursor)
    }

    @Test
    fun `no token means no history request at all`() {
        val transport = FakeHeaderTransport { throw AssertionError("must not reach the network") }
        assertNull(client(transport, token = null).listMessagesPage(room))
        assertNull(client(transport, token = null).listMessagesSince(room, afterCursor = "c"))
        assertTrue(transport.calls.isEmpty())
    }
}

package com.example.chat

import com.example.chat.data.api.ApiRealtimeClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 13 Dec 2026: the socket authenticates with `Authorization: Bearer <token>` on the
 * HTTP upgrade instead of `?token=` in the URL, so the credential no longer appears in
 * proxy, browser or server access logs.
 */
class ApiRealtimeSocketAuthHeaderTest {

    private class RecordingFactory : ApiRealtimeClient.SocketFactory {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()

        override fun connect(url: String, listener: ApiRealtimeClient.SocketListener): ApiRealtimeClient.Socket =
            connect(url, listener, emptyMap())

        override fun connect(
            url: String,
            listener: ApiRealtimeClient.SocketListener,
            headers: Map<String, String>,
        ): ApiRealtimeClient.Socket {
            calls.add(url to headers)
            return object : ApiRealtimeClient.Socket {
                override fun send(text: String): Boolean = true
                override fun close() {}
            }
        }
    }

    /** Runs posted (delay 0) work immediately and parks timers, so the ping loop cannot spin. */
    private class RunPostedScheduler : ApiRealtimeClient.Scheduler {
        private val parked = mutableListOf<() -> Unit>()
        override fun schedule(delayMillis: Long, task: () -> Unit): ApiRealtimeClient.Scheduler.Cancelable {
            if (delayMillis <= 0L) task() else parked.add(task)
            return ApiRealtimeClient.Scheduler.Cancelable { parked.remove(task) }
        }
    }

    private fun client(factory: RecordingFactory, token: String?) = ApiRealtimeClient(
        webSocketUrl = { "wss://api.example.test/api/v1/chat/ws/user-1" },
        token = { token },
        socketFactory = factory,
        scheduler = RunPostedScheduler(),
    )

    @Test
    fun `upgrade carries the bearer header and the URL carries no token`() {
        val factory = RecordingFactory()
        client(factory, "tok-123").connect()

        assertEquals(1, factory.calls.size)
        val (url, headers) = factory.calls.single()
        assertEquals("wss://api.example.test/api/v1/chat/ws/user-1", url)
        assertFalse("token must not appear in the URL: $url", url.contains("token="))
        assertEquals("Bearer tok-123", headers["Authorization"])
    }

    @Test
    fun `no token opens no socket`() {
        val factory = RecordingFactory()
        client(factory, null).connect()
        assertTrue(factory.calls.isEmpty())
    }

    @Test
    fun `retired query-token helper leaves the URL untouched`() {
        val url = "wss://api.example.test/api/v1/chat/ws/user-1"
        assertEquals(url, ApiRealtimeClient.withAuthToken(url, "tok-123"))
        assertEquals(url, ApiRealtimeClient.withAuthToken(url, null))
    }
}

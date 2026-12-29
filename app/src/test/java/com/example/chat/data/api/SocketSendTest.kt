package com.example.chat.data.api

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Owner, 2026-12-29: messages can go over the open socket, and a missing answer falls back to the request. */
class SocketSendTest {
    private class FakeSocket(val takes: Boolean) : ApiRealtimeClient.Socket {
        val sent = mutableListOf<String>()
        lateinit var listener: ApiRealtimeClient.SocketListener
        var answer: ((JSONObject) -> String?)? = null
        override fun send(text: String): Boolean {
            sent += text
            answer?.invoke(JSONObject(text))?.let { reply -> Thread { Thread.sleep(20); listener.onMessage(this, reply) }.start() }
            return true
        }
        override fun close() {}
        override val takesMessages: Boolean get() = takes
    }

    private fun client(socket: FakeSocket, scope: Any): ApiRealtimeClient {
        val factory = object : ApiRealtimeClient.SocketFactory {
            override fun connect(url: String, listener: ApiRealtimeClient.SocketListener): ApiRealtimeClient.Socket {
                socket.listener = listener; return socket
            }
        }
        return ApiRealtimeClient({ "wss://chat.example.com/chat/ws/u1" }, { "tok" }, factory, connectionScopeIdentity = { scope })
            .also { it.connect(); Thread.sleep(150) }
    }

    @Test
    fun ackIsReturned() {
        val scope = Any()
        val s = FakeSocket(true)
        s.answer = { frame ->
            if (frame.optString("type") == "send_message_v2") JSONObject().put("type", "send_ack")
                .put("client_id", frame.getJSONObject("data").getString("client_id"))
                .put("data", JSONObject().put("id", "m1").put("room_id", "r1").put("content", "hi")).toString() else null
        }
        val c = client(s, scope)
        val ans = kotlinx.coroutines.runBlocking { c.sendMessageOverSocket("r1", "hi", "temp_1", "text", 2000, scope) }
        assertEquals("send_ack", ans?.optString("type"))
        assertEquals("m1", ans?.getJSONObject("data")?.getString("id"))
    }

    @Test
    fun noAnswerOrOldServerFallsBack() {
        val scope = Any()
        val silent = client(FakeSocket(true), scope)
        assertNull(kotlinx.coroutines.runBlocking { silent.sendMessageOverSocket("r1", "hi", "temp_2", "text", 300, scope) })
        val old = client(FakeSocket(false), scope)
        assertNull(kotlinx.coroutines.runBlocking { old.sendMessageOverSocket("r1", "hi", "temp_3", "text", 300, scope) })
    }
}

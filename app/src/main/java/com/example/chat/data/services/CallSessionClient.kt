package com.example.chat.data.services

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject

/**
 * Opens a call session on Chaty's backend and the phone's relay for it (owner, 2026-12-28). See [CallSessionRelay].
 * Both phones open the same session with the call id; the server lets in only the two people in the call. If the
 * backend has no sessions yet (an older server), [open] returns null and the call goes on exactly as before.
 */
class CallSessionClient(
    /** Base API address and sign-in token of the account making the call; null when signed out. */
    private val account: () -> Pair<String, String>?,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private inner class Active(val callId: String, val sessionId: String, val base: String, val prefix: String,
        val token: String, val relay: CallSessionRelay, val url: String) {
        @Volatile var socket: WebSocket? = null
        @Volatile var closed = false
        @Volatile var failures = 0

        fun connect() {
            if (closed) return
            val request = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
            socket = http.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) { failures = 0 }
                override fun onMessage(webSocket: WebSocket, bytes: ByteString) { relay.onFrame(bytes.toByteArray()) }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { retry(webSocket) }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (code != 1000) retry(webSocket) }
            })
        }

        /** A dropped socket (a network change mid-call) reconnects to the same session a few times. */
        private fun retry(dead: WebSocket) {
            if (closed || socket !== dead) return
            failures++
            if (failures > 6) return
            Thread({
                try { Thread.sleep(400L * failures) } catch (_: InterruptedException) { return@Thread }
                if (!closed && socket === dead) connect()
            }, "chaty-session-retry").apply { isDaemon = true }.start()
        }

        fun send(frame: ByteArray): Boolean = socket?.send(frame.toByteString()) ?: false

        fun close() {
            closed = true
            runCatching { socket?.close(1000, null) }
            relay.close()
            Thread({
                runCatching {
                    http.newCall(Request.Builder().url("$base$prefix/calls/sessions/$sessionId")
                        .header("Authorization", "Bearer $token").delete().build()).execute().close()
                }
            }, "chaty-session-close").apply { isDaemon = true }.start()
        }
    }

    private val active = ConcurrentHashMap<String, Active>()

    /** Opens (or joins) the session for [callId] and returns the ICE server for its relay, or null. */
    suspend fun open(callId: String, peerUserId: String, isCaller: Boolean): Map<String, Any?>? = withContext(Dispatchers.IO) {
        active[callId]?.let { return@withContext it.relay.iceServer() }
        val (rawBase, token) = account() ?: return@withContext null
        val base = rawBase.trimEnd('/')
        if (!base.startsWith("https://") && !base.startsWith("http://10.0.2.2") && !base.startsWith("http://127.0.0.1")) return@withContext null
        val body = JSONObject().put("call_id", callId).put("peer_id", peerUserId).toString()
            .toRequestBody("application/json".toMediaType())
        fun post(prefix: String): Pair<Int, String?>? = runCatching {
            http.newCall(Request.Builder().url("$base$prefix/calls/sessions").header("Authorization", "Bearer $token")
                .post(body).build()).execute().use { r -> r.code to (if (r.isSuccessful) r.body?.string() else null) }
        }.getOrNull()
        var prefix = ""
        var answer = post(prefix) ?: return@withContext null
        if (answer.first == 404) { prefix = "/api/v1"; answer = post(prefix) ?: return@withContext null }
        val json = answer.second ?: return@withContext null
        val data = runCatching { JSONObject(json).optJSONObject("data") }.getOrNull() ?: return@withContext null
        val sessionId = data.optString("session_id").takeIf { it.isNotBlank() } ?: return@withContext null
        val path = prefix + (data.optString("relay_path").takeIf { it.startsWith("/calls/sessions/") } ?: "/calls/sessions/$sessionId/relay")
        val wsUrl = base.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") + path
        lateinit var entry: Active
        val relay = CallSessionRelay(isCaller) { frame -> entry.send(frame) }
        entry = Active(callId, sessionId, base, prefix, token, relay, wsUrl)
        relay.start()
        entry.connect()
        active.put(callId, entry)?.close()
        relay.iceServer()
    }

    /** Closes the session of [callId], or every session when null. */
    fun close(callId: String?) {
        if (callId == null) {
            active.values.forEach { it.close() }
            active.clear()
        } else active.remove(callId)?.close()
    }
}

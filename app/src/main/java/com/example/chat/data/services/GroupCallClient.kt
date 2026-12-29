package com.example.chat.data.services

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
import org.json.JSONObject

/**
 * Talks to the backend's group calls (owner, 2026-12-29): REST for start, join, leave and decline, and one socket
 * per call for roster changes and the call messages between two people in it. See GroupCallState.kt.
 */
class GroupCallClient(
    /** The signed-in account to call as, or null when signed out. */
    private val account: () -> Account?,
) {
    data class Account(val baseUrl: String, val token: String, val tenantId: String, val userId: String)

    class Failure(val code: Int, message: String) : Exception(message)

    interface Listener {
        fun onRoster(info: GroupCallInfo)
        fun onSignal(from: String, data: JSONObject)
        fun onEnded(reason: String?)
        fun onError(status: Int, detail: String, forType: String?) {}
        /** The socket could not be kept open (several tries failed); the call continues on what it has. */
        fun onSocketLost() {}
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()
    private val socketHttp = http.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).build()

    /** "" or "/api/v1": older servers sit behind the versioned prefix only. Learned on the first answer. */
    @Volatile private var prefix: String? = null

    fun currentUserId(): String? = account()?.userId

    private fun base(a: Account): String {
        val raw = a.baseUrl.trimEnd('/')
        if (!raw.startsWith("https://") && !raw.startsWith("http://10.0.2.2") && !raw.startsWith("http://127.0.0.1")) {
            throw Failure(0, "Calls need a secure connection to the server.")
        }
        return raw
    }

    private fun request(a: Account, path: String): Request.Builder =
        Request.Builder().url(base(a) + (prefix ?: "") + path)
            .header("Authorization", "Bearer ${a.token}")
            .header("x-tenant-id", a.tenantId)

    private fun call(method: String, path: String, body: JSONObject?): JSONObject {
        val a = account() ?: throw Failure(401, "Signed out.")
        fun send(): Response {
            val builder = request(a, path)
            val payload = (body ?: JSONObject()).toString().toRequestBody("application/json".toMediaType())
            when (method) {
                "GET" -> builder.get()
                else -> builder.post(payload)
            }
            return http.newCall(builder.build()).execute()
        }
        var response = send()
        if (response.code == 404 && prefix == null && !path.contains("/calls/group/")) {
            response.close()
            prefix = "/api/v1"
            response = send()
        } else if (prefix == null && response.code != 404) prefix = ""
        response.use { r ->
            val text = r.body?.string().orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (!r.isSuccessful) {
                val detail = json?.opt("detail")?.let { if (it is String) it else null }
                    ?: json?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: "The call could not be reached (${r.code})."
                throw Failure(r.code, detail)
            }
            return json ?: JSONObject()
        }
    }

    private fun data(json: JSONObject): JSONObject? = json.optJSONObject("data")

    suspend fun start(roomId: String, video: Boolean): GroupCallInfo = withContext(Dispatchers.IO) {
        val json = call("POST", "/calls/group", JSONObject().put("room_id", roomId).put("kind", if (video) "video" else "audio"))
        GroupCallJson.parse(data(json)) ?: throw Failure(500, "The call could not start.")
    }

    suspend fun join(callId: String): GroupCallInfo = withContext(Dispatchers.IO) {
        GroupCallJson.parse(data(call("POST", "/calls/group/$callId/join", null))) ?: throw Failure(500, "The call could not be joined.")
    }

    suspend fun get(callId: String): GroupCallInfo? = withContext(Dispatchers.IO) {
        try { GroupCallJson.parse(data(call("GET", "/calls/group/$callId", null))) }
        catch (f: Failure) { if (f.code == 404 || f.code == 410) null else throw f }
    }

    suspend fun forRoom(roomId: String): GroupCallInfo? = withContext(Dispatchers.IO) {
        try { GroupCallJson.parse(data(call("GET", "/calls/group/rooms/$roomId", null))?.optJSONObject("call")) }
        catch (f: Failure) { if (f.code == 404) null else throw f }
    }

    suspend fun leave(callId: String) = withContext(Dispatchers.IO) {
        runCatching { call("POST", "/calls/group/$callId/leave", null) }
        Unit
    }

    suspend fun decline(callId: String) = withContext(Dispatchers.IO) {
        runCatching { call("POST", "/calls/group/$callId/decline", null) }
        Unit
    }

    /** REST path for one call message, used while the call socket is reconnecting. */
    fun postSignal(callId: String, to: String, data: JSONObject) {
        Thread({ runCatching { call("POST", "/calls/group/$callId/signal", JSONObject().put("to", to).put("data", data)) } },
            "chaty-group-signal").apply { isDaemon = true }.start()
    }

    /** The open call socket of one call. Reconnects a few times after a network change. */
    inner class CallSocket internal constructor(private val callId: String, private val listener: Listener) {
        @Volatile private var socket: WebSocket? = null
        @Volatile private var closed = false
        @Volatile private var failures = 0
        @Volatile var open = false
            private set

        internal fun connect() {
            if (closed) return
            val a = account() ?: return
            val url = runCatching { base(a) }.getOrNull()?.replaceFirst("https://", "wss://")?.replaceFirst("http://", "ws://")
                ?: return
            val req = Request.Builder().url(url + (prefix ?: "") + "/calls/group/$callId/socket")
                .header("Authorization", "Bearer ${a.token}").header("x-tenant-id", a.tenantId).build()
            socket = socketHttp.newWebSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) { failures = 0; open = true }
                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (socket !== webSocket) return
                    val json = runCatching { JSONObject(text) }.getOrNull() ?: return
                    when (json.optString("type")) {
                        "roster" -> GroupCallJson.parse(json.optJSONObject("call"))?.let(listener::onRoster)
                        "signal" -> {
                            val from = json.optString("from")
                            val data = json.optJSONObject("data")
                            if (from.isNotBlank() && data != null) listener.onSignal(from, data)
                        }
                        "ended" -> { closed = true; listener.onEnded(json.optString("reason").takeIf { it.isNotBlank() }) }
                        "error" -> listener.onError(json.optInt("status"), json.optString("detail"),
                            json.optString("for").takeIf { it.isNotBlank() })
                    }
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    open = false
                    // 4003: not in the call (any more). Nothing to retry.
                    if (response?.code == 403) { listener.onSocketLost(); return }
                    retry(webSocket)
                }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    open = false
                    if (code == 4003) { if (!closed) listener.onSocketLost(); return }
                    if (code != 1000 && code != 4009) retry(webSocket)
                }
            })
        }

        private fun retry(dead: WebSocket) {
            if (closed || socket !== dead) return
            failures++
            if (failures > 8) { listener.onSocketLost(); return }
            Thread({
                try { Thread.sleep(500L * failures) } catch (_: InterruptedException) { return@Thread }
                if (!closed && socket === dead) connect()
            }, "chaty-group-socket-retry").apply { isDaemon = true }.start()
        }

        fun sendSignal(to: String, data: JSONObject) {
            val message = JSONObject().put("type", "signal").put("to", to).put("data", data).toString()
            if (!(open && socket?.send(message) == true)) postSignal(callId, to, data)
        }

        fun sendState(muted: Boolean, video: Boolean) {
            socket?.send(JSONObject().put("type", "state").put("muted", muted).put("video", video).toString())
        }

        /** Leaves through the socket when it is open (the server ends the call if this was the last person). */
        fun leave(): Boolean {
            val sent = open && socket?.send("""{"type":"leave"}""") == true
            close()
            return sent
        }

        fun close() {
            closed = true
            open = false
            runCatching { socket?.close(1000, null) }
        }
    }

    fun openSocket(callId: String, listener: Listener): CallSocket = CallSocket(callId, listener).also { it.connect() }
}

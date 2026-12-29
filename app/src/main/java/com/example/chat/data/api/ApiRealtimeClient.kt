package com.example.chat.data.api

import com.example.chat.core.util.parseIsoOrNow
import com.example.chat.domain.models.ChatMessage
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/** Realtime plane of the api branch's ApiBackendService
 *  (lib/data/services/api_backend_service.dart:593-806, 1551-1564): custom
 *  backend WebSocket connect, 25s ping heartbeat, 4s reconnect, the
 *  new_message / message_edited / message_deleted / messages_cleared /
 *  call_signal / pong events, the send_message WebSocket fallback, and
 *  outgoing call signals. URL resolution is an exact port of
 *  ApiBackendConfig.getWebSocketUrl (lib/data/services/backend_config.dart:80).
 *
 *  Context-free and JVM-testable: the socket and the clock are injected seams,
 *  exactly like ApiChatClient's transport seam. ApiBackendService owns all
 *  chat state; this client only parses wire events and reports them through
 *  [Listener] (Dart applies the optimistic-replace / conversation-bump state
 *  changes in the service, so those stay with the service owner).
 *
 *  Threading mirrors Dart's event loop: every state transition and listener
 *  dispatch runs on the injected [Scheduler]; socket callbacks from any
 *  thread are posted onto it. Public send methods are fire-and-forget from
 *  any thread, like Dart's sink.add.
 */
class ApiRealtimeClient(
    /** Resolves the ws(s) URL for the current session, or null when there is
     *  no usable session/user id (Dart _connectWebSocket returns early when
     *  token/currentUser id is missing; the service also applies the JWT uid
     *  fallback before resolving). Evaluated on every connect attempt. */
    private val webSocketUrl: () -> String?,
    private val token: () -> String?,
    private val socketFactory: SocketFactory = OkHttpSocketFactory(),
    private val scheduler: Scheduler = ExecutorScheduler(),
    /** null keeps the exact fixed 4s reconnect; non-null adds capped exponential backoff with jitter. */
    private val backoff: com.example.chat.data.network.BackoffPolicy? = null,
    private val connectionScopeIdentity: () -> Any? = { null },
    private val connectionScopeGuard: (Any?, () -> Unit) -> Boolean = { _, action -> action(); true },
) {

    /** Minimal socket seam so the client is JVM-testable without OkHttp. */
    interface Socket {
        /** Queues a text frame; false when it could not be queued (closed). */
        fun send(text: String): Boolean
        fun close()
        /** True once the server said this socket also takes messages (send_message_v2). Owner, 2026-12-29. */
        val takesMessages: Boolean get() = false
    }

    interface SocketFactory {
        fun connect(url: String, listener: SocketListener): Socket
    }

    /** Socket callbacks. May arrive on any thread; the client re-posts them
     *  onto the scheduler. */
    interface SocketListener {
        fun onMessage(socket: Socket, text: String)
        fun onFailure(socket: Socket, error: Throwable)
        fun onClosed(socket: Socket)
    }

    /** One-shot delayed task seam (Dart Timer / Timer.periodic). */
    interface Scheduler {
        fun schedule(delayMillis: Long, task: () -> Unit): Cancelable
        fun interface Cancelable {
            fun cancel()
        }
    }

    /** Wire events, delivered on the scheduler thread. State application
     *  (optimistic replace, conversation bump, preview recompute) is the
     *  service owner's job, matching the Dart split. */
    interface Listener {
        /** WebSocket connection opened cleanly for the active account scope. */
        fun onConnected() {}
        /** WebSocket connection dropped unexpectedly and will attempt reconnect. */
        fun onDisconnected() {}
        /** new_message: payload['data'] ?? payload['message'] parsed with
         *  ChatMessage.fromApi. */
        fun onNewMessage(message: ChatMessage) {}
        /** Content-free invalidation, captured owner is mandatory for later reconciliation. */
        fun onReactionAggregate(data: Map<String, Any?>, capturedScope: Any?) {}
        fun onMessageLifecycleChanged(roomId: String, messageId: String?, consumed: Boolean, capturedScope: Any?) {}
        /** message_edited: uid ?? id, room_id, content, editedAt =
         *  DateTime.tryParse(updated_at) ?? DateTime.now(). */
        fun onMessageEdited(roomId: String, messageId: String, newContent: String, editedAt: Instant) {}
        /** message_deleted: uid ?? id, room_id. */
        fun onMessageDeleted(roomId: String, messageId: String) {}
        /** messages_cleared: room_id (dropped when empty, like Dart). */
        fun onMessagesCleared(roomId: String) {}
        /** call_signal: payload['data'] ?? payload, only when it is a Map. */
        fun onCallSignal(data: Map<String, Any?>) {}
        /** security.new_device: server-side security notification (new device
         *  signed in awaiting confirmation). Payload forwarded verbatim. */
        fun onSecurityNewDevice(payload: org.json.JSONObject) {}
        /** new_message carrying an encrypted envelope (MLS secure plane):
         *  routed to the secure ingest instead of the plaintext parser. */
        fun onSecureMessage(data: Map<String, Any?>) {}

        /** MLS edit fan-out (chat UI matrix): same opaque envelope shape as
         *  onSecureMessage plus edited_at; the repository re-decrypts and
         *  updates the local copy. */
        fun onSecureMessageEdited(data: Map<String, Any?>) {}
        /** Timer fan-out is a retention invalidation hint, never proof OFF. */
        fun onRoomRetentionChanged(roomId: String, capturedScope: Any?) {}
        /** config_changed: server configuration was republished; revalidate. */
        fun onConfigChanged() {}
        fun onScopedCallSignal(data: Map<String, Any?>, capturedScope: Any?) { onCallSignal(data) }
        /** messages_read: another participant read [messageIds] in [roomId]. */
        fun onMessagesRead(roomId: String, messageIds: List<String>, readerId: String) {}
        fun onMessageReceiptUpdated(event: MessageReceiptEvent) {}
        fun onScopedMessageReceiptUpdated(event: MessageReceiptEvent, capturedScope: Any?) { onMessageReceiptUpdated(event) }
        /** initial_presence: ids online in the tenant right after connecting. */
        fun onInitialPresence(onlineUserIds: List<String>) {}
        /** user_presence: one user went online/offline (lastSeen is ISO-8601 or null when hidden). */
        fun onPresence(userId: String, isOnline: Boolean, lastSeen: String?) {}
        /** presence.changed (presence plane): privacy-filtered view of one
         *  user for THIS viewer - exactly one of online / lastSeenAt / approx
         *  is meaningful; all null means the server shows nothing. */
        fun onPresenceChanged(userId: String, online: Boolean, lastSeenAt: String?, approx: String?) {}
        /** typing: [userId] started/stopped typing in [roomId]. */
        fun onTyping(roomId: String, userId: String, isTyping: Boolean) {}
        fun onScopedInitialPresence(ids: List<String>, capturedScope: Any?) { onInitialPresence(ids) }
        fun onScopedPresence(userId: String, online: Boolean, lastSeen: String?, capturedScope: Any?) { onPresence(userId, online, lastSeen) }
        fun onScopedPresenceChanged(userId: String, online: Boolean, lastSeen: String?, approx: String?, capturedScope: Any?) { onPresenceChanged(userId, online, lastSeen, approx) }
        fun onScopedTyping(roomId: String, userId: String, typing: Boolean, capturedScope: Any?) { onTyping(roomId, userId, typing) }
        /** messages_delivered: my messages in [roomId] created at or before [deliveredUpTo]
         *  (ISO-8601) reached every other participant's device. */
        fun onMessagesDelivered(roomId: String, deliveredUpTo: String) {}
        /** Distinct bounded event: never interpret as a timestamp watermark. */
        fun onScopedMessagesDelivered(roomId: String, messageIds: List<String>, receiverId: String, capturedScope: Any?) {}

    }

    @Volatile
    var listener: Listener? = null

    /** Dart: bool get isConnected => _channel != null. */
    val isConnected: Boolean get() = socket != null

    @Volatile
    private var socket: Socket? = null

    // Everything below is touched only on the scheduler thread.
    private var socketScope: Any? = null
    private var socketToken: String? = null
    private var socketUrl: String? = null
    private var connecting = false
    private var pingCancel: Scheduler.Cancelable? = null
    /** Last time a pong (or any inbound frame) proved the connection alive. */
    private var lastInboundAt: Long = 0L
    private val nowMs: () -> Long = { System.currentTimeMillis() }
    private var reconnectCancel: Scheduler.Cancelable? = null
    private var reconnectAttempt = 0

    /** Network regained: skip the pending wait and reconnect now (no-op while
     *  connected/connecting or signed out). Safe to call from any thread. */
    fun reconnectNow() = post {
        if (socket != null && (socketToken != token() || socketUrl != webSocketUrl() || socketScope !== connectionScopeIdentity())) cleanupLocked()
        if (OfflineMode.on || socket != null || connecting || token() == null) return@post
        reconnectCancel?.cancel()
        reconnectCancel = null
        reconnectAttempt = 0
        connect()
    }

    private fun post(task: () -> Unit) {
        scheduler.schedule(0, task)
    }

    /** Dart _connectWebSocket: no-op without a session or while
     *  connecting/connected; cancels any pending reconnect; on immediate
     *  failure cleans up and schedules the 4s reconnect. */
    fun connect() = post {
        if (socket != null && (socketToken != token() || socketUrl != webSocketUrl() || socketScope !== connectionScopeIdentity())) cleanupLocked()
        // Turning offline mode off calls reconnectNow, so nothing needs to be scheduled here.
        if (OfflineMode.on || connecting || socket != null) return@post
        val currentToken = token()
        if (currentToken.isNullOrBlank() || currentToken == com.example.chat.data.demo.DemoMode.TOKEN ||
            com.example.chat.data.demo.DemoMode.active) {
            cleanupLocked()
            return@post
        }
        val configuredUrl = webSocketUrl()?.takeIf { it.isNotBlank() } ?: return@post
        val url = runCatching { validateWebSocketUrl(configuredUrl) }.getOrNull() ?: return@post
        reconnectCancel?.cancel()
        reconnectCancel = null
        connecting = true
        socketToken = token(); socketUrl = configuredUrl; socketScope = connectionScopeIdentity()
        val expectedScope = socketScope
        var registered: Socket? = null
        val created = try {
            if (!connectionScopeGuard(expectedScope) {
                if (socketToken == token() && socketUrl == webSocketUrl()) {
                    registered = socketFactory.connect(withAuthToken(url, socketToken), socketListener)
                    socket = registered
                }
            } || registered == null) {
                connecting = false
                return@post
            }
            registered!!
        } catch (_: Exception) {
            connecting = false
            scheduleReconnectLocked()
            return@post
        }
        socket = created
        connecting = false
        schedulePingLocked()
        listener?.onConnected()
    }

    /** Dart signOut path: cancel the reconnect timer and clean up without
     *  scheduling another reconnect. */
    fun disconnect() = post {
        reconnectCancel?.cancel()
        reconnectCancel = null
        cleanupLocked()
    }

    /** Dart sendMessage step 2 (api_backend_service.dart:1551): the WebSocket
     *  fallback used only when the HTTP POST did not confirm. Fire-and-forget;
     *  Dart swallows errors. Returns whether a frame was queued (informational
     *  for logging/tests). */
    /** A frame is sent only on the socket still owned by the initiating account. */
    private fun sendScopedFrame(
        expectedSocket: Socket,
        expectedScope: Any?,
        frame: JSONObject,
    ): Boolean {
        var queued = false
        val accepted = connectionScopeGuard(expectedScope) {
            if (expectedSocket === socket &&
                socketToken == token() &&
                socketUrl == webSocketUrl() &&
                expectedScope === connectionScopeIdentity()
            ) {
                queued = try { expectedSocket.send(frame.toString()) } catch (_: Exception) { false }
            }
        }
        // Previous behavior retained inactive: return accepted && queued
        // Rejected enqueue is not delivery. Keep false so the existing caller owns retry.
        if (accepted && !queued) recoverRejectedSocket(expectedSocket, expectedScope)
        return accepted && queued
    }

    /** A rejected send must not leave connect() stuck behind the same non-null socket.
     * Scheduler-only eviction is fenced to the exact session and socket. No frame is replayed:
     * old SDP/ICE, message content and receipt effects must not cross a call/account change. */
    private fun recoverRejectedSocket(expectedSocket: Socket, expectedScope: Any?) = post {
        connectionScopeGuard(expectedScope) {
            if (expectedSocket === socket && expectedScope === socketScope &&
                expectedScope === connectionScopeIdentity() && socketToken == token() &&
                socketUrl == webSocketUrl()
            ) {
                cleanupLocked()
                try { listener?.onDisconnected() }
                finally { scheduleReconnectLocked() }
            }
        }
    }

    /** Message fallback sends only on the socket still owned by this account. */
    fun sendMessageFallback(roomId: String, content: String): Boolean {
        val safeRoomId = ApiPathSegments.safe(roomId) ?: return false
        val currentSocket = socket ?: return false
        return sendScopedFrame(
            currentSocket,
            socketScope,
            JSONObject().put("type", "send_message").put("room_id", safeRoomId).put("content", content),
        )
    }

    /** Typing indicator is account-scoped and only sent to a validated room. */
    fun sendTyping(roomId: String, isTyping: Boolean): Boolean {
        val safeRoomId = ApiPathSegments.safe(roomId) ?: return false
        val currentSocket = socket ?: return false
        return sendScopedFrame(
            currentSocket,
            socketScope,
            JSONObject().put("type", "typing").put("room_id", safeRoomId).put("is_typing", isTyping),
        )
    }

    private data class RoomReceiptRequest(val roomId: String, val kind: String,
        val socket: Socket, val scope: Any?, val mayContinue: () -> Boolean)
    private val pendingRoomReceipts = java.util.concurrent.ConcurrentHashMap<Pair<String, String>, RoomReceiptRequest>()

    /** Queueing a receipt is not proof that any message was delivered/read. */
    // Previous signature lacked a privacy recheck for later server continuation pages.
    fun sendRoomReceipt(roomId: String, kind: String, expectedScope: Any? = connectionScopeIdentity(),
        mayContinue: () -> Boolean = { true }): Boolean {
        if (kind !in setOf("read", "delivered")) return false
        val safeRoomId = ApiPathSegments.safe(roomId) ?: return false
        val currentSocket = socket ?: return false
        if (expectedScope !== socketScope) return false
        // Previous: RoomReceiptRequest(safeRoomId, kind, currentSocket, expectedScope)
        val pending = RoomReceiptRequest(safeRoomId, kind, currentSocket, expectedScope, mayContinue)
        val key = safeRoomId to kind
        if (pendingRoomReceipts.size >= 128 && !pendingRoomReceipts.containsKey(key)) return false
        pendingRoomReceipts[key] = pending
        val queued = sendRoomReceiptFrame(pending)
        if (!queued) pendingRoomReceipts.remove(key, pending)
        return queued
    }
    // Previous direct sendScopedFrame call had no privacy gate on paged continuation.
    private fun sendRoomReceiptFrame(request: RoomReceiptRequest): Boolean {
        if (!runCatching { request.mayContinue() }.getOrDefault(false)) return false
        return sendScopedFrame(request.socket, request.scope, JSONObject().put("type", "receipt").put("data",
            JSONObject().put("room_id", request.roomId).put("kind", request.kind)))
    }

    /** Message-level seam uses the same typed envelope; return means queued only. */
    fun sendMessageReceipt(messageId: String, kind: String, expectedScope: Any? = connectionScopeIdentity()): Boolean {
        if (kind !in setOf("read", "delivered", "played")) return false
        val safeMessageId = ApiPathSegments.safe(messageId) ?: return false
        val currentSocket = socket ?: return false
        if (expectedScope !== socketScope) return false
        return sendScopedFrame(currentSocket, expectedScope,
            JSONObject().put("type", "receipt").put("data", JSONObject().put("message_id", safeMessageId).put("kind", kind)))
    }

    private class PendingMessageReceipt(val socket: Socket, val scope: Any?,
        val result: kotlinx.coroutines.CompletableDeferred<Boolean>)
    private val pendingMessageReceipts = java.util.concurrent.ConcurrentHashMap<Pair<String, String>, PendingMessageReceipt>()

    /** Success requires a matching server acknowledgment, never just a queued frame.
     * No automatic retries: receipt_error lacks a request ID and may fail all pending waits. */
    suspend fun acknowledgeMessageReceipt(messageId: String, kind: String, expectedScope: Any?): Boolean {
        if (kind !in setOf("read", "delivered", "played")) return false
        val safeId = ApiPathSegments.safe(messageId) ?: return false
        val activeSocket = socket ?: return false
        if (expectedScope !== socketScope || expectedScope !== connectionScopeIdentity()) return false
        if (pendingMessageReceipts.size >= 128) return false
        val key = safeId to kind
        val pending = PendingMessageReceipt(activeSocket, expectedScope, kotlinx.coroutines.CompletableDeferred())
        // One outstanding wait per semantic operation; never replace another caller's wait.
        if (pendingMessageReceipts.putIfAbsent(key, pending) != null) return false
        return try {
            if (!sendMessageReceipt(safeId, kind, expectedScope)) false
            else kotlinx.coroutines.withTimeoutOrNull(10_000L) { pending.result.await() } == true &&
                activeSocket === socket && expectedScope === connectionScopeIdentity()
        } finally {
            pendingMessageReceipts.remove(key, pending)
            pending.result.cancel()
        }
    }
    private fun failPendingMessageReceipts() {
        pendingMessageReceipts.entries.toList().forEach { (key, pending) ->
            if (pendingMessageReceipts.remove(key, pending)) pending.result.complete(false)
        }
    }

    /** Prior legacy frame: JSONObject().put("type", "delivered").put("room_id", safeRoomId). */
    fun sendDelivered(roomId: String): Boolean = sendRoomReceipt(roomId, "delivered")

    /** Recording indicator on the custom backend WebSocket; no Supabase RPC. */
    fun sendRecording(roomId: String, isRecording: Boolean): Boolean {
        val s = socket ?: return false
        val expectedScope = socketScope
        var queued = false
        val accepted = connectionScopeGuard(expectedScope) {
            if (s === socket && socketToken == token() && socketUrl == webSocketUrl() &&
                expectedScope === connectionScopeIdentity()
            ) {
                queued = try {
                    s.send(
                        JSONObject()
                            .put("type", "recording")
                            .put("room_id", roomId)
                            .put("is_recording", isRecording)
                            .toString(),
                    )
                } catch (_: Exception) { false }
            }
        }
        // Previous behavior retained inactive: return accepted && queued
        if (accepted && !queued) recoverRejectedSocket(s, expectedScope)
        return accepted && queued
    }

    /** Dart sendCallSignal (api_backend_service.dart:807): sends
     *  {type: call_signal, target_user_id, data}; no-op when disconnected. */
    fun sendCallSignal(targetUserId: String, data: Map<String, Any?>): Boolean {
        val safeTargetUserId = ApiPathSegments.safe(targetUserId) ?: return false
        val s = socket ?: return false
        val expectedScope = socketScope
        var queued = false
        val accepted = connectionScopeGuard(expectedScope) {
            if (s === socket && socketToken == token() && socketUrl == webSocketUrl() && expectedScope === connectionScopeIdentity()) {
                queued = try {
                    s.send(JSONObject().put("type", "call_signal").put("target_user_id", safeTargetUserId).put("data", toJson(data)).toString())
                } catch (_: Exception) { false }
            }
        }
        // Previous no-op recovery retained inactive: if (!accepted || !queued) connect()
        if (accepted && !queued) recoverRejectedSocket(s, expectedScope)
        else if (!accepted) connect()
        return queued
    }

    // ── Sending over the open socket (owner, 2026-12-29: the clock showed 2-4 seconds) ──────────────────────────────
    // A message goes over the socket that is already open, so it needs no separate request, headers or fresh secure
    // connection. The server runs the same send with the same client_id dedupe; when no answer comes in time the caller
    // falls back to the normal request with the same client_id, which can never create a second message.
    private val pendingSends = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<JSONObject>>()

    /** True when a message can go over the socket right now. */
    val canSendMessages: Boolean get() = socket?.takesMessages == true

    /** Sends a message over the socket and waits for the server's answer: the ack or error object, or null on timeout. */
    suspend fun sendMessageOverSocket(roomId: String, content: String, clientId: String, messageType: String,
                                      timeoutMs: Long, expectedScope: Any? = connectionScopeIdentity()): JSONObject? {
        val safeRoomId = ApiPathSegments.safe(roomId) ?: return null
        val s = socket ?: return null
        if (!s.takesMessages || expectedScope !== socketScope || clientId.isBlank()) return null
        val waiter = kotlinx.coroutines.CompletableDeferred<JSONObject>()
        pendingSends[clientId]?.cancel()
        pendingSends[clientId] = waiter
        try {
            val frame = JSONObject().put("type", "send_message_v2").put("data", JSONObject()
                .put("room_id", safeRoomId).put("content", content).put("client_id", clientId).put("msg_type", messageType))
            if (!sendScopedFrame(s, expectedScope, frame)) return null
            return kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { waiter.await() }
        } finally {
            pendingSends.remove(clientId, waiter)
        }
    }

    // ── Internals (scheduler thread only) ────────────────────────────────

    private val socketListener = object : SocketListener {
        override fun onMessage(socket: Socket, text: String) = post {
            if (socket !== this@ApiRealtimeClient.socket) return@post
            if (socketToken != token() || socketUrl != webSocketUrl() || socketScope !== connectionScopeIdentity()) return@post
            reconnectAttempt = 0
            lastInboundAt = nowMs()
            handleMessage(text)
        }

        override fun onFailure(socket: Socket, error: Throwable) = post {
            if (socket !== this@ApiRealtimeClient.socket) return@post
            cleanupLocked()
            listener?.onDisconnected()
            scheduleReconnectLocked()
        }

        override fun onClosed(socket: Socket) = post {
            if (socket !== this@ApiRealtimeClient.socket) return@post
            cleanupLocked()
            listener?.onDisconnected()
            scheduleReconnectLocked()
        }
    }

    /** Dart _cleanupWebSocket. */
    private fun cleanupLocked() {
        // A send waiting on this socket falls back to the normal request at once (status 0 = no answer).
        pendingSends.values.forEach { it.complete(JSONObject().put("type", "send_error").put("status", 0)) }
        failPendingMessageReceipts()
        pendingRoomReceipts.clear()
        pingCancel?.cancel()
        pingCancel = null
        lastInboundAt = 0L
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
        socketToken = null; socketUrl = null
        connecting = false
    }

    /** Dart _scheduleReconnect: 4s later, reconnect only when a session
     *  remains and the channel is still down. */
    private fun scheduleReconnectLocked() {
        if (token() == null) return
        reconnectCancel?.cancel()
        val delayMs = backoff?.delayMs(reconnectAttempt++) ?: RECONNECT_DELAY_MS
        reconnectCancel = scheduler.schedule(delayMs) {
            reconnectCancel = null
            if (token() != null && socket == null) connect()
        }
    }

    /** Dart Timer.periodic(25s) ping heartbeat, as a self-rescheduling task.
     *  Stops when the channel or session is gone; a failed ping cleans up and
     *  schedules the reconnect, exactly like Dart. */
    private fun schedulePingLocked() {
        pingCancel?.cancel()
        if (lastInboundAt == 0L) lastInboundAt = nowMs()  // fresh connection starts alive
        pingCancel = scheduler.schedule(PING_INTERVAL_MS) { pingTick() }
    }

    private fun pingTick() {
        val s = socket
        if (s == null || token() == null) {
            pingCancel = null
            return
        }
        // Dead-connection detection: a proxy may have killed the socket without
        // a close frame. No inbound traffic for PONG_TIMEOUT_MS => reconnect.
        if (lastInboundAt > 0 && nowMs() - lastInboundAt > PONG_TIMEOUT_MS) {
            pingCancel = null
            cleanupLocked()
            listener?.onDisconnected()
            scheduleReconnectLocked()
            return
        }
        val ok = try {
            s.send("""{"type":"ping"}""")
        } catch (_: Exception) {
            false
        }
        if (!ok) {
            pingCancel = null
            cleanupLocked()
            listener?.onDisconnected()
            scheduleReconnectLocked()
            return
        }
        schedulePingLocked()
    }

    /** Dart _channel.stream.listen onMessage: parse errors swallowed, pong
     *  ignored, every other event dispatched by its 'type'. */
    private fun handleMessage(text: String) {
        try {
            val payload = JSONObject(text)
            when (payload.optString("type", "")) {
                "pong" -> { lastInboundAt = nowMs() }
                "send_ack", "send_error" -> {
                    val cid = payload.optString("client_id", "")
                    if (cid.isNotEmpty()) pendingSends[cid]?.complete(payload)
                }
                "call_signal" -> {
                    val raw = if (payload.has("data") && !payload.isNull("data")) {
                        payload.get("data")
                    } else {
                        payload
                    }
                    (raw as? JSONObject)?.let {
                        val signal = ApiChatClient.deepMap(it).toMutableMap()
                        val outer = payload.optString("sender_id", "")
                        val inner = signal["sender_id"]?.toString().orEmpty()
                        if (outer.isNotEmpty() && inner.isNotEmpty() && outer != inner) return
                        if (inner.isEmpty() && outer.isNotEmpty()) signal["sender_id"] = outer
                        val eventId = payload.optString("event_id", "").ifEmpty { payload.optString("id", "") }
                        if (eventId.isNotEmpty() && !signal.containsKey("event_id")) signal["event_id"] = eventId
                        listener?.onScopedCallSignal(signal, socketScope)
                    }
                }
                // Group calls (owner, 2026-12-29): rings and "call going in this group" for the group call layer.
                "group_call_ring", "group_call_state", "group_call_ring_cancel" ->
                    com.example.chat.data.services.GroupCallEvents.dispatch(payload.optString("type"), payload)
                "security.new_device" -> {
                    listener?.onSecurityNewDevice(payload)
                }
                "message_reactions_changed" -> {
                    val raw = dataOrMessage(payload) ?: payload
                    listener?.onReactionAggregate(ApiChatClient.deepMap(raw), socketScope)
                }
                "messages_changed", "view_once_consumed" -> {
                    val raw = dataOrMessage(payload) ?: payload
                    val roomId = str(raw, "room_id") ?: return
                    listener?.onMessageLifecycleChanged(roomId, str(raw, "message_id") ?: str(raw, "id"),
                        payload.optString("type") == "view_once_consumed", socketScope)
                }
                "new_message" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val mapped = ApiChatClient.deepMap(raw)
                    if (mapped["encrypted"] == true) {
                        listener?.onSecureMessage(mapped)
                    } else {
                        listener?.onNewMessage(ChatMessage.fromApi(mapped))
                    }
                }
                "disappear_changed" -> {
                    val raw = dataOrMessage(payload) ?: return
                    listener?.onRoomRetentionChanged(str(raw, "room_id") ?: return, socketScope)
                }
                "config_changed" -> {
                    listener?.onConfigChanged()
                }
                // Live backend emits message_updated for edits (message_edited
                // was the Dart-era name); accept both.
                "message_edited", "message_updated" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val mapped = ApiChatClient.deepMap(raw)
                    if (mapped["encrypted_payload"] != null || mapped["encrypted"] == true) {
                        listener?.onSecureMessageEdited(mapped)
                    } else {
                        val msgId = str(raw, "uid") ?: str(raw, "id") ?: ""
                        val roomId = str(raw, "room_id") ?: ""
                        val newContent = str(raw, "content") ?: ""
                        val editedAt = parseIsoOrNow(str(raw, "edited_at") ?: str(raw, "updated_at"))
                        listener?.onMessageEdited(roomId, msgId, com.example.chat.core.messages.ReplyLinkCodec.decode(newContent).text, editedAt)
                    }
                }
                "message_deleted" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val msgId = str(raw, "uid") ?: str(raw, "id") ?: ""
                    val roomId = str(raw, "room_id") ?: ""
                    listener?.onMessageDeleted(roomId, msgId)
                }
                "messages_cleared" -> {
                    val raw = dataOrMessage(payload)
                    val roomId = raw?.let { str(it, "room_id") } ?: ""
                    if (roomId.isNotEmpty()) listener?.onMessagesCleared(roomId)
                }
                "receipt_updated" -> {
                    val raw = dataOrMessage(payload) ?: return
                    // Message-level acks never continue room batches or imply aggregate tick state.
                    val messageId = (raw.opt("message_id") as? String)?.takeIf { it.isNotBlank() }
                    if (messageId != null) {
                        val kind = raw.optString("kind")
                        val updated = raw.opt("updated") as? Number ?: return
                        if (kind !in setOf("read", "delivered", "played") || updated.toLong() < 0) return
                        val key = messageId to kind
                        val pending = pendingMessageReceipts[key] ?: return
                        if (pending.socket === socket && pending.scope === socketScope &&
                            pending.scope === connectionScopeIdentity() && pendingMessageReceipts.remove(key, pending))
                            pending.result.complete(true) // 0 means already covered, also success.
                        return
                    }
                    val room = raw.optString("room_id")
                    val kind = raw.optString("kind")
                    val updated = raw.opt("updated") as? Number ?: return
                    val more = raw.opt("has_more") as? Boolean ?: return
                    if (updated.toLong() < 0 || kind !in setOf("read", "delivered")) return
                    val key = room to kind
                    val pending = pendingRoomReceipts[key] ?: return
                    if (pending.socket !== socket || pending.scope !== socketScope) {
                        pendingRoomReceipts.remove(key, pending)
                        return
                    }
                    if (!more) pendingRoomReceipts.remove(key, pending) // updated=0 is still success.
                    else if (updated.toLong() > 0) {
                        // Resume only a matching initiated room operation; never use frame order.
                        scheduler.schedule(25L) {
                            if (pendingRoomReceipts[key] === pending && !sendRoomReceiptFrame(pending))
                                pendingRoomReceipts.remove(key, pending)
                        }
                    } else pendingRoomReceipts.remove(key, pending) // inconsistent non-advancing batch, no loop.
                }
                "receipt_error" -> {
                    // No retry for membership/transition/malformed errors. This response has
                    // no request identifier, so retire pending continuation, never guess its owner.
                    pendingRoomReceipts.clear()
                    failPendingMessageReceipts()
                }
                "message_receipt_updated" -> {
                    val raw = dataOrMessage(payload) ?: return
                    MessageReceiptEvent.parse(raw)?.let { listener?.onScopedMessageReceiptUpdated(it, socketScope) }
                }
                "messages_read" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val roomId = str(raw, "room_id") ?: return
                    // Live backend sends {room_id, user_id, read_at} with no
                    // message_ids array (it means: everything read up to
                    // read_at). Deliver with an empty list so the service can
                    // mark all of my messages in the room read, instead of
                    // dropping the event entirely.
                    val ids = raw.optJSONArray("message_ids")
                    val list = ids?.let { arr ->
                        (0 until arr.length()).mapNotNull { i -> arr.optString(i, "").ifEmpty { null } }
                    } ?: emptyList()
                    val reader = str(raw, "reader_id") ?: str(raw, "user_id") ?: ""
                    listener?.onMessagesRead(roomId, list, reader)
                }
                "messages_delivered_scoped" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val roomId = str(raw, "room_id") ?: return
                    val receiver = str(raw, "user_id") ?: return
                    val ids = raw.optJSONArray("message_ids") ?: return
                    if (ids.length() !in 1..100) return
                    val list = (0 until ids.length()).mapNotNull { ids.optString(it, "").ifBlank { null } }
                    listener?.onScopedMessagesDelivered(roomId, list, receiver, socketScope)
                }
                "messages_delivered" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val roomId = str(raw, "room_id") ?: return
                    val upTo = str(raw, "delivered_up_to") ?: return
                    listener?.onMessagesDelivered(roomId, upTo)
                }
                "initial_presence" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val ids = raw.optJSONArray("online_user_ids") ?: return
                    listener?.onScopedInitialPresence((0 until ids.length()).mapNotNull { i -> ids.optString(i, "").ifEmpty { null } }, socketScope)
                }
                "user_presence" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val userId = str(raw, "user_id") ?: return
                    listener?.onScopedPresence(userId, raw.optBoolean("is_online", false), str(raw, "last_seen"), socketScope)
                }
                "presence.changed" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val userId = str(raw, "user_id") ?: return
                    listener?.onScopedPresenceChanged(
                        userId,
                        raw.optBoolean("online", false),
                        str(raw, "last_seen_at"),
                        str(raw, "approx"), socketScope,
                    )
                }
                "typing" -> {
                    val raw = dataOrMessage(payload) ?: return
                    val roomId = str(raw, "room_id") ?: return
                    val userId = str(raw, "user_id") ?: return
                    listener?.onScopedTyping(roomId, userId, raw.optBoolean("is_typing", true), socketScope)
                }
            }
        } catch (_: Exception) {
            // Dart: debugPrint + swallow; the channel stays up.
        }
    }

    /** Dart: payload['data'] ?? payload['message'], null-tolerant; anything
     *  that is not a JSON object is dropped (Dart would throw inside
     *  ChatMessage.fromApi / index assignment and swallow). */
    private fun dataOrMessage(payload: JSONObject): JSONObject? {
        val raw = if (payload.has("data") && !payload.isNull("data")) {
            payload.get("data")
        } else if (payload.has("message") && !payload.isNull("message")) {
            payload.get("message")
        } else {
            null
        }
        return raw as? JSONObject
    }

    companion object {
        /** The backend authenticates the socket with ?token=<access token> (browsers and
         *  OkHttp both send it on the upgrade request); without it the server closes with 4401. */
        fun withAuthToken(url: String, token: String?): String {
            if (token.isNullOrBlank() || Regex("[?&]token=").containsMatchIn(url)) return url
            val encoded = java.net.URLEncoder.encode(token, "UTF-8")
            return url + (if (url.contains('?')) "&" else "?") + "token=" + encoded
        }

        /** Takes the token= query value out of [url]; returns the address without it and the token (or null). */
        fun splitAuthToken(url: String): Pair<String, String?> {
            val q = url.indexOf('?')
            if (q < 0) return url to null
            var token: String? = null
            val kept = url.substring(q + 1).split('&').filter { part ->
                if (part.startsWith("token=")) {
                    token = java.net.URLDecoder.decode(part.removePrefix("token="), "UTF-8").takeIf { it.isNotBlank() }
                    false
                } else part.isNotEmpty()
            }
            val base = url.substring(0, q)
            return (if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")) to token
        }

        const val PING_INTERVAL_MS = 25_000L  // Dart Timer.periodic(25s); also keeps proxies from killing the socket
        /** No pong for this many ms => the connection is silently dead. */
        const val PONG_TIMEOUT_MS = 2 * PING_INTERVAL_MS
        const val RECONNECT_DELAY_MS = 4_000L

        /** Dart map access: missing key or JSON null both read as null. */
        private fun str(obj: JSONObject, key: String): String? {
            if (!obj.has(key) || obj.isNull(key)) return null
            return obj.get(key).toString()
        }

        /** jsonEncode-equivalent for call-signal payloads: maps and lists
         *  become JSON containers, null stays an explicit JSON null. */
        private fun toJson(value: Any?): Any = when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> {
                val out = JSONObject()
                for ((k, v) in value) if (k != null) out.put(k.toString(), toJson(v))
                out
            }
            is List<*> -> {
                val out = JSONArray()
                for (v in value) out.put(toJson(v))
                out
            }
            is JSONObject, is JSONArray -> value
            else -> value
        }

        /** Exact port of ApiBackendConfig.getWebSocketUrl
         *  (lib/data/services/backend_config.dart:80-108). Precedence:
         *  custom override -> WEBSOCKET_URL env -> REST base with ws scheme.
         *  A value containing '/ws/school' is ignored at each level.
         *  '{userId}' / '$userId' placeholders are substituted; otherwise the
         *  standard '/chat/ws/<userId>' path is appended. */
        private fun validateWebSocketUrl(value: String): String {
            val uri = runCatching { java.net.URI(value.trim()) }.getOrElse {
                throw IllegalArgumentException("WebSocket URL is invalid.", it)
            }
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase().orEmpty().removePrefix("[").removeSuffix("]")
            val loopback = host == "localhost" || host == "127.0.0.1" ||
                host.startsWith("127.") || host == "10.0.2.2" || host == "::1"
            val tokenSuppliedByConfig = uri.rawQuery
                ?.split('&')
                ?.any { it.substringBefore('=').equals("token", ignoreCase = true) } == true
            require(uri.host.isNullOrBlank().not() && uri.rawUserInfo == null && uri.rawFragment == null) {
                "WebSocket URL must have a host and cannot contain credentials or a fragment."
            }
            require(scheme == "wss" || (scheme == "ws" && loopback)) {
                "WebSocket connections must use WSS except for loopback development hosts."
            }
            require(!tokenSuppliedByConfig) {
                "WebSocket URL must not contain a configured token parameter."
            }
            return uri.toASCIIString()
        }

        /** Exact port of ApiBackendConfig.getWebSocketUrl. User IDs are always
         *  validated as a single path segment. Remote connections must use
         *  WSS because the bearer token is attached to the upgrade request. */
        fun resolveWebSocketUrl(
            userId: String,
            customWebSocketUrl: String?,
            envWebSocketUrl: String = "",
            restApiBaseUrl: String,
        ): String {
            val cleanUserId = userId.trim()
            require(ApiPathSegments.safe(cleanUserId) != null) {
                "WebSocket user ID contains invalid path characters."
            }
            val candidate = when {
                !customWebSocketUrl.isNullOrEmpty() && !customWebSocketUrl.contains("/ws/school") -> {
                    val ws = customWebSocketUrl.trim()
                    if (ws.contains("{userId}") || ws.contains("\$userId")) {
                        ws.replace("{userId}", cleanUserId).replace("\$userId", cleanUserId)
                    } else "${ws.replace(Regex("/+$"), "")}/chat/ws/$cleanUserId"
                }
                envWebSocketUrl.isNotEmpty() && !envWebSocketUrl.contains("/ws/school") -> {
                    if (envWebSocketUrl.contains("{userId}") || envWebSocketUrl.contains("\$userId")) {
                        envWebSocketUrl.replace("{userId}", cleanUserId).replace("\$userId", cleanUserId)
                    } else "${envWebSocketUrl.replace(Regex("/+$"), "")}/chat/ws/$cleanUserId"
                }
                else -> {
                    val base = restApiBaseUrl
                        .replaceFirst("https://", "wss://")
                        .replaceFirst("http://", "ws://")
                        .replace(Regex("/api/v[0-9]+/?$"), "")
                        .replace(Regex("/+$"), "")
                    "$base/chat/ws/$cleanUserId"
                }
            }
            return validateWebSocketUrl(candidate)
        }
    }

    /** Production scheduler: a single daemon thread, so all client state is
     *  confined to one thread like Dart's event loop. */
    class ExecutorScheduler : Scheduler {
        private val executor = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "ApiRealtimeClient").apply { isDaemon = true }
        }

        override fun schedule(delayMillis: Long, task: () -> Unit): Scheduler.Cancelable {
            val future = executor.schedule(
                { task() },
                delayMillis,
                java.util.concurrent.TimeUnit.MILLISECONDS,
            )
            return Scheduler.Cancelable { future.cancel(false) }
        }

        fun shutdown() {
            executor.shutdown()
        }
    }

    /** Production socket factory backed by OkHttp's WebSocket. OkHttp queues
     *  frames until the socket opens, matching Dart's WebSocketChannel
     *  behavior of accepting sink.add before the connection completes. */
    class OkHttpSocketFactory : SocketFactory {
        private val client = okhttp3.OkHttpClient()

        override fun connect(url: String, listener: SocketListener): Socket {
            lateinit var webSocket: okhttp3.WebSocket
            var sendCapable = false
            // Compact frames (cw1), owner 2026-12-29: the socket asks with ?wire=cw1. Until the server answers that it
            // agreed, everything stays JSON text, so an older server sees no change. After that, JSON events go both
            // ways as cw1 frames and are turned back into the same JSON text here, so the client above is unchanged.
            val wireLock = Any()
            var encoder: CompactWire.Encoder? = null
            var decoder: CompactWire.Decoder? = null
            val socket = object : Socket {
                override fun send(text: String): Boolean = synchronized(wireLock) {
                    val enc = encoder
                    val head = text.trimStart()
                    if (enc != null && (head.startsWith("{") || head.startsWith("["))) {
                        val frame = runCatching { enc.encodeJsonText(text) }.getOrNull()
                        if (frame != null) return@synchronized webSocket.send(okio.ByteString.of(*frame))
                        // The encoder may be half-updated: start over on a fresh connection.
                        webSocket.close(1000, "wire reset")
                        return@synchronized false
                    }
                    webSocket.send(text)
                }
                override fun close() {
                    webSocket.close(1000, null)
                }
                override val takesMessages: Boolean get() = synchronized(wireLock) { encoder != null && sendCapable }
            }
            // Security review 2026-12-28 (A6): the access token travels in the Authorization header, never in the
            // address, so proxies and server logs don't record it. The server reads the header (websocket.py).
            val (bareUrl, authToken) = splitAuthToken(url)
            val wireUrl = if (Regex("[?&]wire=").containsMatchIn(bareUrl)) bareUrl
                else bareUrl + (if (bareUrl.contains('?')) "&" else "?") + "wire=cw1"
            webSocket = client.newWebSocket(
                okhttp3.Request.Builder().url(wireUrl).apply { if (authToken != null) header("Authorization", "Bearer $authToken") }.build(),
                object : okhttp3.WebSocketListener() {
                    override fun onMessage(ws: okhttp3.WebSocket, text: String) {
                        if (CompactWire.isWireAck(text)) {
                            val takes = runCatching { JSONObject(text).optBoolean("send", false) }.getOrDefault(false)
                            synchronized(wireLock) {
                                encoder = CompactWire.Encoder()
                                decoder = CompactWire.Decoder()
                                sendCapable = takes
                            }
                            return
                        }
                        listener.onMessage(socket, text)
                    }

                    override fun onMessage(ws: okhttp3.WebSocket, bytes: okio.ByteString) {
                        val dec = synchronized(wireLock) { decoder } ?: return
                        val text = runCatching { dec.decodeToJsonText(bytes.toByteArray()) }.getOrElse {
                            ws.close(1000, "wire reset")
                            return
                        }
                        listener.onMessage(socket, text)
                    }

                    override fun onFailure(ws: okhttp3.WebSocket, t: Throwable, response: okhttp3.Response?) =
                        listener.onFailure(socket, t)

                    override fun onClosed(ws: okhttp3.WebSocket, code: Int, reason: String) =
                        listener.onClosed(socket)

                    override fun onClosing(ws: okhttp3.WebSocket, code: Int, reason: String) {
                        ws.close(1000, null)
                    }
                },
            )
            return socket
        }
    }
}

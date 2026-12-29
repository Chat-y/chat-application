package com.example.chat.data.services

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import com.example.chat.notifications.GroupCallRingNotifier

/** Chat-socket events about group calls reach the app here (ApiRealtimeClient hands them over). */
object GroupCallEvents {
    @Volatile var sink: ((String, JSONObject) -> Unit)? = null
    val TYPES = setOf("group_call_ring", "group_call_state", "group_call_ring_cancel")

    fun dispatch(type: String, payload: JSONObject) {
        val data = payload.optJSONObject("data") ?: payload
        runCatching { sink?.invoke(type, data) }
    }
}

/**
 * One group call at a time (owner, 2026-12-29): ringing, joining, the call itself and leaving. The roster comes from
 * the backend; media is a [GroupCallMesh]. A group call and a one-to-one call never run together: each refuses to
 * start while the other is going, and the backend answers a one-to-one call to someone in a group call with busy.
 */
class GroupCallManager(
    private val context: Context,
    private val client: GroupCallClient,
    private val newSessions: () -> CallSessionClient,
    private val iceServers: suspend () -> List<Map<String, Any?>>,
    /** True while a one-to-one call is ringing or going. */
    private val oneToOneBusy: () -> Boolean,
    /** The group's name for the ring and call screen. */
    private val roomTitle: (String) -> String?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val _state = MutableStateFlow(GroupCallUi())
    val state: StateFlow<GroupCallUi> = _state

    /** Running group calls per group chat, for the chat's "Join" bar. */
    private val _roomCalls = MutableStateFlow<Map<String, GroupCallInfo>>(emptyMap())
    val roomCalls: StateFlow<Map<String, GroupCallInfo>> = _roomCalls

    private var mesh: GroupCallMesh? = null
    private var socket: GroupCallClient.CallSocket? = null
    private var ringTimeout: Job? = null
    private var clearEnded: Job? = null

    val inCall: Boolean get() = _state.value.phase == GroupCallPhase.joining || _state.value.phase == GroupCallPhase.inCall

    init {
        GroupCallEvents.sink = { type, data -> onSocketEvent(type, data) }
    }

    private fun update(change: (GroupCallUi) -> GroupCallUi) { _state.value = change(_state.value) }

    // --- ringing -----------------------------------------------------------------------------------------------

    fun onSocketEvent(type: String, data: JSONObject) {
        val callId = data.optString("call_id")
        val roomId = data.optString("room_id")
        when (type) {
            "group_call_ring" -> scope.launch {
                ring(callId, roomId, data.optString("kind") == "video", data.optString("started_by"), data.optString("started_by_name"))
            }
            "group_call_ring_cancel" -> scope.launch { stopRinging(callId) }
            "group_call_state" -> {
                val active = data.optBoolean("active")
                val count = data.optInt("participant_count")
                val current = _roomCalls.value.toMutableMap()
                if (active && roomId.isNotBlank()) {
                    val ids = data.optJSONArray("participant_ids")
                    val people = buildList { if (ids != null) for (i in 0 until ids.length()) add(GroupCallPerson(ids.optString(i), "")) }
                    current[roomId] = (current[roomId]?.takeIf { it.callId == callId } ?: GroupCallInfo(callId, roomId,
                        if (data.optString("kind") == "video") "video" else "audio", true))
                        .copy(participants = people.takeIf { it.size == count } ?: people)
                } else current.remove(roomId)
                _roomCalls.value = current
                if (!active) scope.launch { stopRinging(callId) }
            }
        }
    }

    /** A push woke the app for a group call: check it is still going and that this account is not in it. */
    suspend fun onPush(callId: String) {
        val info = runCatching { client.get(callId) }.getOrNull() ?: return
        if (!info.active || info.joined) return
        ring(info.callId, info.roomId, info.isVideo, info.startedBy, info.startedByName)
    }

    private suspend fun ring(callId: String, roomId: String, video: Boolean, startedBy: String, startedByName: String) = lock.withLock {
        if (callId.isBlank()) return@withLock
        val now = _state.value
        if (now.phase == GroupCallPhase.ringing && now.info?.callId == callId) return@withLock
        if (!GroupCallPolicy.shouldRing(client.currentUserId(), startedBy, now.phase, oneToOneBusy())) return@withLock
        val title = roomTitle(roomId).orEmpty().ifBlank { "Group call" }
        clearEnded?.cancel()
        _state.value = GroupCallUi(
            phase = GroupCallPhase.ringing,
            info = GroupCallInfo(callId, roomId, if (video) "video" else "audio", true, startedBy = startedBy, startedByName = startedByName),
            title = title, myUserId = client.currentUserId(), ringFrom = startedByName,
        )
        GroupCallRingNotifier.show(context, callId, title, startedByName, video)
        ringTimeout?.cancel()
        ringTimeout = scope.launch {
            delay(GroupCallPolicy.RING_MILLIS)
            stopRinging(callId)
        }
    }

    private suspend fun stopRinging(callId: String) = lock.withLock {
        GroupCallRingNotifier.cancel(context, callId)
        val now = _state.value
        if (now.phase == GroupCallPhase.ringing && now.info?.callId == callId) {
            ringTimeout?.cancel()
            _state.value = GroupCallUi()
        }
    }

    suspend fun decline(callId: String? = _state.value.info?.callId) {
        val id = callId ?: return
        stopRinging(id)
        client.decline(id)
    }

    // --- joining -----------------------------------------------------------------------------------------------

    /** Starts the group's call, or joins the one running there. */
    suspend fun start(roomId: String, title: String, video: Boolean) {
        check(!oneToOneBusy()) { "Finish your current call first." }
        if (inCall) {
            check(_state.value.info?.roomId == roomId) { "You are already in a group call." }
            return
        }
        update { GroupCallUi(phase = GroupCallPhase.joining, title = title, myUserId = client.currentUserId(),
            info = GroupCallInfo("", roomId, if (video) "video" else "audio", true)) }
        val info = try { client.start(roomId, video) } catch (e: Exception) {
            update { GroupCallUi() }
            throw e
        }
        enter(info, title)
    }

    /** Answers a ring, or joins from the chat's "Join" bar. */
    suspend fun join(callId: String, roomId: String? = null, title: String? = null) {
        check(!oneToOneBusy()) { "Finish your current call first." }
        if (inCall) return
        ringTimeout?.cancel()
        GroupCallRingNotifier.cancel(context, callId)
        val ringing = _state.value
        val name = title ?: ringing.title.ifBlank { roomId?.let(roomTitle) ?: "Group call" }
        update { it.copy(phase = GroupCallPhase.joining, title = name, myUserId = client.currentUserId()) }
        val info = try { client.join(callId) } catch (e: Exception) {
            update { GroupCallUi(phase = GroupCallPhase.ended, title = name,
                message = (e as? GroupCallClient.Failure)?.message ?: "The call could not be joined.") }
            scheduleClear()
            throw e
        }
        enter(info, name)
    }

    private suspend fun enter(info: GroupCallInfo, title: String) {
        val me = client.currentUserId() ?: run { client.leave(info.callId); update { GroupCallUi() }; return }
        val media = GroupCallMesh(context, newSessions(), iceServers, object : GroupCallMesh.Events {
            override fun sendSignal(to: String, data: JSONObject) { socket?.sendSignal(to, data) ?: client.postSignal(info.callId, to, data) }
            override fun onLink(peerId: String, link: GroupPeerLink) { update { it.copy(links = it.links + (peerId to link)) } }
            override fun onVideoChanged() { videoRevision.value++ }
            override fun onForegroundLost() { scope.launch { leave("Android stopped the call in the background.") } }
        })
        lock.withLock {
            mesh?.close()
            mesh = media
            _state.value = GroupCallUi(phase = GroupCallPhase.joining, info = info, title = title, myUserId = me,
                cameraOn = info.isVideo, speakerOn = info.isVideo)
        }
        try {
            media.prepare(info.callId, me, info.isVideo)
        } catch (e: Exception) {
            lock.withLock { if (mesh === media) mesh = null }
            media.close()
            client.leave(info.callId)
            update { GroupCallUi(phase = GroupCallPhase.ended, title = title, message = e.message?.takeIf { it.length in 1..140 } ?: "The call could not start.") }
            scheduleClear()
            return
        }
        update { it.copy(phase = GroupCallPhase.inCall, joinedAtMillis = System.currentTimeMillis(),
            speakerOn = media.route == AudioRouteType.speaker) }
        showServiceNotice()
        socket = client.openSocket(info.callId, object : GroupCallClient.Listener {
            override fun onRoster(info: GroupCallInfo) { scope.launch { applyRoster(info) } }
            override fun onSignal(from: String, data: JSONObject) { scope.launch { mesh?.onSignal(from, data) } }
            override fun onEnded(reason: String?) { scope.launch { finish(GroupCallPolicy.endedText(reason)) } }
            override fun onError(status: Int, detail: String, forType: String?) { if (status == 410) scope.launch { finish("Call ended") } }
            override fun onSocketLost() { scope.launch { checkStillIn(info.callId) } }
        })
        applyRoster(info)
        if (info.isVideo) socket?.sendState(muted = false, video = true)
    }

    /** Bumped when any video track appears, goes or flips, so the call screen re-binds its renderers. */
    val videoRevision = MutableStateFlow(0)

    private suspend fun applyRoster(info: GroupCallInfo) = lock.withLock {
        val media = mesh ?: return@withLock
        val me = _state.value.myUserId ?: return@withLock
        if (!info.active) return@withLock
        val plan = GroupMeshPlan.plan(me, media.peerIds, info.participants)
        plan.drop.forEach(media::drop)
        plan.connect.forEach { (peer, iOffer) -> media.connect(peer, iOffer) }
        val stillThere = info.participants.map { it.userId }.toSet()
        _state.value = _state.value.copy(info = info, links = _state.value.links.filterKeys { it in stillThere })
        _roomCalls.value = _roomCalls.value + (info.roomId to info)
    }

    private suspend fun checkStillIn(callId: String) {
        val info = runCatching { client.get(callId) }.getOrNull()
        if (info == null || !info.active || !info.joined) finish("Call ended")
    }

    // --- controls ----------------------------------------------------------------------------------------------

    fun toggleMute() {
        val muted = !_state.value.muted
        mesh?.setMuted(muted)
        update { it.copy(muted = muted) }
        socket?.sendState(muted, _state.value.cameraOn)
    }

    suspend fun toggleCamera() {
        val media = mesh ?: return
        val wanted = !_state.value.cameraOn
        if (wanted && !GroupCallPolicy.canTurnOnCamera(_state.value.info)) {
            throw IllegalStateException("Video works with up to ${GroupCallPolicy.MAX_VIDEO_PEOPLE} people.")
        }
        val on = media.setCamera(wanted)
        update { it.copy(cameraOn = on) }
        showServiceNotice()
        videoRevision.value++
        socket?.sendState(_state.value.muted, on)
    }

    private fun showServiceNotice() {
        val now = _state.value
        CallForegroundService.showGroupCall(now.title.ifBlank { "Group call" },
            if (now.isVideoCall || now.cameraOn) "Group video call" else "Group voice call")
    }

    fun switchCamera() { mesh?.switchCamera() }

    fun setRoute(route: AudioRouteType) {
        val media = mesh ?: return
        media.setRoute(route)
        update { it.copy(speakerOn = route == AudioRouteType.speaker) }
    }

    val route: AudioRouteType get() = mesh?.route ?: AudioRouteType.earpiece
    val media: GroupCallMesh? get() = mesh

    // --- leaving -----------------------------------------------------------------------------------------------

    suspend fun leave(message: String? = null) {
        val callId = _state.value.info?.callId?.takeIf { it.isNotBlank() }
        finish(message ?: "You left the call")
        if (callId != null) client.leave(callId)
    }

    private suspend fun finish(message: String) {
        val closing = lock.withLock {
            val m = mesh
            mesh = null
            socket?.close()
            socket = null
            val now = _state.value
            if (now.phase == GroupCallPhase.idle || now.phase == GroupCallPhase.ringing) return@withLock m
            now.info?.roomId?.let { room -> _roomCalls.value = _roomCalls.value.filterKeys { it != room } }
            _state.value = now.copy(phase = GroupCallPhase.ended, message = message, links = emptyMap())
            m
        }
        closing?.close()
        scheduleClear()
    }

    private fun scheduleClear() {
        clearEnded?.cancel()
        clearEnded = scope.launch {
            delay(1_800)
            if (_state.value.phase == GroupCallPhase.ended) _state.value = GroupCallUi()
        }
    }

    @Volatile private var accountUserId: String? = null

    /** Sign-out or an account switch ends the call quietly. A token refresh for the same account changes nothing. */
    fun onAccountChanged(userId: String?) {
        val previous = accountUserId
        accountUserId = userId
        if (previous == null || previous == userId) return
        scope.launch {
            val ringing = _state.value.takeIf { it.phase == GroupCallPhase.ringing }?.info?.callId
            if (ringing != null) stopRinging(ringing)
            if (inCall) leave()
            _roomCalls.value = emptyMap()
        }
    }

    /** The chat asks whether its group has a call going (when it opens). */
    suspend fun refreshRoom(roomId: String): GroupCallInfo? {
        val info = runCatching { client.forRoom(roomId) }.getOrNull()
        _roomCalls.value = if (info != null && info.active) _roomCalls.value + (roomId to info) else _roomCalls.value - roomId
        return info
    }
}

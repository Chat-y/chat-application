package com.example.chat.data.services

import com.example.chat.domain.models.CallDirection
import com.example.chat.domain.models.CallOutcome
import com.example.chat.domain.models.CallRecord
import com.example.chat.domain.models.CallType
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/** Explicit typed states for the WebRTC & signaling state machine.
 *  Exact port of lib/domain/models/call_state.dart (CallSessionState). */
enum class CallSessionState {
    idle,
    initiating,
    ringing,
    incoming,
    connecting,
    connected,
    reconnecting,
    declined,
    busy,
    missed,
    ended,
    failed;

    /** Terminal states cannot transition back into a live media session. */
    val isTerminal: Boolean
        get() = this == idle || this == declined || this == busy ||
            this == missed || this == ended || this == failed
}

/** Available audio routing outputs. Port of call_state.dart AudioRouteType. */
enum class AudioRouteType { earpiece, speaker, wiredHeadset, bluetooth }

/** Information model representing an active or recent call session.
 *  Exact port of call_state.dart ChatyCallSession. */
data class ChatyCallSession(
    val callId: String,
    val remoteUserId: String,
    val remoteDisplayName: String,
    val remoteAvatarInitials: String? = null,
    val remoteAvatarColorHex: String? = null,
    val isVideo: Boolean,
    val isOutgoing: Boolean,
    val state: CallSessionState,
    val startedAt: Instant,
    val connectedAt: Instant? = null,
    val endedAt: Instant? = null,
    val audioRoute: AudioRouteType = AudioRouteType.speaker,
    val isMuted: Boolean = false,
    val isCameraOff: Boolean = false,
    val isFrontCamera: Boolean = true,
    val isSharingScreen: Boolean = false,
    val isDemo: Boolean = false,
    val isLocallyHeld: Boolean = false,
    val isRemotelyHeld: Boolean = false,
    val healthIssue: CallHealthIssue? = null,
    val failureStage: CallFailureStage? = null,
) {
    /** Whether the session is currently active or establishing media. */
    val isActive: Boolean
        get() = state == CallSessionState.connecting ||
            state == CallSessionState.connected ||
            state == CallSessionState.reconnecting ||
            state == CallSessionState.initiating ||
            (state == CallSessionState.ringing && isOutgoing)
}

enum class CallHealthIssue { setupTimedOut, microphoneUnavailable }

/** Peer-connection transport states mapped from org.webrtc (kept webrtc-free
 *  so the state machine is JVM-testable). Mirrors the Dart switch on
 *  RTCPeerConnectionState. */
enum class CallTransportState { connected, disconnected, failed, closed, other }

/** Adaptive video envelope selected from measured/current uplink capacity. Audio remains enabled. */
enum class CallNetworkProfile(
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val maxBitrateBps: Int,
    val audioBitrateBps: Int,
) {
    ultraWeak(160, 90, 5, 70_000, 12_000),
    weak(320, 180, 8, 140_000, 16_000),
    balanced(480, 270, 15, 350_000, 20_000),
    strong(640, 360, 24, 700_000, 24_000),
    high(1280, 720, 30, 1_200_000, 32_000),
}

/** Media engine seam over the WebRTC transport. The Android implementation
 *  (WebRtcCallMediaController) wraps org.webrtc; JVM tests substitute a fake.
 *  Every method mirrors the flutter_webrtc calls in
 *  call_signaling_service.dart. */
interface CallMediaController {
    val hasLocalMedia: Boolean
    val hasRemoteMedia: Boolean

    /** _createMediaTransport: build the peer connection and open local media. */
    suspend fun prepare(isVideo: Boolean, lowData: Boolean, iceServers: List<Map<String, Any?>>)

    /** Applies a live uplink-aware video profile without interrupting audio. */
    suspend fun applyNetworkProfile(profile: CallNetworkProfile) { /* optional for JVM fakes */ }

    /** createOffer + setLocalDescription; returns the local SDP offer. */
    suspend fun createOffer(isVideo: Boolean): String

    /** createAnswer + setLocalDescription; returns the local SDP answer. */
    suspend fun createAnswer(isVideo: Boolean): String

    /** setRemoteDescription; [type] is "offer" or "answer". */
    suspend fun setRemoteDescription(sdp: String, type: String)

    /** addCandidate for a remote ICE candidate. */
    suspend fun addRemoteCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?)

    /** Enables/disables local audio tracks (Dart toggleMute). No-op false when
     *  there is no local media. */
    fun setAudioEnabled(enabled: Boolean): Boolean

    /** Enables/disables local video tracks (Dart toggleCamera). */
    fun setVideoEnabled(enabled: Boolean): Boolean

    /** Audio-to-video seam. Default false keeps older/fake providers honest. */
    val supportsVideoUpgrade: Boolean get() = false
    suspend fun prepareVideoUpgrade() { throw UnsupportedOperationException("Video upgrade unavailable") }
    suspend fun commitVideoUpgrade() { throw UnsupportedOperationException("Video upgrade unavailable") }
    suspend fun abortVideoUpgrade() { }

    /** Local playout pause. False means the provider does not implement safe local hold. */
    val supportsLocalHold: Boolean get() = false
    fun setRemoteAudioEnabled(enabled: Boolean): Boolean = false

    /** Helper.switchCamera on the first local video track. */
    suspend fun switchCamera(): Boolean

    /** Helper.setSpeakerphoneOn. */
    suspend fun setSpeakerphoneOn(on: Boolean)

    /** getDisplayMedia + replaceTrack on the video sender. */
    suspend fun startScreenShare(): Boolean

    /** Restore the camera track and stop the screen stream. */
    suspend fun stopScreenShare()

    /** Called when Android/user revokes the MediaProjection outside the normal stop flow. */
    fun setOnScreenShareStopped(listener: (() -> Unit)?) { }

    /** Full teardown (Dart _disposeMediaTransport). */
    suspend fun dispose()
    /** Optional for JVM fakes; native controllers report loss without retrying media. */
    fun setOnForegroundExecutionLost(listener: (() -> Unit)?) {}
    fun setOnMicrophoneUnavailable(listener: (() -> Unit)?) {}

    /** Local ICE candidate produced by the peer connection. */
    var onLocalIceCandidate: ((candidate: String, sdpMid: String?, sdpMLineIndex: Int?) -> Unit)?

    /** Remote media stream arrived (Dart onTrack with streams). */
    var onRemoteStream: (() -> Unit)?

    /** Peer-connection state changed (Dart onConnectionState). */
    var onConnectionState: ((CallTransportState) -> Unit)?

    /** ICE connection state failed (Dart onIceConnectionState == Failed). */
    var onIceFailed: (() -> Unit)?

    /** ICE restart (calls matrix): re-gather candidates on network switch or ICE
     *  failure without dropping the call. False when unsupported or not prepared. */
    fun restartIce(): Boolean = false
}

/** Outbound signaling sink: ApiBackendService.sendCallSignal on the api
 *  branch - fire-and-forget over the custom-backend WebSocket with payload
 *  {"type":"call_signal","target_user_id":...,"data":signalData}. */
/** 13 Dec 2026: raised when the authenticated ICE endpoint returns nothing usable, so a
 *  call cannot gather any candidate. Carries a message the call screen shows verbatim. */
class CallIceServersUnavailable : IllegalStateException(CallSignalingService.CALL_SERVERS_MISSING_MESSAGE)

fun interface CallSignalSender {
    fun sendCallSignal(targetUserId: String, data: Map<String, Any?>)
}

private data class QueuedCandidate(
    val candidate: String,
    val sdpMid: String?,
    val sdpMLineIndex: Int?,
)

/**
 * Production call-session controller. Exact behavioral port of
 * lib/data/services/call_signaling_service.dart restricted to the custom
 * backend (api-hub) signaling path: offers/answers/ICE/decline/busy/hangup
 * travel as `call_signal` WebSocket payloads via [CallSignalSender], matching
 * the Dart ApiBackendService branch. The Dart file's Supabase Postgres
 * signaling fallback is intentionally not ported (custom-backend target).
 *
 * WebRTC remains the media source of truth through [CallMediaController].
 */
class CallSignalingService(
    private val scope: CoroutineScope,
    private val currentUserId: () -> String?,
    private val currentUserDisplayName: () -> String = { "User" },
    private val currentUserAvatarInitials: () -> String? = { null },
    private val currentUserAvatarColorHex: () -> String? = { null },
    private val signalSender: CallSignalSender,
    private val mediaFactory: () -> CallMediaController,
    /** Dart dataStore.addCallRecord sink for terminal call records. */
    private val callRecordSink: (CallRecord) -> Unit = {},
    /** Short-lived ICE server credentials supplied by Chaty's authenticated custom API.
     *  Default falls back to Google STUN only when the custom endpoint is unavailable. */
    private val iceServersProvider: suspend () -> List<Map<String, Any?>> = { defaultIceServers() },
    private val lowDataUsageEnabled: () -> Boolean = { false },
    private val now: () -> Instant = { Instant.now() },
    private val onCallWaiting: (String) -> Unit = {},
    /** Durable local disposition must complete before answer/decline media or network effects. */
    private val beforeIncomingDisposition: suspend (Any?, String) -> Unit = { _, _ -> },
    private val captureAccountScope: () -> Any? = { null },
    private val accountScopeValid: (Any?) -> Boolean = { true },
    private val accountScopeGuard: (Any?, () -> Unit) -> Boolean = { _, action -> action(); true },
    /** Authenticated server + peer capability for THIS call. Default denied, not guessed. */
    private val videoUpgradeCapability: (String, String) -> Boolean = { _, _ -> false },
    /** Feature-specific authenticated relay AND peer support. Never inferred from ordinary calls. */
    private val callExtrasCapability: (String, String, String) -> Boolean = { _, _, _ -> false },
    private val monotonicMillis: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    private val remoteNameFor: (String) -> String? = { null },
    private val canInitiateCall: () -> Boolean = { true },
    private val onFailureStage: (CallFailureStage) -> Unit = {},
) {
    private fun remoteName(userId: String, supplied: String?): String =
// Previous implementation retained: remoteNameFor(userId)?.trim()?.takeIf { it.isNotEmpty() }
// Previous implementation retained:     ?: supplied?.trim()?.takeIf { it.isNotEmpty() } ?: "Contact"
        CallContactName.first(remoteNameFor(userId), supplied) ?: "Contact"

    /** Incoming display metadata is not identity evidence. Never trust a push/offer's name. */
    /**
     * 13 Dec 2026: the callee has to see who is calling. The offer carries the caller's own name,
     * so that wins; the contact store is the fallback for a caller who sent none. Length is
     * capped because the value arrives from the network.
     */
    private fun remoteCallerName(senderId: String, signalName: String?): String {
        val offered = signalName?.trim().orEmpty()
        if (offered.isNotEmpty() && offered.length <= 64) return offered
        return incomingName(senderId)
    }

    private fun incomingName(userId: String): String =
// Previous implementation retained: CallIncomingIdentity.displayName(remoteNameFor(userId))
        CallIncomingIdentity.displayName(CallContactName.meaningful(remoteNameFor(userId)))

    var currentSession: ChatyCallSession? = null
        private set
    var callDurationSeconds: Int = 0
        private set

    private var cachedRemoteOfferSdp: String? = null
    private var media: CallMediaController? = null
    // ICE restart bookkeeping (calls matrix "survive network switch mid-call"):
    // bounded retries, reset when the connection recovers or a new call starts.
    private var iceRestartAttempts = 0
    private var iceRestartJob: Job? = null
    private fun recordSetupHealth(error: Throwable) {
        val issue = when (error) {
            is CallOperationTimedOut -> CallHealthIssue.setupTimedOut
            is CallMicrophoneUnavailable -> CallHealthIssue.microphoneUnavailable
            else -> return
        }
        currentSession = currentSession?.copy(healthIssue = issue)
        CallFailureDiagnostics.report(if (issue == CallHealthIssue.setupTimedOut)
            CallFailureStage.SETUP_DEADLINE else CallFailureStage.MICROPHONE_UNAVAILABLE)
    }
    private val peerIceRefreshRequests = CallIceRefreshRequestGate()
    private var outgoingRestartOwner: Any? = null
    private val nativeSdpMutex = kotlinx.coroutines.sync.Mutex()
    private var pendingRestartId: String? = null
    private var pendingRestartOffer: Map<String, Any?>? = null
    private var applyingRestartAnswer = false
    private var connectedDuringRestartAnswer = false
    private val seenRestartOffers = linkedSetOf<String>()
    private val cachedRestartAnswers = linkedMapOf<String, Map<String, Any?>>()
    private var lastNetworkTransport: String? = null
    private var lastAppliedNetworkProfile: CallNetworkProfile? = null
    private var callAccountScope: Any? = null

    /** Account-bound terminal receipt for optional local aggregate feedback; no media or IO. */
    fun completedCallIdFor(expected: Any?): String? {
        var id: String? = null
        accountScopeGuard(expected) {
            val session = currentSession
            if (callAccountScope === expected && session != null && !session.isDemo &&
                session.state.isTerminal && session.connectedAt != null) id = session.callId
        }
        return id
    }


    private data class RingingIce(val owner: Any?, val callId: String, val started: Long, val result: Deferred<Result<List<Map<String, Any?>>>>)
    private var ringingIce: RingingIce? = null

    /** Fetch only TURN/STUN config while ringing. No peer, microphone or camera before Answer. */
    private fun prefetchRingingIce(owner: Any?, callId: String) {
        ringingIce?.result?.cancel()
        ringingIce = RingingIce(owner, callId, monotonicMillis(), scope.async {
            try {
                requireCallIdentity(owner, callId)
                // 13 Dec 2026: no STUN substitution. An empty list now means the call
                // fails plainly in createMediaTransport instead of quietly using Google STUN.
                // Previous: iceServersProvider().ifEmpty { defaultIceServers() } / catch { defaultIceServers() }
                val servers = try {
                    iceServersProvider()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }
                requireCallIdentity(owner, callId)
                // 14 Dec 2026: the prefetch reports what the authenticated route actually returned,
                // including nothing. The built-in floor is applied at the point of use in iceForCall,
                // after a failure has been retried for real - wrapping the floor in here made a
                // transient failure look like success, so Answer never asked the provider again and a
                // backend that came back during the ring was never used. See patch 0007.
                Result.success(servers)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { Result.failure(error) }
        })
    }

    private suspend fun iceForCall(owner: Any?, callId: String): List<Map<String, Any?>> {
        val cached = ringingIce
        ringingIce = null
        if (cached != null && cached.owner === owner && cached.callId == callId &&
            monotonicMillis() - cached.started in 0L..30_000L) {
            try {
                val servers = cached.result.await().getOrThrow()
                if (servers.isNotEmpty()) return servers
            }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { requireCallIdentity(owner, callId) }
        } else cached?.result?.cancel()
        // 14 Dec 2026: the built-in floor is what a call uses when the endpoint is missing or empty, so
        // an empty list can no longer fail a call. The authenticated route still wins when it answers.
        return try {
            iceServersProvider().ifEmpty { CallIceDefaults.servers() }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CallIceDefaults.servers()
        }
    }
    private fun requireCallScope(expected: Any?) {
        if (!accountScopeValid(expected)) throw kotlinx.coroutines.CancellationException("Call account scope changed")
    }
    private fun requireCallIdentity(expected: Any?, callId: String, peer: CallMediaController? = null) {
        var matches = false
        accountScopeGuard(expected) {
            matches = callAccountScope === expected && currentSession?.callId == callId &&
                currentSession?.state?.isTerminal == false && (peer == null || media === peer)
        }
        if (!matches) throw kotlinx.coroutines.CancellationException("Call session changed")
    }
    private fun guardCall(expected: Any?, callId: String, peer: CallMediaController? = null, action: () -> Unit): Boolean {
        var ran = false
        accountScopeGuard(expected) {
            if (callAccountScope === expected && currentSession?.callId == callId &&
                currentSession?.state?.isTerminal == false && (peer == null || media === peer)) {
                action(); ran = true
            }
        }
        return ran
    }
    private val queuedRemoteCandidates = mutableListOf<QueuedCandidate>()
    private var remoteDescriptionReady = false
    private var localDescriptionSignaled = false
    private val pendingLocalCandidates = java.util.Collections.synchronizedSet(linkedSetOf<QueuedCandidate>())

    private var upgrade: CallVideoUpgradeCoordinator? = null
    val videoUpgradePhase: VideoUpgradeState.Phase get() = upgrade?.state?.phase ?: VideoUpgradeState.Phase.AUDIO
    val videoUpgradeNotice: String? get() = upgrade?.notice
    val canRequestVideoUpgrade: Boolean get() {
        val s = currentSession ?: return false
        return s.state == CallSessionState.connected && !s.isVideo && !s.isDemo && media?.supportsVideoUpgrade == true && videoUpgradeCapability(s.callId, s.remoteUserId)
    }
    private fun upgradeForCurrentCall(): CallVideoUpgradeCoordinator? {
        upgrade?.let { return it }
        val s = currentSession ?: return null
        val peer = media ?: return null
        val me = currentUserId() ?: return null
        val expected = callAccountScope
        if (!peer.supportsVideoUpgrade || !videoUpgradeCapability(s.callId, s.remoteUserId)) return null
        return CallVideoUpgradeCoordinator(me, s.remoteUserId, peer, scope,
            valid = { runCatching { requireCallIdentity(expected, s.callId, peer) }.isSuccess },
            send = { type, id, sdp -> guardCall(expected, s.callId, peer) {
                signalSender.sendCallSignal(s.remoteUserId, buildMap {
                    put("signal_type", type); put("call_id", s.callId); put("request_id", id); put("protocol_version", 1)
                    if (sdp != null) put("sdp", sdp)
                })
            } }, changed = { guardCall(expected, s.callId, peer) { notifyChanged() }; Unit },
            videoChanged = { video -> guardCall(expected, s.callId, peer) {
                currentSession = currentSession?.copy(isVideo = video, isCameraOff = !video)
                notifyChanged()
            }; Unit },
        ).also { upgrade = it }
    }
    fun requestVideoUpgrade(): Boolean = canRequestVideoUpgrade && upgradeForCurrentCall()?.request(UUID.randomUUID().toString(), true) == true
    fun acceptVideoUpgrade(): Boolean = upgradeForCurrentCall()?.acceptIncoming() == true
    fun declineVideoUpgrade() { upgrade?.cancel("Video request declined", decline = true) }
    fun cancelVideoUpgrade() { upgrade?.cancel() }
    fun returnToAudio() { upgrade?.returnToAudio() }
    private fun closeVideoUpgrade() { upgrade?.close(); upgrade = null; clearCallExtras() }

    var callReaction: CallReaction? = null; private set
    private var reactionExpiry: Job? = null
    private var lastLocalReactionMillis = Long.MIN_VALUE
    private var lastPeerReactionMillis = Long.MIN_VALUE
    private val seenPeerReactions = linkedSetOf<String>()
    /** A completed send attempt is not delivery acknowledgement. Never claim the peer saw this notice. */
    var localHoldNoticeAttempted: Boolean = false; private set
    var lastWaitingCallerName: String? = null; private set
    private val waitingOffers = linkedSetOf<Triple<String, String, String>>()
    private var localHoldRevision = 0L
    private var remoteHoldRevision = -1L
    val canHoldLocally: Boolean get() = currentSession?.let { it.state == CallSessionState.connected && !it.isSharingScreen } == true && media?.supportsLocalHold == true
    val canNotifyHold: Boolean get() = currentSession?.let { callExtrasCapability(it.callId, it.remoteUserId, "hold_v1") } == true
    fun toggleLocalHold(): Boolean {
        var applied = false
        val expected = callAccountScope
        val session = currentSession ?: return false
// Previous implementation retained: // Previous implementation retained:         guardCall(expected, session.callId) {
// Previous implementation retained:         guardCall(expected, session.callId, peer) {
        guardCall(expected, session.callId) {
            val active = currentSession ?: return@guardCall
            val peer = media ?: return@guardCall
            if (active.state != CallSessionState.connected || active.isSharingScreen || !peer.supportsLocalHold) return@guardCall
            val held = !active.isLocallyHeld
            if (!peer.setRemoteAudioEnabled(!held)) return@guardCall
            if (!peer.setAudioEnabled(!held && !active.isMuted)) {
                peer.setRemoteAudioEnabled(!active.isLocallyHeld); return@guardCall
            }
            if (active.isVideo && !peer.setVideoEnabled(!held && !active.isCameraOff)) {
                // Never label a video call held if its camera would keep transmitting.
                peer.setAudioEnabled(!active.isLocallyHeld && !active.isMuted)
                peer.setRemoteAudioEnabled(!active.isLocallyHeld)
                return@guardCall
            }
            currentSession = active.copy(isLocallyHeld = held)
// Previous implementation retained: if (callExtrasCapability(active.callId, active.remoteUserId, "hold_v1")) {
// Previous implementation retained:     localHoldRevision++
// Previous implementation retained:     signalSender.sendCallSignal(active.remoteUserId, mapOf("signal_type" to "call_hold", "call_id" to active.callId,
// Previous implementation retained:         "protocol_version" to 1, "held" to held, "revision" to localHoldRevision))
// Previous implementation retained: }
// Previous implementation retained: applied = true; notifyChanged()
            // Media has already changed. A rejected/throwing optional notice must not hide that state.
            applied = true
            localHoldNoticeAttempted = false
            try {
                if (callExtrasCapability(active.callId, active.remoteUserId, "hold_v1")) {
                    localHoldRevision++
                    signalSender.sendCallSignal(active.remoteUserId,
                        mapOf("signal_type" to "call_hold", "call_id" to active.callId,
                            "protocol_version" to 1, "held" to held, "revision" to localHoldRevision))
                    localHoldNoticeAttempted = true
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { /* Local media state remains authoritative. */ }
            finally { notifyChanged() }
        }
        return applied
    }
    private fun showReaction(reaction: CallReaction, expected: Any?, callId: String) {
        callReaction = reaction
        reactionExpiry?.cancel()
        reactionExpiry = scope.launch {
            delay((reaction.expiresAtMillis - monotonicMillis()).coerceIn(1L, CallExtrasPolicy.reactionLifetimeMillis))
            guardCall(expected, callId) { if (callReaction?.id == reaction.id) { callReaction = null; notifyChanged() } }
        }
        notifyChanged()
    }
    /** Returns false if unsupported emoji, ended call or rate limit. Local-only is explicitly exposed. */
    fun sendLocalCallReaction(emoji: String): Boolean {
        val session = currentSession ?: return false
        var sent = false
        val expected = callAccountScope
// Previous implementation retained: // Previous implementation retained:         guardCall(expected, session.callId) {
// Previous implementation retained:         guardCall(expected, session.callId, peer) {
        guardCall(expected, session.callId) {
            val active = currentSession ?: return@guardCall
            val tick = monotonicMillis()
            if (active.state != CallSessionState.connected || !CallExtrasPolicy.permittedReaction(emoji) ||
                (lastLocalReactionMillis != Long.MIN_VALUE && tick - lastLocalReactionMillis < CallExtrasPolicy.minimumReactionIntervalMillis)) return@guardCall
            lastLocalReactionMillis = tick
            val id = UUID.randomUUID().toString()
            val delivered = callExtrasCapability(active.callId, active.remoteUserId, "reactions_v1")
            if (delivered) signalSender.sendCallSignal(active.remoteUserId, mapOf("signal_type" to "call_reaction", "call_id" to active.callId,
                "protocol_version" to 1, "reaction_id" to id, "emoji" to emoji, "ttl_ms" to CallExtrasPolicy.reactionLifetimeMillis))
            showReaction(CallReaction(id, emoji, false, delivered, tick + CallExtrasPolicy.reactionLifetimeMillis), expected, active.callId)
            sent = true
        }
        return sent
    }
    private fun clearCallExtras() {
        reactionExpiry?.cancel(); reactionExpiry = null; callReaction = null
        lastLocalReactionMillis = Long.MIN_VALUE; lastPeerReactionMillis = Long.MIN_VALUE; seenPeerReactions.clear()
        localHoldRevision = 0; remoteHoldRevision = -1
        peerIceRefreshRequests.reset()
        pendingRestartId = null; pendingRestartOffer = null; seenRestartOffers.clear(); cachedRestartAnswers.clear()
        applyingRestartAnswer = false; connectedDuringRestartAnswer = false
        localHoldNoticeAttempted = false
        lastWaitingCallerName = null; waitingOffers.clear()
    }

    /** Run under the captured account/call/peer guard, after offer/answer enqueue. */
    private fun flushLocalCandidates(session: ChatyCallSession) {
        localDescriptionSignaled = true
        val pending = synchronized(pendingLocalCandidates) {
            pendingLocalCandidates.toList().also { pendingLocalCandidates.clear() }
        }
        pending.forEach { candidate ->
            atCallStageSync(CallFailureStage.SIGNALING) { signalSender.sendCallSignal(session.remoteUserId,
                CallSignalCodec.outgoingCandidate(session.callId, candidate.candidate, candidate.sdpMid, candidate.sdpMLineIndex)) }
        }
    }

    private var ringTimeoutJob: Job? = null
    private var connectionTimeoutJob: Job? = null
    private var durationJob: Job? = null
    private val loggedCallIds = mutableSetOf<String>()
    private var acceptingCallId: String? = null
    private var endingCallId: String? = null
    private var endCallJob: Job? = null

    @Volatile
    private var initialized = false
    private var initializeJob: Job? = null

    /** Dart ChangeNotifier surface (addListener/removeListener/notifyListeners). */
    private val callWaitingListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    fun addCallWaitingListener(listener: () -> Unit) { callWaitingListeners.add(listener) }
    fun removeCallWaitingListener(listener: () -> Unit) { callWaitingListeners.remove(listener) }
    private val stateListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    fun addStateListener(listener: () -> Unit) {
        stateListeners.add(listener)
    }

    fun removeStateListener(listener: () -> Unit) {
        stateListeners.remove(listener)
    }

    private fun notifyChanged() {
        for (listener in stateListeners) listener()
    }

    val hasLocalMedia: Boolean get() = media?.hasLocalMedia == true
    val hasRemoteMedia: Boolean get() = media?.hasRemoteMedia == true

    /** The live media transport, exposed for UI video-surface attachment
     *  (Dart OngoingCallScreen reads localStream/remoteStream the same way).
     *  Android UI downcasts to CallVideoSurfaceProvider; tests never touch it. */
    val activeMedia: CallMediaController? get() = media

    val isInActiveCall: Boolean
        get() = currentSession?.let {
            it.state == CallSessionState.connecting ||
                it.state == CallSessionState.connected ||
                it.state == CallSessionState.reconnecting
        } == true

    val hasActiveSession: Boolean get() = currentSession?.state?.isTerminal == false

    /** Auth-transition hook: synchronous detach only. Returned cleanup owns the
     * detached peer and cannot touch a later account's media/session. */
    fun detachForAccountTransition(next: Any?): (suspend () -> Unit)? {
        if (callAccountScope === next) return null
        closeVideoUpgrade()
        val old = media
        media = null; currentSession = null; callAccountScope = next
        iceRestartJob?.cancel(); iceRestartJob = null; outgoingRestartOwner = null
        ringingIce?.result?.cancel(); ringingIce = null
        acceptingCallId = null
        cachedRemoteOfferSdp = null; remoteDescriptionReady = false; queuedRemoteCandidates.clear()
        localDescriptionSignaled = false; pendingLocalCandidates.clear()
        ringTimeoutJob?.cancel(); connectionTimeoutJob?.cancel(); endCallJob?.cancel()
        ringTimeoutJob = null; connectionTimeoutJob = null; endCallJob = null; endingCallId = null
        stopDurationTimer(); callDurationSeconds = 0
        return { old?.dispose(); notifyChanged() }
    }

    /** Dart initialize(): one-time guard shared by concurrent callers. */
    /** Reuse the same authenticated TURN/STUN credential provider for file DataChannels. */
    suspend fun iceServersForTransfer(): List<Map<String, Any?>> =
        try {
            // 14 Dec 2026: the built-in floor, same as calls. An empty endpoint no longer means "no path".
            iceServersProvider().ifEmpty { CallIceDefaults.servers() }
        } catch (error: Exception) {
            // 13 Dec 2026: no STUN substitution for file transfers either. Empty means the
            // transfer fails plainly rather than quietly relying on Google's servers.
            android.util.Log.w(
                "ChatyICE",
                "TURN credentials unavailable; no relay or STUN will be substituted",
                // Previous implementation retained: error,
                // Network/provider exceptions can include credential-bearing URLs or response text.
            )
            // 14 Dec 2026: a failed lookup is not a reason to have no servers at all.
            CallIceDefaults.servers()
        }

    fun initialize() {
        if (initialized) return
        if (initializeJob != null) return
        initialized = true
    }

    /** Inbound `call_signal` WebSocket payload (Dart _handleApiCallSignal).
     *  Wire from the realtime client's call_signal event stream. */
    suspend fun handleRemoteSignal(
        signal: Map<String, Any?>,
        validScope: () -> Boolean = { true },
        guardScope: ((() -> Unit) -> Boolean) = { action -> action(); true },
    ) {
        if (!validScope()) return
        val signalType = signal["signal_type"]?.toString()
        val callId = signal["call_id"]?.toString() ?: ""
        val senderId = signal["sender_id"]?.toString()
            ?: signal["caller_id"]?.toString()
            ?: ""
        val myId = currentUserId()

        if (myId == null || callId.isEmpty()) return
        if (senderId.isBlank() || senderId == myId) return // Ignore missing sender and own echo
        if (signalType != "offer") {
            val active = currentSession ?: return
            if (active.callId != callId || active.remoteUserId != senderId || active.state.isTerminal) return
        }

        val expectedAccount = callAccountScope
        val receiveValid = {
            validScope() && (signalType == "offer" || runCatching { requireCallIdentity(expectedAccount, callId) }.isSuccess)
        }
        val receiveGuard: ((() -> Unit) -> Boolean) = { action ->
            var applied = false
            guardScope {
                if (signalType == "offer") { action(); applied = true }
                else applied = guardCall(expectedAccount, callId, action = action)
            }
            applied
        }
        if (signalType == "call_hold" || signalType == "call_reaction") {
            if (!receiveValid() || currentSession?.state != CallSessionState.connected ||
                (signal["protocol_version"] != 1 && signal["protocol_version"] != 1L)) return
            receiveGuard extras@{
                val active = currentSession ?: return@extras
                if (signalType == "call_hold") {
                    if (!callExtrasCapability(callId, senderId, "hold_v1")) return@extras
                    val revision = (signal["revision"] as? Number)?.toLong() ?: return@extras
                    val held = signal["held"] as? Boolean ?: return@extras
                    if (revision <= remoteHoldRevision || revision < 0) return@extras
                    remoteHoldRevision = revision; currentSession = active.copy(isRemotelyHeld = held); notifyChanged()
                } else {
                    if (!callExtrasCapability(callId, senderId, "reactions_v1")) return@extras
                    val id = signal["reaction_id"] as? String ?: return@extras
                    val emoji = signal["emoji"] as? String ?: return@extras
                    val ttl = (signal["ttl_ms"] as? Number)?.toLong() ?: return@extras
                    val tick = monotonicMillis()
                    if (id.isBlank() || id.length > 128 || id in seenPeerReactions || ttl !in 1..CallExtrasPolicy.reactionLifetimeMillis ||
                        !CallExtrasPolicy.permittedReaction(emoji) || (lastPeerReactionMillis != Long.MIN_VALUE && tick-lastPeerReactionMillis < CallExtrasPolicy.minimumReactionIntervalMillis)) return@extras
                    seenPeerReactions.add(id); if (seenPeerReactions.size > 64) seenPeerReactions.remove(seenPeerReactions.first())
                    lastPeerReactionMillis = tick
                    showReaction(CallReaction(id, emoji, true, true, tick + ttl), expectedAccount, callId)
                }
            }
            return
        }
        if (signalType?.startsWith("video_") == true) {
            if (!receiveValid() || currentSession?.state != CallSessionState.connected) return
            if (signal["protocol_version"] != 1 && signal["protocol_version"] != 1L) return
            val id = signal["request_id"] as? String ?: return
            if (id.isBlank() || id.length > 128) return
            val u = upgradeForCurrentCall() ?: return
            when (signalType) {
                "video_upgrade_request" -> u.incoming(id)
                "video_upgrade_accept" -> u.accepted(id)
                "video_upgrade_offer" -> u.offer(id, CallSignalCodec.sdp(signal["sdp"]))
                "video_upgrade_answer" -> u.answer(id, CallSignalCodec.sdp(signal["sdp"]))
                "video_upgrade_commit" -> u.commit(id)
                "video_upgrade_decline", "video_upgrade_cancel" -> if (u.state.requestId == id) u.cancel(if (signalType == "video_upgrade_decline") "Video request declined" else "Video request cancelled", false)
                "video_return_audio" -> if (u.state.requestId == id) u.returnToAudio(false)
            }
            return
        }
        when (signalType) {
            "ice_refresh_request" -> {
                // Non-offer preflight above requires the current call ID and exact remote sender.
                receiveGuard {
                    val active = currentSession
                    if (active?.isOutgoing == true && media != null && outgoingRestartOwner == null &&
                        (active.state == CallSessionState.connected || active.state == CallSessionState.reconnecting) &&
                        peerIceRefreshRequests.tryAcquire(monotonicMillis())) {
// Previous implementation retained:                         media?.let { attemptIceRestart(expectedAccount, callId, it) }
                        val resend = pendingRestartOffer
                        if (pendingRestartId != null && resend != null)
                            signalSender.sendCallSignal(active.remoteUserId, resend)
                        else media?.let { attemptIceRestart(expectedAccount, callId, it) }
                    }
                }
            }
            "offer" -> {
                var abandonedPeer: CallMediaController? = null
                receiveGuard offerGuard@{
                val offerSdp = CallSignalCodec.sdp(signal["sdp"] ?: signal["offer"])
                if (offerSdp.isBlank()) return@offerGuard
                val active = currentSession
                if (active?.callId == callId && active.remoteUserId != senderId) return@offerGuard
                if (signal["ice_restart"] == true && (active?.callId != callId || active.state.isTerminal)) return@offerGuard
                if (active != null && active.callId != callId && !active.state.isTerminal) {
                    // Same-peer simultaneous calls converge on the smaller ID. Never
                    // interrupt a connected call or replace it for a third caller.
                    val incomingWinsGlare = active.isOutgoing && !active.isDemo &&
                        active.remoteUserId == senderId &&
                        (active.state == CallSessionState.initiating || active.state == CallSessionState.ringing) &&
                        callId < active.callId
                    if (incomingWinsGlare) {
                        ringTimeoutJob?.cancel()
                        connectionTimeoutJob?.cancel()
                        stopDurationTimer()
                        currentSession = active.copy(state = CallSessionState.ended, endedAt = now())
                        abandonedPeer = detachMediaTransport()
                        signalSender.sendCallSignal(active.remoteUserId, mapOf(
                            "signal_type" to "hangup", "call_id" to active.callId, "reason" to "simultaneous_call",
                        ))
// Previous implementation retained:                         logCallRecordOnce(active, CallDirection.outgoing, callDurationSeconds)
                        logCallRecordOnce(active, CallDirection.outgoing, callDurationSeconds, CallOutcome.cancelled)
// Previous implementation retained:                         abandonedPeer = detachMediaTransport()
                        // Old peer was detached before external effects above.
                    } else {
                        signalSender.sendCallSignal(senderId, mapOf(
                            "signal_type" to "busy",
                            "call_id" to callId,
                            "reason" to "already_in_call",
                        ))
// Previous implementation retained: onCallWaiting(remoteName(senderId, signal["caller_name"]?.toString()))
// Previous implementation retained: onCallWaiting(incomingName(senderId))
// Previous implementation retained: callWaitingListeners.forEach { it() }
                        // Busy is sent for each delivery, but WS/REST duplicates alert only once.
                        // Never hold or replace the current session for a second caller.
                        if (waitingOffers.add(Triple(active.callId, callId, senderId))) {
                            if (waitingOffers.size > 64) waitingOffers.remove(waitingOffers.first())
                            lastWaitingCallerName = incomingName(senderId)
                            runCatching { onCallWaiting(lastWaitingCallerName ?: "Unknown caller") }
                            callWaitingListeners.forEach { listener -> runCatching { listener() } }
                        }
                        return@offerGuard
                    }
                }

                // Dual-channel delivery can repeat an offer. Never reset an
                // existing session or revive a terminal call with the same ID.
                if (active?.callId == callId) {
                    // ICE-restart renegotiation (calls matrix): same call id with a
                    // fresh offer. Apply it and answer; keep the session alive.
// Previous implementation retained:                     if (signal["ice_restart"] == true &&
// Previous implementation retained:                         (active.state == CallSessionState.connected ||
                    if (signal["ice_restart"] == true && !active.isOutgoing &&
                        (active.state == CallSessionState.connected ||
                            active.state == CallSessionState.reconnecting)
                    ) {
                        val restartId = signal["restart_id"] as? String ?: return@offerGuard
                        if (restartId.isBlank() || restartId.length > 128) return@offerGuard
                        if (!seenRestartOffers.add(restartId)) {
                            cachedRestartAnswers[restartId]?.let { signalSender.sendCallSignal(senderId, it) }
                            return@offerGuard
                        }
                        if (seenRestartOffers.size > 64) seenRestartOffers.remove(seenRestartOffers.first())
                        val restartOfferSdp = CallSignalCodec.sdp(signal["sdp"] ?: signal["offer"])
                        val peer = media
                        if (restartOfferSdp.isNotBlank() && peer != null) {
                            val restartAccount = captureAccountScope()
                            scope.launch {
                                nativeSdpMutex.withLock {
                                runCatching {
                                    requireCallIdentity(restartAccount, callId, peer)
                                    atCallStage(CallFailureStage.REMOTE_DESCRIPTION) { peer.setRemoteDescription(restartOfferSdp, "offer") }
                                    requireCallIdentity(restartAccount, callId, peer)
                                    val restartAnswer = atCallStage(CallFailureStage.SDP_ANSWER) { peer.createAnswer(active.isVideo) }
                                    requireCallIdentity(restartAccount, callId, peer)
                                    guardCall(restartAccount, callId, peer) {
// Previous implementation retained:                                         atCallStageSync(CallFailureStage.SIGNALING) { signalSender.sendCallSignal(senderId, mapOf(
// Previous implementation retained:                                             "signal_type" to "answer",
// Previous implementation retained:                                             "sdp" to restartAnswer,
                                        val payload = mapOf("signal_type" to "answer", "call_id" to callId,
                                            "ice_restart" to true, "restart_id" to restartId, "sdp" to restartAnswer)
                                        cachedRestartAnswers[restartId] = payload
                                        if (cachedRestartAnswers.size > 64) cachedRestartAnswers.remove(cachedRestartAnswers.keys.first())
                                        atCallStageSync(CallFailureStage.SIGNALING) { signalSender.sendCallSignal(senderId, payload) }
                                    }
                                }.onFailure { failure ->
// Previous implementation retained:                                     if (failure !is kotlinx.coroutines.CancellationException)
                                    if (failure !is kotlinx.coroutines.CancellationException) {
                                        CallFailureDiagnostics.report(CallFailureStage.ICE_RESTART)
                                        guardCall(restartAccount, callId, peer) {
                                            recordSetupHealth(failure)
                                            markTransportFailed("Call renegotiation failed.", CallFailureStage.ICE_RESTART)
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                    return@offerGuard
                }
                callAccountScope = captureAccountScope()
                cachedRemoteOfferSdp = offerSdp
                callDurationSeconds = 0
                val isVideo = CallSignalCodec.isVideo(signal)
                currentSession = ChatyCallSession(
                    callId = callId,
                    remoteUserId = senderId,
// Previous implementation retained: remoteDisplayName = remoteName(senderId, signal["caller_name"]?.toString()),
// Previous implementation retained: remoteAvatarInitials = signal["caller_avatar_initials"]?.toString(),
// Previous implementation retained: remoteAvatarColorHex = signal["caller_avatar_color_hex"]?.toString(),
                    remoteDisplayName = remoteCallerName(senderId, signal["caller_name"]?.toString()),
                    // Initials derive from the resolved name in the UI. The offer cannot impersonate its avatar.
                    remoteAvatarInitials = null,
                    remoteAvatarColorHex = null,
                    isVideo = isVideo,
                    isOutgoing = false,
                    state = CallSessionState.incoming,
                    startedAt = now(),
                    audioRoute = if (isVideo) AudioRouteType.speaker else AudioRouteType.earpiece,
                )
                prefetchRingingIce(callAccountScope, callId)
                notifyChanged()

                ringTimeoutJob?.cancel()
                ringTimeoutJob = scope.launch {
                    // Previous implementation retained: delay(40_000)
                delay(CallRingPolicy.TIMEOUT_MILLIS)
                    val s = currentSession
                    if (receiveValid() && s?.callId == callId && s.state == CallSessionState.incoming) {
                        receiveGuard { endCall(reason = "no_answer") }
                    }
                }
                }
                abandonedPeer?.dispose()
            }

            "answer" -> {
                val session = currentSession
                if (session?.callId == callId && session.isOutgoing) {
                    val answerSdp = CallSignalCodec.sdp(signal["sdp"] ?: signal["answer"])
                    val peer = media
                    val isRestartAnswer = signal["ice_restart"] == true
                    if (answerSdp.isNotEmpty() && peer != null && (!remoteDescriptionReady || isRestartAnswer)) {
                        ringTimeoutJob?.cancel()
                        if (!receiveValid()) return
// Previous implementation retained:                         atCallStage(CallFailureStage.REMOTE_DESCRIPTION) { peer.setRemoteDescription(answerSdp, "answer") }
                        var descriptionApplied = false
                        nativeSdpMutex.withLock {
                            if (!receiveValid()) return@withLock
                            if (isRestartAnswer && (signal["restart_id"] as? String) != pendingRestartId) return@withLock
                            if (isRestartAnswer && pendingRestartId == null) return@withLock
                            if (isRestartAnswer) { applyingRestartAnswer = true; connectedDuringRestartAnswer = false }
                            try {
                                atCallStage(CallFailureStage.REMOTE_DESCRIPTION) {
                                    callOperationDeadline(CallOperationDeadline.SDP_MILLIS) { peer.setRemoteDescription(answerSdp, "answer") }
                                }
                            } catch (failure: Throwable) {
                                guardCall(expectedAccount, callId, peer) {
                                    recordSetupHealth(failure)
                                    markTransportFailed("Remote answer setup failed.", CallFailureStage.REMOTE_DESCRIPTION)
                                }
                                throw failure
                            } finally { applyingRestartAnswer = false }
                            if (isRestartAnswer) {
                                pendingRestartId = null; pendingRestartOffer = null
                                if (connectedDuringRestartAnswer) handlePeerConnectionState(CallTransportState.connected)
                            }
                            descriptionApplied = true
                        }
                        if (!descriptionApplied || !receiveValid()) return
                        if (!receiveGuard {
                            if (currentSession?.callId == callId && media === peer) {
                                remoteDescriptionReady = true
                                iceRestartAttempts = 0
                                val live = currentSession!!
                                // setRemoteDescription can synchronously report connected.
                                // Signaling must not regress that media-proven state, nor
                                // claim an ICE restart succeeded from an SDP answer alone.
                                currentSession = live.copy(state = when {
                                    live.state == CallSessionState.connected -> CallSessionState.connected
                                    isRestartAnswer -> CallSessionState.reconnecting
                                    else -> CallSessionState.connecting
                                })
                                if (currentSession?.state != CallSessionState.connected) startConnectionTimeout(callId)
                                notifyChanged()
                            }
                        }) return
                        flushRemoteCandidates(receiveValid, receiveGuard)
                    }
                }
            }

            "ice_candidate", "candidate" -> {
                if (currentSession?.callId == callId) {
                    val decoded = CallSignalCodec.candidate(signal)
                    if (decoded != null) {
                        val candidate = QueuedCandidate(decoded.candidate, decoded.sdpMid, decoded.sdpMLineIndex)
                        val peer = media
                        if (!remoteDescriptionReady || peer == null) receiveGuard { queuedRemoteCandidates.add(candidate) }
                        else {
                            if (!receiveValid()) return
                            peer.addRemoteCandidate(candidate.candidate, candidate.sdpMid, candidate.sdpMLineIndex)
                            if (!receiveValid()) return
                        }
                    }
                }
            }

            "busy", "decline", "reject" -> {
                val session = currentSession
// Previous implementation retained:                 if (session?.callId == callId) {
                if (session?.callId == callId && !session.state.isTerminal) {
                    var oldPeer: CallMediaController? = null
                    if (!receiveGuard {
// Previous implementation retained:                     ringTimeoutJob?.cancel()
// Previous implementation retained:                     connectionTimeoutJob?.cancel()
// Previous implementation retained:                     stopDurationTimer()
// Previous implementation retained:                     val duration = callDurationSeconds
// Previous implementation retained:                     logCallRecordOnce(
// Previous implementation retained:                         session,
// Previous implementation retained:                         if (session.isOutgoing) CallDirection.outgoing else CallDirection.missed,
// Previous implementation retained:                         duration,
// Previous implementation retained:                         if (signalType == "busy") CallOutcome.busy else CallOutcome.declined,
// Previous implementation retained:                     )
// Previous implementation retained: // Previous implementation retained: // Previous implementation retained:                     currentSession = session.copy(
// Previous implementation retained: // Previous implementation retained:                     currentSession = currentSession?.copy(
// Previous implementation retained:                     currentSession = session.copy(
// Previous implementation retained:                         state = if (signalType == "busy") CallSessionState.busy else CallSessionState.declined,
// Previous implementation retained:                         endedAt = now(),
// Previous implementation retained:                     )
// Previous implementation retained:                         closeVideoUpgrade()
// Previous implementation retained:                         oldPeer = media
// Previous implementation retained:                         media = null; remoteDescriptionReady = false; queuedRemoteCandidates.clear()
// Previous implementation retained:                         localDescriptionSignaled = false; pendingLocalCandidates.clear()
// Previous implementation retained:                         notifyChanged()
                        ringTimeoutJob?.cancel(); connectionTimeoutJob?.cancel(); stopDurationTimer()
                        val duration = callDurationSeconds
                        currentSession = currentSession?.copy(state = if (signalType == "busy") CallSessionState.busy else CallSessionState.declined, endedAt = now())
                        oldPeer = detachMediaTransport()
                        val effects = CallMediaCleanup()
                        effects.attempt { notifyChanged() }
                        effects.attempt { logCallRecordOnce(session,
                            if (session.isOutgoing) CallDirection.outgoing else CallDirection.missed, duration,
                            if (signalType == "busy") CallOutcome.busy else CallOutcome.declined) }
                        effects.finish()
                    }) return
// Previous implementation retained:                     oldPeer?.dispose()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { oldPeer?.dispose() }
                    if (!receiveValid()) return
                }
            }
            "hangup", "end", "cancel" -> {
                val session = currentSession
                if (session?.callId == callId && !session.state.isTerminal) {
                    var oldPeer: CallMediaController? = null
                    if (!receiveGuard {
                        ringTimeoutJob?.cancel(); connectionTimeoutJob?.cancel(); stopDurationTimer()
                        val duration = callDurationSeconds
                        currentSession = currentSession?.copy(state = CallSessionState.ended, endedAt = now())
                        oldPeer = detachMediaTransport()
                        val effects = CallMediaCleanup()
                        effects.attempt { notifyChanged() }
                        effects.attempt { logCallRecordOnce(session,
                            if (session.isOutgoing) CallDirection.outgoing else if (session.connectedAt != null || duration > 0) CallDirection.incoming else CallDirection.missed, duration,
                            if (signalType == "cancel" && session.connectedAt == null) CallOutcome.cancelled else CallOutcome.ended) }
                        effects.finish()
                    }) return
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { oldPeer?.dispose() }
                    if (!receiveValid()) return
                }
            }

// Previous implementation retained:             "hangup", "end", "cancel" -> {
// Previous implementation retained:                 val session = currentSession
// Previous implementation retained:                 if (session?.callId == callId) {
// Previous implementation retained:                     var oldPeer: CallMediaController? = null
// Previous implementation retained:                     if (!receiveGuard {
// Previous implementation retained:                     ringTimeoutJob?.cancel()
// Previous implementation retained:                     connectionTimeoutJob?.cancel()
// Previous implementation retained:                     stopDurationTimer()
// Previous implementation retained:                     val duration = callDurationSeconds
// Previous implementation retained:                     logCallRecordOnce(
// Previous implementation retained:                         session,
// Previous implementation retained:                         if (session.isOutgoing) CallDirection.outgoing
// Previous implementation retained: // Previous implementation retained:                         else (if (duration > 0) CallDirection.incoming else CallDirection.missed),
// Previous implementation retained:                         else (if (session.connectedAt != null || duration > 0) CallDirection.incoming else CallDirection.missed),
// Previous implementation retained:                         duration,
// Previous implementation retained:                         if (signalType == "cancel" && session.connectedAt == null) CallOutcome.cancelled else CallOutcome.ended,
// Previous implementation retained:                     )
// Previous implementation retained: // Previous implementation retained: // Previous implementation retained:                     currentSession = session.copy(
// Previous implementation retained: // Previous implementation retained:                     currentSession = currentSession?.copy(
// Previous implementation retained:                     currentSession = session.copy(
// Previous implementation retained:                         state = CallSessionState.ended,
// Previous implementation retained:                         endedAt = now(),
// Previous implementation retained:                     )
// Previous implementation retained:                         closeVideoUpgrade()
// Previous implementation retained:                         oldPeer = media
// Previous implementation retained:                         media = null; remoteDescriptionReady = false; queuedRemoteCandidates.clear()
// Previous implementation retained:                         localDescriptionSignaled = false; pendingLocalCandidates.clear()
// Previous implementation retained:                         notifyChanged()
// Previous implementation retained:                     }) return
// Previous implementation retained:                     oldPeer?.dispose()
// Previous implementation retained:                     if (!receiveValid()) return
// Previous implementation retained:                 }
// Previous implementation retained:             }
        }
    }

    private val outgoingInitiationInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Process service instance guard covers permission/setup/signaling completion, not a timer. */
    suspend fun initiateCall(
        remoteUserId: String,
        remoteDisplayName: String,
        remoteAvatarInitials: String? = null,
        remoteAvatarColorHex: String? = null,
        isVideo: Boolean,
        expectedAccountScope: Any? = null,
    ) {
        check(outgoingInitiationInFlight.compareAndSet(false, true)) { "A call is already starting." }
        try {
            initiateCallOwned(remoteUserId, remoteDisplayName, remoteAvatarInitials,
                remoteAvatarColorHex, isVideo, expectedAccountScope)
        } finally { outgoingInitiationInFlight.set(false) }
    }

    /** Starts a real outgoing WebRTC call (Dart initiateCall, api-hub path). */
// Previous implementation retained:     suspend fun initiateCall(
    private suspend fun initiateCallOwned(
        remoteUserId: String,
        remoteDisplayName: String,
        remoteAvatarInitials: String? = null,
        remoteAvatarColorHex: String? = null,
        isVideo: Boolean,
        expectedAccountScope: Any? = null,
    ) {
        // Preserve the initiating UI scope across initialize(), which may suspend.
        val expectedAccount = expectedAccountScope ?: captureAccountScope()
        requireCallScope(expectedAccount)
        initialize()
        requireCallScope(expectedAccount)
        val myId = currentUserId() ?: throw IllegalStateException("Authentication required.")
        require(remoteUserId.isNotEmpty() && remoteUserId != myId) {
            "A different call participant is required."
        }
        val existing = currentSession
        if (existing != null && !existing.state.isTerminal) {
            throw IllegalStateException("You are already in another call. Please end it before starting a new one.")
        }

        check(canInitiateCall()) { "No validated internet connection. Connect before calling." }

        val callId = UUID.randomUUID().toString()
        var previousPeer: CallMediaController? = null
        if (!accountScopeGuard(expectedAccount) {
        check(!hasActiveSession) { "Another call is active" }
        previousPeer = detachMediaTransport()
        callDurationSeconds = 0
        cachedRemoteOfferSdp = null
        callAccountScope = expectedAccount
        currentSession = ChatyCallSession(
            callId = callId,
            remoteUserId = remoteUserId,
            remoteDisplayName = remoteName(remoteUserId, remoteDisplayName),
            remoteAvatarInitials = remoteAvatarInitials,
            remoteAvatarColorHex = remoteAvatarColorHex,
            isVideo = isVideo,
            isOutgoing = true,
            state = CallSessionState.initiating,
            startedAt = now(),
            audioRoute = if (isVideo) AudioRouteType.speaker else AudioRouteType.earpiece,
        )
        notifyChanged()
        }) return

        try {
            atCallStage(CallFailureStage.CLEANUP) { previousPeer?.dispose() }
            requireCallIdentity(expectedAccount, callId)
            val peer = createMediaTransport(isVideo, expectedAccount, callId)
            requireCallIdentity(expectedAccount, callId, peer)
            // Previous implementation retained: val offerSdp = atCallStage(CallFailureStage.SDP_OFFER) {
// Previous implementation retained:                 peer.createOffer(isVideo)
// Previous implementation retained:             }
val offerSdp = atCallStage(CallFailureStage.SDP_OFFER) {
                callOperationDeadline(CallOperationDeadline.SDP_MILLIS) { peer.createOffer(isVideo) }
            }
            requireCallIdentity(expectedAccount, callId, peer)
            if (offerSdp.isEmpty()) {
                throw IllegalStateException("WebRTC did not produce an SDP offer.")
            }

            if (!guardCall(expectedAccount, callId, peer) {
            atCallStageSync(CallFailureStage.SIGNALING) { signalSender.sendCallSignal(remoteUserId, mapOf(
                "signal_type" to "offer",
                "call_id" to callId,
                "call_type" to if (isVideo) "video" else "voice",
                "caller_id" to myId,
                "caller_name" to currentUserDisplayName(),
                "caller_avatar_initials" to currentUserAvatarInitials(),
                "caller_avatar_color_hex" to currentUserAvatarColorHex(),
                "is_video" to isVideo,
                "sdp" to offerSdp,
            )) }

            currentSession?.let { flushLocalCandidates(it) }
            currentSession = currentSession?.copy(state = CallSessionState.ringing)
            notifyChanged()

            }) return
            if (!guardCall(expectedAccount, callId) {
            ringTimeoutJob?.cancel()
            ringTimeoutJob = scope.launch {
                // Previous implementation retained: delay(40_000)
                    delay(CallRingPolicy.TIMEOUT_MILLIS)
                val state = currentSession?.state
                if (!accountScopeValid(expectedAccount) || currentSession?.callId != callId) return@launch
                if (state == CallSessionState.ringing ||
                    state == CallSessionState.initiating ||
                    state == CallSessionState.connecting
                ) {
                    guardCall(expectedAccount, callId) { endCall(reason = "no_answer") }
                }
            }
            }) return
        } catch (error: Throwable) {
            // Previous implementation retained: guardCall(expectedAccount, callId) { markTransportFailed("Call setup failed.", CallFailureDiagnostics.stageOf(error)) }
guardCall(expectedAccount, callId) {
                recordSetupHealth(error)
                markTransportFailed("Call setup failed.", CallFailureDiagnostics.stageOf(error))
            }
            throw error
        }
    }

    /** Accepts an incoming call (Dart acceptCall, api-hub path). */
    suspend fun acceptCall() {
        initialize()
        val expectedAccount = callAccountScope
        requireCallScope(expectedAccount)
        val session = currentSession
        if (session == null || session.state != CallSessionState.incoming) {
            throw IllegalStateException("No authorized incoming call is available.")
        }

        // Reserve before the first suspend (durable resolution). A duplicate Answer
        // must not resolve twice or mark the first attempt's live media as failed.
        if (!guardCall(expectedAccount, session.callId) {
            check(currentSession?.state == CallSessionState.incoming && acceptingCallId != session.callId) { "Call is already being accepted" }
            acceptingCallId = session.callId
        }) return
        try {
            if (!session.isDemo) beforeIncomingDisposition(expectedAccount, session.callId)
            requireCallIdentity(expectedAccount, session.callId)
            ringTimeoutJob?.cancel()
            if (session.isDemo) {
                callDurationSeconds = 0
// Previous implementation retained: // Previous implementation retained:                 currentSession = session.copy(
// Previous implementation retained:                 currentSession = currentSession?.copy(
                currentSession = session.copy(
                    state = CallSessionState.connected,
                    connectedAt = session.connectedAt ?: now(),
                )
                startDurationTimer()
                notifyChanged()
                return
            }
            try {
                val offerSdp = cachedRemoteOfferSdp
                if (offerSdp.isNullOrEmpty()) {
                    CallFailureDiagnostics.report(CallFailureStage.INCOMING_SDP_MISSING)
                    throw IllegalStateException("Incoming call has no SDP offer.")
                }

                val peer = createMediaTransport(session.isVideo, expectedAccount, session.callId)
                requireCallIdentity(expectedAccount, session.callId, peer)
                // Previous implementation retained: atCallStage(CallFailureStage.REMOTE_DESCRIPTION) { peer.setRemoteDescription(offerSdp, "offer") }
atCallStage(CallFailureStage.REMOTE_DESCRIPTION) {
                    callOperationDeadline(CallOperationDeadline.SDP_MILLIS) { peer.setRemoteDescription(offerSdp, "offer") }
                }
                requireCallIdentity(expectedAccount, session.callId, peer)
                if (!guardCall(expectedAccount, session.callId, peer) { remoteDescriptionReady = true }) return
                flushRemoteCandidates({ runCatching { requireCallIdentity(expectedAccount, session.callId, peer) }.isSuccess },
                    { action -> guardCall(expectedAccount, session.callId, peer, action) })
                requireCallIdentity(expectedAccount, session.callId, peer)
                // Previous implementation retained: val answerSdp = atCallStage(CallFailureStage.SDP_ANSWER) {
// Previous implementation retained:                     peer.createAnswer(session.isVideo)
// Previous implementation retained:                 }
val answerSdp = atCallStage(CallFailureStage.SDP_ANSWER) {
                    callOperationDeadline(CallOperationDeadline.SDP_MILLIS) { peer.createAnswer(session.isVideo) }
                }
                requireCallIdentity(expectedAccount, session.callId, peer)
                if (answerSdp.isEmpty()) {
                    throw IllegalStateException("WebRTC did not produce an SDP answer.")
                }

                if (!guardCall(expectedAccount, session.callId, peer) {
                atCallStageSync(CallFailureStage.SIGNALING) { signalSender.sendCallSignal(session.remoteUserId, mapOf(
                    "signal_type" to "answer",
                    "call_id" to session.callId,
                    "callee_id" to currentUserId(),
                    "sdp" to answerSdp,
                )) }

                flushLocalCandidates(session)
                val live = currentSession!!
                currentSession = live.copy(state = if (live.state == CallSessionState.connected)
                    CallSessionState.connected else CallSessionState.connecting)
                if (currentSession?.state != CallSessionState.connected) startConnectionTimeout(session.callId)
                notifyChanged()
                }) return
            } catch (error: Throwable) {
                // Previous implementation retained: guardCall(expectedAccount, session.callId) { markTransportFailed("Call setup failed.", CallFailureDiagnostics.stageOf(error)) }
guardCall(expectedAccount, session.callId) {
                    recordSetupHealth(error)
                    markTransportFailed("Call setup failed.", CallFailureDiagnostics.stageOf(error))
                }
                throw error
            }
        } finally {
            accountScopeGuard(expectedAccount) { if (acceptingCallId == session.callId) acceptingCallId = null }
        }
    }

// Previous implementation retained:     /** Dart declineCall. */
    /** Dart declineCall. Local terminal state/detach precede fallible external effects. */
    suspend fun declineCall(expectedCallId: String? = null) {
        val expected = callAccountScope
        val incoming = currentSession
        if (incoming != null && incoming.state == CallSessionState.incoming &&
            (expectedCallId == null || incoming.callId == expectedCallId) && !incoming.isDemo) {
            beforeIncomingDisposition(expected, incoming.callId)
            requireCallIdentity(expected, incoming.callId)
        }
        var detached: CallMediaController? = null
// Previous implementation retained:         if (!accountScopeGuard(expected) {
// Previous implementation retained:             val session = currentSession
// Previous implementation retained:             if (session != null && session.state == CallSessionState.incoming &&
// Previous implementation retained:                 (expectedCallId == null || session.callId == expectedCallId)) {
// Previous implementation retained:                 ringTimeoutJob?.cancel(); connectionTimeoutJob?.cancel()
// Previous implementation retained:                 if (!session.isDemo) signalSender.sendCallSignal(session.remoteUserId, mapOf("signal_type" to "decline", "call_id" to session.callId))
// Previous implementation retained: // Previous implementation retained:                 logCallRecordOnce(session, CallDirection.missed, 0)
// Previous implementation retained:                 logCallRecordOnce(session, CallDirection.missed, 0, CallOutcome.declined)
// Previous implementation retained: // Previous implementation retained: // Previous implementation retained:                 currentSession = session.copy(state = CallSessionState.declined, endedAt = now())
// Previous implementation retained: // Previous implementation retained:                 currentSession = currentSession?.copy(state = CallSessionState.declined, endedAt = now())
// Previous implementation retained:                 currentSession = session.copy(state = CallSessionState.declined, endedAt = now())
// Previous implementation retained:                 closeVideoUpgrade()
// Previous implementation retained:                 detached = media; media = null; remoteDescriptionReady = false; queuedRemoteCandidates.clear()
// Previous implementation retained:                         localDescriptionSignaled = false; pendingLocalCandidates.clear()
// Previous implementation retained:                 notifyChanged()
        var first: Throwable? = null
        try {
            accountScopeGuard(expected) {
                val session = currentSession
                if (session != null && session.state == CallSessionState.incoming &&
                    (expectedCallId == null || session.callId == expectedCallId)) {
                    ringTimeoutJob?.cancel(); connectionTimeoutJob?.cancel()
                    currentSession = session.copy(state = CallSessionState.declined, endedAt = now())
                    detached = detachMediaTransport()
                    val effects = CallMediaCleanup()
                    effects.attempt { closeVideoUpgrade() }
                    effects.attempt { notifyChanged() }
                    effects.attempt { if (!session.isDemo) signalSender.sendCallSignal(session.remoteUserId,
                        mapOf("signal_type" to "decline", "call_id" to session.callId)) }
                    effects.attempt { logCallRecordOnce(session, CallDirection.missed, 0, CallOutcome.declined) }
                    effects.finish()
                }
            }
// Previous implementation retained:         }) return
// Previous implementation retained:         detached?.dispose()
        } catch (failure: Throwable) { first = failure }
        finally {
            try { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { detached?.dispose() } }
            catch (cleanup: Throwable) { val prior = first; if (prior == null) first = cleanup else if (prior !== cleanup) prior.addSuppressed(cleanup) }
        }
        first?.let { throw it }
    }

    /** Dart endCall: idempotent per call id. */
    fun endCall(reason: String = "ended") {
        // 13 Dec 2026: hanging up releases the initiation guard. Without this, ending a call
        // while its initiation was still unwinding left the flag set and the next call was
        // refused with "A call is already starting." until that coroutine finished.
        outgoingInitiationInFlight.set(false)
        val expected = callAccountScope
        if (!accountScopeValid(expected)) return
        val session = currentSession
        if (session == null || session.state.isTerminal) {
            return
        }
        if (session.isDemo) {
            ringTimeoutJob?.cancel()
            stopDurationTimer()
// Previous implementation retained: // Previous implementation retained:             currentSession = session.copy(
// Previous implementation retained:             currentSession = currentSession?.copy(
            currentSession = session.copy(
                state = CallSessionState.ended,
                endedAt = now(),
            )
            notifyChanged()
            scope.launch {
                delay(350)
                accountScopeGuard(expected) {
                    if (currentSession?.callId == session.callId) {
                        currentSession = null; callDurationSeconds = 0; notifyChanged()
                    }
                }
            }
            return
        }
        if (endingCallId == session.callId && endCallJob != null) {
            return
        }
        endingCallId = session.callId
        endCallJob = scope.launch {
            try {
// Previous implementation retained:                 if (accountScopeValid(expected) && currentSession?.callId == session.callId) endCallSession(session, expected)
                if (accountScopeValid(expected) && currentSession?.callId == session.callId) endCallSession(session, expected, reason)
            } finally {
                if (endingCallId == session.callId) {
                    endCallJob = null
                    endingCallId = null
                }
            }
        }
    }

// Previous implementation retained: // Previous implementation retained:     private suspend fun endCallSession(session: ChatyCallSession, expected: Any?) {
// Previous implementation retained:     private suspend fun endCallSession(session: ChatyCallSession, expected: Any?, reason: String) {
    private suspend fun endCallSession(session: ChatyCallSession, expected: Any?, reason: String) {
        var detached: CallMediaController? = null
// Previous implementation retained:         if (!accountScopeGuard(expected) {
// Previous implementation retained:             if (currentSession?.callId == session.callId) {
// Previous implementation retained:                 ringTimeoutJob?.cancel(); connectionTimeoutJob?.cancel(); stopDurationTimer()
// Previous implementation retained:                 signalSender.sendCallSignal(session.remoteUserId, mapOf("signal_type" to "hangup", "call_id" to session.callId))
// Previous implementation retained: // Previous implementation retained:                 val direction = if (session.isOutgoing) CallDirection.outgoing else if (callDurationSeconds > 0) CallDirection.incoming else CallDirection.missed
// Previous implementation retained: // Previous implementation retained:                 logCallRecordOnce(session, direction, callDurationSeconds)
// Previous implementation retained:                 val direction = if (session.isOutgoing) CallDirection.outgoing else if (session.connectedAt != null || callDurationSeconds > 0) CallDirection.incoming else CallDirection.missed
// Previous implementation retained:                 val outcome = when {
// Previous implementation retained:                     reason == "connection_timeout" -> CallOutcome.failed
// Previous implementation retained:                     reason == "no_answer" -> CallOutcome.missed
// Previous implementation retained:                     session.connectedAt == null && session.isOutgoing -> CallOutcome.cancelled
// Previous implementation retained:                     else -> CallOutcome.ended
        var first: Throwable? = null
        try {
            accountScopeGuard(expected) {
                val live = currentSession
                if (live?.callId == session.callId && !live.state.isTerminal) {
                    ringTimeoutJob?.cancel(); connectionTimeoutJob?.cancel(); stopDurationTimer()
                    currentSession = live.copy(state = CallSessionState.ended, endedAt = now())
                    detached = detachMediaTransport()
                    val direction = if (live.isOutgoing) CallDirection.outgoing else if (live.connectedAt != null || callDurationSeconds > 0) CallDirection.incoming else CallDirection.missed
                    val outcome = when {
                        reason == "connection_timeout" -> CallOutcome.failed
                        reason == "no_answer" -> CallOutcome.missed
                        live.connectedAt == null && live.isOutgoing -> CallOutcome.cancelled
                        else -> CallOutcome.ended
                    }
                    val effects = CallMediaCleanup()
                    effects.attempt { closeVideoUpgrade() }
                    effects.attempt { notifyChanged() }
                    effects.attempt { signalSender.sendCallSignal(live.remoteUserId,
                        mapOf("signal_type" to "hangup", "call_id" to live.callId)) }
                    effects.attempt { logCallRecordOnce(live, direction, callDurationSeconds, outcome) }
                    effects.finish()
                }
// Previous implementation retained:                 logCallRecordOnce(session, direction, callDurationSeconds, outcome)
// Previous implementation retained: // Previous implementation retained: // Previous implementation retained:                 currentSession = session.copy(state = CallSessionState.ended, endedAt = now())
// Previous implementation retained: // Previous implementation retained:                 currentSession = currentSession?.copy(state = CallSessionState.ended, endedAt = now())
// Previous implementation retained:                 currentSession = session.copy(state = CallSessionState.ended, endedAt = now())
// Previous implementation retained:                 closeVideoUpgrade()
// Previous implementation retained:                 detached = media; media = null; remoteDescriptionReady = false; queuedRemoteCandidates.clear()
// Previous implementation retained:                         localDescriptionSignaled = false; pendingLocalCandidates.clear()
// Previous implementation retained:                 notifyChanged()
            }
// Previous implementation retained:         }) return
// Previous implementation retained:         detached?.dispose()
        } catch (failure: Throwable) { first = failure }
        finally {
            try { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { detached?.dispose() } }
            catch (cleanup: Throwable) { val prior = first; if (prior == null) first = cleanup else if (prior !== cleanup) prior.addSuppressed(cleanup) }
        }
        first?.let { throw it }
    }

    /** Demo walk: initiating -> ringing (1.2s) -> connected (1.8s), or a held
     *  incoming demo. Exact port of startDemoCall. */
    fun startDemoCall(
        remoteUserId: String,
        remoteDisplayName: String,
        remoteAvatarInitials: String? = null,
        remoteAvatarColorHex: String? = null,
        isVideo: Boolean = false,
        isOutgoing: Boolean = true,
    ) {
        ringTimeoutJob?.cancel()
        stopDurationTimer()
        callDurationSeconds = 0

        val callId = "demo-${UUID.randomUUID()}"
        currentSession = ChatyCallSession(
            callId = callId,
            remoteUserId = remoteUserId,
            remoteDisplayName = remoteName(remoteUserId, remoteDisplayName),
            remoteAvatarInitials = remoteAvatarInitials,
            remoteAvatarColorHex = remoteAvatarColorHex,
            isVideo = isVideo,
            isOutgoing = isOutgoing,
            state = if (isOutgoing) CallSessionState.initiating else CallSessionState.incoming,
            startedAt = now(),
            audioRoute = if (isVideo) AudioRouteType.speaker else AudioRouteType.earpiece,
            isDemo = true,
        )
        notifyChanged()

        if (!isOutgoing) {
            // Incoming demo: hold until the UI answers or declines.
            return
        }

        ringTimeoutJob = scope.launch {
            delay(1200)
            val s = currentSession
            if (s == null || !s.isDemo || s.state.isTerminal) return@launch
            currentSession = s.copy(state = CallSessionState.ringing)
            notifyChanged()

            delay(1800)
            val current = currentSession
            if (current == null || !current.isDemo || current.state.isTerminal) return@launch
            currentSession = current.copy(
                state = CallSessionState.connected,
                connectedAt = now(),
            )
            callDurationSeconds = 0
            startDurationTimer()
            notifyChanged()
        }
    }

    fun rejectDemoCall() {
        val session = currentSession
        if (session == null || !session.isDemo) return
        ringTimeoutJob?.cancel()
        stopDurationTimer()
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(
// Previous implementation retained:         currentSession = currentSession?.copy(
        currentSession = session.copy(
            state = CallSessionState.declined,
            endedAt = now(),
        )
        notifyChanged()
    }

    fun failDemoCall() {
        val session = currentSession
        if (session == null || !session.isDemo) return
        ringTimeoutJob?.cancel()
        stopDurationTimer()
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(
// Previous implementation retained:         currentSession = currentSession?.copy(
        currentSession = session.copy(
            state = CallSessionState.failed,
            endedAt = now(),
        )
        notifyChanged()
    }

    /** Legacy entry point now routes the bounded real/local-only reaction workflow. */
    fun sendCallReaction(emoji: String) { sendLocalCallReaction(emoji) }

    fun toggleMute() {
        accountScopeGuard(callAccountScope) control@{
        val session = currentSession ?: return@control
        val nextMuted = !session.isMuted
        if (session.isDemo) {
// Previous implementation retained: // Previous implementation retained:             currentSession = session.copy(isMuted = nextMuted)
// Previous implementation retained:             currentSession = currentSession?.copy(isMuted = nextMuted)
            currentSession = session.copy(isMuted = nextMuted)
            notifyChanged()
            return@control
        }
        val stream = media ?: return@control
        if (!stream.hasLocalMedia) return@control
        if (!stream.setAudioEnabled(!nextMuted && !session.isLocallyHeld)) return@control
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(isMuted = nextMuted)
// Previous implementation retained:         currentSession = currentSession?.copy(isMuted = nextMuted)
        currentSession = session.copy(isMuted = nextMuted)
        notifyChanged()
        }
    }

    fun toggleCamera() {
        accountScopeGuard(callAccountScope) control@{
        val session = currentSession
        if (session == null || !session.isVideo) return@control
        val nextCameraOff = !session.isCameraOff
        if (session.isDemo) {
// Previous implementation retained: // Previous implementation retained:             currentSession = session.copy(isCameraOff = nextCameraOff)
// Previous implementation retained:             currentSession = currentSession?.copy(isCameraOff = nextCameraOff)
            currentSession = session.copy(isCameraOff = nextCameraOff)
            notifyChanged()
            return@control
        }
        val stream = media ?: return@control
        if (!stream.hasLocalMedia) return@control
        if (!stream.setVideoEnabled(!nextCameraOff && !session.isLocallyHeld)) return@control
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(isCameraOff = nextCameraOff)
// Previous implementation retained:         currentSession = currentSession?.copy(isCameraOff = nextCameraOff)
        currentSession = session.copy(isCameraOff = nextCameraOff)
        notifyChanged()
        }
    }

    val isSharingScreen: Boolean get() = currentSession?.isSharingScreen == true

    suspend fun startScreenShare() {
        val expected = callAccountScope
        requireCallScope(expected)
        val session = currentSession
        val peer = media
        if (session == null || peer == null || !session.isVideo) return
        if (session.isSharingScreen || session.isLocallyHeld) return
        if (!peer.startScreenShare()) return
        requireCallScope(expected)
// Previous implementation retained: // Previous implementation retained:         if (!guardCall(expected, session.callId) {
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(isSharingScreen = true)
        if (!guardCall(expected, session.callId, peer) {
        currentSession = currentSession?.copy(isSharingScreen = true)
        notifyChanged()
        }) return
    }

    suspend fun stopScreenShare() {
        val expected = callAccountScope
        requireCallScope(expected)
        val session = currentSession
        val peer = media
// Previous implementation retained:         if (session == null || !session.isSharingScreen) return
        if (session == null || peer == null || !session.isSharingScreen) return
        peer?.stopScreenShare()
        requireCallScope(expected)
// Previous implementation retained: // Previous implementation retained:         if (!guardCall(expected, session.callId) {
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(isSharingScreen = false)
        if (!guardCall(expected, session.callId, peer) {
        currentSession = currentSession?.copy(isSharingScreen = false)
        notifyChanged()
        }) return
    }

    suspend fun toggleScreenShare() {
        if (isSharingScreen) stopScreenShare() else startScreenShare()
    }

    suspend fun switchCamera() {
        val expected = callAccountScope
        requireCallScope(expected)
        val session = currentSession
        val stream = media
        if (session == null || stream == null || !session.isVideo) return
        if (session.isSharingScreen) return
        if (!stream.hasLocalMedia) return
        val switched = stream.switchCamera()
        if (!switched) return
        requireCallScope(expected)
// Previous implementation retained: // Previous implementation retained:         if (!guardCall(expected, session.callId) {
// Previous implementation retained: // Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(isFrontCamera = !session.isFrontCamera)
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(isFrontCamera = (stream as? CallVideoSurfaceProvider)?.isFrontCamera
// Previous implementation retained: // Previous implementation retained:             ?: !session.isFrontCamera)
        if (!guardCall(expected, session.callId, stream) {
// Previous implementation retained:         currentSession = currentSession?.copy(isFrontCamera = !session.isFrontCamera)
        currentSession = currentSession?.copy(isFrontCamera = (stream as? CallVideoSurfaceProvider)?.isFrontCamera
            ?: !(currentSession?.isFrontCamera ?: session.isFrontCamera))
        notifyChanged()
        }) return
    }

    /** Called whenever Android reports a new network estimate. Audio is never disabled;
     * video is adapted to the available uplink and low-data preference. */
    suspend fun onNetworkStatusChanged(
        upstreamKbps: Int,
        downstreamKbps: Int,
        packetLossPercent: Double = 0.0,
        roundTripTimeMs: Long = 0L,
    ) {
        val session = currentSession ?: return
        // Adapt audio-only calls too. On voice calls the media controller updates
        // only the Opus sender; video tracks simply do not exist.
        if (!session.isActive || session.isDemo) return
        val effectiveBandwidth = listOf(upstreamKbps, downstreamKbps)
            .filter { it > 0 }
            .minOrNull() ?: upstreamKbps
        val profile = when {
            packetLossPercent >= 12.0 || roundTripTimeMs >= 1_500L || effectiveBandwidth in 1..69 ->
                CallNetworkProfile.ultraWeak
            packetLossPercent >= 6.0 || roundTripTimeMs >= 900L || effectiveBandwidth in 70..179 ->
                CallNetworkProfile.weak
            packetLossPercent >= 3.0 || roundTripTimeMs >= 550L || effectiveBandwidth in 180..449 ->
                CallNetworkProfile.balanced
            effectiveBandwidth in 450..899 -> CallNetworkProfile.strong
            effectiveBandwidth >= 900 -> CallNetworkProfile.high
            else -> CallNetworkProfile.weak
        }.let { selected ->
            if (lowDataUsageEnabled() && selected.ordinal > CallNetworkProfile.balanced.ordinal) {
                CallNetworkProfile.balanced
            } else selected
        }
        if (profile != lastAppliedNetworkProfile) {
            lastAppliedNetworkProfile = profile
            media?.applyNetworkProfile(profile)
        }
    }

    suspend fun setAudioRoute(route: AudioRouteType) {
        val expected = callAccountScope
        requireCallScope(expected)
        val session = currentSession ?: return
        if (session.isDemo) {
            requireCallScope(expected)
        if (!guardCall(expected, session.callId) {
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(audioRoute = route)
        currentSession = currentSession?.copy(audioRoute = route)
            notifyChanged()
        }) return
            return
        }
        if (route != AudioRouteType.speaker && route != AudioRouteType.earpiece) {
            throw UnsupportedOperationException(
                "Select Bluetooth/headset through the system audio route.",
            )
        }
        val oldPeer = media
        requireCallIdentity(expected, session.callId, oldPeer)
        oldPeer?.setSpeakerphoneOn(route == AudioRouteType.speaker)
        requireCallScope(expected)
// Previous implementation retained: // Previous implementation retained:         if (!guardCall(expected, session.callId) {
// Previous implementation retained: // Previous implementation retained:         currentSession = session.copy(audioRoute = route)
        if (!guardCall(expected, session.callId, oldPeer) {
        currentSession = currentSession?.copy(audioRoute = route)
        notifyChanged()
        }) return
    }

    private suspend fun createMediaTransport(isVideo: Boolean, expectedAccount: Any?, callId: String): CallMediaController {
        requireCallIdentity(expectedAccount, callId)
        // Previous implementation retained: val iceServers = atCallStage(CallFailureStage.ICE_CONFIG) { iceForCall(expectedAccount, callId) }
val iceServers = atCallStage(CallFailureStage.ICE_CONFIG) {
            callOperationDeadline(CallOperationDeadline.SDP_MILLIS) { iceForCall(expectedAccount, callId) }
        }
        // 14 Dec 2026: the built-in floor means this list is never empty in practice; the guard stays as
        // the last line of defence instead of being the normal path it was between 13 and 14 Dec.
        // 13 Dec 2026: with nothing from the authenticated ICE endpoint there is no
        // candidate path at all, so the call fails with a reason the UI can show, instead
        // of silently substituting Google STUN and failing later as an ICE timeout.
        if (iceServers.isEmpty()) {
            guardCall(expectedAccount, callId) {
                markTransportFailed(CALL_SERVERS_MISSING_MESSAGE, CallFailureStage.ICE_CONFIG)
            }
            throw CallIceServersUnavailable()
        }
        requireCallIdentity(expectedAccount, callId)
        var previous: CallMediaController? = null
        if (!guardCall(expectedAccount, callId) {
            // Incoming trickle ICE can arrive while ringing, before media exists.
            // Preserve this call's candidates while replacing only its old transport.
            val pending = queuedRemoteCandidates.toList()
            previous = detachMediaTransport()
            queuedRemoteCandidates.addAll(pending)
        }) throw kotlinx.coroutines.CancellationException("Call changed")
        atCallStage(CallFailureStage.CLEANUP) { previous?.dispose() }
        requireCallIdentity(expectedAccount, callId)
        val peer = atCallStage(CallFailureStage.NATIVE_FACTORY) { mediaFactory() }
        lastAppliedNetworkProfile = null
        peer.setOnScreenShareStopped {
            guardCall(expectedAccount, callId, peer) {
                val active = currentSession
                if (active?.isSharingScreen == true) {
                    currentSession = active.copy(isSharingScreen = false)
                    notifyChanged()
                }
            }
        }
        if (!guardCall(expectedAccount, callId) { media = peer }) { peer.dispose(); throw kotlinx.coroutines.CancellationException("Call changed") }

        peer.onLocalIceCandidate = { candidate, sdpMid, sdpMLineIndex ->
            if (candidate.isNotEmpty()) guardCall(expectedAccount, callId, peer) {
                val session = currentSession!!
                val item = QueuedCandidate(candidate, sdpMid, sdpMLineIndex)
                if (localDescriptionSignaled) {
                    atCallStageSync(CallFailureStage.SIGNALING) { signalSender.sendCallSignal(session.remoteUserId,
                        CallSignalCodec.outgoingCandidate(callId, candidate, sdpMid, sdpMLineIndex)) }
                } else if (pendingLocalCandidates.size < 128) {
                    pendingLocalCandidates.add(item)
                }
            }
        }
        peer.onRemoteStream = { guardCall(expectedAccount, callId, peer) { notifyChanged() } }
        peer.onConnectionState = { state -> guardCall(expectedAccount, callId, peer) { handlePeerConnectionState(state) } }
        peer.setOnForegroundExecutionLost {
            guardCall(expectedAccount, callId, peer) { markTransportFailed("Call foreground execution was lost.", CallFailureStage.FOREGROUND) }
        }
        peer.onIceFailed = { guardCall(expectedAccount, callId, peer) { attemptIceRestart(expectedAccount, callId, peer) } }
        peer.setOnMicrophoneUnavailable {
            guardCall(expectedAccount, callId, peer) {
                currentSession = currentSession?.copy(healthIssue = CallHealthIssue.microphoneUnavailable)
                markTransportFailed("Call microphone unavailable.", CallFailureStage.MICROPHONE_UNAVAILABLE)
            }
        }
        atCallStage(CallFailureStage.LOCAL_CAPTURE) { peer.prepare(isVideo, lowDataUsageEnabled(), iceServers) }
        try { requireCallIdentity(expectedAccount, callId, peer) }
        catch (cancelled: kotlinx.coroutines.CancellationException) { peer.dispose(); throw cancelled }
        (peer as? CallVideoSurfaceProvider)?.let { surfaces ->
            guardCall(expectedAccount, callId, peer) {
                currentSession = currentSession?.copy(isFrontCamera = surfaces.isFrontCamera)
                notifyChanged()
            }
        }
        atCallStage(CallFailureStage.INITIAL_ROUTE) { peer.setSpeakerphoneOn(isVideo) }
        requireCallIdentity(expectedAccount, callId, peer)
        return peer
    }

    private fun handlePeerConnectionState(state: CallTransportState) {
        val session = currentSession ?: return
        when (state) {
            CallTransportState.connected -> {
                if (pendingRestartId != null) {
                    // An old transport's connected event must not cancel this negotiation's deadline.
                    if (applyingRestartAnswer) connectedDuringRestartAnswer = true
                    return
                }
                ringTimeoutJob?.cancel()
                connectionTimeoutJob?.cancel()
                iceRestartAttempts = 0
                currentSession = session.copy(
                    state = CallSessionState.connected,
                    connectedAt = session.connectedAt ?: now(),
                )
                startDurationTimer()
                notifyChanged()
            }
            CallTransportState.disconnected -> {
                if (session.state == CallSessionState.connected ||
                    session.state == CallSessionState.reconnecting
                ) {
                    currentSession = session.copy(state = CallSessionState.reconnecting)
                    startConnectionTimeout(session.callId)
                    notifyChanged()
                    media?.let { attemptIceRestart(callAccountScope, session.callId, it) }
                }
            }
            CallTransportState.failed -> {
                val peer = media
                if (peer != null && (session.state == CallSessionState.connected ||
                        session.state == CallSessionState.reconnecting)
                ) {
                    attemptIceRestart(callAccountScope, session.callId, peer)
                } else {
                    markTransportFailed("WebRTC peer connection failed.", CallFailureStage.PEER_CONNECTION)
                }
            }
            CallTransportState.closed -> stopDurationTimer()
            CallTransportState.other -> Unit
        }
    }

    /** ICE restart (calls matrix "survive network switch mid-call", WebRTC
     *  restartIce standard practice): re-gather candidates without dropping the
     *  call. Bounded retries; the caller re-offers with ice_restart=true, the
     *  callee restarts locally and waits for that offer. */
    private fun attemptIceRestart(expectedAccount: Any?, callId: String, peer: CallMediaController) {
        if (!guardCall(expectedAccount, callId, peer) {}) return
        val session = currentSession ?: return
        if (session.callId != callId) return
        if (session.state != CallSessionState.connected &&
            session.state != CallSessionState.reconnecting
        ) {
            // ICE failed before the transport was established (initiating,
            // ringing, connecting): there is no live media path to restart,
            // so the call itself has failed. Matches the Dart behaviour the
            // parity tests pin down.
            if (!session.state.isTerminal) markTransportFailed("ICE negotiation failed.", CallFailureStage.ICE_NEGOTIATION)
            return
        }
// Previous implementation retained:         if (outgoingRestartOwner != null) return
        if (outgoingRestartOwner != null || pendingRestartId != null) return
        if (iceRestartAttempts >= 3) {
            markTransportFailed("ICE negotiation failed after restart attempts.", CallFailureStage.ICE_NEGOTIATION)
            return
        }
        iceRestartAttempts += 1
        if (session.state != CallSessionState.reconnecting) {
            currentSession = session.copy(state = CallSessionState.reconnecting)
            startConnectionTimeout(callId)
            notifyChanged()
        }
// Previous implementation retained:         // Previous call retained: if (!peer.restartIce()) return
// Previous implementation retained:         if (!atCallStageSync(CallFailureStage.ICE_RESTART) { peer.restartIce() }) {
// Previous implementation retained:             CallFailureDiagnostics.report(CallFailureStage.ICE_RESTART_REFUSED)
// Previous implementation retained:             return
// Previous implementation retained:         }
// Previous implementation retained:         if (!session.isOutgoing) return
// Previous implementation retained:         iceRestartJob?.cancel()
// Previous implementation retained:         iceRestartJob = scope.launch {
// Previous implementation retained:             runCatching {
// Previous implementation retained:                 val offerSdp
        // The callee cannot renegotiate by restartIce alone: it must ask the original caller.
        if (!session.isOutgoing) {
            guardCall(expectedAccount, callId, peer) {
                atCallStageSync(CallFailureStage.SIGNALING) {
                    signalSender.sendCallSignal(session.remoteUserId, mapOf(
                        "signal_type" to "ice_refresh_request", "call_id" to callId))
                }
            }
            return
        }
        if (!atCallStageSync(CallFailureStage.ICE_RESTART) { peer.restartIce() }) {
            CallFailureDiagnostics.report(CallFailureStage.ICE_RESTART_REFUSED)
            return
        }
        val restartOwner = Any()
        outgoingRestartOwner = restartOwner
        val restartId = UUID.randomUUID().toString()
        pendingRestartId = restartId
        iceRestartJob = scope.launch {
            try {
            nativeSdpMutex.withLock {
            runCatching {
                requireCallIdentity(expectedAccount, callId, peer)
// Previous implementation retained:                 val offerSdp = atCallStage(CallFailureStage.SDP_OFFER) { peer.createOffer(session.isVideo) }
                val offerSdp = atCallStage(CallFailureStage.SDP_OFFER) {
                    callOperationDeadline(CallOperationDeadline.SDP_MILLIS) { peer.createOffer(session.isVideo) }
                }
                guardCall(expectedAccount, callId, peer) {
// Previous implementation retained:                     atCallStageSync(CallFailureStage.SIGNALING) { signalSender.sendCallSignal(session.remoteUserId, mapOf(
// Previous implementation retained:                         "signal_type" to "offer",
// Previous implementation retained:                         "call_id" to callId,
// Previous implementation retained:                         "call_type" to if (session.isVideo) "video" else "voice",
// Previous implementation retained:                         "ice_restart" to true,
// Previous implementation retained:                         "is_video" to session.isVideo,
// Previous implementation retained:                         "sdp" to offerSdp,
// Previous implementation retained:                     )) }
                    val payload = mapOf("signal_type" to "offer", "call_id" to callId,
                        "call_type" to if (session.isVideo) "video" else "voice",
                        "ice_restart" to true, "restart_id" to restartId,
                        "is_video" to session.isVideo, "sdp" to offerSdp)
                    pendingRestartOffer = payload
                    atCallStageSync(CallFailureStage.SIGNALING) { signalSender.sendCallSignal(session.remoteUserId, payload) }
                }
            }.onFailure { failure ->
// Previous implementation retained:                 if (failure !is kotlinx.coroutines.CancellationException)
                if (failure !is kotlinx.coroutines.CancellationException) {
                    CallFailureDiagnostics.report(CallFailureStage.ICE_RESTART)
                    guardCall(expectedAccount, callId, peer) {
                        recordSetupHealth(failure)
                        markTransportFailed("Call renegotiation failed.", CallFailureStage.ICE_RESTART)
                    }
                }
            }
            }
            } finally { if (outgoingRestartOwner === restartOwner) outgoingRestartOwner = null }
        }
    }

    /** Network transport changed (Wi-Fi <-> cellular). While a call is active,
     *  restart ICE so the media path is re-established on the new network. */
// Previous implementation retained:     fun onNetworkTransportChanged(transport: String) {
// Previous implementation retained:         val session = currentSession ?: return
    fun onNetworkTransportChanged(transport: String) {
        val last = lastNetworkTransport
        lastNetworkTransport = transport
        val session = currentSession ?: return
        if (session.state != CallSessionState.connected &&
            session.state != CallSessionState.reconnecting
        ) {
            lastNetworkTransport = transport
            return
        }
// Previous implementation retained:         val last = lastNetworkTransport
// Previous implementation retained:         lastNetworkTransport = transport
// Previous implementation retained:         if (last != null && last != transport && transport != "unknown") {
        if (last != null && last != transport && transport != "unknown") {
            media?.let { attemptIceRestart(callAccountScope, session.callId, it) }
        }
    }

    private fun markTransportFailed(message: String, stage: CallFailureStage = CallFailureStage.UNKNOWN) {
        android.util.Log.e("ChatyCall", "markTransportFailed: $message (stage: ${stage.name})")
        accountScopeGuard(callAccountScope) failed@{
// Previous implementation retained:         val session = currentSession
// Previous implementation retained:         if (session == null || session.state == CallSessionState.failed) return@failed
// Previous implementation retained:         ringTimeoutJob?.cancel()
// Previous implementation retained:         connectionTimeoutJob?.cancel()
// Previous implementation retained:         stopDurationTimer()
// Previous implementation retained:         logCallRecordOnce(
// Previous implementation retained:             session,
// Previous implementation retained:             if (session.isOutgoing) CallDirection.outgoing
// Previous implementation retained: // Previous implementation retained:             else (if (callDurationSeconds > 0) CallDirection.incoming else CallDirection.missed),
// Previous implementation retained:             else (if (session.connectedAt != null || callDurationSeconds > 0) CallDirection.incoming else CallDirection.missed),
// Previous implementation retained:             callDurationSeconds,
// Previous implementation retained:             CallOutcome.failed,
// Previous implementation retained:         )
// Previous implementation retained:         currentSession = session.copy(
// Previous implementation retained:             state = CallSessionState.failed,
// Previous implementation retained:             endedAt = now(),
// Previous implementation retained:         )
// Previous implementation retained:         val oldPeer = detachMediaTransport()
// Previous implementation retained:         notifyChanged()
// Previous implementation retained:         scope.launch { oldPeer?.dispose() }
            val session = currentSession
            if (session == null || session.state.isTerminal) return@failed
            ringTimeoutJob?.cancel(); connectionTimeoutJob?.cancel(); stopDurationTimer()
            currentSession = session.copy(state = CallSessionState.failed, endedAt = now(), failureStage = stage)
            val oldPeer = detachMediaTransport()
            // Debug observer runs only after native ownership has detached.
            runCatching { onFailureStage(stage) }
            // Queue cleanup before notification/history work. A throwing sink cannot strand capture.
// Previous implementation retained:             scope.launch(kotlinx.coroutines.NonCancellable) { oldPeer?.dispose() }
            // detachMediaTransport already queued uncancellable cleanup independently.
            val effects = CallMediaCleanup()
            effects.attempt { notifyChanged() }
            effects.attempt { logCallRecordOnce(session,
                if (session.isOutgoing) CallDirection.outgoing
                else if (session.connectedAt != null || callDurationSeconds > 0) CallDirection.incoming else CallDirection.missed,
                callDurationSeconds, CallOutcome.failed) }
            effects.finish()
        }
    }

    private suspend fun failCurrentCall(error: Throwable) {
        markTransportFailed("Call setup failed.", CallFailureDiagnostics.stageOf(error))
    }

    private fun startConnectionTimeout(callId: String) {
        val expected = callAccountScope
        connectionTimeoutJob?.cancel()
        connectionTimeoutJob = scope.launch {
            delay(25_000)
            val session = currentSession
            if (session == null ||
                session.callId != callId ||
                (session.state != CallSessionState.connecting &&
                    session.state != CallSessionState.reconnecting)
            ) {
                return@launch
            }
            guardCall(expected, callId) {
                CallFailureDiagnostics.report(CallFailureStage.CONNECTION_TIMEOUT)
                endCall(reason = "connection_timeout")
            }
        }
    }

    private fun startDurationTimer() {
        if (durationJob != null) return
        callDurationSeconds = 0
        val expected = callAccountScope
        val callId = currentSession?.callId ?: return
        durationJob = scope.launch {
            while (isActive) {
                delay(1000)
                if (!guardCall(expected, callId) { callDurationSeconds++; notifyChanged() }) return@launch
            }
        }
    }

    private fun stopDurationTimer() {
        durationJob?.cancel()
        durationJob = null
    }

    private fun logCallRecordOnce(
        session: ChatyCallSession,
        direction: CallDirection,
        durationSec: Int,
        outcome: CallOutcome,
    ) {
// Previous implementation retained:         if (!loggedCallIds.add(session.callId)) return
        synchronized(loggedCallIds) {
        if (loggedCallIds.contains(session.callId)) return
        val myId = currentUserId() ?: ""
        callRecordSink(
            CallRecord(
                id = session.callId,
                callerId = if (session.isOutgoing) myId else session.remoteUserId,
                participantIds = listOf(myId, session.remoteUserId),
                type = if (session.isVideo) CallType.video else CallType.voice,
                direction = direction,
                durationSeconds = durationSec.toLong(),
                outcome = outcome,
                wasConnected = session.connectedAt != null || durationSec > 0,
                timestamp = session.startedAt,
            ),
        )
        loggedCallIds.add(session.callId) // Commit only after the sink returns successfully.
        }
    }

    private suspend fun flushRemoteCandidates(
        validScope: () -> Boolean = { true },
        guardScope: ((() -> Unit) -> Boolean) = { action -> action(); true },
    ) {
        if (!validScope()) return
        val peer = media
        if (peer == null || !remoteDescriptionReady) return
        val pending = queuedRemoteCandidates.toList()
        if (!guardScope { queuedRemoteCandidates.clear() }) return
        for (candidate in pending) {
            if (!validScope()) return
            peer.addRemoteCandidate(candidate.candidate, candidate.sdpMid, candidate.sdpMLineIndex)
            if (!validScope()) return
        }
    }

    /** Called only while the caller owns the expected account guard. */
    private fun detachMediaTransport(): CallMediaController? {
        val peer = media
        media = null // Sever ownership before any callback, signaling or history effect can throw.
        iceRestartJob?.cancel(); iceRestartJob = null; outgoingRestartOwner = null
        if (peer != null) scope.launch(kotlinx.coroutines.NonCancellable) {
            try { peer.dispose() }
// Previous implementation retained:             catch (_: Exception) { onDebug("Call media cleanup could not be confirmed.") }
            catch (_: Exception) { /* Native owner retains cleanup uncertainty; no successful teardown claim. */ }
        }
        ringingIce?.result?.cancel(); ringingIce = null
// Previous implementation retained:         closeVideoUpgrade()
        localDescriptionSignaled = false; pendingLocalCandidates.clear()
// Previous implementation retained:         remoteDescriptionReady = false
// Previous implementation retained:         queuedRemoteCandidates.clear()
// Previous implementation retained:         val peer = media
// Previous implementation retained:         media = null
        remoteDescriptionReady = false; queuedRemoteCandidates.clear()
        try { closeVideoUpgrade() }
// Previous implementation retained:         catch (_: Exception) { onDebug("Call extras cleanup could not be confirmed.") }
        catch (_: Exception) { /* Detach and native cleanup already queued before optional extras cleanup. */ }
        return peer
    }

    private suspend fun disposeMediaTransport(expected: Any?) {
        var peer: CallMediaController? = null
        if (!accountScopeGuard(expected) { peer = detachMediaTransport() }) return
        peer?.dispose()
    }

    /** Dart dispose(). */
    fun dispose() {
        ringingIce?.result?.cancel(); ringingIce = null
        ringTimeoutJob?.cancel()
        connectionTimeoutJob?.cancel()
        stopDurationTimer()
        var peer: CallMediaController? = null
        accountScopeGuard(callAccountScope) { peer = detachMediaTransport() }
        scope.launch { peer?.dispose() }
    }

    companion object {
        /** Message shown when the server provides no ICE servers. */
        const val CALL_SERVERS_MISSING_MESSAGE: String =
            "Chaty did not provide any call servers. Check your connection and try again."

        /** 14 Dec 2026: the floor is back, at the owner's word. The authenticated
         *  /chat/call/ice-servers route still wins when it returns anything; this is what a call uses
         *  when that route is missing, empty or fails, so a missing backend route can no longer kill a
         *  call before it starts. See [CallIceDefaults] for how each entry was verified.
         *
         *  Previous body (13 Dec 2026 to 14 Dec 2026), kept for review: emptyList(), which made
         *  createMediaTransport throw CallIceServersUnavailable on every call against a backend with
         *  no ice-servers route.
         */
        fun defaultIceServers(): List<Map<String, Any?>> = CallIceDefaults.servers()
    }
}

package com.example.chat.core.audio

import com.example.chat.data.services.AudioRouteType
import com.example.chat.data.services.CallSignalingService
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Integrates Chaty's [CallSignalingService] and WebRTC media with the native
 * audio subsystem. Exact port of lib/core/audio/call_audio_controller.dart.
 *
 * Preserves acoustic echo cancellation, microphone noise suppression, and
 * voice processing, while providing capability-aware route switching
 * (earpiece, speaker, bluetooth, wired).
 *
 * Note: this is the core-audio coordination controller - distinct from
 * com.example.chat.data.services.CallAudioController, which owns the
 * AudioManager/WebRTC mechanics driven by the signaling state machine.
 */
interface CallAudioSessionDriver {
    val activeRoute: AudioOutputRoute
    suspend fun initializeCallAudio(isVideo: Boolean = false): Boolean
    suspend fun switchMediaRoute(targetRoute: AudioOutputRoute): Boolean
    suspend fun terminateCallAudio()
}

class CallAudioController(
    private val coordinator: AudioPolicyGate,
    private val capabilityService: AudioCapabilityService,
    private val signalingService: CallSignalingService? = null,
// Previous implementation retained: ) {
) : CallAudioSessionDriver {
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    /** Live platform route observation for the current call; released with the session. */
    private var routeWatch: AutoCloseable? = null

// Previous implementation retained:     val activeRoute: AudioOutputRoute get() = coordinator.activeRoute
    override val activeRoute: AudioOutputRoute get() = coordinator.activeRoute
    val sessionState: AudioSessionState get() = coordinator.state
    val isDualActive: Boolean get() = capabilityService.isDualOutputActive

    fun addListener(listener: () -> Unit) { listeners.addIfAbsent(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
    private fun notifyListeners() { listeners.forEach { it() } }

    /** Start audio session coordinated with call engine. */
// Previous implementation retained:     suspend fun initializeCallAudio(isVideo: Boolean = false): Boolean {
    override suspend fun initializeCallAudio(isVideo: Boolean): Boolean {
        // 14 Dec 2026 (audio audit items 1-3): the call used to start pinned to the earpiece for
        // voice and the speaker for video. It now starts on a connected Bluetooth/wired/USB
        // headset when there is one, and otherwise asks for the platform default rather than
        // forcing a device. isVideo stays in the signature; the route is no longer decided by it.
        val available = capabilityService.availableCommunicationRoutes
        // Previous route selection retained (14 Dec 2026), superseded by CallAudioRouteSelection:
        //     val defaultRoute = if (isVideo) {
        //         AudioOutputRoute.speaker
        //     } else {
        //         if (available.contains(AudioOutputRoute.receiver)) AudioOutputRoute.receiver
        //         else if (available.contains(AudioOutputRoute.speaker)) AudioOutputRoute.speaker
        //         else AudioOutputRoute.systemDefault
        //     }
        val initialRoute = CallAudioRouteSelection.initialRoute(available)
        val ok = coordinator.startCallSession(initialRoute = initialRoute)
        if (ok) {
            watchPlatformRoute()
            pushSignalingRoute(initialRoute)
        }
        notifyListeners()
        return ok
    }

    /**
     * Follow the route the platform actually reports, so a headset plugged in during the call is
     * picked up and the in-call indicator shows the real route instead of the last requested one.
     */
    private fun watchPlatformRoute() {
        if (routeWatch != null) return
        routeWatch = runCatching {
            capabilityService.observeCommunicationRoute { route ->
                coordinator.onPlatformRouteChanged(route)
                notifyListeners()
            }
        }.getOrNull()
    }

    /** Only a speaker/earpiece choice is meaningful to signaling; external routes stay with the platform. */
    private suspend fun pushSignalingRoute(route: AudioOutputRoute) {
        val signalingRoute = when (route) {
            AudioOutputRoute.speaker -> AudioRouteType.speaker
            AudioOutputRoute.receiver -> AudioRouteType.earpiece
            else -> return
        }
        try {
            signalingService?.setAudioRoute(signalingRoute)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }

    /** Switch audio route during an active call. */
// Previous implementation retained:     suspend fun switchRoute(targetRoute: AudioOutputRoute): Boolean {
    suspend fun switchRoute(targetRoute: AudioOutputRoute): Boolean {
        val success = coordinator.setCallRoute(targetRoute)
        // Previous signaling push retained (14 Dec 2026): it forced earpiece for anything that was
        // not the speaker, which overwrote the external route the platform had chosen.
        //     if (targetRoute == AudioOutputRoute.speaker) signalingService.setAudioRoute(speaker)
        //     else if (targetRoute == AudioOutputRoute.receiver) signalingService.setAudioRoute(earpiece)
        if (success) pushSignalingRoute(targetRoute)
        notifyListeners()
        return success
    }

    /** Media path must not select a different output after a failed route request. */
    override suspend fun switchMediaRoute(targetRoute: AudioOutputRoute): Boolean {
        val switched = (coordinator as? NoFallbackCallRouteGate)?.setCallRouteWithoutFallback(targetRoute) == true
        notifyListeners()
        return switched
    }

    /** Teardown call audio session deterministically. */
// Previous implementation retained:     suspend fun terminateCallAudio() {
    override suspend fun terminateCallAudio() {
        routeWatch?.let { watch -> runCatching { watch.close() } }
        routeWatch = null
        coordinator.endCallSession()
        notifyListeners()
    }
}

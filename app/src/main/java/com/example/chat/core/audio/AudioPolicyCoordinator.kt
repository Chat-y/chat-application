package com.example.chat.core.audio

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Concurrency-safe state machine managing session ownership and route transitions.
 * Exact port of lib/core/audio/audio_policy_coordinator.dart.
 *
 * Precedence Rules (verbatim from Dart doc):
 * 1. Active Call owns communication session.
 * 2. Explicit User Route selection takes precedence over automatic preference.
 * 3. Connected External Devices handled according to platform routing.
 * 4. Media playback follows playback policy when no higher-priority session owns audio.
 * 5. Notifications NEVER seize ownership from an active call.
 * 6. Every session has deterministic cleanup (releaseSession).
 *
 * Dart serialized transitions with a Completer-based spin lock; the Kotlin
 * port uses a fair Mutex, which preserves the same "one transition at a time"
 * guarantee for suspend callers.
 */
class AudioPolicyCoordinator(
    private val capabilityService: AudioCapabilityService,
    diagnosticsEnabled: Boolean = com.example.chat.BuildConfig.DEBUG,
// Previous implementation retained: ) : AudioPolicyGate {
) : AudioPolicyGate, NoFallbackCallRouteGate {

    private var _state: AudioSessionState = AudioSessionState.idle
    private var _activeOwner: AudioUseCase? = null
    private var _activeRoute: AudioOutputRoute = AudioOutputRoute.systemDefault
// Previous implementation retained:     private val _diagnostics = mutableListOf<AudioPolicyDiagnosticEvent>()
    private val _diagnostics = AudioDiagnosticBuffer(diagnosticsEnabled, 200)
    val routeFailureCount: Long get() = _diagnostics.failureCount()
    private val transitionMutex = Mutex()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val _policyState = kotlinx.coroutines.flow.MutableStateFlow(
        AudioPolicySnapshot(_state, _activeOwner, _activeRoute))
    val policyState: kotlinx.coroutines.flow.StateFlow<AudioPolicySnapshot> = _policyState.asStateFlow()

    override val state: AudioSessionState get() = _state
    override val activeOwner: AudioUseCase? get() = _activeOwner
    override val activeRoute: AudioOutputRoute get() = _activeRoute
// Previous implementation retained:     override val diagnostics: List<AudioPolicyDiagnosticEvent> get() = _diagnostics.toList()
    override val diagnostics: List<AudioPolicyDiagnosticEvent> get() = _diagnostics.snapshot()

    override fun addListener(listener: () -> Unit) { listeners.addIfAbsent(listener) }
    override fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
// Previous implementation retained:     private fun notifyListeners() { listeners.forEach { it() } }
    private fun notifyListeners() {
        _policyState.value = AudioPolicySnapshot(_state, _activeOwner, _activeRoute)
        listeners.forEach { it() }
    }

// Previous implementation retained:     private fun recordEvent(message: String, useCase: AudioUseCase? = null, error: String? = null) {
    private fun recordEvent(message: String, useCase: AudioUseCase? = null, error: String? = null,
        routeFailure: Boolean = false) {
// Previous implementation retained:         _diagnostics.add(
        _diagnostics.record(
            AudioPolicyDiagnosticEvent(
                message = message,
                useCase = useCase ?: _activeOwner ?: AudioUseCase.media,
                route = _activeRoute,
                state = _state,
                error = error,
// Previous implementation retained:             )
            ), routeFailure = routeFailure,
        )
// Previous implementation retained:         if (_diagnostics.size > 100) {
// Previous implementation retained:             _diagnostics.removeAt(0)
// Previous implementation retained:         }

    }

    /** Acquire audio session for VoIP call. */
    override suspend fun startCallSession(initialRoute: AudioOutputRoute): Boolean =
        transitionMutex.withLock {
            recordEvent("Starting call audio session", useCase = AudioUseCase.communication)
            _state = AudioSessionState.callStarting
            _activeOwner = AudioUseCase.communication
            notifyListeners()

            try {
                capabilityService.beginCommunicationSession()
                // A connected Bluetooth or wired headset wins over the speaker or earpiece default (owner, 2026-12-25).
                val live = runCatching { capabilityService.refreshCapabilities(AudioUseCase.communication).availableRoutes }.getOrDefault(emptyList())
                val startRoute = if (initialRoute == AudioOutputRoute.speaker || initialRoute == AudioOutputRoute.receiver || initialRoute == AudioOutputRoute.systemDefault) {
                    when {
                        AudioOutputRoute.bluetooth in live -> AudioOutputRoute.bluetooth
                        AudioOutputRoute.wiredHeadset in live -> AudioOutputRoute.wiredHeadset
                        AudioOutputRoute.usb in live -> AudioOutputRoute.usb
                        else -> initialRoute
                    }
                } else initialRoute
                var caps = capabilityService.setPreferredRoute(
                    AudioUseCase.communication,
                    startRoute,
                )
                // Owner's 20:27 report: with Bluetooth connected, calls failed to set up. When the phone refuses the
                // headset route, start on the usual speaker or earpiece instead of failing the whole call.
                if (caps.failureKind != null && startRoute != initialRoute) {
                    recordEvent("Headset route refused; using default", error = caps.failureKind.name)
                    caps = capabilityService.setPreferredRoute(AudioUseCase.communication, initialRoute)
                }
                if (caps.failureKind != null) {
                    _state = AudioSessionState.failed
                    recordEvent("Native call audio setup failed", error = caps.failureKind.name)
                    notifyListeners()
                    return@withLock false
                }
                _activeRoute = caps.activeRoute
                _state = stateForRoute(_activeRoute)
                recordEvent("Call audio session established", useCase = AudioUseCase.communication)
                notifyListeners()
                true
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state = AudioSessionState.failed
                recordEvent("Call session setup failed", useCase = AudioUseCase.communication, error = e.toString())
                notifyListeners()
                false
            }
        }

    /** Settings cannot race a coordinator-owned call transition. Recheck live ringing/demo state too. */
    suspend fun setSettingsRoute(
        route: AudioOutputRoute,
        hasLiveCall: () -> Boolean = { false },
    ): AudioCapabilities? = transitionMutex.withLock {
        if (_activeOwner == AudioUseCase.communication || hasLiveCall()) return@withLock null
        capabilityService.setPreferredRoute(AudioUseCase.communication, route)
    }

    /** Actual call-media path: report a failed request, never choose a louder fallback. */
    override suspend fun setCallRouteWithoutFallback(route: AudioOutputRoute): Boolean =
        transitionMutex.withLock {
            if (_activeOwner != AudioUseCase.communication) return@withLock false
            try {
                val caps = capabilityService.setPreferredRoute(AudioUseCase.communication, route)
                if (caps.failureKind != null) {
                    recordEvent("Native call route failed", error = caps.failureKind.name, routeFailure = true)
                    return@withLock false
                }
                _activeRoute = caps.activeRoute
                _state = stateForRoute(_activeRoute)
                notifyListeners()
// Previous implementation retained:                 val matched = caps.activeRoute == route
                val matched = caps.failureKind == null && caps.activeRoute == route
// Previous implementation retained:                 recordEvent(if (matched) "Media route confirmed: $route" else "Media route unconfirmed: $route")
                recordEvent(if (matched) "Media route confirmed: $route" else "Media route unconfirmed: $route",
// Previous implementation retained:                     error = if (matched) null else "Route mismatch")
                    error = if (matched) null else "Route mismatch", routeFailure = !matched)
                matched
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
// Previous implementation retained:                 recordEvent("Media route request failed without fallback", error = failure.toString())
                recordEvent("Media route request failed without fallback", error = failure.javaClass.simpleName,
                    routeFailure = true)
                false
            }
        }

    /** Change call audio route (receiver, speaker, bluetooth, wired headset). */
    override suspend fun setCallRoute(route: AudioOutputRoute): Boolean =
        setCallRouteWithoutFallback(route)

// Superseded fallback route implementation retained inactive:
//     override suspend fun setCallRoute(route: AudioOutputRoute): Boolean =
//         transitionMutex.withLock {
//             if (_activeOwner != AudioUseCase.communication) {
//                 recordEvent("Rejected route change: call is not active owner")
//                 return@withLock false
//             }
//             recordEvent("Switching call route to $route", useCase = AudioUseCase.communication)
//             try {
//                 val caps = capabilityService.setPreferredRoute(
//                     AudioUseCase.communication,
//                     route,
//                 )
//                 _activeRoute = caps.activeRoute
//                 _state = stateForRoute(_activeRoute)
//                 recordEvent("Call route successfully updated to $_activeRoute", useCase = AudioUseCase.communication)
//                 notifyListeners()
//                 true
//             } catch (e: Exception) {
//                 if (e is kotlinx.coroutines.CancellationException) throw e
// // Previous implementation retained:                 recordEvent("Call route update failed, falling back", useCase = AudioUseCase.communication, error = e.toString())
//                 recordEvent("Call route update failed, falling back", useCase = AudioUseCase.communication,
//                     error = e.javaClass.simpleName, routeFailure = true)
//                 // Safe fallback to speakerphone or receiver
//                 try {
//                     val fallback = capabilityService.setPreferredRoute(
//                         AudioUseCase.communication,
//                         AudioOutputRoute.speaker,
//                     )
//                     _activeRoute = fallback.activeRoute
//                     _state = stateForRoute(_activeRoute)
//                     notifyListeners()
//                 } catch (inner: Exception) {
//                     if (inner is kotlinx.coroutines.CancellationException) throw inner
//                 }
//                 false
//             }
//         }
//

    /** Handle media playback session acquisition. */
    override suspend fun startMediaSession(): Boolean =
        transitionMutex.withLock {
            // If a call is active, call has strict precedence; do not override.
            if (_activeOwner == AudioUseCase.communication) {
                recordEvent("Media playback cannot override active call session")
                return@withLock false
            }
            _activeOwner = AudioUseCase.media
            _state = AudioSessionState.mediaActive
            recordEvent("Media audio session active", useCase = AudioUseCase.media)
            notifyListeners()
            true
        }

    /** Play notification sound effect without stealing communication session.
     *  Dart intentionally does NOT serialize this under the transition lock. */
    override suspend fun playNotificationSound(playerAction: suspend () -> Unit) {
        // If call is active, follow in-call policy: never reconfigure session.
        if (_activeOwner == AudioUseCase.communication) {
            recordEvent("Playing in-call notification without reconfiguring communication route", useCase = AudioUseCase.notification)
            try {
                playerAction()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            }
            return
        }

        recordEvent("Playing notification sound", useCase = AudioUseCase.notification)
        try {
            playerAction()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }

    /** Release call session deterministically. */
    override suspend fun endCallSession() {
        transitionMutex.withLock {
            if (_activeOwner != AudioUseCase.communication) return@withLock
            recordEvent("Releasing call audio session", useCase = AudioUseCase.communication)
            _state = AudioSessionState.releasing
            notifyListeners()

            try {
                capabilityService.releaseSession(AudioUseCase.communication)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
// Previous implementation retained:                 recordEvent("Error releasing session: $e")
                recordEvent("Error releasing session", error = e.javaClass.simpleName)
            } finally {
                _activeOwner = null
                _activeRoute = AudioOutputRoute.systemDefault
                _state = AudioSessionState.idle
                recordEvent("Call audio session cleanly released")
                notifyListeners()
            }
        }
    }

    /** Release media session. */
    override suspend fun stopMediaSession() {
        transitionMutex.withLock {
            if (_activeOwner != AudioUseCase.media) return@withLock
            _activeOwner = null
            _state = AudioSessionState.idle
            recordEvent("Media audio session stopped")
            notifyListeners()
        }
    }

    /** Handle interruptions (phone call, alarm, audio focus loss).
     *  Dart is synchronous and NOT serialized; the port preserves that. */
    override fun onInterruption(began: Boolean) {
        if (began) {
            recordEvent("Audio interruption began")
            _state = AudioSessionState.interrupted
            notifyListeners()
        } else {
            recordEvent("Audio interruption ended, recovering")
            _state = AudioSessionState.recovering
            if (_activeOwner == AudioUseCase.communication) {
                _state = stateForRoute(_activeRoute)
            } else if (_activeOwner == AudioUseCase.media) {
                _state = AudioSessionState.mediaActive
            } else {
                _state = AudioSessionState.idle
            }
            notifyListeners()
        }
    }

    companion object {
        fun stateForRoute(route: AudioOutputRoute): AudioSessionState = when (route) {
            AudioOutputRoute.receiver -> AudioSessionState.receiverCall
            AudioOutputRoute.speaker -> AudioSessionState.speakerphoneCall
            AudioOutputRoute.bluetooth,
            AudioOutputRoute.hearingAid,
            AudioOutputRoute.wiredHeadset,
            AudioOutputRoute.usb -> AudioSessionState.externalCall
            else -> AudioSessionState.receiverCall
        }
    }
}


/** Immutable display state. Legacy listeners remain for existing non-Compose owners. */
data class AudioPolicySnapshot(val state: AudioSessionState, val activeOwner: AudioUseCase?, val activeRoute: AudioOutputRoute)


/** Opt-in contract for media routing that does not redirect to a fallback device. */
interface NoFallbackCallRouteGate {
    suspend fun setCallRouteWithoutFallback(route: AudioOutputRoute): Boolean
}

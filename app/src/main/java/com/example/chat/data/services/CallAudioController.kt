package com.example.chat.data.services

import android.content.Context
import android.media.AudioManager
import android.os.Build
import com.example.chat.core.audio.AudioOutputRoute
import com.example.chat.core.audio.CallAudioRouteSelection

/**
 * Integrates the call controller with the native audio subsystem. Port of
 * lib/core/audio/call_audio_controller.dart's observable behavior: a call
 * audio session starts in MODE_IN_COMMUNICATION and teardown restores
 * MODE_NORMAL.
 *
 * 14 Dec 2026 (audio audit items 1-2): this controller no longer pins the earpiece for voice and
 * the speaker for video. A call starts on a connected Bluetooth/wired/USB headset when there is
 * one, and otherwise leaves device choice to the platform. Below API 31 a Bluetooth route is
 * selected by starting SCO, which the previous version never did.
 *
 * Bluetooth/headset selection otherwise stays on the system audio route, exactly as
 * CallSignalingService.setAudioRoute documents.
 */
class CallAudioController(
    appContext: Context,
    private val signalingService: CallSignalingService? = null,
) {
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
    private fun notifyListeners() { for (l in listeners) l() }

    val activeRoute: AudioRouteType
        get() = if (audioManager.isSpeakerphoneOn) AudioRouteType.speaker else AudioRouteType.earpiece

    /** Start audio session coordinated with the call engine. */
    suspend fun initializeCallAudio(isVideo: Boolean): Boolean {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        // Previous implementation retained (14 Dec 2026): pinned the route from isVideo.
        //     audioManager.isSpeakerphoneOn = isVideo
        //     signalingService?.setAudioRoute(if (isVideo) AudioRouteType.speaker else AudioRouteType.earpiece)
        val initialRoute = CallAudioRouteSelection.initialRoute(connectedOutputRoutes())
        applyCommunicationRoute(initialRoute)
        try {
            signalingService?.setAudioRoute(
                if (initialRoute == AudioOutputRoute.speaker) AudioRouteType.speaker
                else AudioRouteType.earpiece,
            )
        } catch (_: Exception) {
        }
        notifyListeners()
        return true
    }

    /** Switch audio route during an active call. */
    suspend fun switchRoute(targetRoute: AudioRouteType): Boolean {
        when (targetRoute) {
            AudioRouteType.speaker -> audioManager.isSpeakerphoneOn = true
            AudioRouteType.earpiece -> audioManager.isSpeakerphoneOn = false
            else -> return false
        }
        try {
            when (targetRoute) {
                AudioRouteType.speaker -> signalingService?.setAudioRoute(AudioRouteType.speaker)
                AudioRouteType.earpiece -> signalingService?.setAudioRoute(AudioRouteType.earpiece)
                else -> Unit
            }
        } catch (_: Exception) {
        }
        notifyListeners()
        return true
    }

    /** Teardown call audio session deterministically. */
    suspend fun terminateCallAudio() {
        audioManager.isSpeakerphoneOn = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        }
        audioManager.mode = AudioManager.MODE_NORMAL
        notifyListeners()
    }

    private fun connectedOutputRoutes(): List<AudioOutputRoute> = runCatching {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.isSink }
            .mapNotNull { com.example.chat.core.audio.audioRouteForDeviceType(it.type) }
            .distinct()
    }.getOrDefault(emptyList())

    /** Apply a route; systemDefault hands device choice back to the platform. */
    private fun applyCommunicationRoute(route: AudioOutputRoute) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (route == AudioOutputRoute.systemDefault) {
                audioManager.clearCommunicationDevice()
            } else {
                audioManager.availableCommunicationDevices
                    .firstOrNull {
                        it.isSink &&
                            com.example.chat.core.audio.audioRouteMatchesDeviceType(route, it.type)
                    }
                    ?.let { audioManager.setCommunicationDevice(it) }
            }
        } else {
            @Suppress("DEPRECATION")
            when (route) {
                AudioOutputRoute.bluetooth -> {
                    audioManager.isSpeakerphoneOn = false
                    runCatching { audioManager.startBluetoothSco() }
                }
                AudioOutputRoute.speaker -> audioManager.isSpeakerphoneOn = true
                else -> audioManager.isSpeakerphoneOn = false
            }
        }
    }
}

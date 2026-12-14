package com.example.chat.core.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Production Android implementation of [ChatyAudioPlatform], replacing the
 * Flutter MethodChannel native side of lib/core/audio/chaty_audio_platform.dart
 * with direct AudioManager calls. Error fallbacks match the Dart catch-blocks
 * (default capabilities / systemDefault / notVerified).
 *
 * HARDWARE-VERIFICATION GAP: route enumeration, setCommunicationDevice
 * behavior, and dual-output status are device- and OEM-dependent and cannot
 * be validated without a physical device.
 */
class AndroidChatyAudioPlatform(context: Context) : ChatyAudioPlatform {

// Previous implementation retained:     private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    // ── call-audio route following (14 Dec 2026, audio audit items 1-3) ──
    // While a communication session is open the platform follows connected headsets instead of
    // pinning the earpiece: a device added or removed mid-call re-selects the route, and the
    // observers below are told so the in-call indicator can show the real route.
    private val routeObservers = CopyOnWriteArrayList<(AudioOutputRoute) -> Unit>()
    @Volatile private var communicationSessionActive = false
    private var deviceFollowRegistered = false
    /** Route in use before an external device took over, restored when it is unplugged. */
    private var routeBeforeExternal: AudioOutputRoute? = null

    private val followDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
            followCommunicationDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
            followCommunicationDevice()
        }
    }

    /** Headset plug, noisy-route and SCO state changes that no AudioDeviceCallback reports. */
    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_HEADSET_PLUG,
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> followCommunicationDevice()
                AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED -> emitObservedRoute()
            }
        }
    }

    override suspend fun beginCommunicationSession() {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        communicationSessionActive = true
        startDeviceFollowing()
    }

    override suspend fun getCapabilities(useCase: AudioUseCase): AudioCapabilities =
        try {
            queryCapabilities()
// Previous implementation retained:         } catch (_: Exception) {
// Previous implementation retained:             defaultAudioCapabilities(useCase)
        } catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            failedAudioCapabilities(useCase, failure)
        }

    override suspend fun getCurrentRoute(useCase: AudioUseCase): AudioOutputRoute =
        try {
            currentCommunicationRoute()
        } catch (_: Exception) {
            AudioOutputRoute.systemDefault
        }

    override suspend fun setPreferredRoute(
        useCase: AudioUseCase,
        route: AudioOutputRoute,
    ): AudioCapabilities =
        try {
// Previous implementation retained:             if (useCase == AudioUseCase.communication) {
// Previous implementation retained:                 audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
// Previous implementation retained:             }
            applyRoute(route)
            queryCapabilities()
// Previous implementation retained:         } catch (_: Exception) {
// Previous implementation retained:             defaultAudioCapabilities(useCase)
        } catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            failedAudioCapabilities(useCase, failure)
        }

    override suspend fun getDualOutputStatus(useCase: AudioUseCase): DualOutputStatus =
        // No standard Android API can verify simultaneous earpiece+speaker
        // output; matches the Dart notVerified fallback when the platform
        // channel could not confirm.
        DualOutputStatus.notVerified

    override suspend fun releaseSession(useCase: AudioUseCase) {
// Previous implementation retained:         try {
// Previous implementation retained:             if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
// Previous implementation retained:                 audioManager.clearCommunicationDevice()
// Previous implementation retained:             }
// Previous implementation retained:             audioManager.isSpeakerphoneOn = false
// Previous implementation retained:             if (audioManager.isBluetoothScoOn) {
// Previous implementation retained:                 audioManager.stopBluetoothSco()
// Previous implementation retained:                 audioManager.isBluetoothScoOn = false
// Previous implementation retained:             }
// Previous implementation retained:             audioManager.mode = AudioManager.MODE_NORMAL
// Previous implementation retained:         } catch (_: Exception) {
// Previous implementation retained:             // Ignored for release, matching the Dart implementation.
// Previous implementation retained:         }
        // Leaving the call: stop following before the route is restored, so a late device
        // callback cannot re-select a headset during teardown.
        communicationSessionActive = false
        stopDeviceFollowing()
        routeBeforeExternal = null
        // Each restoration is attempted even when an earlier OEM operation throws.
        attemptAudioCleanup(listOf(
            { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audioManager.clearCommunicationDevice() },
            { audioManager.isSpeakerphoneOn = false },
            { audioManager.stopBluetoothSco() },
            { audioManager.isBluetoothScoOn = false },
            { audioManager.mode = AudioManager.MODE_NORMAL },
        ))
    }

    override fun observeCallRoute(listener: (AudioOutputRoute) -> Unit): AutoCloseable {
        routeObservers.addIfAbsent(listener)
        // A late subscriber still learns the route the call is on right now.
        emitObservedRoute()
        return AutoCloseable { routeObservers.remove(listener) }
    }

    override val capabilityChanges: Flow<AudioCapabilities> = callbackFlow {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
// Previous implementation retained:                 trySend(queryCapabilities())
                trySend(capabilitySnapshot())
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
// Previous implementation retained:                 trySend(queryCapabilities())
                trySend(capabilitySnapshot())
            }
        }
// Previous implementation retained:         audioManager.registerAudioDeviceCallback(callback, null)
        audioManager.registerAudioDeviceCallback(callback, mainHandler)
        awaitClose { audioManager.unregisterAudioDeviceCallback(callback) }
    }

    override val routeChanges: Flow<AudioOutputRoute> = callbackFlow {
        fun emitCurrentRoute() {
            try { trySend(currentCommunicationRoute()) }
            catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                // A failed query is not evidence that output changed to system default.
            }
        }
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
// Previous implementation retained:                 trySend(currentCommunicationRoute())
                emitCurrentRoute()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
// Previous implementation retained:                 trySend(currentCommunicationRoute())
                emitCurrentRoute()
            }
        }
// Previous implementation retained:         audioManager.registerAudioDeviceCallback(callback, null)
// Previous implementation retained:         awaitClose { audioManager.unregisterAudioDeviceCallback(callback) }
        audioManager.registerAudioDeviceCallback(callback, mainHandler)
        val communicationListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
// Previous implementation retained:             AudioManager.OnCommunicationDeviceChangedListener { trySend(currentCommunicationRoute()) }.also {
            AudioManager.OnCommunicationDeviceChangedListener { emitCurrentRoute() }.also {
                audioManager.addOnCommunicationDeviceChangedListener(
                    androidx.core.content.ContextCompat.getMainExecutor(appContext), it)
            }
        } else null
// Previous implementation retained:         trySend(currentCommunicationRoute())
        emitCurrentRoute()
        awaitClose {
            audioManager.unregisterAudioDeviceCallback(callback)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && communicationListener != null) {
                audioManager.removeOnCommunicationDeviceChangedListener(communicationListener)
            }
        }
    }

    private fun capabilitySnapshot(): AudioCapabilities = try { queryCapabilities() }
        catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            failedAudioCapabilities(AudioUseCase.communication, failure)
        }

    private fun queryCapabilities(): AudioCapabilities {
        val routes = mutableListOf<AudioOutputRoute>()
// Previous implementation retained:         val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val devices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.availableCommunicationDevices.filter { it.isSink }
        } else audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink }
        val hasEarpiece = devices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        val hasSpeaker = devices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        val hasBluetooth = devices.any {
// Previous implementation retained:             it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
            audioRouteMatchesDeviceType(AudioOutputRoute.bluetooth, it.type)
        }
        val hasWired = devices.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        }
        val hasUsb = devices.any {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        routes.add(AudioOutputRoute.systemDefault)
        if (hasSpeaker) routes.add(AudioOutputRoute.speaker)
        if (hasEarpiece) routes.add(AudioOutputRoute.receiver)
        if (hasBluetooth) routes.add(AudioOutputRoute.bluetooth)
        if (hasWired) routes.add(AudioOutputRoute.wiredHeadset)
        if (hasUsb) routes.add(AudioOutputRoute.usb)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && devices.any {
            audioRouteMatchesDeviceType(AudioOutputRoute.hearingAid, it.type)
        }) routes.add(AudioOutputRoute.hearingAid)
        return AudioCapabilities(
            availableRoutes = routes,
            activeRoute = currentCommunicationRoute(),
            dualOutputStatus = DualOutputStatus.notVerified,
            isStereoSupported = false,
            platform = "android",
        )
    }

    private fun currentCommunicationRoute(): AudioOutputRoute {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return when (audioManager.communicationDevice?.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputRoute.speaker
// Previous implementation retained:                 AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> AudioOutputRoute.bluetooth
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER -> AudioOutputRoute.bluetooth
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                    AudioOutputRoute.wiredHeadset
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> AudioOutputRoute.usb
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AudioOutputRoute.receiver
                AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutputRoute.hearingAid
                else -> AudioOutputRoute.systemDefault
            }
        }
        @Suppress("DEPRECATION")
        return when {
            audioManager.isBluetoothScoOn -> AudioOutputRoute.bluetooth
            audioManager.isSpeakerphoneOn -> AudioOutputRoute.speaker
            audioManager.isWiredHeadsetOn -> AudioOutputRoute.wiredHeadset
            else -> AudioOutputRoute.receiver
        }
    }

    private fun applyRoute(route: AudioOutputRoute) {
        // Check at use time as permission can be revoked while Settings stays open.
        // No device names or addresses are read or logged by this route selector.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (route == AudioOutputRoute.bluetooth || route == AudioOutputRoute.hearingAid)) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(appContext,
                    android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                throw SecurityException("Nearby devices permission is required for Bluetooth audio")
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
// Previous implementation retained:             val targetType = when (route) {
// Previous implementation retained:                 AudioOutputRoute.speaker -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
// Previous implementation retained:                 AudioOutputRoute.bluetooth -> AudioDeviceInfo.TYPE_BLUETOOTH_SCO
// Previous implementation retained:                 AudioOutputRoute.wiredHeadset -> AudioDeviceInfo.TYPE_WIRED_HEADSET
// Previous implementation retained:                 AudioOutputRoute.usb -> AudioDeviceInfo.TYPE_USB_HEADSET
// Previous implementation retained:                 else -> null
// Previous implementation retained:             }
// Previous implementation retained:             if (targetType == null || route == AudioOutputRoute.receiver || route == AudioOutputRoute.systemDefault) {
            if (route == AudioOutputRoute.systemDefault) {
                // "Platform default" means a connected headset if there is one; otherwise hand the
                // choice back to the platform instead of pinning the earpiece.
                val external = externalCommunicationRoute()
                if (external != null) {
                    selectCommunicationDevice(external)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                selectCommunicationDevice(route)
            }
        } else {
            require(route != AudioOutputRoute.hearingAid) { "Hearing-aid communication selection requires API 31" }
            @Suppress("DEPRECATION")
            when (route) {
                AudioOutputRoute.speaker -> {
                    stopScoForCommunication()
                    audioManager.isSpeakerphoneOn = true
                }
                AudioOutputRoute.bluetooth -> {
                    audioManager.isSpeakerphoneOn = false
                    // API 24-30 never started SCO: without it a Bluetooth headset stayed silent
                    // and the call fell back to the earpiece.
                    startScoForCommunication()
                }
                AudioOutputRoute.systemDefault -> {
                    if (externalCommunicationRoute() == AudioOutputRoute.bluetooth) {
                        audioManager.isSpeakerphoneOn = false
                        startScoForCommunication()
                    } else {
                        stopScoForCommunication()
                        audioManager.isSpeakerphoneOn = false
                    }
                }
                else -> {
                    // Wired/USB: the platform routes MODE_IN_COMMUNICATION to the jack by itself.
                    stopScoForCommunication()
                    audioManager.isSpeakerphoneOn = false
                }
            }
        }
    }

    /** Select one of the live communication devices, rejecting non-output devices. */
    private fun selectCommunicationDevice(route: AudioOutputRoute) {
        val matchingDevice = audioManager.availableCommunicationDevices.firstOrNull {
            it.isSink && audioRouteMatchesDeviceType(route, it.type)
        }
        val device = matchingDevice ?: if (route == AudioOutputRoute.receiver) {
            // Fall back to speaker if earpiece is missing on device (e.g. tablet or emulator)
            audioManager.availableCommunicationDevices.firstOrNull {
                it.isSink && audioRouteMatchesDeviceType(AudioOutputRoute.speaker, it.type)
            }
        } else null

        if (device != null) {
            if (!audioManager.setCommunicationDevice(device)) {
                throw IllegalStateException("setCommunicationDevice rejected route $route")
            }
        } else if (route == AudioOutputRoute.receiver) {
            audioManager.clearCommunicationDevice()
        } else {
            throw IllegalStateException("No communication device for route $route")
        }
    }

    @Suppress("DEPRECATION")
    private fun startScoForCommunication() {
        if (audioManager.isBluetoothScoOn) return
        runCatching { audioManager.startBluetoothSco() }
    }

    @Suppress("DEPRECATION")
    private fun stopScoForCommunication() {
        if (!audioManager.isBluetoothScoOn) return
        runCatching { audioManager.stopBluetoothSco() }
    }

    private fun outputDevices(): List<AudioDeviceInfo> = runCatching {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink }
    }.getOrDefault(emptyList())

    /** Connected external call device, preferring Bluetooth, then wired, USB and hearing aid. */
    private fun externalCommunicationRoute(): AudioOutputRoute? =
        CallAudioRouteSelection.externalRoute(
            outputDevices().mapNotNull { audioRouteForDeviceType(it.type) }.distinct(),
        )

    /**
     * A headset arrived or left during a call. Only a headset moves the route here: an explicit
     * speaker or earpiece choice stays where the caller put it.
     */
    private fun followCommunicationDevice() {
        if (!communicationSessionActive) return
        val observed = externalCommunicationRoute()
        val current = runCatching { currentCommunicationRoute() }
            .getOrDefault(AudioOutputRoute.systemDefault)
        val target: AudioOutputRoute
        if (observed != null) {
            if (current == observed) return
            if (!CallAudioRouteSelection.isExternal(current)) routeBeforeExternal = current
            target = observed
        } else {
            // The external device left: restore what the call was on before it arrived.
            if (!CallAudioRouteSelection.isExternal(current)) return
            target = routeBeforeExternal ?: AudioOutputRoute.systemDefault
            routeBeforeExternal = null
        }
        runCatching { applyRoute(target) }
        emitObservedRoute()
    }

    private fun emitObservedRoute() {
        if (routeObservers.isEmpty()) return
        val route = runCatching { currentCommunicationRoute() }.getOrNull() ?: return
        for (observer in routeObservers) runCatching { observer(route) }
    }

    private fun startDeviceFollowing() {
        if (deviceFollowRegistered) return
        deviceFollowRegistered = true
        runCatching { audioManager.registerAudioDeviceCallback(followDeviceCallback, mainHandler) }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(sessionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(sessionReceiver, filter)
            }
        }
    }

    private fun stopDeviceFollowing() {
        if (!deviceFollowRegistered) return
        deviceFollowRegistered = false
        runCatching { audioManager.unregisterAudioDeviceCallback(followDeviceCallback) }
        runCatching { appContext.unregisterReceiver(sessionReceiver) }
    }
}


/** Device type to logical route. Used to notice a headset that is present but not yet selected. */
internal fun audioRouteForDeviceType(type: Int): AudioOutputRoute? = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER -> AudioOutputRoute.bluetooth
    AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
        AudioOutputRoute.wiredHeadset
    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> AudioOutputRoute.usb
    AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutputRoute.hearingAid
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AudioOutputRoute.receiver
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputRoute.speaker
    else -> null
}


/** Logical route matching, shared by selection fixtures. No persistent route model changes. */
internal fun audioRouteMatchesDeviceType(route: AudioOutputRoute, type: Int): Boolean = when (route) {
    AudioOutputRoute.receiver -> type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
    AudioOutputRoute.speaker -> type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
// Previous implementation retained:     AudioOutputRoute.bluetooth -> type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
    AudioOutputRoute.bluetooth -> type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER
    AudioOutputRoute.wiredHeadset -> type == AudioDeviceInfo.TYPE_WIRED_HEADSET || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
    AudioOutputRoute.usb -> type == AudioDeviceInfo.TYPE_USB_HEADSET || type == AudioDeviceInfo.TYPE_USB_DEVICE
    AudioOutputRoute.hearingAid -> type == AudioDeviceInfo.TYPE_HEARING_AID
    AudioOutputRoute.systemDefault -> false
}

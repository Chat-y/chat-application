package com.example.chat.core.audio

/**
 * Call-audio route policy (14 Dec 2026, audio audit items 1-3).
 *
 * The app used to pin the earpiece for voice and the speaker for video. That overrode a headset
 * the user had actually connected and, below API 31, never started SCO at all. The rule now is:
 * a connected external device wins, otherwise the platform decides (its own default in
 * MODE_IN_COMMUNICATION is the earpiece), and a device plugged in during a call is adopted.
 *
 * Pure Kotlin: no AudioManager, no device names, so the rule is reviewable and testable without
 * a device.
 */
object CallAudioRouteSelection {

    /** Devices that take over call audio when present, in the order a call should prefer them. */
    private val externalPriority = listOf(
        AudioOutputRoute.bluetooth,
        AudioOutputRoute.wiredHeadset,
        AudioOutputRoute.usb,
        AudioOutputRoute.hearingAid,
    )

    fun isExternal(route: AudioOutputRoute): Boolean = route in externalPriority

    /** The connected external device a call should use, or null when there is none. */
    fun externalRoute(availableRoutes: List<AudioOutputRoute>): AudioOutputRoute? =
        externalPriority.firstOrNull { it in availableRoutes }

    /**
     * Initial route for a call. Never forces earpiece or speaker: with no headset the request is
     * [AudioOutputRoute.systemDefault], which hands the choice back to the platform.
     */
    fun initialRoute(availableRoutes: List<AudioOutputRoute>): AudioOutputRoute =
        externalRoute(availableRoutes) ?: AudioOutputRoute.systemDefault

    /**
     * Route to adopt after the platform reported [observed] while [active] was in use.
     * Only a headset arriving or leaving moves the route here; an explicit speaker/earpiece
     * request belongs to the caller and is never overridden.
     */
    fun adopt(observed: AudioOutputRoute, active: AudioOutputRoute): AudioOutputRoute? = when {
        observed == active -> null
        isExternal(observed) -> observed
        isExternal(active) -> observed
        else -> null
    }
}

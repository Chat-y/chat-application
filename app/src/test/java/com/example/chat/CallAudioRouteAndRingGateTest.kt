package com.example.chat

import com.example.chat.core.audio.AudioOutputRoute
import com.example.chat.core.audio.CallAudioRouteSelection
import com.example.chat.core.audio.CallRingDecision
import com.example.chat.core.audio.CallRingGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pure policy coverage for the 14 Dec 2026 call-audio fixes (route selection and ring gating).
 * No AudioManager, no device, no HAL: this proves the rule, not the hardware.
 */
class CallAudioRouteAndRingGateTest {

    @Test
    fun connectedHeadsetWinsAndNoRouteIsPinned() {
        assertEquals(
            AudioOutputRoute.bluetooth,
            CallAudioRouteSelection.initialRoute(
                listOf(AudioOutputRoute.receiver, AudioOutputRoute.speaker, AudioOutputRoute.bluetooth),
            ),
        )
        assertEquals(
            AudioOutputRoute.wiredHeadset,
            CallAudioRouteSelection.initialRoute(
                listOf(AudioOutputRoute.receiver, AudioOutputRoute.wiredHeadset),
            ),
        )
        // No headset: hand the choice back to the platform instead of forcing earpiece or speaker.
        assertEquals(
            AudioOutputRoute.systemDefault,
            CallAudioRouteSelection.initialRoute(
                listOf(AudioOutputRoute.receiver, AudioOutputRoute.speaker),
            ),
        )
    }

    @Test
    fun headsetArrivalAndLossMoveTheRouteButExplicitChoicesDoNot() {
        assertEquals(
            AudioOutputRoute.wiredHeadset,
            CallAudioRouteSelection.adopt(AudioOutputRoute.wiredHeadset, AudioOutputRoute.receiver),
        )
        assertEquals(
            AudioOutputRoute.wiredHeadset,
            CallAudioRouteSelection.adopt(AudioOutputRoute.wiredHeadset, AudioOutputRoute.speaker),
        )
        assertEquals(
            AudioOutputRoute.receiver,
            CallAudioRouteSelection.adopt(AudioOutputRoute.receiver, AudioOutputRoute.wiredHeadset),
        )
        // A speaker/earpiece report during a headset-free call is the caller's own choice.
        assertNull(CallAudioRouteSelection.adopt(AudioOutputRoute.speaker, AudioOutputRoute.receiver))
        assertNull(CallAudioRouteSelection.adopt(AudioOutputRoute.receiver, AudioOutputRoute.systemDefault))
        assertNull(CallAudioRouteSelection.adopt(AudioOutputRoute.bluetooth, AudioOutputRoute.bluetooth))
    }

    @Test
    fun doNotDisturbVibrateAndQuietHoursAreHonoured() {
        // Normal ringer, no DND: sound, and vibration follows the vibrate-for-calls setting.
        assertEquals(CallRingDecision(true, true), decide(CallRingGate.RINGER_NORMAL, CallRingGate.FILTER_ALL, true))
        assertEquals(CallRingDecision(true, false), decide(CallRingGate.RINGER_NORMAL, CallRingGate.FILTER_ALL, false))
        // Vibrate mode: buzz, never sound.
        assertEquals(CallRingDecision(false, true), decide(CallRingGate.RINGER_VIBRATE, CallRingGate.FILTER_ALL, false))
        // Silent mode: nothing at all.
        assertEquals(CallRingDecision(false, false), decide(CallRingGate.RINGER_SILENT, CallRingGate.FILTER_ALL, true))
        // Do Not Disturb: no sound, and no vibration when the phone is not set to vibrate.
        assertEquals(CallRingDecision(false, true), decide(CallRingGate.RINGER_NORMAL, CallRingGate.FILTER_PRIORITY, true))
        assertEquals(CallRingDecision(false, false), decide(CallRingGate.RINGER_NORMAL, CallRingGate.FILTER_NONE, true))
        assertEquals(CallRingDecision(false, false), decide(CallRingGate.RINGER_NORMAL, CallRingGate.FILTER_ALARMS, false))
        // Quiet hours win over a normal ringer.
        assertEquals(CallRingDecision(false, false),
            CallRingGate.decide(CallRingGate.RINGER_NORMAL, CallRingGate.FILTER_ALL, true, quietHours = true))
    }

    private fun decide(ringerMode: Int, filter: Int, vibrateWhenRinging: Boolean): CallRingDecision =
        CallRingGate.decide(ringerMode, filter, vibrateWhenRinging, quietHours = false)
}

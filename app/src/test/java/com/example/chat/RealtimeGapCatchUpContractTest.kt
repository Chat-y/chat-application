package com.example.chat

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Owner, 2026-12-29: a planned socket close must still trigger the reconnect catch-up. */
class RealtimeGapCatchUpContractTest {
    private val source = File("src/main/kotlin/com/example/chat/data/api/ApiBackendService.kt").readText()

    @Test
    fun plannedClosesRecordTheGapBeforeDisconnecting() {
        val stop = source.substringAfter("Lifecycle.Event.ON_STOP").substringBefore("activeSyncJob?.cancel()")
        assertTrue(stop.indexOf("markRealtimeGap()") in 0 until stop.indexOf("realtime.disconnect()"))
        val call = source.substringAfter("fun onCallSessionStateChanged()").substringBefore("fun markRealtimeGap")
        assertTrue(call.indexOf("markRealtimeGap()") in 0 until call.indexOf("realtime.disconnect()"))
        assertTrue(source.substringAfter("private fun markRealtimeGap()").substringBefore("\n    }").contains("socketWasDisconnected = true"))
    }

    @Test
    fun reconnectAfterAGapRunsThePushCatchUp() {
        val connected = source.substringAfter("override fun onConnected()").substringBefore("override fun onDisconnected()")
        assertTrue(connected.contains("if (wasDown)") && connected.contains("syncFromPushNudge(connectedOwner)"))
    }
}

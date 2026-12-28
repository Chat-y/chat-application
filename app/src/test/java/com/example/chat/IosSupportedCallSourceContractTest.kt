package com.example.chat

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Source wiring guard only, not pixel/Compose/device proof. */
class IosSupportedCallSourceContractTest {
    private fun source(name: String): String {
        val p = "app/src/main/kotlin/com/example/chat/ui/calls/$name"
        return listOf(File(p), File("../$p")).first { it.exists() }.readText()
    }
    @Test fun controlsExistOnlyWithTheirCallbacks() {
        val s = source("OngoingCallScreen.kt")
        val body = s.substringAfter("private fun callControls(").substringBefore("/** Top or bottom furniture over video.")
        for (label in listOf("Mute", "Camera", "Flip")) assertTrue(label, body.contains("CallControlItem(\"$label\""))
        assertTrue(body.contains("if (onRequestVideo != null) add(CallControlItem(\"Video\""))
        assertTrue(body.contains("if (onToggleHold != null) add(CallControlItem(\"Hold\""))
        assertTrue(body.contains("if (onCallTools != null) add(CallControlItem(\"React\""))
        for (label in listOf("Voicemail", "FaceTime", "Keypad", "Translation", "Add call", "Record")) assertFalse(body.contains("\"$label\""))
    }
    @Test fun everyDesignEndsTheCallThroughTheSameCallback() {
        val s = source("bundles/BundleOngoingCallView.kt")
        assertEquals(1, Regex("private fun RoundEnd\\(call: ActiveCall, diameter: Dp = ").findAll(s).count())
        assertTrue(s.contains("call.palette.onDecline, call.onEnd"))
        assertFalse(s.contains("onClick = {}"))
    }
    @Test fun changedSurfacesRemainTokenized() {
        for (name in listOf("OngoingCallScreen.kt", "bundles/BundleIncomingCallView.kt")) {
            val s = source(name)
            assertFalse(name, s.contains("Color(0x"))
            assertFalse(name, s.contains("Color.White"))
            assertFalse(name, s.contains("Color.Black"))
        }
    }
}

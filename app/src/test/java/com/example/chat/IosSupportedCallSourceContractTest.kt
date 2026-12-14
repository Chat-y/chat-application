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
    /** 14 Dec 2026: the two stable incoming routes no longer share one control shape. CHATY_DEFAULT
     *  renders the approved named Answer/Decline capsules (his 14 Nov rule: named controls are
     *  capsules), and APPLE_IOS keeps the real slide-to-answer pill. Neither route may grow a
     *  keyguard branch or the retired iOS extras. */
    @Test fun defaultBundleUsesNamedCapsulesAndAppleIosKeepsTheSlider() {
        val s = source("bundles/BundleIncomingCallView.kt")
        val default = s.substringAfter("private fun ChatyDefaultIncomingCall(")
            .substringBefore("private fun AppleIosIncomingCall(")
        assertTrue(default.contains("Text(\"Answer\""))
        assertTrue(default.contains("Text(\"Decline\""))
        assertFalse(default.contains("IosSlideToAnswerPill("))
        assertFalse(default.contains("isKeyguardLocked"))
        assertFalse(default.contains("BundleActionButton("))
        for (label in listOf("Message", "Voicemail", "FaceTime", "Keypad"))
            assertFalse(label, default.contains("\"$label\""))
        val apple = s.substringAfter("private fun AppleIosIncomingCall(")
            .substringBefore("private fun IosSlideToAnswerPill(")
        assertTrue(apple.contains("IosSlideToAnswerPill(tokens.acceptColor, onAccept, onDecline)"))
        assertFalse(apple.contains("isKeyguardLocked"))
    }
    @Test fun productionAudioSelectsSupportedControlsWithoutFakeVideo() {
        val s = source("OngoingCallScreen.kt")
        assertTrue(s.contains("if (!session.isVideo && iosLayout)"))
        val body = s.substringAfter("private fun IosSupportedAudioControls(")
            .substringBefore("/** Exactly four primary audio controls.")
        assertTrue(body.contains("video?.let"))
        assertTrue(body.contains("more?.let"))
        for (label in listOf("Speaker", "Mute", "End")) assertTrue(body.contains("CallControlAction(\"$label\""))
        for (label in listOf("Voicemail", "FaceTime", "Keypad", "Translation")) assertFalse(body.contains("\"$label\""))
        assertTrue(body.contains("Modifier.size(60.dp)"))
    }
    @Test fun changedSurfacesRemainTokenized() {
        for (name in listOf("OngoingCallScreen.kt", "bundles/BundleIncomingCallView.kt")) {
            val s = SourceTree.liveCode(source(name))
            assertFalse(name, s.contains("Color(0x"))
            assertFalse(name, s.contains("Color.White"))
            assertFalse(name, s.contains("Color.Black"))
        }
    }
}

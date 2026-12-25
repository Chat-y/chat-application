package com.example.chat

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Narrow source regression. Does not replace Compose/device/pixel or signaling tests. */
class CallRedesignSourceContractTest {
 private fun source(path:String): String = listOf(File(path),File("../$path")).first { it.exists() }.readText()
 @Test fun savedIdsAndTheDefaultNeverMove() {
  val registry=source("app/src/main/kotlin/com/example/chat/ui/calls/bundles/CallExperienceBundle.kt")
  val old=registry.substringAfter("    CHATY_DEFAULT(").substringBefore("    APPLE_IOS(")
  val fresh=registry.substringAfter("    APPLE_IOS(").substringBefore("    SAMSUNG_ONE_UI(")
  val glass=registry.substringAfter("    LIQUID_GLASS(").substringBefore(");")
  assertTrue(old.contains("id = \"chaty_default\""));assertTrue(old.contains("displayName = \"Immersive\""))
  assertTrue(fresh.contains("id = \"apple_ios\""));assertTrue(fresh.contains("displayName = \"iOS\""))
  assertTrue(glass.contains("id = \"liquid_glass\""));assertTrue(glass.contains("displayName = \"Chaty default\""));assertTrue(glass.contains("badge = \"Default\""))
  assertTrue(registry.contains("?: LIQUID_GLASS"))
  val prefs=source("app/src/main/kotlin/com/example/chat/ui/calls/CallPresentation.kt")
  assertTrue(prefs.contains("val callExperienceBundleId: String = \"liquid_glass\""))
 }
 @Test fun callSurfacesTakeColoursFromThePalette() {
  for(f in listOf("OngoingCallScreen.kt","InAppCallPip.kt","bundles/BundleIncomingCallView.kt")) {
   val body=source("app/src/main/kotlin/com/example/chat/ui/calls/$f")
   assertFalse(f,body.contains("Color(0x"));assertFalse(f,body.contains("Color.White"));assertFalse(f,body.contains("Color.Black"))
  }
 }
 @Test fun previewIsSeparateAndProductionCapabilityRemainsDenied() {
  val p=source("app/src/main/kotlin/com/example/chat/ui/calls/IncomingLocalCameraPreview.kt")
  assertTrue(p.contains("Preview.Builder()"));assertFalse(p.contains("org.webrtc"));assertFalse(p.contains("VideoCapture"));assertFalse(p.contains("unbindAll"))
  val rtc=source("app/src/main/java/com/example/chat/data/services/WebRtcCallMediaController.kt")
  assertTrue(rtc.contains("override val supportsVideoUpgrade: Boolean get() = false"))
  val service=source("app/src/main/java/com/example/chat/data/services/CallSignalingService.kt")
  assertTrue(service.contains("videoUpgradeCapability: (String, String) -> Boolean = { _, _ -> false }"))
 }
}

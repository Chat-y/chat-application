package com.example.chat
import java.io.File
import org.junit.Assert.*
import org.junit.Test
/** Source guard only, not Compose measurement, gesture or pixel proof. */
class IncomingSpecificationUiContractTest {
 private fun source():String {
  val p="app/src/main/kotlin/com/example/chat/ui/calls/bundles/BundleIncomingCallView.kt"
  return listOf(File(p),File("../$p")).first{it.exists()}.readText()
 }
 @Test fun stableNineRoutesAndAppleLockSliderAreKept() {
  val s=source()
  for(id in listOf("CHATY_DEFAULT","APPLE_IOS","SAMSUNG_ONE_UI","GOOGLE_PHONE_LATEST","GOOGLE_PHONE_CLASSIC","VIVO_IQOO","AZURE_RING_VERTICAL","MONO_CHEVRON_DARK","NEXTCLOUD_TALK"))
   assertEquals(id,1,Regex("CallBundleId\\.$id ->").findAll(s).count())
  assertTrue(s.contains("CallBundleId.CHATY_DEFAULT -> ChatyDefaultIncomingCall"))
  assertTrue(s.contains("CallBundleId.APPLE_IOS -> AppleIosIncomingCall"))
  // 14 Dec 2026: CHATY_DEFAULT renders the approved named capsules; the real slider belongs to
  // APPLE_IOS, whose route still resolves to AppleIosIncomingCall. Both must stay keyguard-free.
  val defaultBody=s.substringAfter("private fun ChatyDefaultIncomingCall(")
   .substringBefore("private fun AppleIosIncomingCall(")
  assertTrue(defaultBody.contains("Text(\"Answer\""))
  assertTrue(defaultBody.contains("Text(\"Decline\""))
  assertFalse(defaultBody.contains("IosSlideToAnswerPill("))
  assertFalse(defaultBody.contains("isKeyguardLocked"))
  assertFalse(defaultBody.contains("if (isLocked)"))
  val iosBody=s.substringAfter("private fun AppleIosIncomingCall(")
   .substringBefore("private fun IosSlideToAnswerPill(")
  assertTrue(iosBody.contains("IosSlideToAnswerPill(tokens.acceptColor, onAccept, onDecline)"))
  assertFalse(iosBody.contains("isKeyguardLocked"))
 }
 @Test fun tokensBoundedSurfaceAndExplicitDirectionalAccessibility() {
  val s=SourceTree.liveCode(source())
  assertFalse(s.contains("Color(0x"));assertFalse(s.contains("Color.White"));assertFalse(s.contains("Color.Black"))
  assertTrue(s.contains("widthIn(max = 480.dp)"))
  assertTrue(s.contains("thresholdDp = 112f"));assertTrue(s.contains("thresholdDp = 96f"))
  assertTrue(s.contains("upA11yLabel = \"Answer call\", downA11yLabel = null"))
  assertTrue(s.contains("kotlin.math.abs(start) <= kotlin.math.abs(dx) -> 0"))
  assertFalse(s.contains("HD Voice Call"));assertFalse(s.contains("ORIGIN OS CALL"))
 }
}

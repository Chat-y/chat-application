package com.example.chat
import java.io.File
import org.junit.Assert.*
import org.junit.Test
/** Source guard only, not Compose measurement, gesture or pixel proof. */
class IncomingSpecificationUiContractTest {
 private fun source(name:String):String {
  val p="app/src/main/kotlin/com/example/chat/ui/calls/$name"
  return listOf(File(p),File("../$p")).first{it.exists()}.readText()
 }
 @Test fun everyDesignHasOneAnswerRoute() {
  val routes=source("bundles/BundleIncomingCallView.kt").substringAfter("private fun AnswerActions(").substringBefore("@Composable")
  for(id in com.example.chat.ui.calls.bundles.CallBundleId.entries)
   assertEquals(id.name,1,Regex("CallBundleId\\.${id.name} ->").findAll(routes).count())
 }
 // Owner's request (24 Dec): no incoming design answers by tap, locked or not.
 @Test fun everyIncomingDesignAnswersByGesture() {
  val s=source("bundles/BundleIncomingCallView.kt")
  for(name in listOf("DefaultAnswer","GlassAnswer")) {
   val body=s.substringAfter("private fun $name(").substringBefore("\n}\n")
   assertTrue(name,body.contains("AnswerSlider("));assertTrue(name,body.contains("DeclineLane("))
  }
  val answers=s.substringAfter("private fun AnswerActions(").substringBefore("/** The phone's own lock state")
  assertFalse(answers.contains("CallWideAction("));assertFalse(answers.contains("CallRoundAction("))
 }
 @Test fun everyGestureHasASpokenButtonAndTokenColours() {
  val g=source("CallAnswerGestures.kt")
  assertTrue(g.contains("onClick(\"Answer call\") { onAnswer(); true }"))
  assertTrue(g.contains("CustomAccessibilityAction(\"Decline call\")"))
  for(slide in listOf("AnswerSlider","AnswerPill","AnswerLift","AnswerRing"))
   assertTrue(slide,g.substringAfter("internal fun $slide(").substringBefore("\n}\n").contains(".answerSemantics("))
  assertTrue(source("CallComponents.kt").contains("widthIn(max = 480.dp)"))
  for(f in listOf("bundles/BundleIncomingCallView.kt","bundles/BundleOngoingCallView.kt","CallComponents.kt")) assertFalse(f,source(f).contains("Color(0x"))
 }
}

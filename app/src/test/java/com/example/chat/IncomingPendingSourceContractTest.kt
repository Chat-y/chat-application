package com.example.chat
import java.io.File
import org.junit.Assert.*
import org.junit.Test
class IncomingPendingSourceContractTest {
 @Test fun everyDesignReceivesPendingGuardedUiIntents() {
  val p="app/src/main/kotlin/com/example/chat/ui/calls/bundles/BundleIncomingCallView.kt"
  val s=listOf(File(p),File("../$p")).first{it.exists()}.readText()
  assertTrue(s.contains("if (!latestPending) latestAccept()"));assertTrue(s.contains("if (!latestPending) latestDecline()"))
  // The raw callbacks go nowhere else: designs only ever see the guarded pair.
  assertTrue(s.contains("!actionPending, requestAccept, requestDecline)"))
  assertEquals(1,Regex("rememberUpdatedState\\(onAccept\\)").findAll(s).count())
  assertFalse(s.contains("CallSignalingService"))
 }
}

package com.example.chat

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Source regression for the ring-scoped incoming-call path (13 Dec 2026).
 *  Narrow by design: it pins the wiring that makes a closed app ring, and does not
 *  replace device proof of a real call. */
class IncomingCallRingSourceContractTest {
    private fun source(path: String): String = listOf(File(path), File("../$path")).first { it.exists() }.readText()

    @Test fun manifestDeclaresARingScopedServiceAndNoPermanentChannel() {
        val manifest = source("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("com.example.chat.notifications.IncomingCallRingService"))
        assertTrue(manifest.contains("android:foregroundServiceType=\"shortService\""))
        // The always-on channel was rejected: a permanent notification is not the design.
        assertFalse(manifest.contains("<service\n            android:name=\"com.example.chat.notifications.CallChannelService\""))
    }

    @Test fun pushStartsTheRingServiceBeforeAnyNetworkWork() {
        val fcm = source("app/src/main/java/com/example/chat/notifications/ChatyFirebaseMessagingService.kt")
        // The handler classifies the payload twice: the first `when` only enqueues the recovery worker,
        // the ring start is in the second one. Scope to the last occurrence.
        val branch = fcm.substringAfterLast("is PushEnvelope.Route.IncomingCall ->").substringBefore("PushEnvelope.Route.Ignore")
        val ringIndex = branch.indexOf("IncomingCallRingService.start(")
        val wakeIndex = branch.indexOf("onAccountIncomingCallNudgeAndWait")
        assertTrue("ring service starts in the incoming-call branch", ringIndex >= 0)
        assertTrue("service starts before the network wake", ringIndex < wakeIndex)
        // One poster call only, and it is commented out: the service owns the notification.
        assertEquals(1, Regex("ChatyNotificationPoster\\.postIncomingCall\\(").findAll(branch).count())
        assertTrue(branch.contains("// ChatyNotificationPoster.postIncomingCall("))
    }

    @Test fun ringServiceIsBoundedDrainsAndStopsWithTheCall() {
        val s = source("app/src/main/java/com/example/chat/notifications/IncomingCallRingService.kt")
        assertTrue(s.contains("FOREGROUND_SERVICE_TYPE_SHORT_SERVICE"))
        assertTrue("bounded by the ring timeout", s.contains("CallRingPolicy.TIMEOUT_MILLIS"))
        assertTrue("durable inbox is the recovery path", s.contains("replayAccountCallInbox"))
        assertTrue(s.contains("ensureRealtimeConnected"))
        assertTrue(s.contains("CallSessionState.incoming"))
        assertTrue(s.contains("stopForeground(STOP_FOREGROUND_REMOVE)"))
        assertFalse("no sticky restart", s.contains("START_STICKY"))
    }

    @Test fun notificationIsRenderedAsACallOnApi31AndAbove() {
        val poster = source("app/src/main/java/com/example/chat/notifications/ChatyNotificationPoster.kt")
        assertTrue(poster.contains("NotificationCompat.CallStyle.forIncomingCall"))
        assertTrue(poster.contains("Build.VERSION.SDK_INT >= 31"))
        assertTrue(poster.contains("setFullScreenIntent"))
        assertTrue(poster.contains("CATEGORY_CALL"))
    }

    @Test fun declineAndHangUpEndTheRingService() {
        val receiver = source("app/src/main/kotlin/com/example/chat/notifications/CallActionReceiver.kt")
        assertEquals(2, Regex("IncomingCallRingService\\.stop\\(context\\)").findAll(receiver).count())
    }
}

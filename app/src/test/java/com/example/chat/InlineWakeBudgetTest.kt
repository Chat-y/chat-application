package com.example.chat

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The FCM callback's time budget (14 Dec 2026).
 *
 * `onMessageReceived` is allowed roughly twenty seconds before the platform stops caring whether it
 * returned. The callback blocked for up to twelve seconds of sync on top of a blocking WorkManager
 * enqueue, so on a slow cold start the total could run past the window and be killed mid-sync - the
 * one outcome the durable continuation exists to prevent, arriving by the back door.
 *
 * The budget is now one deadline for the whole callback, with the sync taking what is left of it. That
 * does not change when a notification appears: the inline attempt could already be cut short, and the
 * continuation finishes the work either way. Source contract - a FirebaseMessagingService cannot be
 * driven from a JVM test.
 */
class InlineWakeBudgetTest {

    private val source: String
        get() = File(if (File("app/src/main").exists()) "app/src/main" else "src/main")
            .resolve("java/com/example/chat/notifications/ChatyFirebaseMessagingService.kt")
            .readText()

    @Test
    fun theWholeCallbackSharesOneBudgetBelowThePlatformWindow() {
        val budget = Regex("CALLBACK_BUDGET_MS = ([0-9_]+)L").find(source)?.groupValues?.get(1)?.replace("_", "")?.toLong()
        val sync = Regex("SYNC_BUDGET_MS = ([0-9_]+)L").find(source)?.groupValues?.get(1)?.replace("_", "")?.toLong()
        assertTrue("callback budget must be declared", budget != null)
        assertTrue("sync budget must be declared", sync != null)
        // Comfortably inside the ~20 s the platform allows, leaving room to return cleanly.
        assertTrue("callback budget under the platform window", budget!! < 20_000L)
        assertTrue("the sync cannot outlive the callback", sync!! <= budget)
    }

    @Test
    fun theSyncTakesWhatIsLeftRatherThanAFixedSlice() {
        assertTrue(source.contains("val deadline = android.os.SystemClock.elapsedRealtime() + CALLBACK_BUDGET_MS"))
        assertTrue(source.contains("fun remainingMs()"))
        // Every wait is bounded by what is left, not by a constant.
        assertTrue(Regex("withTimeoutOrNull\\(minOf\\(SYNC_BUDGET_MS, remainingMs\\(\\)\\)\\)").containsMatchIn(source))
    }

    @Test
    fun theDurableContinuationIsStillPersistedBeforeAnyNetworkWork() {
        val enqueue = source.indexOf("AccountPushRecoveryWorker.enqueue(")
        val sync = source.indexOf("handler.onAccountSyncNudgeAndWait(")
        assertTrue("the continuation is enqueued first", enqueue >= 0 && sync > enqueue)
    }
}

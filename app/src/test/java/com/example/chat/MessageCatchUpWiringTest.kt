package com.example.chat

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The background catch-up decision, pinned (14 Dec 2026).
 *
 * Push-only has no backstop: if FCM drops a nudge nothing else fetches until the app is opened. This
 * worker is that backstop, and what it costs is the whole reason it needs pinning - a cadence and a
 * constraint set that drift upward turn a rare safety net into a battery complaint. Source contract:
 * WorkManager cannot be driven from a JVM test, so this holds the wiring and the numbers, not the run.
 */
class MessageCatchUpWiringTest {

    private fun source(relative: String): String =
        File(if (File("app/src/main").exists()) "app/src/main" else "src/main").resolve(relative).readText()

    private val worker: String
        get() = source("java/com/example/chat/notifications/MessageCatchUpWorker.kt")

    private val backend: String
        get() = source("kotlin/com/example/chat/data/api/ApiBackendService.kt")

    @Test
    fun theCadenceAndItsConstraintsStayBounded() {
        assertTrue(worker.contains("INTERVAL_MINUTES = 30L"))
        assertTrue(worker.contains("setRequiredNetworkType(NetworkType.CONNECTED)"))
        assertTrue(worker.contains("setRequiresBatteryNotLow(true)"))
        // UPDATE, never KEEP: re-scheduling must not stack a second periodic job.
        assertTrue(worker.contains("ExistingPeriodicWorkPolicy.UPDATE"))
        assertTrue(worker.contains("cancelUniqueWork(UNIQUE_NAME)"))
    }

    @Test
    fun itRunsOnlyForASignedInBackgroundApp() {
        assertTrue(worker.contains("if (DemoMode.active) return@withContext Result.success()"))
        assertTrue(worker.contains("isAtLeast(Lifecycle.State.STARTED)"))
        assertTrue(worker.contains("if (foreground) return@withContext Result.success()"))
        assertTrue(worker.contains("if (!ServiceLocator.apiBackend.isAuthenticated) return@withContext Result.success()"))
    }

    @Test
    fun itIsScheduledWithTheSessionAndDroppedOnSignOut() {
        val scheduled = backend.indexOf("MessageCatchUpWorker.schedule(appContext)")
        val sessionSchedule = backend.indexOf("SessionRefreshWorker.schedule(appContext) // keep the session alive")
        assertTrue("scheduled alongside the session refresh", scheduled > sessionSchedule)
        val cancelled = backend.indexOf("MessageCatchUpWorker.cancel(appContext)")
        val sessionCancel = backend.indexOf("SessionRefreshWorker.cancel(appContext)")
        assertTrue("cancelled with the session", cancelled > sessionCancel)
    }
}

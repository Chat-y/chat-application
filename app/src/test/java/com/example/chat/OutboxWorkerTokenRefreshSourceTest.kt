package com.example.chat

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The outbox retry worker is the one send path that runs in a process nobody opened (14 Dec 2026).
 *
 * It used to flush with whatever access token the process had restored. Access tokens live about
 * fifteen minutes, so a message typed during an outage was retried forty times against an expired
 * token and only left the device when the app was next opened or an unrelated push refreshed the
 * session. The worker now refreshes first and follows the owner the refresh returns.
 *
 * This is a source contract, not a behavioural test: retryActiveOutboxFromWorker needs the whole
 * ApiBackendService (session, encrypted stores, transport) and cannot be instantiated in a JVM test.
 * It proves the call is present and ordered before the flush; it does not prove the refresh succeeds.
 */
class OutboxWorkerTokenRefreshSourceTest {

    private val source: String
        get() = File(if (File("app/src/main").exists()) "app/src/main" else "src/main")
            .resolve("kotlin/com/example/chat/data/api/ApiBackendService.kt")
            .readText()

    private val workerBody: String
        get() = source
            .substringAfter("suspend fun retryActiveOutboxFromWorker(")
            .substringBefore("private suspend fun scheduleOutboxRecovery")

    @Test
    fun workerRefreshesTheTokenBeforeItFlushes() {
        val body = workerBody
        val refresh = body.indexOf("ensureFreshToken(")
        val flush = body.indexOf("flushOutbox()")
        assertTrue("the worker must call ensureFreshToken", refresh >= 0)
        assertTrue("the worker must flush the queue", flush >= 0)
        assertTrue("the refresh must come before the flush", refresh < flush)
    }

    @Test
    fun workerFollowsTheOwnerTheRefreshReturns() {
        val body = workerBody
        assertTrue(body.contains("val owner = ensureFreshToken(expected) ?: return false"))
        // A rotation is a new scope for the same account; the flush and the "still queued" answer
        // must both be bound to the owner the refresh handed back, never to live auth.
        assertTrue(body.contains("if (authSnapshot() !== owner) return false"))
        assertTrue(!body.contains("flushOutbox()\n        if (authSnapshot() !== expected) return false"))
    }
}

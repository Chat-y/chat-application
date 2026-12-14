package com.example.chat

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What happens at the end of the retry chain, and what a 401 does inside it (14 Dec 2026).
 *
 * Two behaviours are pinned here:
 *  - the worker's last attempt ends with the rows in a durable failed state the chat already renders a
 *    red mark for, instead of returning success and orphaning them on the clock;
 *  - a 401 renews the credential and retries the same entry instead of being treated as an outage.
 *
 * These are source contracts. `MessageOutboxRetryWorker.doWork` needs WorkManager and
 * `abandonOutboxRetries` needs the whole ApiBackendService (session, encrypted stores, transport), so
 * neither can be instantiated in a JVM test; the 401 classification itself is covered behaviourally by
 * SendUnauthorizedClassificationTest. What is proven here is that the wiring exists and is ordered.
 */
class OutboxExhaustionSourceTest {

    private fun source(relative: String): String =
        File(if (File("app/src/main").exists()) "app/src/main" else "src/main").resolve(relative).readText()

    private val worker: String
        get() = source("kotlin/com/example/chat/data/api/MessageOutboxRetryWorker.kt")

    private val backend: String
        get() = source("kotlin/com/example/chat/data/api/ApiBackendService.kt")

    private val abandonBody: String
        get() = backend.substringAfter("suspend fun abandonOutboxRetries(")
            .substringBefore("private suspend fun scheduleOutboxRecovery")

    private val flushBody: String
        get() = backend.substringAfter("private suspend fun flushConversationOutbox(")
            .substringBefore("Retry for a failed (red) message")

    @Test
    fun theLastAttemptDoesNotReturnSuccessWithRowsStillQueued() {
        val body = worker
        val stillQueued = body.indexOf("val stillQueued = ServiceLocator.apiBackend.retryActiveOutboxFromWorker(hash)")
        val retry = body.indexOf("Result.retry()")
        val exhausted = body.indexOf("if (stillQueued) finishExhausted(hash)")
        assertTrue("the worker must keep the queue result", stillQueued >= 0)
        assertTrue("the retry branch must come first", retry > stillQueued)
        assertTrue("the exhausted branch must exist", exhausted > retry)
        // One cap, named, used on both paths: the literal that used to be duplicated is gone.
        assertEquals(2, Regex("runAttemptCount < MAX_ATTEMPTS").findAll(body).count())
        assertTrue(!body.contains("runAttemptCount < 40"))
    }

    @Test
    fun theExhaustedPathReusesTheExistingFailedState() {
        val body = worker
        assertTrue(body.contains("runCatching { ServiceLocator.apiBackend.abandonOutboxRetries(hash) }"))
        val abandon = abandonBody
        // The same durable flag a rejected send sets, persisted, and published as the red mark.
        assertTrue(abandon.contains("copy(failed = true)"))
        assertTrue(abandon.contains("persistOutboxLocked()"))
        assertTrue(abandon.contains("DeliveryState.failed"))
        // Held and conflicted rows carry their own state and their own reason: never rewritten here.
        assertTrue(abandon.contains("!e.held && !e.requiresReconciliation && !e.failed"))
        // A failed persist rolls the flip back rather than claiming a state it did not save.
        assertTrue(abandon.contains("for ((i, e) in previous) outbox[i] = e"))
    }

    @Test
    fun a401RenewsTheCredentialAndRetriesTheSameEntry() {
        val body = flushBody
        val unauthorized = body.indexOf("if (result == ApiChatClient.SendResult.Unauthorized)")
        val refresh = body.indexOf("ensureFreshToken(scope)")
        val offlineBreak = body.indexOf("result == ApiChatClient.SendResult.Offline) break")
        assertTrue("the flush loop must handle 401 explicitly", unauthorized >= 0)
        assertTrue("a 401 must renew the credential", refresh > unauthorized)
        assertTrue("the renewal must happen before the outage break", refresh < offlineBreak)
        // Exactly one renewal per pass, and an unchanged token is not retried with.
        assertTrue(body.contains("if (renewed) break"))
        assertTrue(body.contains("fresh.token == scope.token"))
        assertTrue(body.contains("scope = fresh"))
    }
}

package com.example.chat

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first send of a session decrypted the outbox through the Keystore and
 *  fsynced it twice on the caller's thread, which is the UI thread for a
 *  composer send. A behaviour test would need a Context, a Keystore and a
 *  Looper, so this pins the dispatcher on the four sites that carry the work. */
class OutboxOffMainThreadContractTest {
    private val root get() = if (File("app/src/main").exists()) File("app/src/main") else File("src/main")
    private val service by lazy {
        File(root, "kotlin/com/example/chat/data/api/ApiBackendService.kt")
            .readText()
            .replace(Regex("\\s+"), " ")
    }

    @Test
    fun theOutboxLoadAndTheEnqueueLeaveTheCallersThread() {
        assertTrue(service.contains("withContext(Dispatchers.IO) { ensureOutboxLoaded(expected) }"))
        assertTrue(service.contains("withContext(Dispatchers.IO) { enqueueOutbox(OutboxEntry("))
    }

    @Test
    fun theConfirmationCommitLeavesTheCallersThread() {
        assertTrue(
            service.contains(
                "val updated = withContext(Dispatchers.IO) { withAuthScope(expectedScope) { removeFromOutbox(entry.tempId)",
            ),
        )
    }

    @Test
    fun bothRetryPersistsLeaveTheCallersThread() {
        assertTrue(
            service.contains(
                "check(withContext(Dispatchers.IO) { withAuthScope(expected) { synchronized(outboxLock) { " +
                    "val index = outbox.indexOfFirst { it.tempId == messageId }",
            ),
        )
        assertTrue(
            service.contains(
                "check(withContext(Dispatchers.IO) { withAuthScope(owner) { synchronized(outboxLock) { " +
                    "val index = outbox.indexOfFirst { it.tempId == messageId && it.requiresReconciliation }",
            ),
        )
    }
}

package com.example.chat

import com.example.chat.data.messaging.ConversationsRepository
import com.example.chat.data.messaging.SupabaseRpc
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Synthetic account-scope guard proofs: no real accounts, no network.
 *  [FakeScopeOwner] reproduces the production ApiAccountScopeOwner semaphore
 *  contract: ALL mutations and all guarded check+write pairs share one lock,
 *  so no generation change can interpose between check and write.
 *
 *  Effective-source adaptation: the candidate-era hydration entry points
 *  (applyHydratedConversationIfCurrent/applyHydratedMessagesIfCurrent/
 *  clearForAccountChange) are not part of the effective production source;
 *  the restore-listed branch ConversationsRepository exposes the same
 *  protection through the scope-guarded load paths, and the production
 *  account-switch wipe is the SessionLifecycleService pattern of direct
 *  store clears. Every original stale-account regression assertion below is
 *  preserved and exercised through those real production behaviors.
 *
 *  HANG RULE (14 Dec 2026): every test body runs under [TEST_TIMEOUT_MS] and every load under test
 *  runs in [supervisorScope], so a load that is refused cannot cancel the test and a wait that a
 *  refused load will never satisfy fails in seconds instead of holding a 45-minute CI job with no
 *  output. If you add a test here, keep both. */
class AccountSwitchTimelineGuardTest {

    companion object {
        /** These tests do no I/O and sleep for at most a few milliseconds; anything near this is a hang. */
        private const val TEST_TIMEOUT_MS = 10_000L
    }

    private class FakeScopeOwner {
        private val lock = Any()
        private var current: Any? = null
        fun adopt(scope: Any?) = synchronized(lock) { current = scope }
        fun snapshot(): Any? = synchronized(lock) { current }
        fun withScope(expected: Any?, action: () -> Unit): Boolean = synchronized(lock) {
            if (expected == null || current !== expected) false else { action(); true }
        }
    }

    /**
     * A load that lost its account race is refused, not applied. Production surfaces the account change
     * as an exception out of the load, so the refusal is asserted where it is raised: on the child's own
     * [Deferred], inside [supervisorScope], so structured concurrency cannot cancel the test around it.
     *
     * Only that one exception is caught, and it is asserted rather than discarded. [Deferred.await] is
     * the only suspension here, and it is bounded by the test's [TEST_TIMEOUT_MS], so this helper cannot
     * hang.
     *
     * The CancellationException branch is load-bearing: kotlin.coroutines.cancellation.CancellationException
     * extends java.util.concurrent.CancellationException, which extends IllegalStateException, so a single
     * `catch (IllegalStateException)` would swallow a cancellation exactly as runCatching does. It is
     * caught first and rethrown, so a cancelled load (a timeout, a cancelled scope) can never be read as
     * a refusal. Do not collapse these two branches and do not replace them with runCatching.
     */
    private suspend fun assertRefused(load: Deferred<*>) {
        val refusal = try {
            load.await()
            null
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: IllegalStateException) {
            error
        }
        assertTrue(
            "a stale completion must be refused by the account guard, not reported as a successful " +
                "load; got: ${refusal?.message ?: "no exception, the load completed"}",
            refusal?.message?.contains("Account changed") == true,
        )
    }

    private class FakeRpc : SupabaseRpc {
        @Volatile var messagesResponse: List<Map<String, Any?>> = emptyList()
        @Volatile var conversationsResponse: List<Map<String, Any?>> = emptyList()
        @Volatile var messagesDelay: CompletableDeferred<Unit>? = null
        @Volatile var conversationsDelay: CompletableDeferred<Unit>? = null
        @Volatile var messagesCalls = 0
        val messagesEntered = CompletableDeferred<Unit>()
        val secondMessagesEntered = CompletableDeferred<Unit>()
        val conversationsEntered = CompletableDeferred<Unit>()
        // 14 Dec 2026: the interface contract is that a client binds a request to the identity it is
        // given, or fails closed. This fake does not model identity, so it returns itself, exactly as
        // ApiMlsRpcClient does for a null scope. Inheriting the throwing default made every repository
        // read die with "This client cannot bind an account-scoped request." before any guard ran.
        override fun forScope(expectedScope: Any?): SupabaseRpc = this

        override suspend fun rpc(function: String, params: Map<String, Any?>): Any? = when (function) {
            "get_conversation_messages" -> { messagesCalls++; messagesEntered.complete(Unit); if (messagesCalls >= 2) secondMessagesEntered.complete(Unit); messagesDelay?.await(); messagesResponse }
            "get_my_conversations" -> { conversationsEntered.complete(Unit); conversationsDelay?.await(); conversationsResponse }
            else -> emptyList<Any?>()
        }
    }

    private class RecordingCache : com.example.chat.data.messaging.SnapshotCacheStore {
        data class Write(val userId: String, val scope: String, val value: Any?)
        val writes = mutableListOf<Write>()
        // 14 Dec 2026: loadMessages runs the strict retention sweep, and the interface default for the
        // revision inventory throws on purpose. An empty inventory is the honest answer for a fake that
        // stores nothing, so the sweep is a no-op instead of a hard failure.
        override suspend fun listRevisionPayloadScopes(userId: String): List<String> = emptyList()

        override suspend fun readJson(userId: String, scope: String): Any? = null
        override suspend fun writeJson(userId: String, scope: String, value: Any?) {
            writes.add(Write(userId, scope, value))
        }
    }

    private fun row(id: String, chat: String, sender: String, body: String): Map<String, Any?> =
        mapOf("id" to id, "conversation_id" to chat, "sender_id" to sender,
            "body" to body, "type" to "text", "created_at" to "2026-10-27T00:00:00Z")

    private fun repo(rpc: FakeRpc, owner: FakeScopeOwner, user: String? = "u",
        cache: RecordingCache? = null) = ConversationsRepository(
        rpc = rpc, mls = { null }, currentUserId = { user },
        snapshotCache = cache,
        snapshotScope = cache?.let { CoroutineScope(Dispatchers.Unconfined) },
        scopeSnapshot = { owner.snapshot() },
        withScope = { expected, action -> owner.withScope(expected, action) },
    )

    @Test fun delayedOldAccountMessagesDroppedAfterSwitch() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); owner.adopt(Any()) // account A
            val rpc = FakeRpc().apply {
                messagesResponse = listOf(row("a1", "c1", "peer", "old account secret"))
                messagesDelay = CompletableDeferred()
            }
            val repo = repo(rpc, owner)
            // The load runs in supervisorScope: its refusal stays on its own Job instead of cancelling
            // this test's scope, and it is asserted by assertRefused rather than caught and discarded.
            supervisorScope {
                val load = async { repo.loadMessages("c1") }
                rpc.messagesEntered.await()
                owner.adopt(Any()) // switch to B mid-flight (mutation under owner lock)
                rpc.messagesDelay!!.complete(Unit)
                assertRefused(load)
            }
            assertTrue(repo.messagesByChatId.isEmpty())
        }
    }

    @Test fun staleLoadConversationsDoesNotClobberNewAccountHydrate() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); owner.adopt(Any())
            val rpc = FakeRpc().apply {
                conversationsResponse = listOf(mapOf("conversation_id" to "a1", "kind" to "direct", "title" to "Old"))
                conversationsDelay = CompletableDeferred()
            }
            val repo = repo(rpc, owner)
            supervisorScope {
                val load = async { repo.loadConversations(loadMembers = false) }
                rpc.conversationsEntered.await()
                owner.adopt(Any()) // switch account mid-flight
                // Production hydration under the new account: a fresh scope-guarded
                // load wholesale-replaces the store (branch loadConversations clears
                // then putAll inside the owner-lock guard).
                rpc.conversationsDelay!!.complete(Unit)
                rpc.conversationsResponse = listOf(mapOf("conversation_id" to "b1", "kind" to "direct", "title" to "New"))
                repo.loadConversations(loadMembers = false)
                assertRefused(load)
            }
            assertEquals(setOf("b1"), repo.conversationsById.keys)
        }
    }

    @Test fun sameChatIdAcrossAccountsKeepsOnlyCurrentRows() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); val scopeA = Any(); owner.adopt(scopeA)
            val rpc = FakeRpc()
            val repo = repo(rpc, owner)
            rpc.messagesResponse = listOf(row("a1", "c1", "peer", "A row"))
            repo.loadMessages("c1")
            assertEquals(listOf("a1"), repo.messagesByChatId["c1"]!!.map { it.id })
            supervisorScope {
                // An A-scoped completion started BEFORE the switch loses its race even
                // though it finishes after B's hydrate.
                val gate = CompletableDeferred<Unit>(); rpc.messagesDelay = gate
                val stale = async { repo.loadMessages("c1") } // captures scopeA here
                var spins = 0
                while (rpc.messagesCalls < 2 && spins++ < 1000) kotlinx.coroutines.delay(2)
                assertEquals(2, rpc.messagesCalls)
                owner.adopt(Any())
                // Production account-switch wipe (SessionLifecycleService pattern:
                // direct store clears at the transition).
                repo.conversationsById.clear()
                repo.messagesByChatId.clear()
                repo.usersById.clear()
                gate.complete(Unit)
                // Production hydration under the new account.
                rpc.messagesResponse = listOf(row("b1", "c1", "peer", "B row"))
                repo.loadMessages("c1")
                assertRefused(stale)
            }
            assertEquals(listOf("b1"), repo.messagesByChatId["c1"]!!.map { it.id })
        }
    }

    @Test fun accountSwitchWipeDropsStaleHydration() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); val scopeA = Any(); owner.adopt(scopeA)
            val rpc = FakeRpc().apply {
                conversationsResponse = listOf(mapOf("conversation_id" to "c1", "kind" to "direct", "title" to "T"))
                messagesResponse = listOf(row("m1", "c1", "peer", "x"))
            }
            val repo = repo(rpc, owner)
            repo.loadConversations(loadMembers = false)
            repo.loadMessages("c1")
            assertTrue(repo.conversationsById.isNotEmpty())
            assertTrue(repo.messagesByChatId.isNotEmpty())
            supervisorScope {
                // A completion captured under the OLD account that finishes after the
                // switch must never republish into wiped stores.
                val gate = CompletableDeferred<Unit>(); rpc.messagesDelay = gate
                val stale = async { repo.loadMessages("c1") } // captures scopeA
                // Start the suspended second load before changing the owner identity.
                rpc.secondMessagesEntered.await()
                assertEquals(2, rpc.messagesCalls)
                // Switch: production wipe is the direct-clear pattern.
                owner.adopt(Any())
                repo.conversationsById.clear()
                repo.messagesByChatId.clear()
                repo.usersById.clear()
                gate.complete(Unit)
                assertRefused(stale)
            }
            assertTrue(repo.conversationsById.isEmpty())
            assertTrue(repo.messagesByChatId.isEmpty())
            assertTrue(repo.usersById.isEmpty())
        }
    }

    @Test fun sameUserGenerationChangeDropsInFlightButPreservesPublished() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); owner.adopt(Any())
            val rpc = FakeRpc().apply {
                messagesResponse = listOf(row("m1", "c1", "peer", "published"))
            }
            val repo = repo(rpc, owner)
            repo.loadMessages("c1")
            assertEquals(1, repo.messagesByChatId["c1"]!!.size)
            // Same user, new generation (renewal/tenant/route): NO wipe is issued,
            // published rows stay, and anything captured under the old generation
            // is dropped.
            supervisorScope {
                val gate = CompletableDeferred<Unit>(); rpc.messagesDelay = gate
                val stale = async { repo.loadMessages("c2") } // captures the old generation
                var spins = 0
                while (rpc.messagesCalls < 2 && spins++ < 1000) kotlinx.coroutines.delay(2)
                assertEquals(2, rpc.messagesCalls)
                owner.adopt(Any())
                gate.complete(Unit)
                assertRefused(stale)
            }
            assertEquals(1, repo.messagesByChatId["c1"]!!.size)
            assertTrue(repo.messagesByChatId["c2"] == null)
            assertTrue(repo.conversationsById.isEmpty())
        }
    }

    @Test fun nullScopeCaptureFailsClosedAfterLogin() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner() // logged out: current == null
            val rpc = FakeRpc().apply {
                messagesResponse = listOf(row("x1", "c1", "peer", "pre-login"))
            }
            val repo = repo(rpc, owner, user = null)
            supervisorScope {
                // 14 Dec 2026: a null scope is refused by requireOwner at the top of loadMessages, before
                // the load touches the network, so this load never calls the rpc and FakeRpc's
                // messagesEntered is never completed. Waiting for that signal here is what hung this
                // class for 45 minutes: the load had already been refused while the test waited for a
                // call that by design never happens, and the old un-wrapped failure was the only thing
                // that used to end the wait. The refusal is asserted on the child Job, and the absent
                // call is asserted too, which is stronger than the old wait: it pins the refusal to the
                // guard and to "nothing left this process" rather than to a late response.
                val load = async { repo.loadMessages("c1") } // captures null
                assertRefused(load)
                assertEquals("a null-scope load must be refused before it reaches the network",
                    0, rpc.messagesCalls)
                owner.adopt(Any()) // login to B after the refused load
            }
            assertTrue("a null-captured completion must never publish after login",
                repo.messagesByChatId.isEmpty())
        }
    }

    @Test fun logoutDuringPendingLoadDropsWrite() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); owner.adopt(Any())
            val rpc = FakeRpc().apply {
                messagesResponse = listOf(row("a1", "c1", "peer", "secret"))
                messagesDelay = CompletableDeferred()
            }
            val repo = repo(rpc, owner)
            supervisorScope {
                val load = async { repo.loadMessages("c1") }
                rpc.messagesEntered.await()
                owner.adopt(null) // logout mid-flight
                rpc.messagesDelay!!.complete(Unit)
                assertRefused(load)
            }
            assertTrue(repo.messagesByChatId.isEmpty())
        }
    }

    @Test fun persistNeverRunsForStaleCompletion() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); owner.adopt(Any())
            val cache = RecordingCache()
            val rpc = FakeRpc().apply {
                messagesResponse = listOf(row("a1", "c1", "peer", "stale"))
                messagesDelay = CompletableDeferred()
            }
            val repo = repo(rpc, owner, cache = cache)
            supervisorScope {
                val load = async { repo.loadMessages("c1") }
                rpc.messagesEntered.await()
                owner.adopt(Any())
                rpc.messagesDelay!!.complete(Unit)
                assertRefused(load)
            }
            assertTrue(cache.writes.isEmpty())
        }
    }

    @Test fun persistUsesGuardCapturedUserIdAndRows() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); owner.adopt(Any())
            val cache = RecordingCache()
            val rpc = FakeRpc().apply {
                conversationsResponse = listOf(mapOf("conversation_id" to "c1", "kind" to "direct", "title" to "T"))
            }
            val repo = repo(rpc, owner, user = "userA", cache = cache)
            repo.loadConversations(loadMembers = false)
            assertEquals(1, cache.writes.size)
            assertEquals("userA", cache.writes[0].userId)
            assertEquals("conversations", cache.writes[0].scope)
        }
    }

    @Test fun rapidSwitchBtoADropsBCompletion() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val owner = FakeScopeOwner(); owner.adopt(Any()) // B active
            val rpc = FakeRpc().apply {
                messagesResponse = listOf(row("b1", "c1", "peer", "B row"))
                messagesDelay = CompletableDeferred()
            }
            val repo = repo(rpc, owner)
            supervisorScope {
                val load = async { repo.loadMessages("c1") }
                rpc.messagesEntered.await()
                owner.adopt(Any()) // rapid switch back to A
                rpc.messagesDelay!!.complete(Unit)
                assertRefused(load)
            }
            assertTrue(repo.messagesByChatId.isEmpty())
        }
    }

    @Test fun legacyConstructorWithoutSeamsRemainsUnguarded() = runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            val rpc = FakeRpc().apply {
                messagesResponse = listOf(row("m1", "c1", "peer", "hello"))
            }
            val repo = ConversationsRepository(rpc = rpc, mls = { null }, currentUserId = { "u" })
            repo.loadMessages("c1")
            assertEquals(1, repo.messagesByChatId["c1"]!!.size)
        }
    }
}

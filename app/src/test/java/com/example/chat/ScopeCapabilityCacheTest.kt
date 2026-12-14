package com.example.chat

import com.example.chat.data.api.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ScopeCapabilityCacheTest {
    private fun owner(g: Long) = ApiAccountScope("me", "token$g", "t", "https://example.invalid", "", g)

    @Test fun repeatedMessagesUseOneProbeUntilTtl() = runBlocking {
        var now = 0L; var probes = 0; val a = owner(1); val cache = ScopeCapabilityCache({ now }, 100)
        repeat(5) {
            assertEquals(Capability.Supported, cache.capability(a, "send", { a }) { probes++; Capability.Supported })
        }
        assertEquals(1, probes)
        now = 100
        assertEquals(Capability.Unsupported, cache.capability(a, "send", { a }) { probes++; Capability.Unsupported })
        assertEquals(2, probes)
    }

    @Test fun anotherScopeNeverInheritsResult() = runBlocking {
        val a = owner(1); val b = owner(2); var current = a; var probes = 0
        val cache = ScopeCapabilityCache({ 0 })
        assertEquals(Capability.Supported, cache.capability(a, "send", { current }) { probes++; Capability.Supported })
        current = b
        assertEquals(Capability.Unknown, cache.capability(a, "send", { current }) { fail("stale probe"); Capability.Supported })
        assertEquals(Capability.Unsupported, cache.capability(b, "send", { current }) { probes++; Capability.Unsupported })
        assertEquals(2, probes)
    }

    @Test fun concurrentMessagesShareProbeAndStaleCompletionIsDropped() = runBlocking {
        val a = owner(1); val b = owner(2); var current = a
        val gate = CompletableDeferred<Unit>(); val started = CompletableDeferred<Unit>()
        val cache = ScopeCapabilityCache({ 0 })
        val job = async {
            cache.capability(a, "send", { current }) { started.complete(Unit); gate.await(); Capability.Supported }
        }
        started.await(); current = b; gate.complete(Unit)
        assertEquals(Capability.Unknown, job.await())
        assertEquals(Capability.Supported, cache.capability(b, "send", { current }) { Capability.Supported })
    }

    /** The defect this fixes: one failed probe used to be cached as "unsupported"
     *  for the whole TTL, so a transient outage disabled the feature and the UI
     *  said the server lacked it. */
    @Test fun aFailedProbeIsNeverCachedAsUnsupported() = runBlocking {
        val a = owner(1); var now = 0L; var probes = 0
        val cache = ScopeCapabilityCache({ now }, 100)
        assertEquals(Capability.Unknown, cache.capability(a, "send", { a }) { probes++; Capability.Unknown })
        assertEquals(1, probes)
        // Not cached: the next call probes again instead of reusing a guess.
        assertEquals(Capability.Supported, cache.capability(a, "send", { a }) { probes++; Capability.Supported })
        assertEquals(2, probes)
        // A later blip keeps the known answer rather than overwriting it.
        now = 1_000
        assertEquals(Capability.Supported, cache.capability(a, "send", { a }) { probes++; Capability.Unknown })
        assertEquals(3, probes)
    }

    @Test fun anExpiredAnswerIsKeptWhenTheRefreshProbeFails() = runBlocking {
        val a = owner(1); var now = 0L
        val cache = ScopeCapabilityCache({ now }, 100)
        assertEquals(Capability.Unsupported, cache.capability(a, "send", { a }) { Capability.Unsupported })
        now = 500
        assertEquals(Capability.Unsupported, cache.capability(a, "send", { a }) { Capability.Unknown })
    }
}

package com.example.chat.data.api

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One owner at a time. Cache only definitive answers, never across scope changes.
 *
 *  [Capability.Unknown] is never stored. A failed probe used to be cached as
 *  "unsupported" for five minutes, so one blip disabled a feature long after
 *  the network came back, and the UI said the server lacked it. Now an Unknown
 *  probe returns the last definitive answer for this owner if there is one,
 *  stale or not, and is otherwise returned as Unknown for the caller to
 *  describe honestly. */
class ScopeCapabilityCache(private val nowMillis: () -> Long, private val ttlMillis: Long = 300_000L) {
    private val lock = Mutex()
    private var owner: ApiAccountScope? = null
    private val values = mutableMapOf<String, Pair<Capability, Long>>()

    suspend fun capability(expected: ApiAccountScope, feature: String, current: () -> ApiAccountScope,
        probe: suspend () -> Capability): Capability = lock.withLock {
        if (current() !== expected) return@withLock Capability.Unknown
        if (owner !== expected) { owner = expected; values.clear() }
        val now = nowMillis()
        val cached = values[feature]
        if (cached != null && now - cached.second in 0 until ttlMillis) return@withLock cached.first
        val probed = probe()
        if (current() !== expected) return@withLock Capability.Unknown
        if (probed != Capability.Unknown) {
            values[feature] = probed to nowMillis()
            return@withLock probed
        }
        // A failed probe is not an answer: keep the last definitive one rather
        // than overwriting it with a guess.
        return@withLock cached?.first ?: Capability.Unknown
    }
}

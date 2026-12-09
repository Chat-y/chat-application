package com.example.chat.island.core

/**
 * Per-key flash cooldown (batch 4, 2026-12-09; extracted pure for tests in batch 5).
 * SmartIsland anti-spam pattern: a chatty source re-posting the same key cannot
 * flash the island more than once per window. Pure time math over an injected
 * clock, so it is JVM-testable; the listener feeds SystemClock.elapsedRealtime().
 */
class FlashCooldown(
    private val windowMs: Long,
    private val clock: () -> Long,
    private val capacity: Int = 64,
) {
    private val shown = linkedMapOf<String, Long>()

    /** True when the key may flash now; records the flash. False inside the window. */
    fun allow(key: String): Boolean {
        val now = clock()
        val last = shown[key]
        if (last != null && now - last < windowMs) return false
        shown[key] = now
        while (shown.size > capacity) shown.remove(shown.keys.first())
        return true
    }

    fun clear() = shown.clear()
}

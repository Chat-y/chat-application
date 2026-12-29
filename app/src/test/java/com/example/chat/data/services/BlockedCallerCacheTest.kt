package com.example.chat.data.services

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Security review 2026-12-28 (A11). */
class BlockedCallerCacheTest {
    private fun waitFor(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 3000
        while (!check() && System.currentTimeMillis() < end) Thread.sleep(10)
    }

    @Test fun `blocked callers are known after the background load and per account`() {
        var me: String? = "me"
        var clock = 0L
        val cache = BlockedCallerCache(CoroutineScope(SupervisorJob()), { me }, { if (me == "me") setOf("bad") else emptySet() }, { clock })
        waitFor { cache.isBlocked("bad") }
        assertTrue(cache.isBlocked("bad"))
        assertFalse(cache.isBlocked("friend"))
        cache.noteChange("friend", true)
        assertTrue(cache.isBlocked("friend"))
        cache.noteChange("bad", false)
        assertFalse(cache.isBlocked("bad"))
        me = "other"; clock += 1
        assertFalse(cache.isBlocked("friend"))
        me = null
        assertFalse(cache.isBlocked("friend"))
    }
}

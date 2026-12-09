package com.example.chat.island.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashCooldownTest {

    @Test fun `first flash is allowed and a repeat inside the window is suppressed`() {
        var now = 1_000L
        val cooldown = FlashCooldown(30_000L, { now })
        assertTrue(cooldown.allow("com.whatsapp|Ada"))
        assertFalse(cooldown.allow("com.whatsapp|Ada"))
        now += 29_999L
        assertFalse(cooldown.allow("com.whatsapp|Ada"))
    }

    @Test fun `flash is allowed again once the window has passed`() {
        var now = 0L
        val cooldown = FlashCooldown(30_000L, { now })
        assertTrue(cooldown.allow("com.whatsapp|Ada"))
        now += 30_000L
        assertTrue(cooldown.allow("com.whatsapp|Ada"))
    }

    @Test fun `different keys cool down independently`() {
        var now = 0L
        val cooldown = FlashCooldown(30_000L, { now })
        assertTrue(cooldown.allow("com.whatsapp|Ada"))
        assertTrue(cooldown.allow("com.whatsapp|Bo"))
        assertTrue(cooldown.allow("org.telegram|Ada"))
        assertFalse(cooldown.allow("com.whatsapp|Ada"))
    }

    @Test fun `oldest key is evicted past capacity and may flash again`() {
        var now = 0L
        val cooldown = FlashCooldown(30_000L, { now }, capacity = 2)
        assertTrue(cooldown.allow("a"))
        assertTrue(cooldown.allow("b"))
        assertTrue(cooldown.allow("c")) // evicts "a"
        assertTrue(cooldown.allow("a")) // "a" no longer tracked
    }

    @Test fun `clear resets every key`() {
        var now = 0L
        val cooldown = FlashCooldown(30_000L, { now })
        assertTrue(cooldown.allow("a"))
        cooldown.clear()
        assertTrue(cooldown.allow("a"))
    }
}

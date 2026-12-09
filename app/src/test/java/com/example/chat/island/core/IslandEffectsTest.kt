package com.example.chat.island.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandEffectsTest {

    // ------------------------------------------------------- HeadphoneIcon

    @Test fun `automatic resolves in-ear for wireless and headband for wired`() {
        assertEquals(HeadphoneIcon.InEar, HeadphoneIcon.resolve(HeadphoneIcon.Automatic, wired = false))
        assertEquals(HeadphoneIcon.Headband, HeadphoneIcon.resolve(HeadphoneIcon.Automatic, wired = true))
    }

    @Test fun `explicit choice always wins and unknown keys fall back to automatic`() {
        assertEquals(HeadphoneIcon.Neckband, HeadphoneIcon.resolve(HeadphoneIcon.Neckband, wired = true))
        assertEquals(HeadphoneIcon.Automatic, HeadphoneIcon.from(77))
        assertEquals(HeadphoneIcon.OverEar, HeadphoneIcon.from(3))
    }

    // ------------------------------------------------------- NotificationSwell

    @Test fun `swells one step per notification up to the cap`() {
        var now = 0L
        val swell = NotificationSwell({ now })
        assertEquals(1, swell.eat())
        assertEquals(2, swell.eat())
        assertEquals(3, swell.eat())
        assertEquals(4, swell.eat())
        assertEquals(4, swell.eat()) // capped
        assertEquals(4, swell.current())
    }

    @Test fun `tap returns the island to normal`() {
        var now = 0L
        val swell = NotificationSwell({ now })
        swell.eat(); swell.eat()
        swell.tap()
        assertEquals(0, swell.current())
        assertEquals(1f, swell.widthFactor(), 1e-6f)
    }

    @Test fun `twenty idle minutes reset the swell`() {
        var now = 0L
        val swell = NotificationSwell({ now })
        swell.eat(); swell.eat()
        now += 19 * 60_000L
        assertEquals(2, swell.current())
        now += 2 * 60_000L
        assertEquals(0, swell.current())
    }

    @Test fun `width factor grows six percent per step`() {
        var now = 0L
        val swell = NotificationSwell({ now })
        swell.eat()
        assertEquals(1.06f, swell.widthFactor(), 1e-4f)
    }

    // ------------------------------------------------------- SleepTimer

    @Test fun `volume is full until the fade window then falls linearly`() {
        var now = 0L
        val timer = SleepTimer({ now })
        timer.start(30)
        assertEquals(1f, timer.volumeAt(), 1e-6f)
        now = 30 * 60_000L - 30_000L // fade begins
        assertEquals(1f, timer.volumeAt(), 1e-6f)
        now += 15_000L // halfway through the fade
        assertEquals(0.5f, timer.volumeAt(), 1e-4f)
        now += 15_000L // expired
        assertEquals(0f, timer.volumeAt(), 1e-6f)
        assertTrue(timer.expiredAt())
        assertFalse(timer.active)
    }

    @Test fun `cancel restores full volume and inactivity`() {
        var now = 0L
        val timer = SleepTimer({ now })
        timer.start(15)
        now += 60_000L
        timer.cancel()
        assertEquals(1f, timer.volumeAt(), 1e-6f)
        assertFalse(timer.active)
        assertFalse(timer.expiredAt())
    }

    // ------------------------------------------------------- WeatherEffect

    @Test fun `weather effect keys round-trip and unknown falls back to none`() {
        assertEquals(WeatherEffect.Rain, WeatherEffect.from(1))
        assertEquals(WeatherEffect.Lightning, WeatherEffect.from(2))
        assertEquals(WeatherEffect.Snow, WeatherEffect.from(3))
        assertEquals(WeatherEffect.Sun, WeatherEffect.from(4))
        assertEquals(WeatherEffect.None, WeatherEffect.from(99))
        for (effect in WeatherEffect.entries) {
            assertEquals(effect, WeatherEffect.from(effect.key))
        }
    }

    // ------------------------------------------------------- Blink

    @Test fun `eyes stay open outside the close window`() {
        assertEquals(1f, Blink.openFraction(0), 1e-6f)
        assertEquals(1f, Blink.openFraction(Blink.PERIOD_MS / 2), 1e-6f)
        assertEquals(1f, Blink.openFraction(Blink.PERIOD_MS - Blink.CLOSE_MS - 1), 1e-6f)
    }

    @Test fun `blink closes fully at the middle of the close window and reopens`() {
        val mid = Blink.PERIOD_MS - Blink.CLOSE_MS / 2
        assertEquals(0f, Blink.openFraction(mid), 1e-6f)
        val open = Blink.openFraction(Blink.PERIOD_MS - 1)
        assertTrue(open > 0.9f)
        // Negative times are wrapped into the cycle, never negative openness.
        assertTrue(Blink.openFraction(-1) in 0f..1f)
    }

    // ------------------------------------------------------- TimeCapsule

    @Test fun `time capsule evicts oldest at capacity and reads newest first`() {
        val capsule = TimeCapsule<Int>(3)
        capsule.record(1)
        capsule.record(2)
        capsule.record(3)
        capsule.record(4)
        assertEquals(3, capsule.size)
        assertEquals(listOf(4, 3, 2), capsule.recent())
        assertEquals(listOf(4, 3), capsule.recent(2))
    }

    @Test fun `time capsule with zero capacity records nothing and clear empties`() {
        val zero = TimeCapsule<Int>(0)
        zero.record(1)
        assertEquals(0, zero.size)
        val capsule = TimeCapsule<Int>(2)
        capsule.record(1)
        capsule.clear()
        assertEquals(0, capsule.size)
        assertTrue(capsule.recent().isEmpty())
    }
}

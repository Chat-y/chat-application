package com.example.chat.island.engine

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandMotionTest {

    @Test fun `style keys round trip and unknown keys fall back to Expressive`() {
        assertEquals(IslandMotionStyle.Smooth, IslandMotionStyle.from(0))
        assertEquals(IslandMotionStyle.Expressive, IslandMotionStyle.from(1))
        assertEquals(IslandMotionStyle.Bouncy, IslandMotionStyle.from(2))
        assertEquals(IslandMotionStyle.Expressive, IslandMotionStyle.from(99))
        assertEquals(IslandMotionStyle.Expressive, IslandMotionStyle.from(-1))
    }

    @Test fun `damping increases in strict order from Bouncy to Smooth`() {
        val bouncy = IslandMotion.dampingFor(IslandMotionStyle.Bouncy)
        val expressive = IslandMotion.dampingFor(IslandMotionStyle.Expressive)
        val smooth = IslandMotion.dampingFor(IslandMotionStyle.Smooth)
        assertTrue(bouncy < expressive)
        assertTrue(expressive < smooth)
        assertEquals(1f, smooth, 1e-6f) // critically damped: no overshoot
    }

    @Test fun `reduced motion snaps for every style and speed`() {
        for (style in IslandMotionStyle.entries) {
            for (speed in listOf(.25f, 1f, 4f)) {
                assertTrue(IslandMotion.spec<Unit>(true, style, speed) is SnapSpec)
            }
        }
    }

    @Test fun `spring carries the style damping and speed-scaled stiffness`() {
        val spec = IslandMotion.spec<Unit>(false, IslandMotionStyle.Expressive, 1f)
        assertTrue(spec is SpringSpec)
        spec as SpringSpec
        assertEquals(IslandMotion.dampingFor(IslandMotionStyle.Expressive), spec.dampingRatio, 1e-6f)
        assertEquals(520f, spec.stiffness, 1e-6f)
    }

    @Test fun `speed is coerced into the supported range`() {
        val slow = IslandMotion.spec<Unit>(false, IslandMotionStyle.Smooth, .01f) as SpringSpec
        val fast = IslandMotion.spec<Unit>(false, IslandMotionStyle.Smooth, 99f) as SpringSpec
        assertEquals(520f * .5f, slow.stiffness, 1e-4f)
        assertEquals(520f * 2f, fast.stiffness, 1e-4f)
    }
}

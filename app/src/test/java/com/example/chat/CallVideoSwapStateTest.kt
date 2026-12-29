package com.example.chat

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.chat.ui.calls.CallSelfViewGeometry
import com.example.chat.ui.calls.CallVideoSwapState
import com.example.chat.ui.calls.SelfViewCorner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallVideoSwapStateTest {
    @Test fun tapSwapsAndTapsBack() {
        val swap = CallVideoSwapState()
        assertFalse(swap.selfIsBig("a", remoteVideo = true))
        swap.toggle("a", remoteVideo = true)
        assertTrue(swap.selfIsBig("a", remoteVideo = true))
        swap.toggle("a", remoteVideo = true)
        assertFalse(swap.selfIsBig("a", remoteVideo = true))
    }

    @Test fun noSwapBeforeTheirVideoArrives() {
        val swap = CallVideoSwapState()
        swap.toggle("a", remoteVideo = false)
        assertFalse(swap.selfIsBig("a", remoteVideo = true))
        swap.toggle("a", remoteVideo = true)
        // Their video went away: your own picture is not left big on its own.
        assertFalse(swap.selfIsBig("a", remoteVideo = false))
    }

    @Test fun aNewCallStartsWithThemBigAndAnEndedCallForgets() {
        val swap = CallVideoSwapState()
        swap.toggle("a", remoteVideo = true)
        assertFalse(swap.selfIsBig("b", remoteVideo = true))
        swap.forget("a")
        assertFalse(swap.selfIsBig("a", remoteVideo = true))
    }

    @Test fun pictureShapeIsKeptWithinSensibleBounds() {
        assertEquals(4f / 3f, CallSelfViewGeometry.heightRatio(0, 0), 0.001f)
        assertEquals(4f / 3f, CallSelfViewGeometry.heightRatio(480, 640), 0.001f)
        assertEquals(16f / 9f, CallSelfViewGeometry.heightRatio(720, 1280), 0.001f)
        assertEquals(0.75f, CallSelfViewGeometry.heightRatio(1920, 480), 0.001f)
    }

    @Test fun snapsToTheNearestCorner() {
        val tile = Size(100f, 150f)
        fun near(x: Float, y: Float, v: Offset = Offset.Zero) = CallSelfViewGeometry.nearestCorner(Offset(x, y), v, tile, 0f, 0f, 1000f, 2000f)
        assertEquals(SelfViewCorner.TopStart, near(50f, 100f))
        assertEquals(SelfViewCorner.TopEnd, near(800f, 100f))
        assertEquals(SelfViewCorner.BottomStart, near(50f, 1700f))
        assertEquals(SelfViewCorner.BottomEnd, near(800f, 1700f))
        // A fling towards the bottom carries it to a lower corner.
        assertEquals(SelfViewCorner.BottomEnd, near(800f, 800f, Offset(0f, 3000f)))
        assertEquals(Offset(900f, 1850f), CallSelfViewGeometry.cornerOffset(SelfViewCorner.BottomEnd, tile, 0f, 0f, 1000f, 2000f))
        assertEquals(Offset(12f, 80f), CallSelfViewGeometry.cornerOffset(SelfViewCorner.TopStart, tile, 12f, 80f, 1000f, 2000f))
    }
}

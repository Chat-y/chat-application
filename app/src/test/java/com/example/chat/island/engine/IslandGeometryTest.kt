package com.example.chat.island.engine

import com.example.chat.island.core.KindStyle
import com.example.chat.island.core.SwipeAction
import com.example.chat.island.core.SwipeDir
import com.example.chat.ui.kit.ChatySprings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandGeometryTest {
    private val song = IslandMode.Media("Song", "", true)
    private val note = IslandMode.Notification("Chaty", "Maya", "Secret")
    private val call = IslandMode.Call("Maya", false, 1)

    @Test fun widthNeverPassesTheScreen() {
        for (phase in IslandPhase.entries)
            assertTrue(islandWidth(note, phase, KindStyle(w = 2f, cardW = 2f), 2f, 300f) <= 300f)
        assertTrue(islandWidth(song, IslandPhase.Compact, KindStyle(), 1f, 400f) < islandWidth(song, IslandPhase.Expanded, KindStyle(), 1f, 400f))
    }

    @Test fun closingIsFirmerThanOpening() {
        val open = islandSpring(true, IslandMotionStyle.Natural, 1f)
        val close = islandSpring(false, IslandMotionStyle.Natural, 1f)
        assertEquals(ChatySprings.expand, open)
        assertTrue(close.stiffness > open.stiffness && close.dampingRatio > open.dampingRatio)
        assertEquals(0.0, islandSpring(true, IslandMotionStyle.Calm, 1f).overshoot(), 0.0)
    }

    @Test fun neckThinsAndLetsGo() {
        assertEquals(18f, islandNeck(0f, 36f, 5f), 0.001f)
        assertEquals(0f, islandNeck(41f, 36f, 5f), 0.001f)
        var last = 18f
        for (d in 0..44) { val n = islandNeck(d.toFloat(), 36f, 5f); assertTrue(n <= last); last = n }
    }

    @Test fun rubberResists() {
        assertEquals(0f, islandRubber(0f, 10f), 0f)
        assertTrue(islandRubber(500f, 10f) <= 10f)
        assertEquals(-islandRubber(40f, 10f), islandRubber(-40f, 10f), 0.0001f)
    }

    @Test fun onlyATrustedWindowMayBeLargerThanItsDrawing() {
        assertEquals(IslandWindowMode.TouchRegion, islandWindowMode(accessibility = true, sdk = 33))
        assertEquals(IslandWindowMode.Stepped, islandWindowMode(accessibility = true, sdk = 32))
        assertEquals(IslandWindowMode.Stepped, islandWindowMode(accessibility = false, sdk = 36))
        val bounds = IslandBounds(60f, 100f, 36f)
        assertEquals(IslandWindowSize(1080, 40, true), islandWindowSize(IslandWindowMode.Stepped, bounds, 12f, 1080, 900))
        assertEquals(IslandWindowSize(1080, 900, true), islandWindowSize(IslandWindowMode.TouchRegion, bounds, 12f, 1080, 900))
        assertFalse(islandWindowSize(IslandWindowMode.TouchRegion, null, 12f, 1080, 900).touchable)
    }

    @Test fun sidewaysSwipeDependsOnWhatIsThere() {
        fun act(content: IslandMode, dir: SwipeDir, several: Boolean) = islandSwipeAction(SwipeAction.Switch, content, dir, several)
        // On the music player sideways always changes the track, even with other activities waiting.
        assertEquals(SwipeAction.NextTrack, act(song, SwipeDir.Left, true))
        assertEquals(SwipeAction.Switch, act(note, SwipeDir.Left, true))
        assertEquals(SwipeAction.NextTrack, act(song, SwipeDir.Left, false))
        assertEquals(SwipeAction.PrevTrack, act(song, SwipeDir.Right, false))
        assertEquals(SwipeAction.Dismiss, act(note, SwipeDir.Left, false))
        assertEquals(SwipeAction.None, act(call, SwipeDir.Left, false))
        // An explicit choice from an older version keeps its meaning.
        assertEquals(SwipeAction.NextTrack, islandSwipeAction(SwipeAction.NextTrack, song, SwipeDir.Left, true))
        assertFalse(islandDismissible(call))
    }

    @Test fun hiddenMessagesRevealNothing() {
        val all = arrangeIsland(listOf(IslandActivity("a", note, 1), IslandActivity("b", note, 2), IslandActivity("c", song, 0)))
        val masked = all.masked(IslandMessageDetail.Hidden, "New message")
        assertFalse(masked.toString().contains("Secret") || masked.toString().contains("Maya"))
        assertEquals(all.primary?.key, masked.primary?.key)
        assertEquals("", (maskIsland(note, IslandMessageDetail.NameOnly, "x") as IslandMode.Notification).text)
        assertEquals("Maya", (maskIsland(note, IslandMessageDetail.NameOnly, "x") as IslandMode.Notification).title)
    }
}

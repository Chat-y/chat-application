package com.example.chat.island.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class IslandStateMachineTest {
    private val song = IslandActivity("song", IslandMode.Media("Song", "", true), 0)
    private val note = IslandActivity("note", IslandMode.Notification("Chaty", "Maya", "Hi"), 1)
    private val ring = IslandActivity("ring", IslandMode.Call("Maya", true, 0), 2)

    private fun IslandState.with(vararg items: IslandActivity, announcing: String? = null, arrived: String? = null, open: String? = null) =
        reduceIsland(this, IslandEvent.Changed(arrangeIsland(items.toList(), announcing, open), announcing, arrived))
    private fun IslandState.on(event: IslandEvent) = reduceIsland(this, event)

    @Test fun startsHiddenAndStaysHiddenWithNothing() {
        assertEquals(IslandPhase.Hidden, IslandState().with().phase)
        assertEquals(IslandPhase.Hidden, IslandState().on(IslandEvent.Open).phase)
    }

    @Test fun oneIsCompactTwoAreAPair() {
        assertEquals(IslandPhase.Compact, IslandState().with(song).phase)
        assertEquals(IslandPhase.MinimalPair, IslandState().with(song, note).phase)
    }

    @Test fun arrivalIsWideThenRests() {
        val arrived = IslandState().with(song).with(song, note, announcing = "note", arrived = "note")
        assertEquals(IslandPhase.Arriving, arrived.phase)
        assertEquals("note", arrived.arrangement.primary?.key)
        assertEquals(IslandPhase.Arriving, arrived.with(song, note, announcing = "note").phase)
        val after = arrived.with(song, note)
        assertEquals(IslandPhase.MinimalPair, after.phase)
        assertEquals("song", after.arrangement.primary?.key)
    }

    @Test fun updateWithTheSameKeyKeepsAnOpenCardOpen() {
        val open = IslandState().with(song).on(IslandEvent.Open)
        val update = song.copy(content = IslandMode.Media("Song", "", false))
        val next = open.with(update, open = "song")
        assertEquals(IslandPhase.Expanded, next.phase)
        assertEquals(update, next.arrangement.primary)
    }

    @Test fun messageDoesNotCloseAnOpenCard() {
        val open = IslandState().with(song).on(IslandEvent.Open)
        val next = open.with(song, note, announcing = "note", arrived = "note", open = "song")
        assertEquals(IslandPhase.Expanded, next.phase)
        assertEquals("song", next.arrangement.primary?.key)
    }

    @Test fun ringingCallOpensOnceAndCanBePutAway() {
        val ringing = IslandState().with(song).with(song, ring, arrived = "ring")
        assertEquals(IslandPhase.Expanded, ringing.phase)
        val away = ringing.on(IslandEvent.Close)
        assertEquals(IslandPhase.MinimalPair, away.phase)
        assertEquals(IslandPhase.MinimalPair, away.with(song, ring).phase)
    }

    @Test fun leavingKeepsItsPictureUntilSettled() {
        val leaving = IslandState().with(note).with()
        assertEquals(IslandPhase.Dismissing, leaving.phase)
        assertEquals("note", leaving.arrangement.primary?.key)
        assertSame(leaving, leaving.with())
        assertEquals(IslandState(), leaving.on(IslandEvent.Settled))
    }

    @Test fun newEventTurnsALeavingIslandRound() {
        val leaving = IslandState().with(note).on(IslandEvent.Open).with()
        assertEquals(IslandPhase.Compact, leaving.with(song).phase)
        assertEquals(IslandPhase.Arriving, leaving.with(note, announcing = "note", arrived = "note").phase)
        // The animation that was cancelled may still report. It must not hide what came after it.
        val back = leaving.with(song)
        assertSame(back, back.on(IslandEvent.Settled))
    }
}

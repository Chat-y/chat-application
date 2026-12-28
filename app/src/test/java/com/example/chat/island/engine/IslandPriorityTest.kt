package com.example.chat.island.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IslandPriorityTest {
    private fun at(key: String, content: IslandMode, since: Long = 0) = IslandActivity(key, content, since)
    private fun message(key: String, since: Long = 0) = at(key, IslandMode.Notification("Chaty", key, "text"), since)
    private val ringing = at("ring", IslandMode.Call("Maya", true, 0))
    private val talking = at("talk", IslandMode.Call("Maya", false, 5))
    private val timer = at("timer", IslandMode.Timer(60_000, 60))
    private val recording = at("record", IslandMode.Recording(1, 0), 1)
    private val song = at("song", IslandMode.Media("Song", "Artist", true))
    private val upload = at("up", IslandMode.Live(LiveKind.Upload, "Chaty", "Uploading", "a.jpg", 40))

    @Test fun rankOrderIsTheAgreedOne() {
        val ranked = listOf(ringing, talking, timer, song, message("m"), upload)
        for (start in ranked.indices) {
            val left = ranked.drop(start).shuffled(java.util.Random(start.toLong()))
            assertEquals(ranked[start].key, arrangeIsland(left).primary?.key)
        }
        assertEquals(IslandRank.Timer, islandRank(recording.content))
    }

    @Test fun nothingIsNothing() = assertEquals(IslandArrangement.Empty, arrangeIsland(emptyList()))

    @Test fun showsTwoAndCountsTheRest() {
        val a = arrangeIsland(listOf(upload, song, timer, talking))
        assertEquals("talk", a.primary?.key)
        assertEquals("timer", a.secondary?.key)
        assertEquals(2, a.more)
        assertEquals(2, a.waiting)
    }

    @Test fun messagesAreOneStackLedByTheNewest() {
        val a = arrangeIsland(listOf(message("old", 1), message("new", 3), message("mid", 2)))
        assertEquals("new", a.primary?.key)
        assertNull(a.secondary)
        assertEquals(listOf("mid", "old"), a.stack.map { it.key })
        assertEquals(0, a.more)
    }

    @Test fun arrivingMessageInterruptsMusicAndThenGivesItBack() {
        val both = listOf(song, message("m", 9))
        assertEquals("m", arrangeIsland(both, announcing = "m").primary?.key)
        assertEquals("song", arrangeIsland(both, announcing = "m").secondary?.key)
        assertEquals("song", arrangeIsland(both).primary?.key)
    }

    @Test fun arrivingMessageOnlySitsBesideACall() {
        val a = arrangeIsland(listOf(talking, timer, message("m")), announcing = "m")
        assertEquals("talk", a.primary?.key)
        assertEquals("m", a.secondary?.key)
        assertEquals(1, a.more)
    }

    @Test fun openCardIsNotReplacedExceptByARingingCall() {
        assertEquals("song", arrangeIsland(listOf(song, message("m")), announcing = "m", open = "song").primary?.key)
        assertEquals("ring", arrangeIsland(listOf(song, ringing), open = "song").primary?.key)
    }

    @Test fun chosenActivityComesBackAfterAnInterruption() {
        val all = listOf(timer, song, message("m"))
        assertEquals("song", arrangeIsland(all, chosen = "song").primary?.key)
        assertEquals("m", arrangeIsland(all, announcing = "m", chosen = "song").primary?.key)
        assertEquals("song", arrangeIsland(all, chosen = "song").primary?.key)
        assertEquals("timer", arrangeIsland(all, chosen = "gone").primary?.key)
    }

    @Test fun briefStatusNeverJoinsTheStack() {
        val online = at("s", IslandMode.Notification("Chaty", "Ravi is online", "", brief = true))
        val a = arrangeIsland(listOf(online, message("m")))
        assertEquals("m", a.primary?.key)
        assertEquals("s", a.secondary?.key)
        assertEquals(0, a.stack.size)
    }

    @Test fun sidewaysGoesRoundEverythingOnce() {
        val all = listOf(message("old", 1), song, message("new", 2), timer)
        val seen = generateSequence("timer") { nextIslandActivity(all, it, 1) }.take(5).toList()
        assertEquals(listOf("timer", "song", "new", "old", "timer"), seen)
        assertEquals("old", nextIslandActivity(all, "timer", -1))
        assertNull(nextIslandActivity(listOf(song), "song", 1))
    }
}

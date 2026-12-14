package com.example.chat.ui.navigation

import com.example.chat.core.templates.ChatyNavigationDestinationIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The dock is a subset of the pages, so selection must travel by destination id and never by
 * position. These are the rules the shell relies on.
 */
class NavigationDockTest {

    private val pages = listOf("chats", "updates", "tasks", "calls", "settings", "community")

    @Test
    fun theDockIsTheFourDestinationsInOrder() {
        assertEquals(
            listOf(
                ChatyNavigationDestinationIds.chats,
                ChatyNavigationDestinationIds.updates,
                ChatyNavigationDestinationIds.calls,
                ChatyNavigationDestinationIds.community,
            ),
            NavigationDock.destinationIds,
        )
        assertEquals(4, NavigationDock.destinationIds.size)
    }

    @Test
    fun theDockKeepsSettingsOff() {
        assertFalse(NavigationDock.destinationIds.contains(ChatyNavigationDestinationIds.settings))
        assertFalse(NavigationDock.destinationIds.contains(ChatyNavigationDestinationIds.tasks))
        assertFalse(NavigationDock.destinationIds.contains(ChatyNavigationDestinationIds.groups))
    }

    @Test
    fun everyDockDestinationIsAlsoAKnownDestination() {
        for (id in NavigationDock.destinationIds) {
            assertTrue("$id is not a known destination", ChatyNavigationDestinationIds.known.contains(id))
        }
    }

    @Test
    fun aPageListMissingADockDestinationGetsItAppended() {
        val hidden = listOf("chats", "tasks", "calls", "settings")
        assertEquals(listOf("chats", "tasks", "calls", "settings", "updates", "community"),
            NavigationDock.ensurePresent(hidden))
    }

    @Test
    fun aPageListThatAlreadyHoldsThemKeepsItsOwnOrderAndItsExtras() {
        val already = listOf("chats", "groups", "updates", "tasks", "calls", "settings", "community")
        assertEquals(already, NavigationDock.ensurePresent(already))
    }

    @Test
    fun ensurePresentAddsNothingWhenEveryDockDestinationIsAlreadyThere() {
        // It appends what is missing; it does not tidy up the page list it is given. A caller that
        // hands it duplicates has a catalogue bug, and the dock must not silently reorder or drop
        // pages to hide it.
        val pages = listOf("chats", "updates", "calls", "community", "tasks", "settings")
        val result = NavigationDock.ensurePresent(pages)
        assertEquals(pages, result)
    }

    @Test
    fun aDockTapResolvesToThePageByIdNotByPosition() {
        // Calls is dock position 2 but page 3 here.
        assertEquals(3, NavigationDock.pageIndexFor(ChatyNavigationDestinationIds.calls, pages))
        assertEquals(-1, NavigationDock.pageIndexFor("absent", pages))
    }

    @Test
    fun theDockHighlightsThePageItIsOn() {
        assertEquals("updates", NavigationDock.selectedIdFor(1, pages))
        assertEquals("community", NavigationDock.selectedIdFor(5, pages))
    }

    @Test
    fun aPageOutsideTheDockHighlightsNothing() {
        // Tasks and Settings are still pages; the dock simply is not showing them.
        assertNull(NavigationDock.selectedIdFor(2, pages))
        assertNull(NavigationDock.selectedIdFor(4, pages))
        assertNull(NavigationDock.selectedIdFor(-1, pages))
        assertNull(NavigationDock.selectedIdFor(99, pages))
    }

    @Test
    fun theDockHidesWhileTheKeyboardIsUp() {
        assertFalse(NavigationDock.visible(imeVisible = true))
        assertTrue(NavigationDock.visible(imeVisible = false))
    }

    @Test
    fun labelsComeFromTheCatalogue() {
        assertEquals("Communities", NavigationDock.labelFor(ChatyNavigationDestinationIds.community))
        assertEquals("Chats", NavigationDock.labelFor(ChatyNavigationDestinationIds.chats))
    }
}

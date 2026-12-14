package com.example.chat.ui.navigation

import com.example.chat.core.templates.ChatyNavigationDestinationIds

/**
 * The dock's four destinations, and the rules that keep them addressable by id.
 *
 * The dock shows four destinations; the pager still holds every destination the catalogue
 * enables. So a dock position is not a page index and never may be: a tap carries the
 * destination id, and the page index is looked up. Swiping to a page that is not in the dock
 * leaves no dock item selected, which is the honest reading of a page outside the four.
 *
 * The order is the parent's: Chats, Updates, Calls, Communities.
 */
object NavigationDock {

    /** The dock, in order. Fixed by the redesign, not by the catalogue or the template. */
    val destinationIds: List<String> = listOf(
        ChatyNavigationDestinationIds.chats,
        ChatyNavigationDestinationIds.updates,
        ChatyNavigationDestinationIds.calls,
        ChatyNavigationDestinationIds.community,
    )

    /**
     * The pager's page list with every dock destination guaranteed present.
     *
     * The dock renders all four regardless of the flags that hide a destination from the
     * catalogue, so the page a dock item points at must exist. Missing ids are appended in dock
     * order; existing pages keep their order and are never duplicated or removed, so a template
     * that already lists a destination still decides where it sits in the pager.
     */
    fun ensurePresent(
        pages: List<String>,
        dockIds: List<String> = destinationIds,
    ): List<String> {
        val result = pages.toMutableList()
        for (id in dockIds) if (id !in result) result.add(id)
        return result
    }

    /** Page index for a dock destination, or -1 when the pager does not hold it. */
    fun pageIndexFor(destinationId: String, pages: List<String>): Int = pages.indexOf(destinationId)

    /**
     * Which dock item is selected for the page at [pageIndex]: the page's own id when it is one
     * of the dock's, otherwise null so nothing is highlighted.
     */
    fun selectedIdFor(
        pageIndex: Int,
        pages: List<String>,
        dockIds: List<String> = destinationIds,
    ): String? {
        val id = pages.getOrNull(pageIndex) ?: return null
        return if (id in dockIds) id else null
    }

    /** The dock hides while the keyboard is up; see ChatyDockSpec.HIDES_FOR_IME. */
    fun visible(imeVisible: Boolean): Boolean = !imeVisible

    /** Labels come from the catalogue, never from a second table. */
    fun labelFor(destinationId: String): String = NavigationCatalog.labelFor(destinationId)
}

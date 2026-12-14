package com.example.chat.ui.navigation

import com.example.chat.ReleaseFeatures
import com.example.chat.core.templates.ChatyNavigationDestinationIds

/**
 * What a destination that is not in this build says to the user.
 *
 * The build deliberately switches capabilities off in [ReleaseFeatures] until their server side is
 * deployed, and a navigation template can still offer one of them. Before this, a tapped destination
 * the shell does not host rendered a raw sentence naming an internal id ("Destination \"desktop\" is
 * not hosted in this build yet"), which reads as a broken app rather than a switched-off feature.
 *
 * This is the copy, in one place, and it reads the gates so it cannot drift from the truth. It does
 * not decide whether the entry point should be offered at all: that is a navigation-template
 * question, answered where the destination list is built.
 */
object UnavailableDestinations {

    /** A short heading for the screen. */
    fun titleFor(destinationId: String): String = "Not in this build"

    /** Why the destination is not here, in the user's terms. */
    fun reasonFor(destinationId: String): String = when (destinationId) {
        ChatyNavigationDestinationIds.desktop ->
            if (!ReleaseFeatures.LINKED_DEVICES) {
                "Linked devices needs a device-link API that is not deployed yet, so pairing is switched " +
                    "off in this build. Your chats on this phone are unaffected."
            } else {
                FALLBACK
            }

        ChatyNavigationDestinationIds.updates ->
            if (!ReleaseFeatures.STATUS_UPDATES) {
                "Status updates needs a status API that is not deployed yet, so the tab is switched off " +
                    "in this build."
            } else {
                FALLBACK
            }

        else -> FALLBACK
    }

    private const val FALLBACK =
        "This screen is not in this build yet. It is switched off rather than half-working, and nothing " +
            "else in the app depends on it."
}

package com.example.chat

import org.junit.Assert.*
import org.junit.Test

/** Source fixtures only: no UI or deletion was executed. */
class SelectionBottomDeleteContractTest {
    private fun read(relativePath: String): String {
        val root = if (java.io.File("app/src/main").exists()) java.io.File("app/src/main") else java.io.File("src/main")
        return java.io.File(root, relativePath).readText()
            .lineSequence().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
    }
    /** The screen, where the call site and its callbacks live. */
    private fun source(): String = read("kotlin/com/example/chat/ui/chats/ChatDetailScreen.kt")
    /** CHATY-003: the bar itself now lives in its own file, so its contract is read there. */
    private fun barSource(): String = read("kotlin/com/example/chat/ui/chats/SelectionBar.kt")
    @Test fun selectModeKeepsDeleteBesideTheExistingBottomActions() {
        val bar = barSource().substringAfter("internal fun SelectionActions(").substringBefore("internal fun SelectionActionButton(")
        assertTrue(bar.contains("SelectionAction.forward in actions"))
        assertTrue(bar.contains("SelectionAction.copy in actions"))
        assertTrue(bar.contains("SelectionAction.delete in actions"))
        assertTrue(bar.contains("SelectionAction.star in actions"))
        assertTrue(bar.contains("onDelete)"))
    }
    @Test fun bottomDeleteUsesExistingGuardedDeleteForMeAndSelectionDisablesSwipeReply() {
        val source = source()
        val callback = source.substringAfter("                    onDelete = {").substringBefore("            } else {")
        assertTrue(callback.contains("performSelectionAction(com.example.chat.ui.chats.detail.SelectionAction.delete)"))
        assertTrue(callback.contains("onDeleteMessage(it.id, false)"))
        assertTrue(callback.contains("selectedIds = emptySet()"))
        assertTrue(source.contains("onSwipeReply = if (isSelectionMode || row.messages.size > 1) null"))
    }
}

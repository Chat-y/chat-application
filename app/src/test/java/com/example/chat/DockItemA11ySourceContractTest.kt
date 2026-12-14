package com.example.chat

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source guard for audit A-02: a bottom-dock destination must publish its tab role and
 * whether it is the current destination. Rendering still needs Android proof.
 */
class DockItemA11ySourceContractTest {
    private fun source(): String {
        val path = "app/src/main/kotlin/com/example/chat/ui/navigation/NavigationShells3.kt"
        return listOf(File(path), File("../$path")).first { it.exists() }.readText()
    }

    private fun customNavItem(): String = source()
        .substringAfter("private fun CustomNavItem(")
        .substringBefore("private fun Modifier.graphicsLayerScale")

    @Test fun dockItemIsSelectableWithTheTabRole() {
        assertTrue(
            customNavItem().contains(".selectable(selected = isSelected, onClick = onTap, role = Role.Tab)"),
        )
    }

    @Test fun dockItemIsNoLongerAPlainClickable() {
        assertFalse(customNavItem().contains(".clickable(onClick = onTap)"))
    }
}

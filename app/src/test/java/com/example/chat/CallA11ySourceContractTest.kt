package com.example.chat

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Source guard only. Device semantics, pointer dispatch and pixels need Android proof. */
class CallA11ySourceContractTest {
    private fun source(): String {
        val path = "app/src/main/kotlin/com/example/chat/ui/calls/OngoingCallScreen.kt"
        return listOf(File(path), File("../$path")).first { it.exists() }.readText()
    }
    @Test fun localPreviewSwitchUses48DpButtonWithExistingCallback() {
        // The self view moved into the shared video stage (rounded, draggable, swappable).
        val stagePath = "app/src/main/kotlin/com/example/chat/ui/calls/CallVideoStage.kt"
        val stage = listOf(File(stagePath), File("../$stagePath")).first { it.exists() }.readText()
        val switch = stage.substringAfter("// Draggable local preview PiP").substringBefore("private fun SelfStandIn")
        assertTrue(switch.contains("IconButton(onClick = onSwitchCamera,"))
        assertTrue(switch.contains(".size(48.dp)"))
        assertTrue(switch.contains("semanticLabel = \"Switch camera\""))
    }
    @Test fun missingSessionCloseUsesTextButtonNotClickableText() {
        val close = source().substringAfter("private fun MissingCall")
        assertTrue(close.contains("TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp))"))
        assertFalse(close.contains("modifier = Modifier.clickable { onBack() }"))
    }
}

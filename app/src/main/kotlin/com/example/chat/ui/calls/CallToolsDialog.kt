package com.example.chat.ui.calls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.theme.LocalAppColors

/** Reactions during a call. Hold is its own control on the call screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CallToolsDialog(onReaction: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalAppColors.current
    ChatyConfirmationDialog(
        onDismissRequest = onDismiss,
        title = { Text("Send a reaction", color = colors.foreground) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDC4F", "\uD83C\uDF89", "\uD83D\uDC4B").forEach { emoji ->
                        TextButton(onClick = { onReaction(emoji) }, modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp)) { Text(emoji, fontSize = 26.sp) }
                    }
                }
                Text("It shows for a few seconds. If their app cannot receive reactions, only you see it.", color = colors.foregroundSecondary, fontSize = 14.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close", color = colors.primary) }
        },
    )
}

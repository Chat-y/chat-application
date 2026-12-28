package com.example.chat.ui.chats.detail

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.kit.ChatyDropdownMenuItem

/** Separate centered single-tap presentation. Capability ownership stays with the screen. */
data class MessageMoreOption(val label: String, val enabled: Boolean, val onClick: () -> Unit)

@Composable
fun MessageMoreOptionsDialog(options: List<MessageMoreOption>, onDismiss: () -> Unit) {
    // Only as wide as its longest row (owner, 2026-12-25), centred, with the icons from the chosen icon pack.
    val colors = com.example.chat.ui.theme.LocalAppColors.current
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(24.dp)
                .width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                .widthIn(min = 200.dp, max = 320.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)) // 10 px corners (owner, 2026-12-25)
                .background(com.example.chat.ui.kit.chatyTileColor())
                .padding(6.dp)
                .semantics { paneTitle = "Message actions" },
        ) {
            Text("More options", color = colors.foregroundSecondary, fontSize = 13.sp,
                modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 4.dp))
            options.forEach { option ->
                ChatyDropdownMenuItem(
                    text = { Text(option.label) },
                    leadingIcon = { com.example.chat.ui.icons.ChatyIcon(messageOptionIconId(option.label), semanticLabel = null, modifier = Modifier.size(20.dp)) },
                    enabled = option.enabled,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onDismiss(); option.onClick() },
                )
            }
        }
    }
}

private fun messageOptionIconId(label: String): com.example.chat.ui.icons.ChatyIconId = when (label) {
    "Modify Chat" -> com.example.chat.ui.icons.ChatyIconId.edit
    "Copy" -> com.example.chat.ui.icons.ChatyIconId.copy
    "Copy Selection" -> com.example.chat.ui.icons.ChatyIconId.selectAll
    "Translate", "Change Translator Language" -> com.example.chat.ui.icons.ChatyIconId.translate
    "interaction", "Double Tap Reaction" -> com.example.chat.ui.icons.ChatyIconId.emoji
    "Image quote" -> com.example.chat.ui.icons.ChatyIconId.quote
    "Share" -> com.example.chat.ui.icons.ChatyIconId.share
    "Star", "Unstar", "Starred messages" -> com.example.chat.ui.icons.ChatyIconId.star
    "Notify When Message Read" -> com.example.chat.ui.icons.ChatyIconId.notifications
    else -> com.example.chat.ui.icons.ChatyIconId.info
}

private fun messageOptionIcon(label: String): ImageVector = when (label) {
    "Modify Chat" -> Icons.Outlined.Edit
    "Copy" -> Icons.Outlined.ContentCopy
    "Copy Selection" -> Icons.Outlined.SelectAll
    "Translate", "Change Translator Language" -> Icons.Outlined.Translate
    "interaction" -> Icons.Outlined.EmojiEmotions
    "Double Tap Reaction" -> Icons.Outlined.EmojiEmotions
    "Image quote" -> Icons.Outlined.FormatQuote
    "Share" -> Icons.Outlined.Share
    "Star", "Unstar", "Starred messages" -> Icons.Outlined.StarOutline
    "Notify When Message Read" -> Icons.Outlined.Notifications
    else -> Icons.Outlined.Info
}

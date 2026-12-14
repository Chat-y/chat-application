package com.example.chat.ui.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.theme.ThemeConfig

/** CHATY-003: the multi-select bar, lifted out of ChatDetailScreen.kt unchanged. Three composables
 *  that draw the "N selected" header and its action row; they touch the theme and their callbacks
 *  and nothing else, which is what made them the one responsibility that comes out cleanly. The
 *  bodies are verbatim, including their fully qualified icon and action references, so the move
 *  cannot change what is drawn. */
@Composable
internal fun SelectionHeader(theme: ThemeConfig, count: Int, onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color(theme.surfaceColor)).focusGroup(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close, semanticLabel = "Cancel selection", color = Color(theme.primaryTextColor))
        }
        Text("$count selected", modifier = Modifier.semantics { stateDescription = "$count selected messages" }, color = Color(theme.primaryTextColor), fontWeight = FontWeight.W700, fontSize = 16.sp)
    }
}

@Composable
internal fun SelectionActions(
    theme: ThemeConfig,
    selectedCount: Int,
    actions: Set<com.example.chat.ui.chats.detail.SelectionAction>,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onStar: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(Modifier.background(Color(theme.surfaceColor), RoundedCornerShape(14.dp))
        .horizontalScroll(rememberScrollState()).focusGroup().padding(vertical = 4.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically) {
        if (com.example.chat.ui.chats.detail.SelectionAction.forward in actions) SelectionActionButton(theme, "Forward", "Forward $selectedCount selected messages", onForward) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.forward, semanticLabel = null, color = Color(theme.primaryTextColor))
        }
        if (com.example.chat.ui.chats.detail.SelectionAction.copy in actions) SelectionActionButton(theme, "Copy", "Copy $selectedCount selected messages", onCopy) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.copy, semanticLabel = null, color = Color(theme.primaryTextColor))
        }
        if (com.example.chat.ui.chats.detail.SelectionAction.delete in actions) SelectionActionButton(theme, "Delete", "Delete $selectedCount selected messages", onDelete) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.deleteOutline, semanticLabel = null, color = Color(theme.primaryTextColor))
        }
        if (com.example.chat.ui.chats.detail.SelectionAction.star in actions) SelectionActionButton(theme, "Star", "Star $selectedCount selected messages", onStar) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.star, semanticLabel = null, color = Color(theme.primaryTextColor))
        }
    }
}

@Composable
internal fun SelectionActionButton(theme: ThemeConfig, label: String, actionLabel: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
        .semantics(mergeDescendants = true) { contentDescription = actionLabel }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            icon()
            Text(label, color = Color(theme.primaryTextColor), fontSize = 11.sp)
        }
    }
}

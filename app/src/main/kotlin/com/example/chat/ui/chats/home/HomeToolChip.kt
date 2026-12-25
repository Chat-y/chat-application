package com.example.chat.ui.chats.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalThemeConfig

/** A small icon-and-word chip for list tools under the filters (hide pinned, privacy curtain), in place of bare blue links. */
@Composable
fun HomeToolChip(icon: ChatyIconId, label: String, active: Boolean, onClick: () -> Unit) {
    val theme = LocalThemeConfig.current
    val accent = Color(theme.accentColor)
    val fg = Color(theme.secondaryTextColor)
    val fill by animateColorAsState(if (active) accent.copy(alpha = .16f) else Color(theme.primaryTextColor).copy(alpha = .05f), label = "toolFill")
    Row(Modifier.heightIn(min = 44.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.height(30.dp).clip(RoundedCornerShape(15.dp)).background(fill).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ChatyIcon(icon, size = 15.dp, semanticLabel = null, color = if (active) accent else fg)
            Spacer(Modifier.width(6.dp))
            Text(label, color = if (active) accent else fg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

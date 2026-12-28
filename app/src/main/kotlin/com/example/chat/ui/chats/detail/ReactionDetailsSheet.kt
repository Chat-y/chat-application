package com.example.chat.ui.chats.detail

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.domain.models.MessageReaction
import com.example.chat.ui.theme.LocalAppColors

/**
 * Who reacted to a message, and with what: an All tab, then one tab per emoji with its count, then the people.
 * Your own reaction says "Tap to remove".
 */
@Composable
fun ReactionDetailsSheet(
    reactions: List<MessageReaction>,
    currentUserId: String?,
    nameFor: (String) -> String,
    initialEmoji: String? = null,
    onRemoveMine: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    var tab by remember { mutableStateOf(initialEmoji) }
    val total = reactions.sumOf { it.userIds.size }
    val rows = reactions.filter { tab == null || it.emoji == tab }.flatMap { r -> r.userIds.map { id -> id to r.emoji } }
        .sortedBy { (id, _) -> if (id == currentUserId) "" else nameFor(id).lowercase() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(colors.surfaceElevated)
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {}
                .navigationBarsPadding().padding(bottom = 8.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(colors.foreground.copy(alpha = 0.2f)))
                Text(if (total == 1) "1 reaction" else "$total reactions", Modifier.padding(start = 20.dp, top = 14.dp, bottom = 10.dp).semantics { heading() },
                    color = colors.foreground, fontSize = 17.sp, fontWeight = FontWeight.W700)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable fun chip(key: String?, label: String) {
                        val on = tab == key
                        // Owner, 2026-12-25: the picked chip read as a dark grey block. Now a light accent tint with an accent
                        // outline and accent text; the others are plain. Previous: solid primary fill with onPrimary text.
                        Text(label, color = if (on) colors.primary else colors.foreground, fontSize = 14.sp, fontWeight = if (on) FontWeight.W700 else FontWeight.W500,
                            modifier = Modifier.height(36.dp).clip(CircleShape).background(if (on) colors.primary.copy(alpha = 0.14f) else colors.foreground.copy(alpha = 0.05f))
                                .border(1.dp, if (on) colors.primary.copy(alpha = 0.55f) else colors.foreground.copy(alpha = 0.08f), CircleShape)
                                .clickable(role = Role.Tab) { tab = key }.semantics { selected = on }.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                    chip(null, "All $total")
                    reactions.forEach { r -> chip(r.emoji, "${r.emoji} ${r.userIds.size}") }
                }
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(rows, key = { (id, emoji) -> "$id:$emoji" }) { (id, emoji) ->
                        val mine = id == currentUserId
                        Row(Modifier.fillMaxWidth().then(if (mine) Modifier.clickable { onRemoveMine(emoji) } else Modifier)
                            .padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            val name = if (mine) "You" else nameFor(id)
                            // Their photo when known (owner, 2026-12-25). Previous: an initial only.
                            val person = com.example.chat.ServiceLocator.apiBackend.users.firstOrNull { it.id == id }
                            val photo = if (mine) com.example.chat.ServiceLocator.apiBackend.currentUser?.avatarUrl else person?.avatarUrl
                            com.example.chat.ui.chats.home.HomeAvatar(initials = name.take(1).uppercase(), color = colors.primary.copy(alpha = 0.6f),
                                size = 40f, shape = "circle", url = photo)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(name, color = colors.foreground, fontSize = 15.sp, fontWeight = FontWeight.W600)
                                if (mine) Text("Tap to remove", color = colors.foregroundSecondary, fontSize = 12.sp)
                            }
                            Text(emoji, fontSize = 22.sp)
                        }
                    }
                }
            }
        }
    }
}

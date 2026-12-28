package com.example.chat.ui.chats.detail

import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.domain.models.ChatMessage
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * One message and every reply that quotes it, gathered in one place, so a conversation that branched
 * reads in order. The original sits on top, the replies follow in the order they were sent. The X at
 * the top right goes back to the chat; Reply under the original answers it again.
 */
/** Every message linked to [anchorId] by replies: up to the first message of the chain, then every reply to any of them. */
fun replyChain(messages: List<ChatMessage>, anchorId: String): List<ChatMessage> {
    val byId = messages.associateBy { it.id }
    var top = byId[anchorId] ?: return emptyList()
    val seen = mutableSetOf(top.id)
    while (true) { val up = top.replyToMessageId?.let { byId[it] } ?: break; if (!seen.add(up.id)) break; top = up }
    val chain = linkedSetOf(top.id)
    var grew = true
    while (grew) {
        grew = false
        for (m in messages) if (m.id !in chain && m.replyToMessageId != null && m.replyToMessageId in chain) { chain.add(m.id); grew = true }
    }
    return messages.filter { it.id in chain }.sortedBy { it.createdAt }
}

/**
 * A conversation gathered in one place: the first message, then every reply in that chain, in the order sent,
 * resting at the bottom over the chat, which is blurred and dimmed behind. The tapped reply is highlighted.
 * Tapping a message there jumps to it in the chat; Reply answers the first message.
 */
@Composable
fun ReplyThreadView(
    root: ChatMessage,
    replies: List<ChatMessage>,
    currentUserId: String,
    senderName: (String) -> String,
    onReply: (ChatMessage) -> Unit,
    onClose: () -> Unit,
    focusId: String? = null,
    onJump: ((String) -> Unit)? = null,
    // Reply right here (owner, 2026-12-25). Null keeps only the Reply button, which hands off to the main box.
    onSendReply: ((String, ChatMessage) -> Unit)? = null,
) {
    val colors = LocalAppColors.current
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())
    val all = remember(root, replies) { listOf(root) + replies }
    val hostBars = com.example.chat.ui.kit.rememberHostSystemBars()
    // Owner, 2026-12-28: the gathered conversation sat in its own window, which on some phones was not blurred and
    // let its reply box slip under the navigation bar, so the chat's own box showed through instead. It now draws
    // over the chat inside the same screen: the chat behind is blurred by the chat screen, a solid layer covers it,
    // and the reply box sits above the keyboard and the navigation bar like the chat's own.
    // Previous: Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false,
    // decorFitsSystemWindows = false)) with FLAG_BLUR_BEHIND and a 0.5 dim.
    androidx.activity.compose.BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().zIndex(20f)) {
        var shown by remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
        val reveal by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f,
            androidx.compose.animation.core.spring(0.8f, 380f), label = "replyGather")
        Box(Modifier.fillMaxSize().background(colors.background.copy(alpha = (if (android.os.Build.VERSION.SDK_INT >= 31) 0.62f else 0.94f) * reveal))
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, onClick = onClose)) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Conversation", Modifier.semantics { heading() }, color = colors.foreground, fontSize = 18.sp, fontWeight = FontWeight.W800)
                        Text(if (all.size == 2) "2 messages" else "${all.size} messages", color = colors.foregroundSecondary, fontSize = 12.sp)
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(colors.foreground.copy(alpha = 0.1f)).clickable(role = Role.Button, onClick = onClose)
                            .semantics { contentDescription = "Close conversation" },
                        contentAlignment = Alignment.Center,
                    ) { ChatyIcon(ChatyIconId.close, size = 22.dp, color = colors.foreground) }
                }
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                androidx.compose.runtime.LaunchedEffect(all.size) { if (all.isNotEmpty()) listState.scrollToItem(all.lastIndex) }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
                    itemsIndexed(all, key = { _, m -> m.id }) { i, m ->
                        val mine = m.senderId == currentUserId
                        val focused = m.id == focusId
                        val quoted = m.replyToMessageId?.let { q -> all.firstOrNull { it.id == q } }
                        // Each bubble rises into place a moment after the one before it.
                        val rise = ((reveal - i * 0.04f) / 0.7f).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxWidth().graphicsLayer { alpha = rise; translationY = (1f - rise) * 40.dp.toPx() },
                            contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                            val shape = RoundedCornerShape(LocalChatyForm.current.bubbleOuter)
                            Column(
                                // Same widest bubble as the chat (about four fifths of the screen). Previous: widthIn(max = 320.dp).
                                Modifier.widthIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.8f).dp).clip(shape)
                                    .background(if (mine) colors.primary.copy(alpha = if (focused) 0.42f else 0.26f).compositeOver(colors.surface) else colors.surface)
                                    .then(if (focused) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                                    .clickable(enabled = onJump != null) { onJump?.invoke(m.id) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                if (!mine) Text(senderName(m.senderId), color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.W700)
                                // The quoted message, drawn like the quote inside a chat bubble: a bar, who wrote it, and the text.
                                if (quoted != null && i > 0) Row(Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(8.dp))
                                    .background(colors.foreground.copy(alpha = 0.07f)).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                                    Box(Modifier.width(3.dp).fillMaxHeight().background(colors.primary))
                                    Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                        Text(if (quoted.senderId == currentUserId) "You" else senderName(quoted.senderId),
                                            color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.W700, maxLines = 1)
                                        Text(quoted.text.ifBlank { quoted.attachment?.name ?: "Message" }, color = colors.foregroundSecondary,
                                            fontSize = 12.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    }
                                }
                                Text(m.text.ifBlank { m.attachment?.name ?: "Message" }, color = colors.foreground, fontSize = 15.sp)
                                // Time with the ticks for your own messages, as in the chat (owner, 2026-12-28).
                                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                                    Text(time.format(m.createdAt), color = colors.foregroundSecondary, fontSize = 11.sp)
                                    if (mine) {
                                        val theme = com.example.chat.ui.theme.LocalThemeConfig.current
                                        Spacer(Modifier.width(4.dp))
                                        DeliveryStatusIcon(style = theme.deliveryTickStyle, state = m.deliveryState,
                                            unreadColor = colors.foregroundSecondary, readColor = Color(theme.successColor), size = 15.dp)
                                    }
                                }
                            }
                        }
                    }
                }
                if (onSendReply != null) {
                    // A reply box under the conversation: what you send answers the latest message here.
                    var draft by remember { androidx.compose.runtime.mutableStateOf("") }
                    val target = all.firstOrNull { it.id == focusId } ?: all.last()
                    Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 12.dp, vertical = 10.dp)
                        .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {}) {
                        Text("Replying to " + (if (target.senderId == currentUserId) "yourself" else senderName(target.senderId)),
                            color = colors.foregroundSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 14.dp, bottom = 6.dp))
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(colors.surface).padding(start = 16.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.foundation.text.BasicTextField(
                                value = draft, onValueChange = { draft = it },
                                textStyle = androidx.compose.ui.text.TextStyle(color = colors.foreground, fontSize = 15.sp),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.primary),
                                modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                                decorationBox = { inner -> Box { if (draft.isEmpty()) Text("Reply", color = colors.foregroundSecondary, fontSize = 15.sp); inner() } },
                            )
                            Box(Modifier.size(42.dp).clip(CircleShape).background(if (draft.isBlank()) colors.primary.copy(alpha = 0.35f) else colors.primary)
                                .clickable(enabled = draft.isNotBlank(), role = Role.Button) { val text = draft.trim(); draft = ""; onSendReply(text, target) }
                                .semantics { contentDescription = "Send reply" }, contentAlignment = Alignment.Center) {
                                ChatyIcon(ChatyIconId.send, size = 20.dp, color = colors.onPrimary)
                            }
                        }
                    }
                } else Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.End) {
                    Row(
                        Modifier.clip(CircleShape).background(colors.primary).clickable(role = Role.Button) { onReply(all.last()) }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChatyIcon(ChatyIconId.reply, size = 18.dp, color = colors.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Reply", color = colors.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.W700)
                    }
                }
            }
        }
    }
}

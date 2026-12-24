package com.example.chat.ui.chats.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.domain.models.ChatMessage
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyPredictiveBackHandler
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.chatyRiseIn
import com.example.chat.ui.kit.chatySinkOut
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.spec

/** Whether the panel belongs to a reply being written or to a quote the reader opened. */
enum class ReplyContextMode { Replying, Reading }

/**
 * Hosts the panel above the composer: it rises from the composer's edge and sinks back into it.
 * Back collapses the branch, then closes the panel. Cancelling a reply keeps the typed draft.
 */
@Composable
fun ReplyContextSlot(
    context: ReplyContext?,
    mode: ReplyContextMode,
    theme: ThemeConfig,
    resolveSenderName: (String) -> String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpenMessage: (String) -> Unit,
    onReturn: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val reduceMotion = rememberChatyReduceMotion()
    // The leaving panel keeps its layout for one exit, but not a message that was just withdrawn.
    val shown = remember { mutableStateOf<Pair<ReplyContext, ReplyContextMode>?>(null) }
    SideEffect { if (context != null) shown.value = context to mode }
    AnimatedVisibility(
        visible = context != null,
        enter = chatyRiseIn(reduceMotion),
        exit = chatySinkOut(reduceMotion),
    ) {
        val current = context?.let { it to mode } ?: shown.value ?: return@AnimatedVisibility
        ReplyContextPanel(
            context = current.first, mode = current.second, theme = theme, resolveSenderName = resolveSenderName,
            expanded = expanded, onExpandedChange = onExpandedChange, onOpenMessage = onOpenMessage,
            onReturn = onReturn, onClose = onClose,
        )
    }
    // No page transform: this Back belongs to the panel, not to the conversation behind it.
    ChatyPredictiveBackHandler(
        enabled = context != null,
        presentation = null,
    ) { if (expanded) onExpandedChange(false) else onClose() }
}

/**
 * The messages a reply is linked to, directly above the composer. The full timeline stays where it
 * is. Rows only navigate; choosing a target, sending and cancelling remain with the caller.
 */
@Composable
fun ReplyContextPanel(
    context: ReplyContext,
    mode: ReplyContextMode,
    theme: ThemeConfig,
    resolveSenderName: (String) -> String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpenMessage: (String) -> Unit,
    onReturn: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val reduceMotion = rememberChatyReduceMotion()
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val keyboardOpen by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val usableHeight = if (keyboardOpen) screenHeight * 0.58f else screenHeight.toFloat()
    // Large type or a short window keeps the target and an explicit path to the rest.
    val limit = if (density.fontScale >= 1.5f || usableHeight < 380f) 1 else ReplyContextPolicy.COMPACT_LIMIT
    val target = context.target
    val hidden = context.hiddenCount(limit)
    val accent = Color(theme.accentColor)
    val primary = Color(theme.primaryTextColor)
    val secondary = Color(theme.secondaryTextColor)

    if (target != null && !expanded && context.ancestors.isEmpty() && onReturn == null && hidden == 0) {
        ReplyChip(target, mode, theme, resolveSenderName(target.senderId), { onOpenMessage(target.id) }, onClose)
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(theme.cardColor))
            .then(if (reduceMotion) Modifier else Modifier.animateContentSize(ChatySprings.expand.spec()))
            .padding(start = 16.dp, end = 4.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChatyIcon(ChatyIconId.reply, semanticLabel = null, color = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                when {
                    target == null -> "Message unavailable"
                    mode == ReplyContextMode.Replying -> "Replying to ${resolveSenderName(target.senderId)}"
                    else -> "In reply to"
                },
                color = accent, fontSize = 12.sp, fontWeight = FontWeight.W700,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (onReturn != null) {
                ChatyTextButton(label = "Go back", onClick = onReturn, modifier = Modifier.heightIn(min = 48.dp))
            }
            if (target != null && (hidden > 0 || expanded)) {
                ChatyTextButton(
                    label = if (expanded) "Show less" else "View related · $hidden",
                    onClick = { onExpandedChange(!expanded) },
                    modifier = Modifier.heightIn(min = 48.dp)
                        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                ChatyIcon(ChatyIconId.close,
                    semanticLabel = if (mode == ReplyContextMode.Replying) "Cancel reply" else "Close replied message",
                    color = primary, modifier = Modifier.size(18.dp))
            }
        }
        if (target == null) {
            Text(
                if (mode == ReplyContextMode.Replying)
                    "It was removed or can't be quoted. Your draft is kept. Cancel the reply to send it as a normal message."
                else "It was removed or isn't in the loaded history.",
                color = secondary, fontSize = 13.sp, lineHeight = 18.sp,
                modifier = Modifier.padding(start = 27.dp, end = 12.dp, bottom = 4.dp),
            )
            return@Column
        }
        val branch = if (expanded) context.ancestors + target else context.compact(limit)
        val showsBoundary = context.hasMissingAncestor && (expanded || branch.size == context.ancestors.size + 1)
        Column(
            if (expanded) Modifier.heightIn(max = (usableHeight * 0.4f).coerceIn(140f, 300f).dp).verticalScroll(rememberScrollState())
            else Modifier,
        ) {
            if (showsBoundary) {
                Text("Earlier message unavailable", color = secondary, fontSize = 12.sp,
                    modifier = Modifier.padding(start = 27.dp, top = 2.dp, bottom = 2.dp))
            }
            branch.forEachIndexed { index, message ->
                BranchRow(
                    message = message, sender = resolveSenderName(message.senderId), theme = theme,
                    isTarget = message.id == target.id, expanded = expanded,
                    joinsAbove = index > 0 || showsBoundary, joinsBelow = index < branch.lastIndex,
                    indented = false, onOpen = { onOpenMessage(message.id) },
                )
            }
            if (expanded && context.related.isNotEmpty()) {
                Text("Also linked", color = secondary, fontSize = 12.sp, fontWeight = FontWeight.W600,
                    modifier = Modifier.padding(start = 27.dp, top = 10.dp, bottom = 2.dp))
                context.related.forEach { message ->
                    BranchRow(
                        message = message, sender = resolveSenderName(message.senderId), theme = theme,
                        isTarget = false, expanded = true, joinsAbove = false, joinsBelow = false,
                        indented = true, onOpen = { onOpenMessage(message.id) },
                    )
                }
            }
        }
    }
}

/** One line of context sitting on the composer: who is being answered, their words, and a way out. */
@Composable
private fun ReplyChip(
    target: ChatMessage, mode: ReplyContextMode, theme: ThemeConfig, sender: String,
    onOpen: () -> Unit, onClose: () -> Unit,
) {
    val accent = Color(theme.accentColor)
    val excerpt = ReplyContextPolicy.excerpt(target)
    Row(
        Modifier.fillMaxWidth().background(Color(theme.surfaceColor)).padding(start = 12.dp, end = 12.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(accent.copy(alpha = if (theme.isDark) 0.16f else 0.10f))
                .clickable(role = Role.Button, onClickLabel = "Show in chat", onClick = onOpen)
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = (if (mode == ReplyContextMode.Replying) "Replying to $sender: " else "$sender: ") + excerpt
                }
                .heightIn(min = 52.dp)
                .padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChatyIcon(ChatyIconId.reply, semanticLabel = null, color = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
                Text(if (mode == ReplyContextMode.Replying) "Reply to $sender" else sender, color = accent, fontSize = 12.5.sp,
                    lineHeight = 16.sp, fontWeight = FontWeight.W700, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(excerpt, color = Color(theme.primaryTextColor), fontSize = 14.sp, lineHeight = 18.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                ChatyIcon(ChatyIconId.close,
                    semanticLabel = if (mode == ReplyContextMode.Replying) "Cancel reply" else "Close replied message",
                    color = Color(theme.primaryTextColor), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun BranchRow(
    message: ChatMessage,
    sender: String,
    theme: ThemeConfig,
    isTarget: Boolean,
    expanded: Boolean,
    joinsAbove: Boolean,
    joinsBelow: Boolean,
    indented: Boolean,
    onOpen: () -> Unit,
) {
    val accent = Color(theme.accentColor)
    val guide = accent.copy(alpha = 0.45f)
    val excerpt = ReplyContextPolicy.excerpt(message)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = if (indented) 12.dp else 0.dp, end = 12.dp)
            .drawBehind {
                // One vertical guide; the node marks which message is being answered.
                val x = if (layoutDirection == LayoutDirection.Ltr) 9.dp.toPx() else size.width - 9.dp.toPx()
                val y = size.height / 2f
                val stroke = 2.dp.toPx()
                if (joinsAbove) drawLine(guide, Offset(x, 0f), Offset(x, y), stroke, StrokeCap.Round)
                if (joinsBelow) drawLine(guide, Offset(x, y), Offset(x, size.height), stroke, StrokeCap.Round)
                drawCircle(if (isTarget) accent else guide, if (isTarget) 5.dp.toPx() else 3.dp.toPx(), Offset(x, y))
            }
            .padding(start = 22.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isTarget) accent.copy(alpha = if (theme.isDark) 0.18f else 0.10f) else Color.Transparent)
            // Compact ancestors are shorter than a touch target, so they read as context only.
            .then(if (expanded || isTarget) Modifier.clickable(role = Role.Button, onClickLabel = "Show in chat", onClick = onOpen)
                else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = (if (isTarget) "Replying to, " else "") + "$sender: $excerpt"
            }
            .heightIn(min = if (expanded || isTarget) 48.dp else 32.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(sender, color = if (isTarget) accent else Color(theme.secondaryTextColor), fontSize = 12.sp,
                fontWeight = FontWeight.W600, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(excerpt, color = Color(theme.primaryTextColor), fontSize = 13.5.sp, lineHeight = 18.sp,
                maxLines = if (isTarget || expanded) 2 else 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

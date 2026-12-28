package com.example.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.chat.data.services.ChatyEventNotification
import com.example.chat.domain.notifications.ContactToastStyle
import com.example.chat.ui.theme.LocalAppColors

/** One geometry definition for the compact presence presentation, independent of event policy. */
internal object PresenceToastMetrics {
    const val MAX_WIDTH_DP = 260 // 2026-12-28: tighter pill. Earlier: 300. Previous: 360. A compact pill, like the settings preview (owner, 2026-12-25).
    const val HORIZONTAL_PADDING_DP = 10
    const val VERTICAL_PADDING_DP = 6
    const val AVATAR_TEXT_GAP_DP = 8
    const val MIN_HEIGHT_DP = 44
}

/** Uses the existing event title/status. Never generates a presence event or changes its permission. */
@Composable
internal fun PresenceToastPill(
    event: ChatyEventNotification,
    style: ContactToastStyle,
    avatarSize: Dp,
    background: Color,
    foreground: Color,
    corner: Dp,
    elevation: Dp,
    showAvatar: Boolean,
    showName: Boolean,
    showPreview: Boolean,
) {
    val colors = LocalAppColors.current
    // Owner, 2026-12-28: a compact pill at the top like the reference they sent, in Chaty's own soft colours rather
    // than the accent blue: a green glow for online, warm amber for typing, over the theme's raised surface, and the
    // width grows smoothly with the name. Previous: theme surface with a plain border and the accent avatar tint.
    val typingEvent = event.icon == com.example.chat.data.realtime.EventNotificationIcon.keyboardAlt
    val status = if (typingEvent) Color(0xFFF5A524) else Color(0xFF2FBF71)
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.widthIn(max = PresenceToastMetrics.MAX_WIDTH_DP.dp)
            .animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 380f))
            .heightIn(min = PresenceToastMetrics.MIN_HEIGHT_DP.dp)
            .shadow(elevation, shape, ambientColor = status.copy(alpha = 0.35f), spotColor = status.copy(alpha = 0.35f))
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(
                status.copy(alpha = 0.22f).compositeOver(background), background)), shape)
            .border(1.dp, status.copy(alpha = 0.55f), shape)
            .padding(horizontal = PresenceToastMetrics.HORIZONTAL_PADDING_DP.dp,
                vertical = PresenceToastMetrics.VERTICAL_PADDING_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showAvatar && style.showAvatar) {
            // Directory lookup only; no new profile retrieval or changed presence audience.
            val profile = event.userId?.let { id -> com.example.chat.ServiceLocator.apiBackend.users.firstOrNull { it.id == id } }
            val initials = event.avatarInitials?.takeIf { it.isNotBlank() } ?: profile?.avatarInitials ?: "?"
            // The letters tile takes the status colour, not the accent blue.
            val tint = status.copy(alpha = 0.85f).compositeOver(background)
            val fallback: @Composable () -> Unit = {
                Box(Modifier.fillMaxSize().background(tint), contentAlignment = Alignment.Center) {
                    Text(initials, color = colors.onAccent, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val pixels = with(LocalDensity.current) { avatarSize.roundToPx().coerceAtLeast(1) }
            Box(Modifier.size(avatarSize).border(2.dp, status, CircleShape).padding(2.dp).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
                com.example.chat.ui.theme.ChatyAsyncImage(
                    profile?.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(),
                    placeholder = fallback, error = fallback,
                    requestSize = coil.size.Size(pixels, pixels),
                )
            }
            Spacer(Modifier.width(PresenceToastMetrics.AVATAR_TEXT_GAP_DP.dp))
        }
        // Respect the existing sender-name / preview switches without leaking a hidden title.
        val label = when {
            showName -> event.title
            showPreview -> event.body
            else -> "Chaty"
        }
        // Owner, 2026-12-25: one line, exactly like the settings preview: "Aarav Online" or "Aarav Typing…".
        // Previous: the name only (and briefly a two-line name and status).
        val typing = event.icon == com.example.chat.data.realtime.EventNotificationIcon.keyboardAlt
        val online = event.icon == com.example.chat.data.realtime.EventNotificationIcon.onlinePrediction
        val line = if (showName && (typing || online)) {
            val name = event.title.removeSuffix(" is typing").removeSuffix(" is online")
            if (typing) "$name Typing…" else "$name Online"
        } else label
        Text(line, modifier = Modifier.weight(1f, fill = false), color = foreground, style = MaterialTheme.typography.bodyMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.W600, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        if (typingEvent) ToastTypingDots(status)
        else Box(Modifier.size(8.dp).clip(CircleShape).background(status))
        Spacer(Modifier.width(4.dp))
    }
}


/** Three dots that rise in turn, for "typing". Still when animations are off. */
@Composable
internal fun ToastTypingDots(color: Color) {
    val still = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "toastTyping")
    val phase by t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(if (still) 600_000 else 1100,
        easing = androidx.compose.animation.core.LinearEasing)), label = "toastTypingT")
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.5.dp), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(10.dp)) {
        repeat(3) { i ->
            val local = ((phase - i * 0.18f) % 1f + 1f) % 1f
            val lift = if (still) 0f else kotlin.math.sin((local * 2f * Math.PI).toFloat()).coerceAtLeast(0f)
            Box(Modifier.size(4.dp).graphicsLayer { translationY = -lift * 3.dp.toPx(); alpha = 0.45f + 0.55f * lift }.clip(CircleShape).background(color))
        }
    }
}


/** The kind colour of an in-app alert: green for messages, violet for calls and voice, teal for media, the preset otherwise. */
internal fun messageToastAccent(event: ChatyEventNotification, preset: Color): Color = when (event.icon) {
    com.example.chat.data.realtime.EventNotificationIcon.chatBubble,
    com.example.chat.data.realtime.EventNotificationIcon.notifications -> Color(0xFF2FBF71)
    com.example.chat.data.realtime.EventNotificationIcon.mic,
    com.example.chat.data.realtime.EventNotificationIcon.micNone -> Color(0xFF8B6CFF)
    com.example.chat.data.realtime.EventNotificationIcon.image,
    com.example.chat.data.realtime.EventNotificationIcon.videocam,
    com.example.chat.data.realtime.EventNotificationIcon.attachFile -> Color(0xFF1FB5C9)
    else -> preset
}

/**
 * The alert that shows on any screen when something arrives (owner, 2026-12-28, after the GB WhatsApp recording):
 * the same family as the presence pill, so every alert looks alike. It appears as a small pill and widens into the
 * card on a spring, then the words fade in, so it never just pops. A new alert from the same person reshapes the
 * card smoothly instead of swapping it. Previous: a plain theme card with a grey border.
 */
@Composable
internal fun MessageToastCard(
    event: ChatyEventNotification,
    title: String,
    body: String?,
    background: Color,
    titleTint: Color,
    bodyTint: Color,
    accent: Color,
    avatarSize: Dp,
    elevation: Dp,
    showAvatar: Boolean,
    icon: com.example.chat.ui.icons.ChatyIconId,
) {
    val colors = LocalAppColors.current
    val reduce = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val grow = androidx.compose.runtime.remember(event.id) { androidx.compose.animation.core.Animatable(if (reduce) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(event.id) {
        grow.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.74f, stiffness = 260f))
    }
    val shape = RoundedCornerShape(26.dp)
    val pillWidth = avatarSize + 24.dp
    androidx.compose.ui.layout.Layout(
        content = {
            Row(
                Modifier.graphicsLayer { alpha = ((grow.value - 0.3f) / 0.6f).coerceIn(0f, 1f) }
                    .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val profile = event.userId?.let { id -> com.example.chat.ServiceLocator.apiBackend.users.firstOrNull { it.id == id } }
                val initials = event.avatarInitials?.takeIf { it.isNotBlank() } ?: profile?.avatarInitials
                if (showAvatar && (initials != null || profile?.avatarUrl != null)) {
                    val tint = accent.copy(alpha = 0.85f).compositeOver(background)
                    val fallback: @Composable () -> Unit = {
                        Box(Modifier.fillMaxSize().background(tint), contentAlignment = Alignment.Center) {
                            Text(initials ?: "?", color = colors.onAccent, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.W700, maxLines = 1)
                        }
                    }
                    val pixels = with(LocalDensity.current) { avatarSize.roundToPx().coerceAtLeast(1) }
                    Box(Modifier.size(avatarSize).border(2.dp, accent, CircleShape).padding(2.dp).clip(CircleShape).background(tint)) {
                        com.example.chat.ui.theme.ChatyAsyncImage(profile?.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(),
                            placeholder = fallback, error = fallback, requestSize = coil.size.Size(pixels, pixels))
                    }
                } else {
                    Box(Modifier.size(avatarSize).clip(CircleShape).background(accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        com.example.chat.ui.icons.ChatyIcon(icon, semanticLabel = null, color = accent, modifier = Modifier.size(avatarSize * 0.52f))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(title, color = titleTint, style = MaterialTheme.typography.bodyMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.W700, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!body.isNullOrBlank()) Text(body, color = bodyTint, style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
            }
        },
        modifier = Modifier.widthIn(max = 420.dp)
            .animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 380f))
            .shadow(elevation, shape, ambientColor = accent.copy(alpha = 0.32f), spotColor = accent.copy(alpha = 0.32f))
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(
                accent.copy(alpha = 0.20f).compositeOver(background), background, background)), shape)
            .border(1.dp, accent.copy(alpha = 0.45f), shape),
    ) { measurables, constraints ->
        val row = measurables.first().measure(constraints.copy(minWidth = 0))
        val narrow = pillWidth.roundToPx().coerceAtMost(row.width)
        val p = grow.value
        val w = (narrow + (row.width - narrow) * p).toInt().coerceIn(narrow, (row.width * 1.03f).toInt().coerceAtMost(constraints.maxWidth))
        layout(w, row.height) { row.place((w - row.width) / 2, 0) }
    }
}

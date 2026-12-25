package com.example.chat.ui.chats.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.VolumeOff
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import com.example.chat.ui.chats.detail.avatarFlightSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.navigation.ReferenceLayoutMetrics
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.core.theme.argbWithAlpha
import com.example.chat.domain.models.Conversation
import com.example.chat.domain.models.ConversationType
import com.example.chat.domain.models.DeliveryState
import com.example.chat.domain.models.HomePreferences
import androidx.compose.foundation.ExperimentalFoundationApi

/** Whether a row opens or closes its run, which decides the corners it rounds. */
data class ConversationTile(val first: Boolean, val last: Boolean)

/** Live presence snapshot for one (conversation, other-user) pair. Null from
 *  the provider means "no presence data" - the Dart screen renders exactly
 *  the same rows with an empty presence string then. */
data class HomePresence(
    val isOnline: Boolean = false,
    val isTyping: Boolean = false,
    val isRecording: Boolean = false,
    val lastSeenAt: java.time.Instant? = null,
)

internal fun conversationRowA11ySummary(
    displayTitle: String,
    subtitle: String,
    unreadCount: Int,
    isPinned: Boolean,
    isMuted: Boolean,
    locked: Boolean,
    selected: Boolean,
    focused: Boolean = false,
): String {
    val parts = mutableListOf(displayTitle)
    if (subtitle.isNotEmpty()) parts.add(subtitle)
    if (unreadCount == 1) parts.add("1 unread message")
    else if (unreadCount > 1) parts.add("$unreadCount unread messages")
    if (isPinned) parts.add("pinned")
    if (isMuted) parts.add("muted")
    if (locked) parts.add("locked")
    if (selected) parts.add("selected")
    // R2-22: spoken when the list owner moved keyboard focus to this row
    // (next-unread / arrow navigation); focus alone never opens the chat.
    if (focused) parts.add("focused")
    return parts.joinToString(", ")
}

/** Port of chats_home_screen.dart _conversationTile: density-scaled row with
 *  template/prefs-driven colors, presence + typing line, draft highlight,
 *  mention badge, delivery ticks for the user's own last message, selection
 *  overlay, online dot, mute/pin indicators, unread badge and hairline
 *  divider. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun ConversationRow(
    conversation: Conversation,
    theme: ThemeConfig,
    homePrefs: HomePreferences,
    chatList: ChatListTemplate,
    density: Double,
    isDark: Boolean,
    cardRows: Boolean,
    isTelegramRows: Boolean,
    displayTitle: String,
    presence: HomePresence?,
    currentUserId: String,
    lastOwnMessageState: DeliveryState?,
    selected: Boolean,
    // R2-22: set by the list owner while keyboard focus sits on this row
    // (next-unread and arrow navigation). Focus only marks the node for
    // assistive tech; it never opens the chat, selects it or marks it read.
    // The visible focus ring stays on the caller's modifier.
    focused: Boolean = false,
    locked: Boolean,
    elapsedTime: Boolean,
    gbOnlineChat: Boolean,
    gbOnlineDotChat: Boolean,
    gbModOnlineColor: Long?,
    gbModLastSeenColor: Long?,
    gbOnlineDotColor: Long?,
    gbHomeCounterBk: Long?,
    gbHomeCounterText: Long?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onPinAction:()->Unit = {},
    onMuteAction:()->Unit = {},
    onArchiveAction:()->Unit = {},
    // R2-26: accessibility-first entry point for a conversation metadata
    // preview (participant count, mute status), separate from selection -
    // long-press keeps selecting. Null (default) keeps today's action set;
    // the caller owns the sheet itself, its contents and any pointer
    // gesture, and passes null for locked rows.
    onPreviewAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    clockMinute: Long = System.currentTimeMillis()/60000,
    /** Place in a run of connected tiles. Null keeps the plain row of the other Home styles. */
    tile: ConversationTile? = null,
    /** Starts a call from the avatar preview, video when true. Null where the chat has no one to call. */
    onStartCall: ((Boolean) -> Unit)? = null,
) {
    val photoCard = androidx.compose.runtime.remember(conversation.id, locked, selected) {
        androidx.compose.runtime.mutableStateOf(false)
    }
    val avatarBounds = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val nameBounds = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    if (photoCard.value && !locked && !selected) {
        val actions = buildList {
            add(AvatarPreviewAction(com.example.chat.ui.icons.ChatyIconId.chats, "Message", onTap))
            if (onStartCall != null) {
                add(AvatarPreviewAction(com.example.chat.ui.icons.ChatyIconId.callAudio, "Call") { onStartCall(false) })
                add(AvatarPreviewAction(com.example.chat.ui.icons.ChatyIconId.callVideo, "Video") { onStartCall(true) })
            }
        }
        AvatarPreview(
            origin = avatarBounds.value, title = displayTitle,
            subtitle = if (conversation.type == ConversationType.direct) "" else "${conversation.participantIds.size} members",
            initials = conversation.avatarInitials ?: displayTitle.take(2).uppercase(),
            color = parseAvatarColorHex(conversation.avatarColorHex, Color(theme.accentColor)),
            url = conversation.avatarUrl, actions = actions, onClosed = { photoCard.value = false },
            onOpenInfo = {
                com.example.chat.ui.chats.detail.AvatarFlight.requestInfo(conversation.id)
                onTap()
            },
        )
    }
    val openChat = {
        com.example.chat.ui.chats.detail.AvatarFlight.depart(conversation.id, avatarBounds.value, nameBounds.value)
        onTap()
    }
    val displayNow = java.time.Instant.ofEpochMilli(clockMinute*60000)
    // R1-44: honour the system 12/24-hour clock preference for every clock
    // this row renders (timestamp, spoken summary, last-seen line). The
    // wave-1 formatter parameter defaults to null, which keeps the legacy
    // 12-hour output for any caller that has not been wired yet.
    val is24Hour = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
    val rowRadius = theme.cornerRadius.coerceIn(0.0, 24.0)
    val tileRadius = if (cardRows) (rowRadius + 2).coerceIn(0.0, 26.0) else rowRadius
    val referenceRows = chatList.referenceDefault && com.example.chat.core.preferences.HomePresentationPolicy.isDefault(homePrefs.homeStyle)
    val effectiveDensity = density * chatListDensityFactor(chatList.density)
    val textSizeScale = (homePrefs.screenTextSize / 17.0).coerceIn(0.7, 1.5)

    val otherId = conversation.participantIds.firstOrNull { it != currentUserId } ?: ""
    val online = conversation.type == ConversationType.direct &&
        otherId.isNotEmpty() &&
        presence?.isOnline == true &&
        !homePrefs.disableContactOnlineLastSeen &&
        gbOnlineChat
    val presenceText =
        if (conversation.type == ConversationType.direct && otherId.isNotEmpty() &&
            !homePrefs.disableContactOnlineLastSeen
        ) {
            when {
                presence?.isRecording == true -> "recording…"
                presence?.isTyping == true -> "typing…"
                presence?.isOnline == true -> "online"
                else -> HomeFormatters.formatLastSeen(presence?.lastSeenAt, now = displayNow, is24Hour = is24Hour)
            }
        } else {
            ""
        }

    // Color resolution: typed HomePreferences over legacy GB keys over theme.
    val contactNameColor = homePrefs.rowContactNameColor?.let { Color(it) } ?: Color(theme.primaryTextColor)
    val messageTextColor = homePrefs.rowTextColor?.let { Color(it) } ?: Color(theme.secondaryTextColor)
    val onlineColor = homePrefs.contactOnlineColor?.let { Color(it) }
        ?: gbModOnlineColor?.let { Color(it) }
        ?: Color(theme.successColor)
    val lastSeenColor = homePrefs.lastSeenColor?.let { Color(it) }
        ?: gbModLastSeenColor?.let { Color(it) }
        ?: Color(theme.secondaryTextColor)
    val onlineDotColor = homePrefs.onlineDotColor?.let { Color(it) }
        ?: gbOnlineDotColor?.let { Color(it) }
        ?: Color(theme.successColor)
    val unreadBgColor = homePrefs.unreadCounterColor?.let { Color(it) }
        ?: gbHomeCounterBk?.let { Color(it) }
        ?: Color(theme.accentColor)
    val unreadTextColor = homePrefs.unreadCounterTextColor?.let { Color(it) }
        ?: gbHomeCounterText?.let { Color(it) }
        ?: Color(theme.onAccentColor)

    val form = com.example.chat.ui.theme.LocalChatyForm.current
    val tileFill = Color(com.example.chat.ui.theme.chatyTileArgb(theme))
    val rowShape = if (tile != null) form.tileShape(tile.first, tile.last) else RoundedCornerShape(tileRadius.dp)
    val tileColor = when {
        tile != null -> androidx.compose.ui.graphics.lerp(tileFill, Color(theme.accentColor),
            if (selected) (if (isDark) 0.24f else 0.16f) else if (conversation.unreadCount > 0 && isDark) 0.09f else 0f)
        selected -> Color(argbWithAlpha(theme.accentColor, if (isDark) 0.16 else 0.10))
        cardRows -> Color(theme.cardColor)
        isTelegramRows -> Color(argbWithAlpha(theme.cardColor, if (isDark) 0.68 else 0.58))
        conversation.isPinned && !com.example.chat.core.preferences.HomePresentationPolicy.isDefault(homePrefs.homeStyle) -> Color(theme.cardColor)
        else -> Color.Transparent
    }

    // Previous oversized geometry retained: (if (referenceRows) 48f else 50f) * effectiveDensity.toFloat()
    val avatarSize = if (tile != null) 52f * effectiveDensity.toFloat() else (if (chatList.compactDefault) ReferenceLayoutMetrics.homeChatAvatarSizeDp.toFloat()
        else if (referenceRows) ReferenceLayoutMetrics.homeChatReferenceAvatarSizeDp.toFloat()
        else ReferenceLayoutMetrics.homeChatTemplateAvatarSizeDp.toFloat()) * effectiveDensity.toFloat()
    val avatarGap = if (referenceRows) ReferenceLayoutMetrics.homeChatReferenceAvatarGapDp else ReferenceLayoutMetrics.homeChatAvatarGapDp
    val rowGap = if (tile != null) 14 else avatarGap
    val avatarShape = if (homePrefs.avatarShape == "circle") chatList.avatarShape else homePrefs.avatarShape
    val subtitleActive = presence?.isTyping == true || presence?.isRecording == true

    // A-03: one TalkBack node per row. The summary derives from the SAME subtitle
    // the row displays (draft / typing / recording / presence / last message).
    val rowSubtitle = when {
        locked -> "Locked conversation"
        conversation.draftText.isNotEmpty() -> "Draft: ${conversation.draftText}"
        subtitleActive -> presenceText
        // Presence is shown once in the right metadata column, not repeated as a subtitle.
        conversation.lastMessageText.isEmpty() -> ""
        else -> conversation.lastMessageText
    }
    val rowDescription = conversationRowA11ySummary(
        displayTitle = displayTitle,
        subtitle = rowSubtitle + if(locked) "" else
            (if (presenceText.isNotEmpty() && presenceText != rowSubtitle) ", " + presenceText else "") +
            ", " + HomeFormatters.formatConversationTimestamp(conversation.lastMessageTime,displayNow, is24Hour = is24Hour) +
            (lastOwnMessageState?.let {", " + it.name} ?: ""),
        unreadCount = conversation.unreadCount,
        isPinned = conversation.isPinned,
        isMuted = conversation.isMuted,
        locked = locked,
        selected = selected,
        focused = focused,
    )

    Column(modifier) {
        Box(
            Modifier
                .then(if (tile != null) Modifier.padding(start = form.listInset, end = form.listInset, bottom = if (tile.last) 0.dp else form.groupGap)
                    else Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                .clip(rowShape)
                .background(tileColor, rowShape)
                .clearAndSetSemantics {
                    contentDescription = rowDescription
                    role = Role.Button
                    this.selected=selected
                    this.focused=focused
                    customActions=listOfNotNull(
                        CustomAccessibilityAction(if(conversation.isPinned) "Unpin" else "Pin") {onPinAction();true},
                        CustomAccessibilityAction(if(conversation.isMuted) "Unmute" else "Mute") {onMuteAction();true},
                        CustomAccessibilityAction("Archive") {onArchiveAction();true},
                        // R2-26: TalkBack/keyboard access to the metadata
                        // preview without touching the long-press selection
                        // gesture. With the default null callback (and on
                        // locked rows) the action set is exactly as before.
                        if (locked) null
                        else onPreviewAction?.let { action ->
                            CustomAccessibilityAction("Conversation details") {action();true}
                        })
                    onClick(label = "Open conversation") { onTap(); true }
                    onLongClick(label = "Select conversation") { onLongPress(); true }
                }
                .combinedClickable(
                    onClick = openChat,
                    onLongClick = onLongPress,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // Previous minimum: chatList.itemHeight * effectiveDensity; padding: 10.dp each axis.
                    .heightIn(min = (chatList.itemHeight * effectiveDensity).dp)
                    .padding(horizontal = if (tile != null) 12.dp else ReferenceLayoutMetrics.homeChatRowHorizontalPaddingDp.dp,
                        vertical = if (tile != null) 11.dp else if (chatList.compactDefault) ReferenceLayoutMetrics.homeChatRowVerticalPaddingDp.dp else ReferenceLayoutMetrics.homeChatTemplateVerticalPaddingDp.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    HomeAvatar(
                        initials = conversation.avatarInitials
                            ?: displayTitle.take(2).uppercase(),
                        color = parseAvatarColorHex(conversation.avatarColorHex, Color(theme.accentColor)),
                        size = avatarSize,
                        shape = avatarShape,
                        url = conversation.avatarUrl,
                        modifier = Modifier.onGloballyPositioned { avatarBounds.value = it.boundsInWindow() }
                            // Flies back from the chat header when this chat closes.
                            .avatarFlightSource(conversation.id)
                            // The portrait leaves its place while the preview holds it.
                            .graphicsLayer { alpha = if (photoCard.value) 0f else 1f }
                            .combinedClickable(enabled = !locked && !selected,
                            onClickLabel = "Preview profile", onClick = { photoCard.value = true },
                            onLongClickLabel = "Select conversation", onLongClick = onLongPress),
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(avatarSize.dp)
                                .background(
                                    Color(argbWithAlpha(theme.accentColor, 0.86)),
                                    if (avatarShape == "circle") androidx.compose.foundation.shape.CircleShape else avatarShapeFor(avatarShape, avatarSize),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.check,
                                semanticLabel = null,
                                color = Color(theme.onAccentColor),
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    } else if (chatList.showPresenceBadge && online &&
                        !homePrefs.disableOnlineDot && gbOnlineDotChat
                    ) {
                        // WA-iOS presence dot sits bottom-right at (-1, -1).
                        Box(Modifier.align(Alignment.BottomEnd).offset(x = 1.dp, y = 1.dp)) {
                            HomeOnlineDot(
                                active = true,
                                // Previous dot sizing: 50f * density.toFloat()
                                avatarSize = avatarSize,
                                color = onlineDotColor,
                                ringColor = if (tile != null) tileColor else Color(theme.backgroundColor),
                            )
                        }
                    }
                }
                // Previous gap: if (referenceRows) 8.dp else 12.dp
                Spacer(Modifier.width(rowGap.dp))
                // Previous content weight retained: Column(Modifier.weight(1f))
                Column(Modifier.weight(ReferenceLayoutMetrics.homeRowContentWeight)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            if (locked) {
                                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.lock,
                                    semanticLabel = null,
                                    color = Color(theme.accentColor),
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                displayTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = contactNameColor,
                                fontSize = (16 * effectiveDensity * textSizeScale * theme.fontScale).sp,
                                fontWeight = if (conversation.unreadCount > 0) FontWeight.W800 else FontWeight.W600,
                                modifier = Modifier.weight(1f, fill = false)
                                    .onGloballyPositioned { nameBounds.value = it.boundsInWindow() }
                                    .avatarFlightSource(com.example.chat.ui.chats.detail.AvatarFlight.nameKey(conversation.id), alignStart = true),
                            )
                            if (false /* Removed raw '@' mention heuristic. Requires structured current-user mention metadata. */) {
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(19.dp)
                                        .background(
                                            homePrefs.mentionIndicatorBgColor?.let { Color(it) }
                                                ?: Color(argbWithAlpha(theme.accentColor, 0.14)),
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {

//Icon(
//                                        Icons.Rounded.AlternateEmail,
//                                        contentDescription = null,
//                                        tint = homePrefs.mentionIconColor?.let { Color(it) }
//                                            ?: Color(theme.accentColor),
//                                        modifier = Modifier.size(12.dp),
//                                    )
                                    com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.atSign, Icons.Rounded.AlternateEmail,
                                        contentDescription = null,
                                        tint = homePrefs.mentionIconColor?.let { Color(it) }
                                            ?: Color(theme.accentColor),
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!locked && lastOwnMessageState != null) {
                            // The shared tick painter (ui/chats/detail), exact
                            // Dart call: style from the theme, 13dp, secondary
                            // unread / accent read.
                            com.example.chat.ui.chats.detail.DeliveryStatusIcon(
                                style = theme.deliveryTickStyle,
                                state = lastOwnMessageState,
                                unreadColor = Color(theme.secondaryTextColor),
                                readColor = if (theme.isDark) Color(0xFF53BDEB) else Color(0xFF34B7F1),
                                size = 13.dp,
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        val subtitleSize = (13.5 * effectiveDensity * textSizeScale * theme.fontScale).sp
                        if (!locked && conversation.draftText.isNotEmpty()) {
                            Text(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color(theme.dangerColor), fontWeight = FontWeight.W700)) {
                                        append("Draft: ")
                                    }
                                    withStyle(SpanStyle(color = messageTextColor)) {
                                        append(conversation.draftText)
                                    }
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = subtitleSize,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Text(
                                rowSubtitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = when {
                                    subtitleActive -> Color(theme.successColor)
                                    conversation.unreadCount > 0 -> contactNameColor
                                    else -> messageTextColor
                                },
                                fontSize = subtitleSize,
                                fontWeight = if (subtitleActive) FontWeight.W700 else FontWeight.W400,
                                modifier = Modifier.weight(1f),
                            )
                        }
//                         if (!locked && presenceText.isNotEmpty() && conversation.lastMessageText.isNotEmpty() && !subtitleActive) {
//                             Spacer(Modifier.width(8.dp))
//                             Text(
//                                 presenceText,
//                                 maxLines = 1,
//                                 overflow = TextOverflow.Ellipsis,
//                                 color = if (online) onlineColor else lastSeenColor,
//                                 fontSize = (9.5 * textSizeScale).sp,
//                                 fontWeight = FontWeight.W600,
//                                 modifier = Modifier.widthIn(max = 105.dp),
//                             )
//                         }
                        // Mute icon moved to the right, beside the pin under the time (owner, 2026-12-25).
//                         if (conversation.isPinned) {
//                             Spacer(Modifier.width(6.dp))
//                             com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.pin,
//                                 semanticLabel = null,
//                                 color = Color(theme.secondaryTextColor),
//                                 modifier = Modifier.size(14.dp),
//                             )
//                         }
                        if (conversation.unreadCount > 0) {
                            Spacer(Modifier.width(7.dp))
                            HomeCountBadge(
                                count = conversation.unreadCount,
                                color = unreadBgColor,
                                textColor = unreadTextColor,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(com.example.chat.ui.navigation.ReferenceLayoutMetrics.homeChatReferenceAvatarGapDp.dp))
                        Column(Modifier.weight(com.example.chat.ui.navigation.ReferenceLayoutMetrics.homeRowMetadataWeight),
                            horizontalAlignment = Alignment.End) {
                        HomeTimeLabel(
                            text = if (elapsedTime) {
                                HomeFormatters.formatElapsedTime(conversation.lastMessageTime,displayNow)
                            } else {
                                HomeFormatters.formatConversationTimestamp(conversation.lastMessageTime,displayNow, is24Hour = is24Hour)
                            },
                            highlight = conversation.unreadCount > 0,
                            color = Color(theme.secondaryTextColor),
                            highlightColor = Color(theme.accentColor),
                        )
                            if (!locked && presenceText.isNotEmpty() && presenceText != rowSubtitle && !subtitleActive &&
                                // The dot on the portrait already says "online" in a tile.
                                !(tile != null && online && chatList.showPresenceBadge && !homePrefs.disableOnlineDot && gbOnlineDotChat)) {
                                Text(presenceText, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = if (online) onlineColor else lastSeenColor,
                                    fontSize = (com.example.chat.ui.navigation.ReferenceLayoutMetrics.homePresenceTextSp * textSizeScale * theme.fontScale).sp,
                                    modifier = Modifier.widthIn(max = com.example.chat.ui.navigation.ReferenceLayoutMetrics.homePresenceMaxWidthDp.dp))
                            }
                            if (conversation.isPinned || conversation.isMuted) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (conversation.isMuted) com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.mute,
                                        semanticLabel = "Muted", color = Color(theme.secondaryTextColor),
                                        modifier = Modifier.size(com.example.chat.ui.navigation.ReferenceLayoutMetrics.homeRowMetadataIconDp.dp))
                                    if (conversation.isPinned) com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.pin,
                                        semanticLabel = "Pinned", color = Color(theme.secondaryTextColor),
                                        modifier = Modifier.size(com.example.chat.ui.navigation.ReferenceLayoutMetrics.homeRowMetadataIconDp.dp))
                                }
                            }
                        }

            }
        }
        if (tile == null && chatList.showDivider && !homePrefs.hideChatsDivider) {
            Box(
                Modifier
                    .padding(start = (ReferenceLayoutMetrics.homeChatRowHorizontalPaddingDp + avatarGap).dp + avatarSize.dp, end = ReferenceLayoutMetrics.homeChatDividerEndPaddingDp.dp)
                    // Previous divider inset: if (referenceRows) 70.dp else 76.dp
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(Color(theme.dividerColor)),
            )
        }
    }
}

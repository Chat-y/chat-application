package com.example.chat.ui.chats.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.chat.ui.kit.ChatySpacing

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
) {
    // Resolved here rather than with the rest of the colours below: the photo-preview dialog
    // needs the row's title colour, and it is drawn before that block runs.
    val contactNameColor = homePrefs.rowContactNameColor?.let { Color(it) } ?: Color(theme.primaryTextColor)
    val photoCard = androidx.compose.runtime.remember(conversation.id, locked, selected) {
        androidx.compose.runtime.mutableStateOf(false)
    }
    if (photoCard.value && !locked && !selected) {
        com.example.chat.ui.kit.ChatyConfirmationDialog(
            onDismissRequest = { photoCard.value = false },
            // The row's own resolved title colour, so the preview dialog matches the row.
            title = { com.example.chat.ui.kit.ChatyText(text = displayTitle, color = contactNameColor) },
            text = {
                HomeAvatar(initials = conversation.avatarInitials ?: displayTitle.take(2).uppercase(),
                    color = parseAvatarColorHex(conversation.avatarColorHex, Color(theme.accentColor)),
                    size = com.example.chat.ui.navigation.ReferenceLayoutMetrics.expandedIdentityHeightDp.toFloat(),
                    shape = homePrefs.avatarShape, url = conversation.avatarUrl)
            },
            confirmButton = {
                com.example.chat.ui.kit.ChatyTextButton(onClick = { photoCard.value = false; onTap() }, label = "Message")
            },
            dismissButton = {
                com.example.chat.ui.kit.ChatyTextButton(onClick = { photoCard.value = false }, label = "Close")
            },
        )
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
    // (contactNameColor is resolved above the photo-preview dialog, which needs it.)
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

    val tileColor = when {
        selected -> Color(argbWithAlpha(theme.accentColor, if (isDark) 0.16 else 0.10))
        cardRows -> Color(theme.cardColor)
        isTelegramRows -> Color(argbWithAlpha(theme.cardColor, if (isDark) 0.68 else 0.58))
        conversation.isPinned && !com.example.chat.core.preferences.HomePresentationPolicy.isDefault(homePrefs.homeStyle) -> Color(theme.cardColor)
        else -> Color.Transparent
    }

    // Previous oversized geometry retained: (if (referenceRows) 48f else 50f) * effectiveDensity.toFloat()
    // 15 Dec 2026: the row's geometry now resolves through ChatyDimens, so a tablet width bucket, a
    // font-scale change or a user density above the seeded range all resolve in one place instead of
    // multiplying a constant by a raw density here. The template still picks the base value; the
    // resolver supplies the rule. At density 1 these values are identical to the ones they replace,
    // which is why this lands without a device pass.
    val dimens = com.example.chat.ui.kit.rememberChatyDimens(rowDensity = effectiveDensity.toFloat())
    val avatarBaseDp = if (chatList.compactDefault) com.example.chat.ui.kit.ChatyDimens.homeChatAvatarSizeDp.toDouble()
        else if (referenceRows) com.example.chat.ui.kit.ChatyDimens.homeChatReferenceAvatarSizeDp.toDouble()
        else com.example.chat.ui.kit.ChatyDimens.homeChatTemplateAvatarSizeDp.toDouble()
    val avatarSize = dimens.rowAvatarFor(avatarBaseDp).value
    val avatarGap = if (referenceRows) dimens.rowAvatarGapReference.value else dimens.rowAvatarGap.value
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
                .padding(horizontal = ChatySpacing.xs, vertical = 2.dp)
                .background(tileColor, RoundedCornerShape(tileRadius.dp))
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
                        },
                        // Audit A-09: clearAndSetSemantics below drops the avatar's own
                        // "Preview photo" click node, so expose the same action here.
                        if (locked || selected) null
                        else CustomAccessibilityAction("Preview photo") { photoCard.value = true; true })
                    onClick(label = "Open conversation") { onTap(); true }
                    onLongClick(label = "Select conversation") { onLongPress(); true }
                }
                .combinedClickable(
                    onClick = onTap,
                    onLongClick = onLongPress,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // Previous minimum: chatList.itemHeight * effectiveDensity; padding: 10.dp each axis.
                    .heightIn(min = dimens.rowHeightFor(chatList.itemHeight))
                    .padding(horizontal = ReferenceLayoutMetrics.homeChatRowHorizontalPaddingDp.dp,
                        vertical = if (chatList.compactDefault) ReferenceLayoutMetrics.homeChatRowVerticalPaddingDp.dp else ReferenceLayoutMetrics.homeChatTemplateVerticalPaddingDp.dp),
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
                        modifier = Modifier.combinedClickable(enabled = !locked && !selected,
                            onClickLabel = "Preview photo", onClick = { photoCard.value = true },
                            onLongClickLabel = "Select conversation", onLongClick = onLongPress),
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(avatarSize.dp)
                                .background(
                                    Color(argbWithAlpha(theme.accentColor, 0.86)),
                                    CircleShape,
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
                                ringColor = Color(theme.backgroundColor),
                            )
                        }
                    }
                }
                // Previous gap: if (referenceRows) 8.dp else 12.dp
                Spacer(Modifier.width(avatarGap.dp))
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
                                Spacer(Modifier.width(ChatySpacing.xs))
                            }
                            // 14 Dec 2026: the kit's text primitive. Size, weight, colour,
                            // lines and the weight modifier are unchanged.
                            com.example.chat.ui.kit.ChatyText(
                                text = displayTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = contactNameColor,
                                // Type role, not a size: 16 sp with the density folded in was a number
                                // nobody could reason about. body is 15 sp, which is the scale's reading
                                // size, and the user's own text size still applies through fontScale.
                                role = com.example.chat.ui.kit.ChatyTypeRole.messageBody,
                                fontScale = (textSizeScale * theme.fontScale).toFloat(),
                                weight = if (conversation.unreadCount > 0) FontWeight.W800 else FontWeight.W600,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            // 14 Dec 2026: this branch was already dead (`if (false)`); it is now
                            // commented rather than deleted, and it was the only reason this file
                            // imported Material icons. The mention badge needs structured
                            // current-user mention metadata that the app does not have yet.
    //                             if (false /* Removed raw '@' mention heuristic. Requires structured current-user mention metadata. */) {
    //                                 Spacer(Modifier.width(4.dp))
    //                                 Box(
    //                                     modifier = Modifier
    //                                         .size(19.dp)
    //                                         .background(
    //                                             homePrefs.mentionIndicatorBgColor?.let { Color(it) }
    //                                                 ?: Color(argbWithAlpha(theme.accentColor, 0.14)),
    //                                             CircleShape,
    //                                         ),
    //                                     contentAlignment = Alignment.Center,
    //                                 ) {

    // //Icon(
    // //                                        Icons.Rounded.AlternateEmail,
    // //                                        contentDescription = null,
    // //                                        tint = homePrefs.mentionIconColor?.let { Color(it) }
    // //                                            ?: Color(theme.accentColor),
    // //                                        modifier = Modifier.size(12.dp),
    // //                                    )
    //                                     com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.atSign, Icons.Rounded.AlternateEmail,
    //                                         contentDescription = null,
    //                                         tint = homePrefs.mentionIconColor?.let { Color(it) }
    //                                             ?: Color(theme.accentColor),
    //                                         modifier = Modifier.size(12.dp),
    //                                     )
    //                                 }
    //                             }
                        }
                    }
                    Spacer(Modifier.height(ChatySpacing.xs))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!locked && lastOwnMessageState != null) {
                            // The shared tick painter (ui/chats/detail), exact
                            // Dart call: style from the theme, 13dp, secondary
                            // unread / accent read.
                            com.example.chat.ui.chats.detail.DeliveryStatusIcon(
                                style = theme.deliveryTickStyle,
                                state = lastOwnMessageState,
                                unreadColor = Color(theme.secondaryTextColor),
                                // 14 Dec 2026: the read tick reads the palette's read-receipt role
                                // instead of a second copy of the dark/light pair.
                                readColor = Color(theme.readReceiptColor),
                                size = 13.dp,
                            )
                            Spacer(Modifier.width(ChatySpacing.xs))
                        }
                        val subtitleScale = (textSizeScale * theme.fontScale).toFloat()
                        if (!locked && conversation.draftText.isNotEmpty()) {
                            // 14 Dec 2026: the kit's annotated text primitive. The two spans,
                            // their colours and the weight are exactly as they were.
                            com.example.chat.ui.kit.ChatyAnnotatedText(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color(theme.dangerColor), fontWeight = FontWeight.W700)) {
                                        append("Draft: ")
                                    }
                                    withStyle(SpanStyle(color = messageTextColor)) {
                                        append(conversation.draftText)
                                    }
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                role = com.example.chat.ui.kit.ChatyTypeRole.caption,
                                fontScale = subtitleScale,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            com.example.chat.ui.kit.ChatyText(
                                text = rowSubtitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = when {
                                    subtitleActive -> Color(theme.successColor)
                                    conversation.unreadCount > 0 -> contactNameColor
                                    else -> messageTextColor
                                },
                                role = com.example.chat.ui.kit.ChatyTypeRole.caption,
                                fontScale = subtitleScale,
                                weight = if (subtitleActive) FontWeight.W700 else FontWeight.W400,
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
                        if (conversation.isMuted) {
                            Spacer(Modifier.width(6.dp))
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.mute,
                                semanticLabel = null,
                                color = Color(theme.secondaryTextColor),
                                modifier = Modifier.size(14.dp),
                            )
                        }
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
                            if (!locked && presenceText.isNotEmpty() && presenceText != rowSubtitle && !subtitleActive) {
                                com.example.chat.ui.kit.ChatyText(
                                    text = presenceText, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = if (online) onlineColor else lastSeenColor,
                                    // 9.5 sp was below any legibility floor. caption is 12 sp.
                                    role = com.example.chat.ui.kit.ChatyTypeRole.caption,
                                    fontScale = (textSizeScale * theme.fontScale).toFloat(),
                                    modifier = Modifier.widthIn(max = com.example.chat.ui.navigation.ReferenceLayoutMetrics.homePresenceMaxWidthDp.dp))
                            }
                            if (conversation.isPinned) {
                                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.pin,
                                    semanticLabel = null, color = Color(theme.secondaryTextColor),
                                    modifier = Modifier.size(com.example.chat.ui.navigation.ReferenceLayoutMetrics.homeRowMetadataIconDp.dp))
                            }
                        }

            }
        }
        if (chatList.showDivider && !homePrefs.hideChatsDivider) {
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

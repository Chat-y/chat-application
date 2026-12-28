package com.example.chat.ui.chats.detail

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.animateFloat
import com.example.chat.ui.kit.liquidglass.drawLiquidGlassInline
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.ensureActive

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Shortcut
// Duplicate import retained: import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VisibilityOff
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import com.example.chat.ui.kit.specOrSnap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
// Duplicate import retained: import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.core.theme.argbWithAlpha
import com.example.chat.data.transfer.P2pFileTransferService
import com.example.chat.core.links.MessageLinkPolicy
import com.example.chat.data.links.LinkPreviewService
import com.example.chat.data.links.sharedLinkPreviewService
import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.ChatTask
import com.example.chat.domain.models.TaskPriority
import com.example.chat.domain.models.TaskStatus
import com.example.chat.domain.models.DeliveryState
import com.example.chat.domain.models.MessageAttachment
import com.example.chat.domain.models.MessageReaction
import com.example.chat.domain.models.MessageType
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/** Optional color overrides mirroring the Dart convPrefs reads in
 *  message_bubble.dart. Null fields fall back to the ThemeConfig colors.
 *  Wiring ChatyPreferencesController.conversation values into this is an
 *  integration-owner seam. */
data class BubbleColorOverrides(
    val rightBubbleColor: Long? = null,
    val leftBubbleColor: Long? = null,
    val rightChatBubbleTextColor: Long? = null,
    val leftChatBubbleTextColor: Long? = null,
    val rightBubbleTimeColor: Long? = null,
    val leftBubbleTimeColor: Long? = null,
    val messageTextSize: Double? = null,
    val groupParticipantNameColor: Long? = null,
    val quotedBackgroundColor: Long? = null,
    val quotedDividerColor: Long? = null,
    val quotedNameColor: Long? = null,
    val quotedMessageColor: Long? = null,
    val deletedMessageIconColor: Long? = null,
    val infoBalloonsBgColor: Long? = null,
    val infoBalloonsTextColor: Long? = null,
    val hyperlinksColor: Long? = null,
    val varyCustomParticipantNames: Boolean = false,
    val multiColourParticipantNames: Boolean = true,
    val messageGapDp: Int? = null,
    val classicTailLastOnly: Boolean = false,
)

/** Slot for remote image rendering. Defaults to the shared Coil-backed
 *  ChatyAsyncImage (ui/theme/ChatyAsyncImage.kt); inject a substitute in
 *  tests or previews. */
typealias RemoteImageSlot = @Composable (url: String, modifier: Modifier, contentDescription: String) -> Unit

/** Default bridge onto the shared wrapper: Crop scaling, Dart placeholder
 *  states come from the callers' container backgrounds. */
val chatyRemoteImage: RemoteImageSlot = { url, modifier, contentDescription ->
    com.example.chat.ui.theme.ChatyAsyncImage(
        url = url,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

private val bubbleMetaTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Dart: MediaQuery.sizeOf(context).width * theme.bubbleMaxWidthFactor.
 *  Responsive plan (8 Nov 2026): never wider than 78% of the pane and a
 *  hard 520dp ceiling so ultra-wide windows stay readable. */
@Composable
private fun bubbleMaxWidth(theme: ThemeConfig): androidx.compose.ui.unit.Dp {
    val paneOverride = com.example.chat.ui.kit.LocalChatPaneWidthDp.current
    val (fallbackWidthDp, _) = com.example.chat.ui.kit.rememberAdaptiveWindowSize()
    val pane = paneOverride ?: fallbackWidthDp.toFloat()
    val factor = theme.bubbleMaxWidthFactor.toFloat().coerceAtMost(0.78f)
    return (pane * factor).coerceAtMost(520f).coerceAtLeast(120f).dp
}

/** Exact port of lib/features/messages/message_bubble.dart against the
 *  current model/theme surface. Flutter-plugin-dependent renderers keep the
 *  Dart layout and state machine but delegate playback/loading to injected
 *  slots (remoteImage, onMediaTap, onVoicePlay). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ChatMessageBubble(
    message: ChatMessage,
    isMe: Boolean,
    theme: ThemeConfig,
    modifier: Modifier = Modifier,
    senderName: String? = null,
    showGroupAvatar: Boolean = true,
    // Chaty #29: group sender avatar quick view; null keeps the avatar inert.
    onAvatarTap: (() -> Unit)? = null,
    // The sender's photo beside incoming group messages (owner, 2026-12-25), when they have one.
    senderAvatarUrl: String? = null,
    senderCluster: SenderClusterPosition = SenderClusterPosition.SINGLE,
    isSenderAdmin: Boolean = false,
    makeTextSelectable: Boolean = true,
    enableAnimatedEmojis: Boolean = true,
    /** Screen-owned accessibility policy. Previews default to no reaction motion. */
    reduceReactionMotion: Boolean = true,
    // Previous default: "Chaty Motion". Explicit saved custom styles remain supported.
    emojiStyle: String = "Android system",
    groupAdminIcon: String = "Default",
    hideAdminNameIcon: Boolean = false,
    voicePlayButtonColor: Color? = null,
    voicePlayingBarColor: Color? = null,
    voicePlaybackSpeed: Double = 1.0,
    voiceUrlResolver: (suspend (String) -> String)? = null,
    isSelected: Boolean = false,
    showDeletedContent: Boolean = false,
    showEditedLabel: Boolean = true,
    viewOnceOpened: Boolean = false,
    retainViewOnce: Boolean = false,
    viewOncePlaybackCompleted: Boolean = false,
    colorOverrides: BubbleColorOverrides? = null,
    remoteImage: RemoteImageSlot? = chatyRemoteImage,
    onLongPress: () -> Unit = {},
    onLongPressWithRect: ((Rect) -> Unit)? = null,
    // GB-style: a single tap on the bubble body (any tap the bubble's own
    // content, like media, does not consume) opens the message options.
    onBubbleTap: ((Rect?) -> Unit)? = null,
    onSwipeReply: (() -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
    onReactionTap: ((String) -> Unit)? = null,
    onReactionBadgeTap: ((MessageReaction) -> Unit)? = null,
    mediaContent: (@Composable () -> Unit)? = null,
    // Chaty #34: in-bubble link previews for text messages (client-side OpenGraph).
    linkPreviewService: LinkPreviewService = sharedLinkPreviewService,
    onMediaTap: (() -> Unit)? = null,
    onMediaTapWithBounds: ((Rect) -> Unit)? = null,
    attachmentBinding: AttachmentConsumerBinding? = null,
    p2pTransferState: P2pFileTransferService.TransferState? = null,
    onVoicePlay: ((MessageAttachment) -> Unit)? = null,
    onViewOnceOpen: (() -> Unit)? = null,
    onViewOncePlaybackCompleted: (() -> Unit)? = null,
    onVoicePlaybackCompleted: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    task: ChatTask? = null,
    onTaskTap: (() -> Unit)? = null,
    onTaskToggle: (() -> Unit)? = null,
    onTaskMenu: ((Rect) -> Unit)? = null,
    currentUserId: String? = null,
    /** Opens the quoted message's context. Null leaves the quote part of the bubble tap. */
    onQuoteTap: (() -> Unit)? = null,
) {
    val longPressNow by androidx.compose.runtime.rememberUpdatedState(onLongPress)
    val longPressRectNow by androidx.compose.runtime.rememberUpdatedState(onLongPressWithRect)
    val bubbleTapNow by androidx.compose.runtime.rememberUpdatedState(onBubbleTap)
    val doubleTapNow by androidx.compose.runtime.rememberUpdatedState(onDoubleTap)
    if (com.example.chat.core.messages.ViewOnceTextPolicy.text(message)) {
        val unavailable = com.example.chat.core.messages.ViewOnceTextPolicy.unavailable(message)
        androidx.compose.material3.Surface(
            modifier = Modifier.padding(8.dp).clickable(enabled = !isMe && !unavailable) { onViewOnceOpen?.invoke() },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(if (unavailable) "No longer available" else "View once message")
                if (!isMe && !unavailable) Text("Tap to open once")
            }
        }
        return // No raw text/link preview/reply/copy/selection/forward affordance.
    }
    val isVisualMedia = message.attachment?.type in setOf("image", "video")
    val mediaInset = with(LocalDensity.current) { 1f.toDp() }
    val bubbleBg = if (isMe) {
        colorOverrides?.rightBubbleColor ?: theme.outgoingBubbleColor
    } else {
        val incoming = colorOverrides?.leftBubbleColor ?: theme.incomingBubbleColor
        // Keep the selected hue, but make white-on-white presets visibly filled.
        if (Color(incoming).luminance() > 0.97f && Color(theme.backgroundColor).luminance() > 0.97f)
            androidx.compose.ui.graphics.lerp(Color(incoming), Color(theme.secondaryTextColor), 0.08f).toArgb().toLong() and 0xFFFFFFFFL
        else incoming
    }
    val resolvedLinkColor = resolveConversationLinkColor(theme, bubbleBg, colorOverrides?.hyperlinksColor)
    val textColor = if (isMe) {
        colorOverrides?.rightChatBubbleTextColor ?: theme.outgoingTextColor
    } else {
        colorOverrides?.leftChatBubbleTextColor ?: theme.incomingTextColor
    }
    val timestampColor = if (isMe) {
        colorOverrides?.rightBubbleTimeColor ?: argbWithAlpha(textColor, 0.65)
    } else {
        colorOverrides?.leftBubbleTimeColor ?: argbWithAlpha(textColor, 0.65)
    }
    val rawTextSize = colorOverrides?.messageTextSize ?: 15.0
    val messageTextSize = rawTextSize.coerceIn(10.0, 30.0)
    // Chaty #36: per-participant group label color, theme-derived; an explicit
    // groupParticipantNameColor override still wins.
    val participantNameColor = resolveConversationParticipantNameColor(theme, bubbleBg, message.senderId,
        colorOverrides?.groupParticipantNameColor, colorOverrides?.varyCustomParticipantNames == true,
        deriveForSender = !isMe && senderName != null, multiColourNames = colorOverrides?.multiColourParticipantNames != false)
    /* Previous default path retained, and preserved by resolver when the opt-in is off.
    val participantNameColor = colorOverrides?.groupParticipantNameColor
        ?: if (!isMe && senderName != null) {
            ParticipantColorPolicy.colorFor(message.senderId, theme.accentColor, theme.surfaceColor)
        } else {
            theme.accentColor
        }
    */

    // --- System message pill ---
    if (message.type == MessageType.system) {
        val infoBg = colorOverrides?.infoBalloonsBgColor ?: argbWithAlpha(theme.surfaceColor, 0.8)
        val infoText = colorOverrides?.infoBalloonsTextColor ?: theme.secondaryTextColor
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 24.dp),
            contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .testTag("message_system_bubble")
                    .background(Color(infoBg), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(theme.cardColor), RoundedCornerShape(12.dp))
                    .padding(vertical = 5.dp, horizontal = 12.dp),
            ) {
                Text(
                    message.text,
                    color = Color(infoText),
                    fontSize = (11.5 * theme.fontScale).sp,
                )
            }
        }
        return
    }

    // --- Deleted for everyone placeholder ---
    if (message.isDeletedForEveryone && !showDeletedContent) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        ) {
            Row(
                Modifier
                    .padding(vertical = 3.dp, horizontal = 12.dp)
                    .background(
                        Color(argbWithAlpha(theme.surfaceColor, 0.55)),
                        RoundedCornerShape(theme.cornerRadius.dp),
                    )
                    .border(
                        1.dp, Color(theme.cardColor),
                        RoundedCornerShape(theme.cornerRadius.dp),
                    )
                    .padding(vertical = 9.dp, horizontal = 13.dp)
                    .pointerInput(message.id) {
                        detectTapGestures(onLongPress = { longPressNow() })
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close,
                    semanticLabel = null,
                    color = Color(colorOverrides?.deletedMessageIconColor ?: theme.secondaryTextColor),
                    modifier = Modifier.size(17.dp),
                )
                Box(Modifier.width(7.dp))
                Text(
                    "This message was deleted",
                    color = Color(theme.secondaryTextColor),
                    fontSize = (13 * theme.fontScale).sp,
                    fontStyle = FontStyle.Italic,
                )
            }
        }
        return
    }

    // --- Emoji-only messages render without the standard bubble fill ---
    val isTextOnly = message.attachment == null &&
        !message.isDeletedForEveryone &&
        message.replyToMessageId == null &&
        message.type == MessageType.text &&
        message.text.isNotEmpty()
    val emojiInfo = if (isTextOnly) classifyEmojiOnly(message.text) else EmojiOnlyInfo(false, 0)

    if (emojiInfo.isEmojiOnly) {
        var emojiBubbleRect by remember { mutableStateOf<Rect?>(null) }
        Column(
            Modifier
                .fillMaxWidth()
                // Previous/default emoji padding: (3 * theme.density).dp
                .padding(vertical = (conversationMessageGap(colorOverrides?.messageGapDp)?.div(2.0) ?: (3 * theme.density)).dp, horizontal = 12.dp)
                .onGloballyPositioned { coords ->
                    emojiBubbleRect = coords.boundsInWindow()
                }
                .pointerInput(message.id, isSelected, onDoubleTap != null) {
                    detectTapGestures(
                        onLongPress = {
                            val rect = emojiBubbleRect
                            if (rect != null && longPressRectNow != null) {
                                longPressRectNow?.invoke(rect)
                            } else {
                                longPressNow()
                            }
                        },
                        onTap = {
                            val rect = emojiBubbleRect
                            if (rect != null) bubbleTapNow?.invoke(rect)
                        },
                        onDoubleTap = if (onDoubleTap != null) ({ doubleTapNow?.invoke() }) else null,
                    )
                },
            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
        ) {
            // Dart message_bubble.dart:291-304: animated engine when the
            // pref is on (expressive 64/44/32dp sizing inside
            // AnimatedEmojiText), else the static Telegram-scale text.
            if (enableAnimatedEmojis) {
                AnimatedEmojiText(
                    text = message.text,
                    fontSize = emojiInfo.fontSize(messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).toFloat(),
                    height = 1.25f,
                    messageId = message.id,
                    emojiStyle = emojiStyle,
                )
            } else {
                Text(
                    message.text,
                    modifier = Modifier.testTag("message_emoji_only_text"),
                    fontSize = emojiInfo.fontSize(messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).sp,
                    lineHeight = (emojiInfo.fontSize(messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current) * 1.25).sp,
                )
            }
            Box(Modifier.height(3.dp))
            Row(
                Modifier
                    .background(
                        Color(argbWithAlpha(bubbleBg, 0.55)),
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    bubbleMetaTimeFormatter.format(message.createdAt.atZone(ZoneId.systemDefault())),
                    modifier = Modifier.testTag("message_timestamp"),
                    color = Color(timestampColor),
                    fontSize = (10 * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).sp,
                )
                if (isMe) {
                Box(Modifier.width(4.dp))
                DeliveryStatusIcon(
                    style = theme.deliveryTickStyle,
                    state = message.deliveryState,
                    unreadColor = tickUnreadColor(Color(bubbleBg), Color(theme.secondaryTextColor)),
                    readColor = tickReadColor(Color(bubbleBg), Color(theme.successColor)),
                    size = 15.dp,
                )
                }
            }
        }
        return
    }

    // --- Standard bubble ---
    SwipeToReplyContainer(
        onSwipeReply = onSwipeReply,
        accentColor = Color(theme.accentColor),
        surfaceColor = Color(theme.surfaceColor),
    ) {
        Row(
            Modifier.testTag("message_bubble").fillMaxWidth().padding(horizontal = 12.dp)
                // Previous/default: FIRST/MIDDLE2dp, SINGLE/LAST12dp.
                .padding(bottom = conversationMessageBottomGap(colorOverrides?.messageGapDp, senderCluster).dp),
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom,
        ) {
            if (!isMe && senderName != null && showGroupAvatar) {
                // Redesign: the sender's real photo (or their default avatar), shown once at the end of a run of
                // their messages, with room kept beside the others so the bubbles stay lined up.
                val lastOfRun = senderCluster == SenderClusterPosition.SINGLE || senderCluster == SenderClusterPosition.LAST
                if (lastOfRun) {
                    com.example.chat.ui.chats.home.HomeAvatar(
                        initials = senderName.split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it[0].uppercase() }.ifEmpty { "?" },
                        color = Color(0xFF6366F1),
                        size = 28f,
                        shape = "circle",
                        url = senderAvatarUrl,
                        modifier = Modifier
                            .padding(end = 8.dp, bottom = 2.dp)
                            .then(if (onAvatarTap != null) Modifier.clip(CircleShape).clickable(
                                role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "View $senderName", onClick = onAvatarTap) else Modifier),
                    )
                } else {
                    Spacer(Modifier.padding(end = 8.dp).size(28.dp))
                }
            }
            /* Previous accent initials circle beside every incoming group message:
            if (!isMe && senderName != null && showGroupAvatar) {
                Box(
                    Modifier
                        .padding(end = 8.dp, bottom = 2.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(theme.accentColor), CircleShape)
                        .then(
                            if (onAvatarTap != null) {
                                Modifier.clickable(
                                    role = androidx.compose.ui.semantics.Role.Button,
                                    onClickLabel = "View $senderName",
                                    onClick = onAvatarTap,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        senderName.split(" ").filter { it.isNotEmpty() }
                            .take(2).joinToString("") { it[0].toString() },
                        color = Color(theme.onAccentColor),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            */
            var bubbleRect by remember { mutableStateOf<Rect?>(null) }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .onGloballyPositioned { coords ->
                        // AppContextMenu anchorRect contract: window px.
                        bubbleRect = coords.boundsInWindow()
                    }
                    .pointerInput(message.id, isSelected, onDoubleTap != null) {
                        detectTapGestures(
                            onLongPress = {
                                val rect = bubbleRect
                                if (longPressRectNow != null && rect != null) {
                                    longPressRectNow?.invoke(rect)
                                } else {
                                    longPressNow()
                                }
                            },
                            onTap = { bubbleTapNow?.invoke(bubbleRect) },
                            onDoubleTap = if (onDoubleTap != null) ({ doubleTapNow?.invoke() }) else null,
                        )
                    }
                    .background(
                        if (isSelected) Color(argbWithAlpha(theme.accentColor, 0.12))
                        else Color.Transparent,
                        RoundedCornerShape(16.dp),
                    ),
                horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
            ) {
                val geometry = BubbleStyleRegistry.getGeometry(theme.bubbleStyle)
                val form = com.example.chat.ui.theme.LocalChatyForm.current
                Column(
                    Modifier
                        .widthIn(max = bubbleMaxWidth(theme))
                        .padding(
                            start = geometry.bubbleMargin.left.dp,
                            top = geometry.bubbleMargin.top.dp,
                            end = geometry.bubbleMargin.right.dp,
                            bottom = geometry.bubbleMargin.bottom.dp,
                        )
                        .drawBehind {
                            if (isVisualMedia) {
                                drawRoundRect(Color(bubbleBg), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
                                drawRoundRect(Color(theme.dividerColor).copy(alpha = 0.45f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                            } else if (theme.bubbleStyle == com.example.chat.core.theme.BubbleStyleId.stock &&
                                form.id != com.example.chat.ui.theme.ChatyFormId.Classic) {
                                // Stock bubbles take the theme's form. A named bubble style is always drawn as chosen.
                                val outer = minOf(form.bubbleOuter.toPx(), size.height / 2f)
                                val joined = minOf(form.bubbleInner.toPx(), outer)
                                val tail = minOf(form.bubbleTail.toPx(), outer)
                                val top = if (senderCluster == SenderClusterPosition.MIDDLE || senderCluster == SenderClusterPosition.LAST) joined else outer
                                val bottom = if (senderCluster == SenderClusterPosition.MIDDLE || senderCluster == SenderClusterPosition.FIRST) joined else tail
                                fun c(r: Float) = androidx.compose.ui.geometry.CornerRadius(r)
                                val path = androidx.compose.ui.graphics.Path().apply {
                                    addRoundRect(androidx.compose.ui.geometry.RoundRect(
                                        androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                                        topLeft = c(if (isMe) outer else top), topRight = c(if (isMe) top else outer),
                                        bottomRight = c(if (isMe) bottom else outer), bottomLeft = c(if (isMe) outer else bottom)))
                                }
                                if (com.example.chat.ui.kit.CHATY_APP_WIDE_GLASS && form.id == com.example.chat.ui.theme.ChatyFormId.Glass) {
                                    // Liquid Glass bubbles come from the central template (Inline tier, nothing sampled).
                                    val glassTokens = com.example.chat.ui.kit.liquidglass.LiquidGlassDefaults.live
                                    val solid = com.example.chat.ui.kit.LiquidGlassQuality.current == com.example.chat.ui.kit.LiquidGlassQuality.ReducedTransparency
                                    drawLiquidGlassInline(if (isMe) com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.BubbleOutgoing else com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.BubbleIncoming,
                                        androidx.compose.ui.graphics.Outline.Generic(path), glassTokens, glassTokens.isDark(theme.isDark),
                                        Color(bubbleBg).copy(alpha = 1f), solid)
                                } else {
                                drawPath(path, Color(bubbleBg))
                                if (!isMe) drawPath(path, Color(theme.dividerColor).copy(alpha = 0.14f),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = density))
                                }
                            } else if (theme.bubbleStyle == com.example.chat.core.theme.BubbleStyleId.stock &&
                                message.type == MessageType.text && conversationClassicGroupedShape(senderCluster, colorOverrides?.classicTailLastOnly == true)) {
                                // Previous/default condition: senderCluster != SenderClusterPosition.SINGLE.
                                val outer = 20.dp.toPx()
                                val inner = 5.dp.toPx()
                                val top = if (senderCluster == SenderClusterPosition.MIDDLE || senderCluster == SenderClusterPosition.LAST) inner else outer
                                val bottom = if (senderCluster == SenderClusterPosition.MIDDLE || senderCluster == SenderClusterPosition.FIRST) inner else outer
                                val path = androidx.compose.ui.graphics.Path().apply {
                                    addRoundRect(androidx.compose.ui.geometry.RoundRect(
                                        androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                                        topLeft = androidx.compose.ui.geometry.CornerRadius(if (isMe) outer else top),
                                        topRight = androidx.compose.ui.geometry.CornerRadius(if (isMe) top else outer),
                                        bottomLeft = androidx.compose.ui.geometry.CornerRadius(if (isMe) outer else bottom),
                                        bottomRight = androidx.compose.ui.geometry.CornerRadius(if (isMe) bottom else outer),
                                    ))
                                }
                                drawPath(path, Color(bubbleBg))
                                if (!isMe) drawPath(path, Color(argbWithAlpha(theme.accentColor, 0.4)),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = density))
                            } else drawBubble(
                                styleId = theme.bubbleStyle,
                                isMe = isMe,
                                fillColor = Color(bubbleBg),
                                strokeColor = Color(argbWithAlpha(theme.accentColor, 0.4)),
                                accentColor = Color(theme.accentColor),
                            )
                        }
                        .padding(
                            start = if (isVisualMedia) mediaInset else geometry.contentPadding.left.dp,
                            top = if (isVisualMedia) mediaInset else geometry.contentPadding.top.dp,
                            end = if (isVisualMedia) mediaInset else geometry.contentPadding.right.dp,
                            bottom = if (isVisualMedia) mediaInset else geometry.contentPadding.bottom.dp,
                        ),
                    horizontalAlignment = Alignment.Start,
                ) {
                    if (!isMe && senderName != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                senderName,
                                color = Color(
                                    participantNameColor,
                                ),
                                fontSize = (11.5 * theme.fontScale).sp,
                                fontWeight = FontWeight.W700,
                            )
                            // Dart message_bubble.dart:443: admin badge next to the sender name. Redesign (owner, 2026-12-25): the icon
                            // now sits in a small tinted "admin" pill, as Telegram and WhatsApp label group admins, so it reads at a glance.
                            if (isSenderAdmin && !hideAdminNameIcon) {
                                Box(Modifier.width(5.dp))
                                Row(
                                    Modifier.clip(RoundedCornerShape(6.dp)).background(Color(participantNameColor).copy(alpha = 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        when (groupAdminIcon) {
                                            "Star" -> Icons.Rounded.Star
                                            "Shield" -> Icons.Rounded.Shield
                                            "Crown" -> Icons.Rounded.MilitaryTech
                                            "Badge" -> Icons.Rounded.WorkspacePremium
                                            else -> Icons.Rounded.VerifiedUser
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                        tint = Color(participantNameColor),
                                    )
                                    Box(Modifier.width(3.dp))
                                    Text("admin", color = Color(participantNameColor), fontSize = (10 * theme.fontScale).sp, fontWeight = FontWeight.W600)
                                }
                            }
                        }
                        Box(Modifier.height(3.dp))
                    }
                    if (message.isDeletedForEveryone && showDeletedContent) {
                        Row(
                            Modifier
                                .padding(bottom = 7.dp)
                                .background(
                                    Color.Black.copy(alpha = 0.12f),
                                    RoundedCornerShape(10.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close,
                                semanticLabel = null,
                                color = Color(
                                    colorOverrides?.deletedMessageIconColor
                                        ?: argbWithAlpha(textColor, 0.8),
                                ),
                                modifier = Modifier.size(14.dp),
                            )
                            Box(Modifier.width(5.dp))
                            Text(
                                "Deleted message",
                                color = Color(argbWithAlpha(textColor, 0.8)),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.W700,
                            )
                        }
                    }
                    if (message.replyToMessageId != null) {
                        Column(
                            Modifier
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .then(if (onQuoteTap == null) Modifier else Modifier.combinedClickable(
                                    role = androidx.compose.ui.semantics.Role.Button,
                                    onClickLabel = "Show replied message",
                                    onClick = onQuoteTap,
                                    // The quote must not swallow the bubble's own long press.
                                    onLongClick = {
                                        val rect = bubbleRect
                                        if (longPressRectNow != null && rect != null) longPressRectNow?.invoke(rect) else longPressNow()
                                    },
                                ))
                                .background(
                                    Color(
                                        colorOverrides?.quotedBackgroundColor
                                            ?: argbWithAlpha(textColor, 0.10),
                                    ),
                                    RoundedCornerShape(8.dp),
                                )
                                .drawBehind {
                                    // 3dp left quote divider bar.
                                    drawRect(
                                        color = Color(
                                            colorOverrides?.quotedDividerColor
                                                ?: (if (isMe) argbWithAlpha(textColor, 0.7) else theme.accentColor),
                                        ),
                                        size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height),
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .padding(start = 4.dp),
                        ) {
                            Text(
                                message.replyToSenderName ?: "Reply",
                                color = Color(
                                    colorOverrides?.quotedNameColor
                                        ?: (if (isMe) textColor else theme.accentColor),
                                ),
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                message.replyToPreviewText ?: "",
                                color = Color(
                                    colorOverrides?.quotedMessageColor
                                        ?: argbWithAlpha(textColor, 0.8),
                                ),
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (message.metadata["forwarded"] == true) {
                        Row(
                            Modifier.padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.forward,
                                semanticLabel = null,
                                color = Color(argbWithAlpha(textColor, 0.6)),
                                modifier = Modifier.size(11.dp),
                            )
                            Box(Modifier.width(3.dp))
                            Text(
                                "Forwarded",
                                color = Color(argbWithAlpha(textColor, 0.6)),
                                fontSize = 10.sp,
                                fontStyle = FontStyle.Italic,
                            )
                        }
                    }
                    // GB/stock parity: view-once covers photo, video AND voice notes.
                    // Voice expires after the first completed playback; image/video
                    // expire after the viewer closes. Enforcement is local to this
                    // device: consumption is persisted per account
                    // (ViewOnceConsumedStore), there is no server-side consume or
                    // revocation, and the pre-existing host retainViewOnce flag
                    // (anti-view-once preference, on by default) keeps an opened
                    // in-session image/video view visible. Rules live in
                    // ViewOnceStatePolicy (JVM-tested).
                    val isViewOnceVoice = message.metadata["view_once"] == true &&
                        (message.attachment?.type == "audio" || message.type == MessageType.audio)
                    val isViewOnceMedia = message.metadata["view_once"] == true &&
                        (message.attachment?.type == "image" || message.attachment?.type == "video")
                    val viewOnceSurface = when {
                        isViewOnceMedia -> com.example.chat.core.messages.ViewOnceStatePolicy.surface(
                            com.example.chat.core.messages.ViewOnceStatePolicy.Kind.MEDIA,
                            opened = viewOnceOpened,
                            retainOpenedMedia = retainViewOnce,
                            playbackCompleted = false,
                        )
                        isViewOnceVoice -> com.example.chat.core.messages.ViewOnceStatePolicy.surface(
                            com.example.chat.core.messages.ViewOnceStatePolicy.Kind.VOICE,
                            opened = viewOnceOpened,
                            retainOpenedMedia = retainViewOnce,
                            playbackCompleted = viewOncePlaybackCompleted,
                        )
                        else -> null
                    }
                    if (viewOnceSurface != null && !isMe &&
                        viewOnceSurface == com.example.chat.core.messages.ViewOnceStatePolicy.Surface.LOCKED
                    ) {
                        ViewOnceLockedCard(
                            isVideo = message.attachment?.type == "video",
                            isVoice = isViewOnceVoice,
                            textColor = Color(textColor),
                            accentColor = Color(theme.accentColor),
                            surfaceColor = Color(theme.surfaceColor),
                            onTap = onViewOnceOpen,
                            retainAfterOpen = retainViewOnce,
                        )
                    } else if (viewOnceSurface != null && !isMe &&
                        viewOnceSurface == com.example.chat.core.messages.ViewOnceStatePolicy.Surface.EXPIRED
                    ) {
                        var expiredDialogOpen by remember(message.id) { mutableStateOf(false) }
                        ViewOnceExpiredCard(
                            textColor = Color(textColor),
                            onTap = { expiredDialogOpen = true },
                        )
                        if (expiredDialogOpen) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { expiredDialogOpen = false },
                                confirmButton = {
                                    androidx.compose.material3.TextButton(onClick = { expiredDialogOpen = false }) {
                                        Text("OK")
                                    }
                                },
                                title = {
                                    Text(
                                        when {
                                            isViewOnceVoice -> "Voice message expired"
                                            message.attachment?.type == "video" -> "Video expired"
                                            else -> "Photo expired"
                                        },
                                    )
                                },
                                text = { Text("This view-once message has expired. Ask the sender to send it again.") },
                            )
                        }
                    } else {
                        when (message.attachment?.type) {
                            "image" -> if (mediaContent != null) Box(Modifier.testTag("message_bubble_media")) { mediaContent() } else {
                                val attachment = message.attachment
                                if (attachment != null) {
                                    val tap: () -> Unit = { val bounds = bubbleRect; if (bounds != null && onMediaTapWithBounds != null) onMediaTapWithBounds(bounds) else onMediaTap?.invoke(); Unit }
                                    if (attachment.url?.startsWith("chaty://transfer/") == true && message.metadata["p2p_invite_ciphertext"]?.toString()?.isNotBlank() == true) P2pFileInviteCard(attachment, isMe, Color(textColor), Color(theme.accentColor), tap, p2pTransferState)
                                    else ImageAttachmentPreview(attachment = attachment, remoteImage = remoteImage, message = message, binding = attachmentBinding, resolveUrl = voiceUrlResolver, onTap = tap)
                                }
                            }
                            "video" -> {
                                val attachment = message.attachment
                                if (attachment != null) {
                                    val tap: () -> Unit = { val bounds = bubbleRect; if (bounds != null && onMediaTapWithBounds != null) onMediaTapWithBounds(bounds) else onMediaTap?.invoke(); Unit }
                                    if (attachment.url?.startsWith("chaty://transfer/") == true &&
                                        message.metadata["p2p_invite_ciphertext"]?.toString()?.isNotBlank() == true
                                    ) {
                                        P2pFileInviteCard(attachment, isMe, Color(textColor), Color(theme.accentColor), tap, p2pTransferState)
                                    } else {
                                        VideoAttachmentPreview(
                                            attachment = attachment,
                                            textColor = Color(textColor),
                                            accentColor = Color(theme.accentColor),
                                            remoteImage = remoteImage,
                                            message = message, binding = attachmentBinding,
                                            resolveUrl = voiceUrlResolver,
                                            onTap = tap,
                                        )
                                    }
                                }
                            }
                            "audio" -> {
                                val attachment = message.attachment
                                if (attachment != null) {
                                    VoiceNoteCard(
                                        attachment = attachment,
                                        textColor = Color(textColor),
                                        accentColor = Color(theme.accentColor),
                                        playButtonColor = voicePlayButtonColor,
                                        playingBarColor = voicePlayingBarColor,
                                        playbackSpeed = voicePlaybackSpeed,
                                        urlResolver = voiceUrlResolver,
                                        message = message, binding = attachmentBinding,
                                        onPlay = onVoicePlay,
                                        onPlaybackCompleted = {
                                            onVoicePlaybackCompleted?.invoke()
                                            if (isViewOnceVoice) onViewOncePlaybackCompleted?.invoke()
                                        },
                                    )
                                }
                            }
                            "document" -> {
                                val attachment = message.attachment
                                if (attachment != null) {
                                    val tap: () -> Unit = { val bounds = bubbleRect; if (bounds != null && onMediaTapWithBounds != null) onMediaTapWithBounds(bounds) else onMediaTap?.invoke(); Unit }
                                    if (attachment.url?.startsWith("chaty://transfer/") == true && message.metadata["p2p_invite_ciphertext"]?.toString()?.isNotBlank() == true) P2pFileInviteCard(attachment, isMe, Color(textColor), Color(theme.accentColor), tap, p2pTransferState)
                                    else DocumentPreview(attachment = attachment, textColor = Color(textColor), accentColor = Color(theme.accentColor), onTap = tap)
                                }
                            }
                        }
                        if (message.type == MessageType.location) {
                            LocationCard(
                                message = message,
                                textColor = Color(textColor),
                                accentColor = Color(theme.accentColor),
                            )
                        }
                        if (message.type == MessageType.contact) {
                            ContactCard(
                                message = message,
                                textColor = Color(textColor),
                                accentColor = Color(theme.accentColor),
                            )
                        }
                        if (message.type == MessageType.taskCard) {
                            TaskCardChip(
                                message = message,
                                task = task,
                                textColor = Color(textColor),
                                theme = theme,
                                onTaskTap = onTaskTap,
                                onTaskToggle = onTaskToggle,
                                onTaskMenu = onTaskMenu,
                            )
                        }
                    }
                    if (message.type != MessageType.taskCard &&
                        message.type != MessageType.location &&
                        message.type != MessageType.contact &&
                        message.text.isNotEmpty()
                    ) {
                        Column(Modifier.testTag("message_bubble_text").padding(horizontal = if (isVisualMedia) 8.dp else 0.dp, vertical = if (isVisualMedia) 4.dp else 0.dp)) {
                            // Dart: convPrefs.makeTextSelectable (default true) wraps
                            // the body text in a selectable region.
                            // Dart message_bubble.dart:1103-1120: the body text
                            // widget is AnimatedEmojiText when the pref is on,
                            // plain text otherwise; makeTextSelectable wraps
                            // whichever text widget the pref produced.
                            val bodyText: @Composable (Modifier) -> Unit = { mod ->
                                if (enableAnimatedEmojis) {
                                    AnimatedEmojiText(
                                        text = message.text,
                                        fontSize = (messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).toFloat(),
                                        color = Color(textColor),
                                        height = 1.35f,
                                        messageId = message.id,
                                        emojiStyle = emojiStyle,
                                    )
                                } else {
                                    // Chaty #34: in-text links render underlined in the theme
                                    // accent and open on tap (Compose LinkAnnotation); long-press
                                    // text selection still works. Plain text keeps the original
                                    // render; the animated-emoji path is unchanged.
                                    val linkSpans = remember(message.text) {
                                        MessageLinkPolicy.linkSpans(message.text)
                                    }
                                    val bodyStyle = TextStyle(
                                        color = Color(textColor),
                                        fontSize = (messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).sp,
                                        lineHeight = (messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current * 1.35).sp,
                                    )
                                    val mentionHandles = LocalMentionHandles.current
                                    val mentionSpans = remember(message.text, mentionHandles) { MentionPolicy.spans(message.text, mentionHandles) }
                                    if (linkSpans.isEmpty() && mentionSpans.isEmpty()) {
                                        BasicText(
                                            text = message.text,
                                            style = bodyStyle,
                                            modifier = mod,
                                        )
                                    } else {
                                        // Previous annotation key: remember(message.text, theme.accentColor)
                                        val linkedText = remember(message.text, resolvedLinkColor, mentionSpans) {
                                            buildAnnotatedString {
                                                append(message.text)
                                                mentionSpans.forEach { range ->
                                                    addStyle(SpanStyle(color = Color(resolvedLinkColor), fontWeight = FontWeight.W700), range.first, range.last + 1)
                                                }
                                                linkSpans.forEach { span ->
                                                    addLink(
                                                        LinkAnnotation.Url(
                                                            url = span.url,
                                                            styles = TextLinkStyles(
                                                                style = SpanStyle(
                                                                    // Previous link tint: Color(theme.accentColor)
                                                                    color = Color(resolvedLinkColor),
                                                                    textDecoration = TextDecoration.Underline,
                                                                ),
                                                            ),
                                                        ),
                                                        span.start,
                                                        span.end,
                                                    )
                                                }
                                            }
                                        }
                                        BasicText(
                                            text = linkedText,
                                            style = bodyStyle,
                                            modifier = mod,
                                        )
                                    }
                                }
                            }
                            val sharedLocation = remember(message.text) { SharedLocationParser.parse(message.text) }
                            if (sharedLocation != null) {
                                LocationMessageCard(sharedLocation, Color(textColor), Color(resolvedLinkColor), senderId = message.senderId)
                            } else if (makeTextSelectable) {
                                SelectionContainer {
                                    bodyText(Modifier)
                                }
                            } else {
                                bodyText(Modifier)
                            }
                        }
                    }
                    if (!isVisualMedia && message.attachment == null && message.type == MessageType.text && SharedLocationParser.parse(message.text) == null) {
                        MessageLinkPolicy.extractUrls(message.text).forEach { link ->
                            LinkPreviewCard(
                                url = link,
                                theme = theme,
                                textColor = Color(textColor),
                                service = linkPreviewService,
                            )
                        }
                    }
                    Row(
                        Modifier.align(Alignment.End).padding(horizontal = if (isVisualMedia) 8.dp else 0.dp, vertical = if (isVisualMedia) 4.dp else 0.dp),
                    ) {
                        MessageMetaRow(message, isMe, textColor, timestampColor, theme,
                            showEditedLabel, bubbleBg, onRetry)
                    }
                }
                if (message.reactions.isNotEmpty()) {
                    // Reactions sit on the bubble itself, tucked against its lower edge on the bubble's own side.
                    Row(
                        Modifier.align(if (isMe) Alignment.End else Alignment.Start).offset(y = (-6).dp).zIndex(1f)
                            .horizontalScroll(rememberScrollState()).padding(start = 10.dp, end = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        message.reactions.forEach { reaction ->
                            androidx.compose.runtime.key(message.id, reaction.emoji) {
                            ReactionBadge(
                                emoji = reaction.emoji,
                                count = reaction.userIds.size,
                                isSelected = !currentUserId.isNullOrBlank() && currentUserId in reaction.userIds,
                                reduceMotion = reduceReactionMotion,
                                backgroundColor = Color(theme.cardColor),
                                activeBorderColor = Color(theme.accentColor),
                                textColor = Color(theme.primaryTextColor),
                                onTap = {
                                    if (onReactionBadgeTap != null) onReactionBadgeTap(reaction)
                                    else onReactionTap?.invoke(reaction.emoji)
                                },
                            )
                            } // Stable badge identity: a different reaction cannot inherit feedback state.
                        }
                    }
                }
            }
        }
    }
}

/** Ticks must contrast with the ACTUAL bubble fill they sit on (Dart:
 *  ThemeData.estimateBrightnessForColor(surface)). */
/** Exact port of the task-card block in lib/features/messages/message_bubble.dart
 *  (message.type == MessageType.taskCard, lines ~586-918). Dart parity notes:
 *  - Container margin vertical 4 / padding 12 / radius 12, 1.2px state border.
 *  - Toggle circle: Dart AnimatedContainer 200ms -> animateColorAsState(tween(200)).
 *  - Dart strikethrough decorationColor (textColor a0.6) has no Compose TextStyle
 *    equivalent; LineThrough renders in text color (framework limitation).
 *  - Menu anchor = chip bounds in window px (Dart: taskCtx RenderBox localToGlobal). */
@Composable
private fun TaskCardChip(
    message: ChatMessage,
    task: ChatTask?,
    textColor: Color,
    theme: ThemeConfig,
    onTaskTap: (() -> Unit)?,
    onTaskToggle: (() -> Unit)?,
    onTaskMenu: ((Rect) -> Unit)?,
) {
    val isCompleted = task?.status == TaskStatus.completed
    val isBlocked = task?.status == TaskStatus.blocked
    val isOverdue = task?.isOverdue == true
    var chipRect by remember { mutableStateOf(Rect.Zero) }

    val toggleBg by animateColorAsState(
        targetValue = if (isCompleted) Color(theme.successColor) else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "taskToggleBg",
    )
    val toggleBorder by animateColorAsState(
        targetValue = if (isCompleted) {
            Color(theme.successColor)
        } else if (isOverdue) {
            Color(theme.dangerColor)
        } else {
            Color(theme.accentColor)
        },
        animationSpec = tween(durationMillis = 200),
        label = "taskToggleBorder",
    )

    Column(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .onGloballyPositioned { chipRect = it.boundsInWindow() }
            .background(
                color = if (isCompleted) {
                    Color.Black.copy(alpha = 0.1f)
                } else {
                    Color(theme.surfaceColor).copy(alpha = 0.85f)
                },
                shape = RoundedCornerShape(12.dp),
            )
            .border(
                width = 1.2.dp,
                color = if (isCompleted) {
                    Color(theme.successColor).copy(alpha = 0.4f)
                } else if (isBlocked) {
                    Color(theme.dangerColor).copy(alpha = 0.5f)
                } else if (isOverdue) {
                    Color(theme.dangerColor).copy(alpha = 0.4f)
                } else {
                    Color(theme.accentColor).copy(alpha = 0.35f)
                },
                shape = RoundedCornerShape(12.dp),
            )
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).then(
                    if (onTaskToggle != null) Modifier.clickable(
                        role = androidx.compose.ui.semantics.Role.Checkbox,
                        onClickLabel = if (isCompleted) "Mark task incomplete" else "Complete task",
                        onClick = onTaskToggle,
                    ).semantics {
                        contentDescription = "Task completion"
                        stateDescription = if (isCompleted) "Completed" else "Incomplete"
                    } else Modifier,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(22.dp).background(toggleBg, CircleShape)
                        .border(2.dp, toggleBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isCompleted) com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.check, semanticLabel = null,
                        color = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = task?.title ?: message.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = textColor,
                    fontWeight = FontWeight.W700,
                    fontSize = (14 * theme.fontScale).sp,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else null,
                ),
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (onTaskTap != null) {
                            Modifier.clickable { onTaskTap() }
                        } else {
                            Modifier
                        },
                    ),
            )
            if (onTaskMenu != null) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.moreOptions,
                    semanticLabel = null,
                    color = textColor.copy(alpha = 0.6f),
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(48.dp)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Task options") { onTaskMenu(chipRect) }
                        .padding(15.dp),
                )
            }
        }
        if (task != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val priorityColor = when (task.priority) {
                    TaskPriority.urgent -> Color(theme.dangerColor)
                    TaskPriority.high -> Color(theme.accentColor)
                    else -> Color(theme.secondaryTextColor)
                }
                Text(
                    text = task.priority.name.uppercase(),
                    style = TextStyle(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.W700,
                        color = priorityColor,
                    ),
                    modifier = Modifier
                        .background(priorityColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Spacer(Modifier.width(6.dp))
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.schedule,
                    semanticLabel = null,
                    color = if (isOverdue) Color(theme.dangerColor) else textColor.copy(alpha = 0.65f),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    task.dueRelativeText,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = if (isOverdue) FontWeight.W700 else FontWeight.W500,
                        color = if (isOverdue) Color(theme.dangerColor) else textColor.copy(alpha = 0.75f),
                    ),
                )
                if (task.checklistItems.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))

//Icon(
//                        Icons.Rounded.Checklist,
//                        contentDescription = null,
//                        tint = textColor.copy(alpha = 0.65f),
//                        modifier = Modifier.size(13.dp),
//                    )
                    com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.checklist, Icons.Rounded.Checklist,
                        contentDescription = null,
                        tint = textColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "${task.completedChecklistCount}/${task.checklistItems.size}",
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.W600,
                            color = textColor.copy(alpha = 0.75f),
                        ),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "View details →",
            style = TextStyle(
                color = Color(theme.accentColor),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.W600,
            ),
            modifier = if (onTaskTap != null) Modifier.clickable { onTaskTap() } else Modifier,
        )
    }
}

private fun tickContrast(first: Color, second: Color): Float {
    val a = first.luminance()
    val b = second.luminance()
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}

private fun tickUnreadColor(surface: Color, secondaryText: Color): Color {
    val preferred = secondaryText.copy(alpha = 1f)
    if (tickContrast(surface, preferred) >= 3f) return preferred
    val light = Color.White
    val dark = Color.Black
    return if (tickContrast(surface, light) >= tickContrast(surface, dark)) light else dark
}

private fun tickReadColor(surface: Color, @Suppress("UNUSED_PARAMETER") success: Color = Color.Unspecified): Color =
    if (surface.luminance() > 0.5f) Color(0xFF34B7F1) else Color(0xFF53BDEB)

@Composable
private fun MessageMetaRow(
    message: ChatMessage,
    isMe: Boolean,
    textColor: Long,
    timestampColor: Long,
    theme: ThemeConfig,
    showEditedLabel: Boolean,
    bubbleBg: Long,
    onRetry: (() -> Unit)?,
) {
    Row(Modifier.defaultMinSize(minWidth = 42.dp), verticalAlignment = Alignment.CenterVertically) {
        if (message.editedAt != null && showEditedLabel) {
            Text(
                "edited",
                color = Color(argbWithAlpha(textColor, 0.58)),
                fontSize = 9.5.sp,
            )
            Box(Modifier.width(4.dp))
        }
        if (message.isPinned) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.pin,
                semanticLabel = null,
                color = Color(argbWithAlpha(textColor, 0.7)),
                modifier = Modifier.size(11.dp),
            )
            Box(Modifier.width(3.dp))
        }
        if (message.isStarred) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.starFilled,
                semanticLabel = null,
                color = Color(theme.accentColor),
                modifier = Modifier.size(11.dp),
            )
            Box(Modifier.width(3.dp))
        }
        Text(
            bubbleMetaTimeFormatter.format(message.createdAt.atZone(ZoneId.systemDefault())),
            color = Color(timestampColor),
            fontSize = (10.5 * theme.fontScale).sp,
            maxLines = 1,
            softWrap = false,
        )
        if (isMe) {
            Box(Modifier.width(4.dp))
            Box(
                Modifier.testTag("message_delivery_status").then(
                    if (message.deliveryState == DeliveryState.failed && onRetry != null) {
                        Modifier.size(48.dp)
                            .semantics(mergeDescendants = true) { }
                            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Retry message") { onRetry() }
                    } else Modifier,
                ),
                contentAlignment = Alignment.Center,
            ) {
                DeliveryStatusIcon(
                    style = theme.deliveryTickStyle,
                    state = message.deliveryState,
                    unreadColor = tickUnreadColor(Color(bubbleBg), Color(theme.secondaryTextColor)),
                    readColor = tickReadColor(Color(bubbleBg), Color(theme.successColor)),
                    size = 15.dp,
                )
            }
        }
    }
}

@Composable
private fun ReactionBadge(
    emoji: String,
    count: Int,
    isSelected: Boolean,
    reduceMotion: Boolean,
    backgroundColor: Color,
    activeBorderColor: Color,
    textColor: Color,
    onTap: () -> Unit,
) {
    val tapNow by androidx.compose.runtime.rememberUpdatedState(onTap)
    // Previous per-badge observer: val reduceMotion = rememberChatyReduceMotion()
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) activeBorderColor else activeBorderColor.copy(alpha = 0.25f),
        animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else
            androidx.compose.animation.core.tween(com.example.chat.ui.kit.ChatyMotion.fastMs),
        label = "reactionBorder",
    )
    // Redesign (owner, 2026-12-25: "reactions need to be rounded and simply animated"): a round pill that pops in
    // with a spring when it first appears, a soft shadow, and the emoji gently animated. The 48dp touch area stays,
    // around the smaller pill.
    val appear = remember { androidx.compose.animation.core.Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduceMotion) appear.animateTo(1f, androidx.compose.animation.core.spring(0.5f, 420f)) }
    Box(
        Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { tapNow() },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .graphicsLayer { scaleX = appear.value; scaleY = appear.value; alpha = appear.value.coerceIn(0f, 1f) }
                .reactionFeedback(count, isSelected, reduceMotion)
                .shadow(3.dp, androidx.compose.foundation.shape.CircleShape)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (isSelected) androidx.compose.ui.graphics.lerp(backgroundColor, activeBorderColor, 0.18f) else backgroundColor)
                .border(width = if (isSelected) 1.5.dp else 1.dp, color = borderColor, shape = androidx.compose.foundation.shape.CircleShape)
                .padding(start = 7.dp, end = if (count > 1) 9.dp else 7.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedEmojiView(unicode = emoji, size = 17f, animate = !reduceMotion, mode = EmojiDisplayMode.reaction)
            if (count > 1) {
                Box(Modifier.width(4.dp))
                Text("$count", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.W700)
            }
        }
    }
    /* Previous badge: RoundedCornerShape(14.dp) row with a 48dp minimum height, static emoji, count shown from 1. */
}

@Composable
private fun ImageAttachmentPreview(
    attachment: MessageAttachment,
    remoteImage: RemoteImageSlot?,
    message: ChatMessage, binding: AttachmentConsumerBinding?,
    resolveUrl: (suspend (String) -> String)?,
    onTap: (() -> Unit)?,
) = MediaAttachmentPreview(attachment, remoteImage, resolveUrl, onTap, false, message, binding)

@Composable
private fun VideoAttachmentPreview(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    remoteImage: RemoteImageSlot?,
    message: ChatMessage, binding: AttachmentConsumerBinding?,
    resolveUrl: (suspend (String) -> String)?,
    onTap: (() -> Unit)?,
) = MediaAttachmentPreview(attachment, remoteImage, resolveUrl, onTap, true, message, binding)

/** Port of _VoiceNotePlayer (message_bubble.dart:1578-1730): signed-url load on first play,
 *  pause/resume, restart after completion, live speed apply while playing, progress bar
 *  (playingBarColor override) and "pos / total" label. Playback engine is android.media.MediaPlayer
 *  (Dart: just_audio); runtime audio behaviour is not hardware-verified. */
@Composable
private fun VoiceNoteCard(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    playButtonColor: Color? = null,
    playingBarColor: Color? = null,
    playbackSpeed: Double = 1.0,
    urlResolver: (suspend (String) -> String)? = null,
    onPlay: ((MessageAttachment) -> Unit)?,
    message: ChatMessage,
    binding: AttachmentConsumerBinding?,
    onPlaybackCompleted: (() -> Unit)? = null,
) {
    val preferences = com.example.chat.ServiceLocator.preferencesController
    var generation by remember(preferences) { androidx.compose.runtime.mutableLongStateOf(preferences.scopeGeneration) }
    androidx.compose.runtime.DisposableEffect(preferences) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        val listener: () -> Unit = {
            main.post { if (alive.get()) generation = preferences.scopeGeneration }
        }
        preferences.addListener(listener); listener()
        onDispose { alive.set(false); preferences.removeListener(listener) }
    }
    val originalGeneration = generation
    androidx.compose.runtime.key(attachment.id, binding?.session, originalGeneration) {
        GuardedVoiceNoteCard(attachment, textColor, accentColor, playButtonColor, playingBarColor,
            playbackSpeed, urlResolver, onPlay, message, binding, onPlaybackCompleted,
            ownerCurrent = { preferences.scopeGeneration == originalGeneration &&
                (binding == null || binding.currentSession() == binding.session) })
    }
}

@Composable
private fun GuardedVoiceNoteCard(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    playButtonColor: Color? = null,
    playingBarColor: Color? = null,
    playbackSpeed: Double = 1.0,
    urlResolver: (suspend (String) -> String)? = null,
    onPlay: ((MessageAttachment) -> Unit)?,
    message: ChatMessage,
    binding: AttachmentConsumerBinding?,
    onPlaybackCompleted: (() -> Unit)? = null,
    ownerCurrent: () -> Boolean,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // A speed chip on the note itself (owner, 2026-12-25): tap to cycle 1x, 1.5x, 2x for this note.
    var localSpeed by remember { mutableStateOf<Double?>(null) }
    val effectiveSpeed = localSpeed ?: playbackSpeed
    val audioContext = androidx.compose.ui.platform.LocalContext.current
    val player = remember { android.media.MediaPlayer() }
    var waveform by remember(message.id) { mutableStateOf<List<Float>?>(VoiceWaveCache.get(audioContext, message.id)) }
    var waveformJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var totalMs by remember { mutableStateOf<Int?>(null) }
    var positionMs by remember { mutableStateOf(0) }
    var playbackSource by remember { mutableStateOf<com.example.chat.data.media.ResolvedSource?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    val completedCallback by androidx.compose.runtime.rememberUpdatedState(onPlaybackCompleted)
    val ownerAlive = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    val voiceLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    fun releasePlaybackLeaseAfterReader() {
        val source = playbackSource; playbackSource = null
        val reader = waveformJob; waveformJob = null
        com.example.chat.core.audio.releaseAfterReader(reader) { releaseConsumerSource(source) }
    }
    val guard = remember(player) {
        com.example.chat.core.audio.CommunicationPlaybackGuard(
            arbiter = com.example.chat.ServiceLocator.communicationMediaArbiter,
            pauseNative = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    if (prepared && player.isPlaying) player.pause()
                    playing = false
                }
            },
            disposeNative = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    player.setOnPreparedListener(null); player.setOnErrorListener(null)
                    player.setOnCompletionListener(null); player.release()
                    prepared = false; playing = false
                    releasePlaybackLeaseAfterReader()
                }
            },
            isOwnerCurrent = { ownerAlive.get() && ownerCurrent() &&
                voiceLifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) },
            nativeOperationTimeoutMillis = 30_000L,
            onCallSuspended = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    playing = false
                    playbackError = "Playback paused for a call. Tap to play again afterward."
                }
            },
        )
    }
    suspend fun resetNativeAndRelease() {
        guard.serializeNativeCleanup {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                player.setOnPreparedListener(null); player.setOnErrorListener(null); player.setOnCompletionListener(null)
                player.reset(); prepared = false; playing = false
                releasePlaybackLeaseAfterReader()
            }
        }
    }
    // Handler posts guarantee the native callback has returned before cleanup starts.
    val nativeCallbackQueue = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    androidx.compose.runtime.DisposableEffect(player, guard) {
        onDispose {
            ownerAlive.set(false); guard.markClosing()
            // Independent of the composition scope, which is being cancelled now.
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate).launch {
                try { guard.dispose() } catch (_: Exception) {
                    // Guard cleanup is retryable and holds its reservation until successful.
                    try { guard.dispose() } catch (_: Exception) {
                        android.util.Log.w("VoiceNoteCard", "Native audio cleanup could not be confirmed")
                    }
                }
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(voiceLifecycleOwner, guard) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) scope.launch {
                guard.pause(); playing = false
            }
        }
        voiceLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { voiceLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    androidx.compose.runtime.LaunchedEffect(playing, effectiveSpeed, guard) {
        if (playing && prepared) {
            try {
                val accepted = guard.runNative {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        player.playbackParams = player.playbackParams.setSpeed(effectiveSpeed.toFloat())
                    }
                }
                if (!accepted) { playing = false; playbackError = "Playback is unavailable during a call or account change." }
            } catch (e: kotlinx.coroutines.CancellationException) {
                resetNativeAndRelease(); throw e
            } catch (_: Exception) {
                resetNativeAndRelease(); playbackError = "Playback speed could not be applied."
            }
        }
        while (playing && ownerAlive.get() && ownerCurrent()) {
            try { positionMs = player.currentPosition } catch (_: IllegalStateException) { playing = false }
            kotlinx.coroutines.delay(100)
        }
    }
    fun fmt(ms: Int): String {
        val sec = ms / 1000
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    }
    fun toggle() {
        if (loading || !ownerAlive.get() || !ownerCurrent()) return
        onPlay?.invoke(attachment)
        scope.launch {
            if (playing) { guard.pause(); playing = false; return@launch }
            loading = true; playbackError = null
            try {
                if (!prepared) {
                    val path = attachment.url
                    check(!path.isNullOrEmpty()) { "Audio is unavailable." }
                    val url = if (binding != null) {
                        val source = binding.resolve(message, true)
                        try {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            check(binding.deliver(source) { playbackSource = source }) { "Session changed" }
                        } catch (e: kotlinx.coroutines.CancellationException) { releaseConsumerSource(source); throw e }
                        source.consumerUri() ?: throw IllegalStateException(source.audioUnavailableMessage())
                    } else urlResolver?.invoke(path) ?: path
                    val accepted = guard.runNative {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                                // MediaPlayer callbacks run on its main-thread creation Looper.
                                // They complete native state only, never reenter guard/arbiter.
                                player.setOnPreparedListener { if (cont.isActive) cont.resumeWith(Result.success(Unit)) }
                                player.setOnErrorListener { _, _, _ ->
                                    if (cont.isActive) cont.resumeWith(Result.failure(IllegalStateException("Audio unavailable")))
                                    true
                                }
                                if (binding != null) player.setDataSource(audioContext, android.net.Uri.parse(url))
                                else player.setDataSource(url)
                                player.prepareAsync()
                            }
                            totalMs = player.duration; prepared = true
                            player.setOnErrorListener { _, _, _ ->
                                nativeCallbackQueue.post {
                                    scope.launch {
                                        resetNativeAndRelease()
                                        if (ownerAlive.get()) playbackError = "Audio could not be played."
                                    }
                                }
                                true
                            }
                            player.setOnCompletionListener {
                                nativeCallbackQueue.post {
                                    scope.launch {
                                        resetNativeAndRelease()
                                        if (ownerAlive.get() && ownerCurrent()) {
                                            positionMs = totalMs ?: 0; completedCallback?.invoke()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    check(accepted) { "Playback blocked" }
                    val source = playbackSource
                    if (waveform == null && source is com.example.chat.data.media.ResolvedSource.Leased) {
                        waveformJob = scope.launch {
                            val peaks = decodeVoiceWaveform(source.lease.file)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            if (ownerAlive.get() && ownerCurrent()) binding?.deliverIfCurrent { waveform = peaks; if (peaks != null) VoiceWaveCache.put(audioContext, message.id, peaks) }
                        }
                    }
                }
                val accepted = guard.runNative {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        // playbackParams can implicitly start native audio, so it belongs here too.
                        player.playbackParams = player.playbackParams.setSpeed(effectiveSpeed.toFloat())
                        if (binding == null) player.start()
                        else check(binding.deliverIfCurrent { player.start() }) { "Session changed" }
                        playing = true
                    }
                }
                if (!accepted) {
                    playing = false
                    playbackError = if (com.example.chat.ServiceLocator.callSignaling.currentSession != null) "Voice messages play after the call ends." else "Playback is unavailable right now. Tap to try again."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                resetNativeAndRelease(); throw e
            } catch (e: Exception) {
                resetNativeAndRelease()
                playbackError = if (com.example.chat.ServiceLocator.callSignaling.currentSession != null)
                    "Voice messages play after the call ends."
                else e.message?.takeIf { it.isNotBlank() && it.length < 90 && !it.contains("Exception") } ?: "This voice message could not be played. Tap to try again."
            } finally { loading = false }
        }
    }
    val fallbackMs = (attachment.durationSeconds.toLong() * 1000).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    val total = totalMs?.takeIf { it > 0 } ?: fallbackMs
    val progress = if (total <= 0) 0f else (positionMs.toFloat() / total).coerceIn(0f, 1f)
    // Owner, 2026-12-25: on themes where the accent is the same colour as the sent bubble, the play button and the
    // wave were drawn in the bubble's own colour and disappeared. Unless the user picked colours, the button and the
    // wave now use the bubble's text colour, which always reads on the bubble (as in Telegram and WhatsApp).
    val accentFill = playButtonColor ?: textColor
    val barColor = playingBarColor ?: textColor
    Row(
        Modifier
            .widthIn(min = 220.dp, max = 260.dp)
            .fillMaxWidth()
            .padding(start = 0.dp, end = 4.dp, top = 4.dp, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The play button wears a thin ring that fills as the note plays.
        Box(
            Modifier
                .size(44.dp)
                .drawBehind {
                    val stroke = 2.5.dp.toPx()
                    drawCircle(accentFill.copy(alpha = 0.22f), size.minDimension / 2f - stroke / 2f, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    if (progress > 0f) drawArc(accentFill, -90f, 360f * progress, false,
                        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, stroke / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                .padding(5.dp)
                .clip(CircleShape)
                .background(accentFill)
                .testTag("voice-note-toggle-" + message.id)
                .clickable(enabled = !loading, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (playing) "Pause voice note" else "Play voice note") { toggle() },
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(16.dp), strokeWidth = 2.dp,
                    color = com.example.chat.ui.kit.themeGlyphColor(accentFill, com.example.chat.ui.theme.LocalThemeConfig.current),
                )
            } else {
                val iconPop by androidx.compose.animation.core.animateFloatAsState(if (playing) 1f else 0f,
                    androidx.compose.animation.core.spring(0.55f, 600f), label = "voicePlayIcon")
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "Pause voice note" else "Play voice note",
                    tint = com.example.chat.ui.kit.themeGlyphColor(accentFill, com.example.chat.ui.theme.LocalThemeConfig.current),
                    modifier = Modifier.size(22.dp).graphicsLayer {
                        val s = 1f - 0.18f * kotlin.math.sin(iconPop * Math.PI.toFloat()); scaleX = s; scaleY = s
                    },
                )
            }
        }
        Box(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            // Rounded bars drawn from the note's own sound. Until it has been read, the bars lie flat and even,
            // so nothing pretends to be the shape of the sound.
            val peaks = waveform
            val bars = 34
            // While it plays, the bars around the playhead ripple like a music visualiser.
            val waveMotion = androidx.compose.animation.core.rememberInfiniteTransition(label = "voiceWave")
            val wavePhase by waveMotion.animateFloat(0f, (2 * Math.PI).toFloat(), androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing)), label = "voiceWavePhase")
            // Until the note's own sound has been read, a slim track shows (no invented shape); once read, the
            // bars grow out of the track with a spring (owner, 2026-12-25: the flat bars looked like a barcode).
            val grow = remember(message.id) { androidx.compose.animation.core.Animatable(if (peaks.isNullOrEmpty()) 0f else 1f) }
            androidx.compose.runtime.LaunchedEffect(peaks) {
                if (!peaks.isNullOrEmpty() && grow.value < 1f) grow.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 260f))
            }
            val levels = remember(peaks) {
                if (peaks.isNullOrEmpty()) List(bars) { 0f } else List(bars) { i ->
                    val from = i * peaks.size / bars
                    val to = ((i + 1) * peaks.size / bars).coerceAtLeast(from + 1).coerceAtMost(peaks.size)
                    peaks.subList(from, to).maxOrNull()?.coerceIn(0f, 1f) ?: 0f
                }
            }
            androidx.compose.foundation.Canvas(
                Modifier.fillMaxWidth().height(30.dp)
                    .pointerInput(prepared, total) {
                        detectTapGestures { at ->
                            if (prepared && total > 0) {
                                val target = (at.x / size.width).coerceIn(0f, 1f) * total
                                runCatching { player.seekTo(target.toInt()) }
                                positionMs = target.toInt()
                            }
                        }
                    }
                    // Drag along the wave to move through the note.
                    .pointerInput(prepared, total) {
                        detectHorizontalDragGestures { change, _ ->
                            if (prepared && total > 0) {
                                change.consume()
                                val target = (change.position.x / size.width).coerceIn(0f, 1f) * total
                                runCatching { player.seekTo(target.toInt()) }
                                positionMs = target.toInt()
                            }
                        }
                    },
            ) {
                val step = size.width / bars
                val width = (step * 0.56f).coerceAtLeast(2f)
                if (peaks.isNullOrEmpty()) {
                    // Owner, 2026-12-25: a voice message showed no wave until it was played. Until the real wave is read
                    // from the file, draw a steady stand-in wave made from the message id, so the bubble never looks empty.
                    // Previous: a slim track with a dot.
                    var seed = message.id.hashCode().toLong() and 0xFFFFFFFFL
                    for (index in 0 until bars) {
                        seed = (seed * 1103515245L + 12345L) and 0x7FFFFFFFL
                        val level = 0.22f + 0.6f * ((seed % 1000L) / 1000f) * (0.6f + 0.4f * kotlin.math.sin(index * 0.55f).let { it * it })
                        val h = (size.height * level).coerceIn(width, size.height)
                        val x = step * index + (step - width) / 2f
                        val played = (index + 0.5f) / bars <= progress
                        drawRoundRect(if (played) barColor else barColor.copy(alpha = 0.38f), androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2f),
                            androidx.compose.ui.geometry.Size(width, h), androidx.compose.ui.geometry.CornerRadius(width / 2f))
                    }
                    return@Canvas
                }
                if (false) {
                    val th = 3.dp.toPx(); val y = size.height / 2f
                    drawRoundRect(barColor.copy(alpha = 0.26f), androidx.compose.ui.geometry.Offset(0f, y - th / 2f),
                        androidx.compose.ui.geometry.Size(size.width, th), androidx.compose.ui.geometry.CornerRadius(th / 2f))
                    if (progress > 0f) drawRoundRect(barColor, androidx.compose.ui.geometry.Offset(0f, y - th / 2f),
                        androidx.compose.ui.geometry.Size(size.width * progress, th), androidx.compose.ui.geometry.CornerRadius(th / 2f))
                    drawCircle(barColor, (if (playing) 6f else 5f).dp.toPx(), androidx.compose.ui.geometry.Offset((size.width * progress).coerceAtLeast(5.dp.toPx()), y))
                    return@Canvas
                }
                levels.forEachIndexed { index, rawLevel ->
                    val level = rawLevel * grow.value
                    val near = if (playing) (1f - kotlin.math.abs((index + 0.5f) / bars - progress) * 6f).coerceIn(0f, 1f) else 0f
                    val ripple = 1f + near * 0.45f * kotlin.math.sin(wavePhase + index * 0.9f)
                    val h = (size.height * (0.14f + 0.86f * level) * ripple).coerceIn(width, size.height)
                    val x = step * index + (step - width) / 2f
                    val played = (index + 0.5f) / bars <= progress
                    drawRoundRect(if (played) barColor else barColor.copy(alpha = 0.32f),
                        androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2f), androidx.compose.ui.geometry.Size(width, h),
                        androidx.compose.ui.geometry.CornerRadius(width / 2f))
                }
                if (progress > 0f) drawCircle(barColor, 4.5.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width * progress, size.height / 2f))
            }
            Box(Modifier.height(4.dp))
            playbackError?.let { Text(it, color = textColor, fontSize = 10.sp) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (playing || positionMs > 0) fmt(positionMs) else if (total > 0) fmt(total) else "--:--",
                    color = textColor.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                val speedLabel = when (effectiveSpeed) { 1.5 -> "1.5×"; 2.0 -> "2×"; else -> "1×" }
                // The speed chip shows while the note plays (or once a speed is picked), as in other messengers.
                val chipIn by androidx.compose.animation.core.animateFloatAsState(if (playing || localSpeed != null) 1f else 0f,
                    androidx.compose.animation.core.spring(0.6f, 500f), label = "voiceSpeedChip")
                if (chipIn > 0.01f) Text(speedLabel, color = barColor, fontSize = 11.sp, fontWeight = FontWeight.W800,
                    modifier = Modifier.graphicsLayer { scaleX = chipIn; scaleY = chipIn; alpha = chipIn }
                        .clip(RoundedCornerShape(10.dp)).background(barColor.copy(alpha = 0.16f))
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Change playback speed") {
                            localSpeed = when (effectiveSpeed) { 1.0 -> 1.5; 1.5 -> 2.0; else -> 1.0 }
                        }.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}

@Composable
private fun DocumentPreview(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    onTap: (() -> Unit)?,
) {
    // Redesign (owner, 2026-12-25: the file card looked plain). A file glyph with a folded corner, coloured by kind
    // (PDF, picture, document, sheet, archive, audio, video), the name and size, and a round open button.
    val extension = if (attachment.name.contains('.')) attachment.name.substringAfterLast('.').uppercase().take(4) else "FILE"
    val kind = when (extension) {
        "PDF" -> Color(0xFFE5484D)
        "JPG", "JPEG", "PNG", "WEBP", "HEIC", "GIF" -> Color(0xFF30A46C)
        "DOC", "DOCX", "TXT", "RTF", "ODT" -> Color(0xFF3E63DD)
        "XLS", "XLSX", "CSV", "ODS" -> Color(0xFF29A383)
        "PPT", "PPTX", "KEY" -> Color(0xFFF76B15)
        "ZIP", "RAR", "7Z", "TAR", "GZ" -> Color(0xFFFFB224)
        "MP3", "M4A", "WAV", "AAC", "OGG", "OPUS" -> Color(0xFF8E4EC6)
        "MP4", "MOV", "MKV", "WEBM" -> Color(0xFFD6409F)
        "APK" -> Color(0xFF46A758)
        else -> accentColor
    }
    Row(
        Modifier
            .widthIn(min = 220.dp, max = 270.dp)
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(textColor.copy(alpha = 0.06f))
            .clickable(enabled = onTap != null, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Open ${attachment.name}") { onTap?.invoke() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(38.dp).height(46.dp), contentAlignment = Alignment.BottomCenter) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val fold = size.width * 0.32f
                val sheet = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, 6f); quadraticBezierTo(0f, 0f, 6f, 0f); lineTo(size.width - fold, 0f); lineTo(size.width, fold)
                    lineTo(size.width, size.height - 6f); quadraticBezierTo(size.width, size.height, size.width - 6f, size.height)
                    lineTo(6f, size.height); quadraticBezierTo(0f, size.height, 0f, size.height - 6f); close()
                }
                drawPath(sheet, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(kind.copy(alpha = 0.95f), kind.copy(alpha = 0.75f))))
                drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(size.width - fold, 0f); lineTo(size.width - fold, fold - 3f)
                    quadraticBezierTo(size.width - fold, fold, size.width - fold + 3f, fold); lineTo(size.width, fold); close() }, Color.White.copy(alpha = 0.45f))
            }
            Text(extension, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.W800, maxLines = 1, modifier = Modifier.padding(bottom = 6.dp))
        }
        Box(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(attachment.name, color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.W600, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box(Modifier.height(2.dp))
            Text("${attachment.size} · $extension", color = textColor.copy(alpha = 0.65f), fontSize = 11.5.sp)
        }
        Box(Modifier.width(8.dp))
        Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(kind.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.chevronRight, semanticLabel = null, color = kind, size = 18.dp)
        }
    }
    /* Previous card: dark translucent row with an accent-tinted icon tile and a bare chevron. */
}

@Composable
private fun LocationCard(message: ChatMessage, textColor: Color, accentColor: Color) {
    val latitude = (message.metadata["latitude"] as? Number)?.toDouble()
        ?: message.metadata["latitude"]?.toString()?.toDoubleOrNull()
    val longitude = (message.metadata["longitude"] as? Number)?.toDouble()
        ?: message.metadata["longitude"]?.toString()?.toDoubleOrNull()
    Column(
        Modifier
            .widthIn(max = 270.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.12f)),
    ) {
        Box(
            Modifier.fillMaxWidth().height(142.dp),
            contentAlignment = Alignment.Center,
        ) {

//Icon(
//                Icons.Rounded.LocationOn,
//                contentDescription = null,
//                tint = accentColor,
//                modifier = Modifier.size(46.dp),
//            )
            com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.location, Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(46.dp),
            )
        }
        Row(
            Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {

//Icon(
//                Icons.Rounded.LocationOn,
//                contentDescription = null,
//                tint = accentColor,
//                modifier = Modifier.size(20.dp),
//            )
            com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.location, Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp),
            )
            Box(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Shared location", color = textColor, fontWeight = FontWeight.W800)
                Text(
                    if (latitude == null || longitude == null) "Tap to open location"
                    else "%.5f, %.5f".format(latitude, longitude),
                    color = textColor.copy(alpha = 0.72f),
                    fontSize = 10.5.sp,
                )
            }
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.openInNew,
                semanticLabel = null,
                color = textColor.copy(alpha = 0.7f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun ContactCard(message: ChatMessage, textColor: Color, accentColor: Color) {
    val name = message.metadata["contact_name"]?.toString()?.trim()
    val phones = (message.metadata["phones"] as? List<*>)?.map { it.toString() }?.filter { it.isNotEmpty() }
        ?: emptyList()
    val emails = (message.metadata["emails"] as? List<*>)?.map { it.toString() }?.filter { it.isNotEmpty() }
        ?: emptyList()
    val fallbackName = message.text.split("\n").first().replaceFirst("👤", "").trim()
    val displayName = if (!name.isNullOrEmpty()) name
    else if (fallbackName.isEmpty()) "Shared contact" else fallbackName
    val initials = displayName.split(Regex("\\s+")).filter { it.isNotEmpty() }
        .take(2).joinToString("") { it[0].toString() }.uppercase()
    Column(
        Modifier
            .widthIn(max = 270.dp)
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(accentColor.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (initials.isEmpty()) "C" else initials,
                    color = accentColor,
                    fontWeight = FontWeight.W800,
                )
            }
            Box(Modifier.width(10.dp))
            Text(
                displayName,
                color = textColor,
                fontWeight = FontWeight.W800,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (phones.isNotEmpty()) {
            Box(Modifier.height(8.dp))
            Text(phones.first(), color = textColor.copy(alpha = 0.78f), fontSize = 11.5.sp)
        }
        if (emails.isNotEmpty()) {
            Box(Modifier.height(3.dp))
            Text(
                emails.first(),
                color = textColor.copy(alpha = 0.72f),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun P2pFileInviteCard(
    attachment: MessageAttachment,
    isMe: Boolean,
    textColor: Color,
    accentColor: Color,
    onTap: () -> Unit,
    transferState: P2pFileTransferService.TransferState? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val transferLabel = when (transferState?.status) {
        "Sending" -> "Sending · ${(transferState.progress * 100).toInt().coerceAtMost(99)}%"
        "Receiving" -> "Receiving · ${(transferState.progress * 100).toInt().coerceAtMost(99)}%"
        "Waiting for recipient" -> "Waiting for recipient"
        "Secure channel connected", "Secure channel ready" -> "Secure connection · ready"
        "Connecting", "Waiting for secure data channel" -> "Connecting securely"
        "Paused by network backpressure", "Network backpressure — waiting" -> "Weak signal · safely queued"
        "Connection interrupted — retrying", "Requesting secure reconnect", "Reconnecting directly…" -> "Reconnecting securely"
        "Waiting for sender / network" -> "Waiting for sender"
        "Peer paused" -> "Recipient paused"
        "Connection could not recover" -> "Connection lost · retry available"
        "Received and verified" -> "Received · ready to play"
        "Sent" -> "Sent securely · verified"
        "Channel closed" -> "Direct connection closed · tap to retry"
        "Waiting for recipient — resuming", "Paused — source ready to resume" -> "Waiting · tap to resume"
        "Failed" -> "Transfer failed · tap to retry/cancel"
        "Cancelled" -> "Transfer cancelled"
        else -> if (isMe) "Waiting for recipient" else "Tap to receive original"
    }
    if (attachment.type == "video") {
        // Keep the invitation looking like a native video message, not a pasted URL.
        // The real media bytes stay peer-to-peer and are never embedded in chat metadata.
        Column(
            Modifier
                .widthIn(min = 220.dp, max = 290.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surface)
                .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                .clickable(onClick = onTap),
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .background(scheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.callVideoOff,
                        semanticLabel = "Video transfer",
                        color = scheme.onSurface.copy(alpha = 0.72f),
                        modifier = Modifier.size(38.dp),
                    )
                    Text("SECURE VIDEO", color = scheme.onSurface.copy(alpha = 0.70f), fontSize = 9.sp, fontWeight = FontWeight.W800)
                }
                Box(
                    Modifier.align(Alignment.Center).size(48.dp)
                        .clip(CircleShape).background(accentColor.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center,
                ) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.playArrow, semanticLabel = "Receive video", color = scheme.onSurface, modifier = Modifier.size(30.dp))
                }
                Text(
                    "END-TO-END ENCRYPTED",
                    modifier = Modifier.align(Alignment.BottomStart).padding(9.dp),
                    color = scheme.onSurface.copy(alpha = 0.75f),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.W800,
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(attachment.name, color = scheme.onSurface, fontWeight = FontWeight.W700, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(attachment.size, color = scheme.onSurface.copy(alpha = 0.68f), fontSize = 11.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        transferLabel,
                        color = accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.W700,
                    )
                }
            }
        }
        return
    }

    Row(
        Modifier
            .widthIn(min = 220.dp, max = 290.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(accentColor.copy(alpha = 0.10f))
            .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .clickable(onClick = onTap)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(accentColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            val fileIcon = if (attachment.type == "image") Icons.Outlined.ImageNotSupported else Icons.Rounded.Description
            Icon(fileIcon, contentDescription = null, tint = accentColor, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(attachment.name, color = textColor, fontWeight = FontWeight.W700, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(attachment.size, color = textColor.copy(alpha = 0.68f), fontSize = 11.sp)
            Text(
                transferLabel,
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.W700,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun ViewOnceLockedCard(
    isVideo: Boolean,
    textColor: Color,
    accentColor: Color,
    surfaceColor: Color,
    onTap: (() -> Unit)?,
    isVoice: Boolean = false,
    retainAfterOpen: Boolean = false,
) {
    Column(
        Modifier
            .widthIn(max = 210.dp)
            .fillMaxWidth()
            .heightIn(min = 130.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceColor.copy(alpha = 0.55f))
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(
                role = androidx.compose.ui.semantics.Role.Button,
                onClickLabel = if (isVoice) "Play view-once voice message" else "Open view-once message",
            ) { onTap?.invoke() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            if (isVoice) Icons.Rounded.MicOff else if (isVideo) Icons.Rounded.VideocamOff else Icons.Outlined.ImageNotSupported,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(30.dp),
        )
        Box(Modifier.height(8.dp))
        Text(
            if (isVoice) "View once voice message" else "View once",
            color = textColor.copy(alpha = 0.85f),
            fontSize = 12.sp,
            fontWeight = FontWeight.W700,
        )
        Box(Modifier.height(2.dp))
        Text(
            // Voice still plays once while retention is on; only image/video
            // stay visible after opening (ViewOnceStatePolicy).
            if (isVoice) "Tap to listen • plays only once"
            else if (retainAfterOpen) "Tap to open"
            else "Tap to open • opens only once",
            color = textColor.copy(alpha = 0.5f),
            fontSize = 9.5.sp,
        )
    }
}

@Composable
private fun ViewOnceExpiredCard(textColor: Color, onTap: (() -> Unit)? = null) {
    Row(
        Modifier
            .widthIn(max = 210.dp)
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(textColor.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
            .clickable(
                role = androidx.compose.ui.semantics.Role.Button,
                onClickLabel = "View-once message expired. Details",
            ) { onTap?.invoke() }
            .padding(12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.eyeOff,
            semanticLabel = null,
            color = textColor.copy(alpha = 0.55f),
            modifier = Modifier.size(16.dp),
        )
        Box(Modifier.width(7.dp))
        Text(
            "Opened • view-once media expired",
            color = textColor.copy(alpha = 0.6f),
            fontSize = 11.sp,
        )
    }
}

/** Port of _SwipeToReplyContainer: progressive swipe-to-reply with a haptic
 *  threshold at 48dp and a 68dp max drag; the reply icon fades/scales in. */
@Composable
private fun SwipeToReplyContainer(
    onSwipeReply: (() -> Unit)?,
    accentColor: Color,
    surfaceColor: Color,
    content: @Composable () -> Unit,
) {
    if (onSwipeReply == null) {
        content()
        return
    }
    val density = LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val reduceMotion = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val reply by androidx.compose.runtime.rememberUpdatedState(onSwipeReply)
    // The offset below is placed relative to the layout direction, so in right-to-left the finger
    // drags towards the start edge and the bubble follows it the same way.
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val thresholdPx = with(density) { 48.dp.toPx() }
    val maxDragPx = with(density) { 68.dp.toPx() }
    var dragOffset by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val resistedOffset = SwipeReplyMotionPolicy.offset(dragOffset, thresholdPx, maxDragPx)
    val animatedOffset = animateFloatAsState(
        targetValue = resistedOffset,
        animationSpec = com.example.chat.ui.kit.ChatySprings.swipeReturn.specOrSnap(dragging || reduceMotion),
        label = "swipeReply",
    )
    // Placement and layers read the offset; composition only learns when the cue appears and arms.
    val cueVisible by remember(thresholdPx) { androidx.compose.runtime.derivedStateOf { animatedOffset.value > thresholdPx * 0.05f } }
    val armed = dragging && dragOffset >= thresholdPx
    val cuePop = animateFloatAsState(if (armed) 1.12f else 1f,
        com.example.chat.ui.kit.ChatySprings.reaction.specOrSnap(reduceMotion), label = "swipeReplyCue")

    Box(
        Modifier.pointerInput(thresholdPx, maxDragPx, view, rtl) {
            var thresholdHapticSent = false
            detectHorizontalDragGestures(
                onDragStart = { dragging = true; thresholdHapticSent = false },
                onDragEnd = {
                    if (dragOffset >= thresholdPx) reply?.invoke()
                    dragOffset = 0f
                    dragging = false
                },
                onDragCancel = { dragOffset = 0f; dragging = false },
                onHorizontalDrag = { change, rawAmount ->
                    val dragAmount = if (rtl) -rawAmount else rawAmount
                    if (!(dragOffset <= 0f && dragAmount < 0f)) {
                        change.consume()
                        dragOffset = (dragOffset + dragAmount).coerceIn(0f, maxDragPx * 4f)
                        if (dragOffset >= thresholdPx && !thresholdHapticSent) {
                            thresholdHapticSent = true
                            com.example.chat.ui.kit.ChatyHapticsPort.threshold(view)
                        }
                    }
                },
            )
        },
    ) {
        if (cueVisible) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset { androidx.compose.ui.unit.IntOffset((animatedOffset.value * 0.45f - with(density) { 24.dp.toPx() }).toInt(), 0) }
                    .size(32.dp)
                    .graphicsLayer {
                        val progress = (animatedOffset.value / thresholdPx).coerceIn(0f, 1f)
                        val s = (0.6f + 0.4f * progress) * cuePop.value
                        scaleX = s
                        scaleY = s
                        alpha = progress
                    }
                    .background(surfaceColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.reply,
                    semanticLabel = "Reply",
                    color = accentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(animatedOffset.value.toInt(), 0) }) {
            content()
        }
    }
}

/* Before serialized communication playback guard, retained unchanged.
@Composable
private fun VoiceNoteCard(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    playButtonColor: Color? = null,
    playingBarColor: Color? = null,
    playbackSpeed: Double = 1.0,
    urlResolver: (suspend (String) -> String)? = null,
    onPlay: ((MessageAttachment) -> Unit)?,
    message: ChatMessage,
    binding: AttachmentConsumerBinding?,
    onPlaybackCompleted: (() -> Unit)? = null,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val audioContext = androidx.compose.ui.platform.LocalContext.current
    val player = remember(attachment.id, binding?.session) { android.media.MediaPlayer() }
    var waveform by remember(attachment.id, binding?.session) { mutableStateOf<List<Float>?>(null) }
    var waveformJob by remember(attachment.id, binding?.session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var loading by remember(attachment.id) { mutableStateOf(false) }
    var playing by remember(attachment.id) { mutableStateOf(false) }
    var prepared by remember(attachment.id) { mutableStateOf(false) }
    var completed by remember(attachment.id) { mutableStateOf(false) }
    var totalMs by remember(attachment.id) { mutableStateOf<Int?>(null) }
    var positionMs by remember(attachment.id) { mutableStateOf(0) }
    var playbackSource by remember(attachment.id, binding?.session) { mutableStateOf<com.example.chat.data.media.ResolvedSource?>(null) }
    var playbackError by remember(attachment.id, binding?.session) { mutableStateOf<String?>(null) }
    fun releasePlaybackLeaseAfterReader() {
        val source = playbackSource; playbackSource = null
        val reader = waveformJob; waveformJob = null
        com.example.chat.core.audio.releaseAfterReader(reader) { releaseConsumerSource(source) }
    }
    androidx.compose.runtime.DisposableEffect(attachment.id, binding?.session) {
        onDispose {
            // Stop player immediately; asynchronous reader completion releases its own lease afterwards.
            try { player.release() } finally { releasePlaybackLeaseAfterReader() }
        }
    }
    val voiceLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(voiceLifecycleOwner, player) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                runCatching { if (player.isPlaying) player.pause() }
                playing = false
            }
        }
        voiceLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { voiceLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    androidx.compose.runtime.LaunchedEffect(playing, playbackSpeed) {
        if (playing && prepared) {
            try {
                player.playbackParams = player.playbackParams.setSpeed(playbackSpeed.toFloat())
            } catch (_: Exception) {}
        }
        while (playing) {
            try { positionMs = player.currentPosition } catch (_: Exception) {}
            kotlinx.coroutines.delay(100)
        }
    }
    fun fmt(ms: Int): String {
        val sec = ms / 1000
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    }
    fun toggle() {
        if (loading) return
        onPlay?.invoke(attachment)
        if (playing) {
            try { player.pause() } catch (_: Exception) {}
            playing = false
            return
        }
        scope.launch {
            try {
                if (!prepared) {
                    loading = true; playbackError = null
                    val path = attachment.url
                    if (path.isNullOrEmpty()) throw IllegalStateException("Voice note path is missing.")
                    val url = if (binding != null) {
                        val result = binding.resolve(message, true)
                        try {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            check(binding.deliver(result) { playbackSource = result }) { "Session changed" }
                        }
                        catch (e: kotlinx.coroutines.CancellationException) { releaseConsumerSource(result); throw e }
                        result.consumerUri() ?: throw IllegalStateException(result.audioUnavailableMessage())
                    } else urlResolver?.invoke(path) ?: path
                    kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                        player.setOnPreparedListener { if (cont.isActive) cont.resumeWith(Result.success(Unit)) }
                        player.setOnErrorListener { _, w, e ->
                            if (cont.isActive) cont.resumeWith(Result.failure(IllegalStateException("Audio error $w/$e")))
                            true
                        }
                        if (binding != null) player.setDataSource(audioContext, android.net.Uri.parse(url))
                        else player.setDataSource(url)
                        player.prepareAsync()
                    }
                    totalMs = player.duration
                    prepared = true
                    val localSource = playbackSource
                    if (waveform == null && localSource is com.example.chat.data.media.ResolvedSource.Leased) {
                        waveformJob?.cancel()
                        waveformJob = scope.launch {
                            val peaks = decodeVoiceWaveform(localSource.lease.file)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            binding?.deliverIfCurrent { waveform = peaks }
                        }
                    }
                    player.setOnCompletionListener {
                        playing = false; completed = false; positionMs = totalMs ?: 0
                        runCatching { player.reset() }; prepared = false
                        releasePlaybackLeaseAfterReader()
                        onPlaybackCompleted?.invoke()
                    }
                }
                if (completed) { player.seekTo(0); completed = false; positionMs = 0 }
                try { player.playbackParams = player.playbackParams.setSpeed(playbackSpeed.toFloat()) } catch (_: Exception) {}
                // A slow prepare can finish after ON_STOP; do not restart hidden audio.
                check(voiceLifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    "Playback paused while app is in background."
                }
                if (binding != null) {
                    check(binding.deliverIfCurrent { player.start(); playing = true }) { "Session changed" }
                } else { player.start(); playing = true }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                playing = false; playbackError = e.message ?: "Audio unavailable"
                runCatching { player.reset() }; prepared = false
                releasePlaybackLeaseAfterReader()
            } finally {
                loading = false
            }
        }
    }

*/

/* Pre-review native callback/error cleanup retained.
    val preferences = com.example.chat.ServiceLocator.preferencesController
    var generation by remember(preferences) { androidx.compose.runtime.mutableLongStateOf(preferences.scopeGeneration) }
    androidx.compose.runtime.DisposableEffect(preferences) {
        val listener: () -> Unit = { generation = preferences.scopeGeneration }
        preferences.addListener(listener); listener()
        onDispose { preferences.removeListener(listener) }
    }
    val originalGeneration = generation
    androidx.compose.runtime.key(attachment.id, binding?.session, originalGeneration) {
        GuardedVoiceNoteCard(attachment, textColor, accentColor, playButtonColor, playingBarColor,
            playbackSpeed, urlResolver, onPlay, message, binding, onPlaybackCompleted,
            ownerCurrent = { preferences.scopeGeneration == originalGeneration &&
                (binding == null || binding.currentSession() == binding.session) })
    }
}

@Composable
private fun GuardedVoiceNoteCard(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    playButtonColor: Color? = null,
    playingBarColor: Color? = null,
    playbackSpeed: Double = 1.0,
    urlResolver: (suspend (String) -> String)? = null,
    onPlay: ((MessageAttachment) -> Unit)?,
    message: ChatMessage,
    binding: AttachmentConsumerBinding?,
    onPlaybackCompleted: (() -> Unit)? = null,
    ownerCurrent: () -> Boolean,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val audioContext = androidx.compose.ui.platform.LocalContext.current
    val player = remember { android.media.MediaPlayer() }
    var waveform by remember { mutableStateOf<List<Float>?>(null) }
    var waveformJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var totalMs by remember { mutableStateOf<Int?>(null) }
    var positionMs by remember { mutableStateOf(0) }
    var playbackSource by remember { mutableStateOf<com.example.chat.data.media.ResolvedSource?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    val completedCallback by androidx.compose.runtime.rememberUpdatedState(onPlaybackCompleted)
    val ownerAlive = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    val voiceLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    fun releasePlaybackLeaseAfterReader() {
        val source = playbackSource; playbackSource = null
        val reader = waveformJob; waveformJob = null
        com.example.chat.core.audio.releaseAfterReader(reader) { releaseConsumerSource(source) }
    }
    val guard = remember(player) {
        com.example.chat.core.audio.CommunicationPlaybackGuard(
            arbiter = com.example.chat.ServiceLocator.communicationMediaArbiter,
            pauseNative = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    if (prepared && player.isPlaying) player.pause()
                    playing = false
                }
            },
            disposeNative = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    player.setOnPreparedListener(null); player.setOnErrorListener(null)
                    player.setOnCompletionListener(null); player.release()
                    prepared = false; playing = false
                    releasePlaybackLeaseAfterReader()
                }
            },
            isOwnerCurrent = { ownerAlive.get() && ownerCurrent() &&
                voiceLifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) },
            onCallSuspended = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    playing = false
                    playbackError = "Playback paused for a call. Tap to play again afterward."
                }
            },
        )
    }
    androidx.compose.runtime.DisposableEffect(player, guard) {
        onDispose {
            ownerAlive.set(false); guard.markClosing()
            // Independent of the composition scope, which is being cancelled now.
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate).launch {
                try { guard.dispose() } catch (_: Exception) {
                    // Guard cleanup is retryable and holds its reservation until successful.
                    try { guard.dispose() } catch (_: Exception) {
                        android.util.Log.w("VoiceNoteCard", "Native audio cleanup could not be confirmed")
                    }
                }
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(voiceLifecycleOwner, guard) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) scope.launch {
                guard.pause(); playing = false
            }
        }
        voiceLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { voiceLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    androidx.compose.runtime.LaunchedEffect(playing, playbackSpeed, guard) {
        if (playing && prepared) {
            try {
                val accepted = guard.runNative {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        player.playbackParams = player.playbackParams.setSpeed(playbackSpeed.toFloat())
                    }
                }
                if (!accepted) { playing = false; playbackError = "Playback is unavailable during a call or account change." }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { guard.pause(); playing = false; playbackError = "Playback speed could not be applied." }
        }
        while (playing && ownerAlive.get() && ownerCurrent()) {
            try { positionMs = player.currentPosition } catch (_: IllegalStateException) { playing = false }
            kotlinx.coroutines.delay(100)
        }
    }
    fun fmt(ms: Int): String {
        val sec = ms / 1000
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    }
    fun toggle() {
        if (loading || !ownerAlive.get() || !ownerCurrent()) return
        onPlay?.invoke(attachment)
        scope.launch {
            if (playing) { guard.pause(); playing = false; return@launch }
            loading = true; playbackError = null
            try {
                if (!prepared) {
                    val path = attachment.url
                    check(!path.isNullOrEmpty()) { "Audio is unavailable." }
                    val url = if (binding != null) {
                        val source = binding.resolve(message, true)
                        try {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            check(binding.deliver(source) { playbackSource = source }) { "Session changed" }
                        } catch (e: kotlinx.coroutines.CancellationException) { releaseConsumerSource(source); throw e }
                        source.consumerUri() ?: throw IllegalStateException(source.audioUnavailableMessage())
                    } else urlResolver?.invoke(path) ?: path
                    val accepted = guard.runNative {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                                // MediaPlayer callbacks run on its main-thread creation Looper.
                                // They complete native state only, never reenter guard/arbiter.
                                player.setOnPreparedListener { if (cont.isActive) cont.resumeWith(Result.success(Unit)) }
                                player.setOnErrorListener { _, _, _ ->
                                    if (cont.isActive) cont.resumeWith(Result.failure(IllegalStateException("Audio unavailable")))
                                    true
                                }
                                if (binding != null) player.setDataSource(audioContext, android.net.Uri.parse(url))
                                else player.setDataSource(url)
                                player.prepareAsync()
                            }
                            totalMs = player.duration; prepared = true
                            player.setOnErrorListener { _, _, _ ->
                                scope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
                                    if (ownerAlive.get()) {
                                        playing = false; prepared = false
                                        runCatching { player.reset() }; releasePlaybackLeaseAfterReader()
                                        playbackError = "Audio could not be played."
                                    }
                                }
                                true
                            }
                            player.setOnCompletionListener {
                                scope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
                                    if (ownerAlive.get() && ownerCurrent()) {
                                        playing = false; positionMs = totalMs ?: 0
                                        player.reset(); prepared = false
                                        releasePlaybackLeaseAfterReader()
                                        completedCallback?.invoke()
                                    }
                                }
                            }
                        }
                    }
                    check(accepted) { "Playback blocked" }
                    val source = playbackSource
                    if (waveform == null && source is com.example.chat.data.media.ResolvedSource.Leased) {
                        waveformJob = scope.launch {
                            val peaks = decodeVoiceWaveform(source.lease.file)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            if (ownerAlive.get() && ownerCurrent()) binding?.deliverIfCurrent { waveform = peaks }
                        }
                    }
                }
                val accepted = guard.runNative {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        // playbackParams can implicitly start native audio, so it belongs here too.
                        player.playbackParams = player.playbackParams.setSpeed(playbackSpeed.toFloat())
                        if (binding == null) player.start()
                        else check(binding.deliverIfCurrent { player.start() }) { "Session changed" }
                        playing = true
                    }
                }
                if (!accepted) {
                    playing = false
                    playbackError = "Playback is unavailable during a call or account change."
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {
                playing = false; playbackError = "Audio could not be played. Try again when no call is active."
                // Reset is not a start operation. Keep it on the player's own dispatcher.
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    if (ownerAlive.get()) { runCatching { player.reset() }; prepared = false; releasePlaybackLeaseAfterReader() }
                }
            } finally { loading = false }
        }
    }

*/

/* Pre-UI-review bubble source retained for comparison.
package com.example.chat.ui.chats.detail

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.ensureActive

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Shortcut
// Duplicate import retained: import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VisibilityOff
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
// Duplicate import retained: import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.core.theme.argbWithAlpha
import com.example.chat.data.transfer.P2pFileTransferService
import com.example.chat.core.links.MessageLinkPolicy
import com.example.chat.data.links.LinkPreviewService
import com.example.chat.data.links.sharedLinkPreviewService
import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.ChatTask
import com.example.chat.domain.models.TaskPriority
import com.example.chat.domain.models.TaskStatus
import com.example.chat.domain.models.DeliveryState
import com.example.chat.domain.models.MessageAttachment
import com.example.chat.domain.models.MessageReaction
import com.example.chat.domain.models.MessageType
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/** Optional color overrides mirroring the Dart convPrefs reads in
 *  message_bubble.dart. Null fields fall back to the ThemeConfig colors.
 *  Wiring ChatyPreferencesController.conversation values into this is an
 *  integration-owner seam. */
data class BubbleColorOverrides(
    val rightBubbleColor: Long? = null,
    val leftBubbleColor: Long? = null,
    val rightChatBubbleTextColor: Long? = null,
    val leftChatBubbleTextColor: Long? = null,
    val rightBubbleTimeColor: Long? = null,
    val leftBubbleTimeColor: Long? = null,
    val messageTextSize: Double? = null,
    val groupParticipantNameColor: Long? = null,
    val quotedBackgroundColor: Long? = null,
    val quotedDividerColor: Long? = null,
    val quotedNameColor: Long? = null,
    val quotedMessageColor: Long? = null,
    val deletedMessageIconColor: Long? = null,
    val infoBalloonsBgColor: Long? = null,
    val infoBalloonsTextColor: Long? = null,
    val hyperlinksColor: Long? = null,
    val varyCustomParticipantNames: Boolean = false,
    val multiColourParticipantNames: Boolean = true,
    val messageGapDp: Int? = null,
    val classicTailLastOnly: Boolean = false,
)

/** Slot for remote image rendering. Defaults to the shared Coil-backed
 *  ChatyAsyncImage (ui/theme/ChatyAsyncImage.kt); inject a substitute in
 *  tests or previews. */
typealias RemoteImageSlot = @Composable (url: String, modifier: Modifier, contentDescription: String) -> Unit

/** Default bridge onto the shared wrapper: Crop scaling, Dart placeholder
 *  states come from the callers' container backgrounds. */
val chatyRemoteImage: RemoteImageSlot = { url, modifier, contentDescription ->
    com.example.chat.ui.theme.ChatyAsyncImage(
        url = url,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

private val bubbleMetaTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Dart: MediaQuery.sizeOf(context).width * theme.bubbleMaxWidthFactor.
 *  Responsive plan (8 Nov 2026): never wider than 78% of the pane and a
 *  hard 520dp ceiling so ultra-wide windows stay readable. */
@Composable
private fun bubbleMaxWidth(theme: ThemeConfig): androidx.compose.ui.unit.Dp {
    val paneOverride = com.example.chat.ui.kit.LocalChatPaneWidthDp.current
    val (fallbackWidthDp, _) = com.example.chat.ui.kit.rememberAdaptiveWindowSize()
    val pane = paneOverride ?: fallbackWidthDp.toFloat()
    val factor = theme.bubbleMaxWidthFactor.toFloat().coerceAtMost(0.78f)
    return (pane * factor).coerceAtMost(520f).coerceAtLeast(120f).dp
}

/** Exact port of lib/features/messages/message_bubble.dart against the
 *  current model/theme surface. Flutter-plugin-dependent renderers keep the
 *  Dart layout and state machine but delegate playback/loading to injected
 *  slots (remoteImage, onMediaTap, onVoicePlay). */
@Composable
fun ChatMessageBubble(
    message: ChatMessage,
    isMe: Boolean,
    theme: ThemeConfig,
    modifier: Modifier = Modifier,
    senderName: String? = null,
    showGroupAvatar: Boolean = true,
    // Chaty #29: group sender avatar quick view; null keeps the avatar inert.
    onAvatarTap: (() -> Unit)? = null,
    senderCluster: SenderClusterPosition = SenderClusterPosition.SINGLE,
    isSenderAdmin: Boolean = false,
    makeTextSelectable: Boolean = true,
    enableAnimatedEmojis: Boolean = true,
    emojiStyle: String = "Chaty Motion",
    groupAdminIcon: String = "Default",
    hideAdminNameIcon: Boolean = false,
    voicePlayButtonColor: Color? = null,
    voicePlayingBarColor: Color? = null,
    voicePlaybackSpeed: Double = 1.0,
    voiceUrlResolver: (suspend (String) -> String)? = null,
    isSelected: Boolean = false,
    showDeletedContent: Boolean = false,
    showEditedLabel: Boolean = true,
    viewOnceOpened: Boolean = false,
    retainViewOnce: Boolean = false,
    viewOncePlaybackCompleted: Boolean = false,
    colorOverrides: BubbleColorOverrides? = null,
    remoteImage: RemoteImageSlot? = chatyRemoteImage,
    onLongPress: () -> Unit = {},
    onLongPressWithRect: ((Rect) -> Unit)? = null,
    // GB-style: a single tap on the bubble body (any tap the bubble's own
    // content, like media, does not consume) opens the message options.
    onBubbleTap: ((Rect?) -> Unit)? = null,
    onSwipeReply: (() -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
    onReactionTap: ((String) -> Unit)? = null,
    onReactionBadgeTap: ((MessageReaction) -> Unit)? = null,
    mediaContent: (@Composable () -> Unit)? = null,
    // Chaty #34: in-bubble link previews for text messages (client-side OpenGraph).
    linkPreviewService: LinkPreviewService = sharedLinkPreviewService,
    onMediaTap: (() -> Unit)? = null,
    onMediaTapWithBounds: ((Rect) -> Unit)? = null,
    attachmentBinding: AttachmentConsumerBinding? = null,
    p2pTransferState: P2pFileTransferService.TransferState? = null,
    onVoicePlay: ((MessageAttachment) -> Unit)? = null,
    onViewOnceOpen: (() -> Unit)? = null,
    onViewOncePlaybackCompleted: (() -> Unit)? = null,
    onVoicePlaybackCompleted: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    task: ChatTask? = null,
    onTaskTap: (() -> Unit)? = null,
    onTaskToggle: (() -> Unit)? = null,
    onTaskMenu: ((Rect) -> Unit)? = null,
) {
    if (com.example.chat.core.messages.ViewOnceTextPolicy.text(message)) {
        val unavailable = com.example.chat.core.messages.ViewOnceTextPolicy.unavailable(message)
        androidx.compose.material3.Surface(
            modifier = Modifier.padding(8.dp).clickable(enabled = !isMe && !unavailable) { onViewOnceOpen?.invoke() },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(if (unavailable) "No longer available" else "View once message")
                if (!isMe && !unavailable) Text("Tap to open once")
            }
        }
        return // No raw text/link preview/reply/copy/selection/forward affordance.
    }
    val isVisualMedia = message.attachment?.type in setOf("image", "video")
    val mediaInset = with(LocalDensity.current) { 1f.toDp() }
    val bubbleBg = if (isMe) {
        colorOverrides?.rightBubbleColor ?: theme.outgoingBubbleColor
    } else {
        val incoming = colorOverrides?.leftBubbleColor ?: theme.incomingBubbleColor
        // Keep the selected hue, but make white-on-white presets visibly filled.
        if (Color(incoming).luminance() > 0.97f && Color(theme.surfaceColor).luminance() > 0.97f)
            androidx.compose.ui.graphics.lerp(Color(incoming), Color(theme.secondaryTextColor), 0.08f).toArgb().toLong() and 0xFFFFFFFFL
        else incoming
    }
    val resolvedLinkColor = resolveConversationLinkColor(theme, bubbleBg, colorOverrides?.hyperlinksColor)
    val textColor = if (isMe) {
        colorOverrides?.rightChatBubbleTextColor ?: theme.outgoingTextColor
    } else {
        colorOverrides?.leftChatBubbleTextColor ?: theme.incomingTextColor
    }
    val timestampColor = if (isMe) {
        colorOverrides?.rightBubbleTimeColor ?: argbWithAlpha(textColor, 0.65)
    } else {
        colorOverrides?.leftBubbleTimeColor ?: argbWithAlpha(textColor, 0.65)
    }
    val rawTextSize = colorOverrides?.messageTextSize ?: 15.0
    val messageTextSize = rawTextSize.coerceIn(10.0, 30.0)
    // Chaty #36: per-participant group label color, theme-derived; an explicit
    // groupParticipantNameColor override still wins.
    val participantNameColor = resolveConversationParticipantNameColor(theme, bubbleBg, message.senderId,
        colorOverrides?.groupParticipantNameColor, colorOverrides?.varyCustomParticipantNames == true,
        deriveForSender = !isMe && senderName != null, multiColourNames = colorOverrides?.multiColourParticipantNames != false)
    /* Previous default path retained, and preserved by resolver when the opt-in is off.
    val participantNameColor = colorOverrides?.groupParticipantNameColor
        ?: if (!isMe && senderName != null) {
            ParticipantColorPolicy.colorFor(message.senderId, theme.accentColor, theme.surfaceColor)
        } else {
            theme.accentColor
        }
    */

    // --- System message pill ---
    if (message.type == MessageType.system) {
        val infoBg = colorOverrides?.infoBalloonsBgColor ?: argbWithAlpha(theme.surfaceColor, 0.8)
        val infoText = colorOverrides?.infoBalloonsTextColor ?: theme.secondaryTextColor
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 24.dp),
            contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .testTag("message_system_bubble")
                    .background(Color(infoBg), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(theme.cardColor), RoundedCornerShape(12.dp))
                    .padding(vertical = 5.dp, horizontal = 12.dp),
            ) {
                Text(
                    message.text,
                    color = Color(infoText),
                    fontSize = (11.5 * theme.fontScale).sp,
                )
            }
        }
        return
    }

    // --- Deleted for everyone placeholder ---
    if (message.isDeletedForEveryone && !showDeletedContent) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        ) {
            Row(
                Modifier
                    .padding(vertical = 3.dp, horizontal = 12.dp)
                    .background(
                        Color(argbWithAlpha(theme.surfaceColor, 0.55)),
                        RoundedCornerShape(theme.cornerRadius.dp),
                    )
                    .border(
                        1.dp, Color(theme.cardColor),
                        RoundedCornerShape(theme.cornerRadius.dp),
                    )
                    .padding(vertical = 9.dp, horizontal = 13.dp)
                    .pointerInput(message.id) {
                        detectTapGestures(onLongPress = { onLongPress() })
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close,
                    semanticLabel = null,
                    color = Color(colorOverrides?.deletedMessageIconColor ?: theme.secondaryTextColor),
                    modifier = Modifier.size(17.dp),
                )
                Box(Modifier.width(7.dp))
                Text(
                    "This message was deleted",
                    color = Color(theme.secondaryTextColor),
                    fontSize = (13 * theme.fontScale).sp,
                    fontStyle = FontStyle.Italic,
                )
            }
        }
        return
    }

    // --- Emoji-only messages render without the standard bubble fill ---
    val isTextOnly = message.attachment == null &&
        !message.isDeletedForEveryone &&
        message.replyToMessageId == null &&
        message.type == MessageType.text &&
        message.text.isNotEmpty()
    val emojiInfo = if (isTextOnly) classifyEmojiOnly(message.text) else EmojiOnlyInfo(false, 0)

    if (emojiInfo.isEmojiOnly) {
        var emojiBubbleRect by remember { mutableStateOf<Rect?>(null) }
        Column(
            Modifier
                .fillMaxWidth()
                // Previous/default emoji padding: (3 * theme.density).dp
                .padding(vertical = (conversationMessageGap(colorOverrides?.messageGapDp)?.div(2.0) ?: (3 * theme.density)).dp, horizontal = 12.dp)
                .onGloballyPositioned { coords ->
                    emojiBubbleRect = coords.boundsInWindow()
                }
                .pointerInput(message.id, isSelected) {
                    detectTapGestures(
                        onLongPress = {
                            val rect = emojiBubbleRect
                            if (rect != null && onLongPressWithRect != null) {
                                onLongPressWithRect(rect)
                            } else {
                                onLongPress()
                            }
                        },
                        onTap = {
                            val rect = emojiBubbleRect
                            if (rect != null) onBubbleTap?.invoke(rect)
                        },
                        onDoubleTap = onDoubleTap?.let { action -> { action() } },
                    )
                },
            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
        ) {
            // Dart message_bubble.dart:291-304: animated engine when the
            // pref is on (expressive 64/44/32dp sizing inside
            // AnimatedEmojiText), else the static Telegram-scale text.
            if (enableAnimatedEmojis) {
                AnimatedEmojiText(
                    text = message.text,
                    fontSize = emojiInfo.fontSize(messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).toFloat(),
                    height = 1.25f,
                    messageId = message.id,
                    emojiStyle = emojiStyle,
                )
            } else {
                Text(
                    message.text,
                    modifier = Modifier.testTag("message_emoji_only_text"),
                    fontSize = emojiInfo.fontSize(messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).sp,
                    lineHeight = (emojiInfo.fontSize(messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current) * 1.25).sp,
                )
            }
            Box(Modifier.height(3.dp))
            Row(
                Modifier
                    .background(
                        Color(argbWithAlpha(bubbleBg, 0.55)),
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    bubbleMetaTimeFormatter.format(message.createdAt.atZone(ZoneId.systemDefault())),
                    modifier = Modifier.testTag("message_timestamp"),
                    color = Color(timestampColor),
                    fontSize = (10 * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).sp,
                )
                Box(Modifier.width(4.dp))
                DeliveryStatusIcon(
                    style = theme.deliveryTickStyle,
                    state = message.deliveryState,
                    unreadColor = tickUnreadColor(Color(bubbleBg), Color(theme.secondaryTextColor)),
                    readColor = tickReadColor(Color(bubbleBg)),
                    size = 15.dp,
                )
            }
        }
        return
    }

    // --- Standard bubble ---
    SwipeToReplyContainer(
        onSwipeReply = onSwipeReply,
        accentColor = Color(theme.accentColor),
        surfaceColor = Color(theme.surfaceColor),
    ) {
        Row(
            Modifier.testTag("message_bubble").fillMaxWidth().padding(horizontal = 12.dp)
                // Previous/default: FIRST/MIDDLE2dp, SINGLE/LAST12dp.
                .padding(bottom = conversationMessageBottomGap(colorOverrides?.messageGapDp, senderCluster).dp),
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom,
        ) {
            if (!isMe && senderName != null && showGroupAvatar) {
                Box(
                    Modifier
                        .padding(end = 8.dp, bottom = 2.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(theme.accentColor), CircleShape)
                        .then(
                            if (onAvatarTap != null) {
                                Modifier.clickable(
                                    role = androidx.compose.ui.semantics.Role.Button,
                                    onClickLabel = "View $senderName",
                                    onClick = onAvatarTap,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        senderName.split(" ").filter { it.isNotEmpty() }
                            .take(2).joinToString("") { it[0].toString() },
                        color = Color(theme.onAccentColor),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            var bubbleRect by remember { mutableStateOf<Rect?>(null) }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .onGloballyPositioned { coords ->
                        // AppContextMenu anchorRect contract: window px.
                        bubbleRect = coords.boundsInWindow()
                    }
                    .pointerInput(message.id, isSelected) {
                        detectTapGestures(
                            onLongPress = {
                                val rect = bubbleRect
                                if (onLongPressWithRect != null && rect != null) {
                                    onLongPressWithRect(rect)
                                } else {
                                    onLongPress()
                                }
                            },
                            onTap = { onBubbleTap?.invoke(bubbleRect) },
                            onDoubleTap = onDoubleTap?.let { d -> { d() } },
                        )
                    }
                    .background(
                        if (isSelected) Color(argbWithAlpha(theme.accentColor, 0.12))
                        else Color.Transparent,
                        RoundedCornerShape(16.dp),
                    ),
                horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
            ) {
                val geometry = BubbleStyleRegistry.getGeometry(theme.bubbleStyle)
                Column(
                    Modifier
                        .widthIn(max = bubbleMaxWidth(theme))
                        .padding(
                            start = geometry.bubbleMargin.left.dp,
                            top = geometry.bubbleMargin.top.dp,
                            end = geometry.bubbleMargin.right.dp,
                            bottom = geometry.bubbleMargin.bottom.dp,
                        )
                        .drawBehind {
                            if (isVisualMedia) {
                                drawRoundRect(Color(bubbleBg), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
                                drawRoundRect(Color(theme.dividerColor).copy(alpha = 0.45f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                            } else if (theme.bubbleStyle == com.example.chat.core.theme.BubbleStyleId.stock &&
                                message.type == MessageType.text && conversationClassicGroupedShape(senderCluster, colorOverrides?.classicTailLastOnly == true)) {
                                // Previous/default condition: senderCluster != SenderClusterPosition.SINGLE.
                                val outer = 20.dp.toPx()
                                val inner = 5.dp.toPx()
                                val top = if (senderCluster == SenderClusterPosition.MIDDLE || senderCluster == SenderClusterPosition.LAST) inner else outer
                                val bottom = if (senderCluster == SenderClusterPosition.MIDDLE || senderCluster == SenderClusterPosition.FIRST) inner else outer
                                val path = androidx.compose.ui.graphics.Path().apply {
                                    addRoundRect(androidx.compose.ui.geometry.RoundRect(
                                        androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                                        topLeft = androidx.compose.ui.geometry.CornerRadius(if (isMe) outer else top),
                                        topRight = androidx.compose.ui.geometry.CornerRadius(if (isMe) top else outer),
                                        bottomLeft = androidx.compose.ui.geometry.CornerRadius(if (isMe) outer else bottom),
                                        bottomRight = androidx.compose.ui.geometry.CornerRadius(if (isMe) bottom else outer),
                                    ))
                                }
                                drawPath(path, Color(bubbleBg))
                                if (!isMe) drawPath(path, Color(argbWithAlpha(theme.accentColor, 0.4)),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = density))
                            } else drawBubble(
                                styleId = theme.bubbleStyle,
                                isMe = isMe,
                                fillColor = Color(bubbleBg),
                                strokeColor = Color(argbWithAlpha(theme.accentColor, 0.4)),
                                accentColor = Color(theme.accentColor),
                            )
                        }
                        .padding(
                            start = if (isVisualMedia) mediaInset else geometry.contentPadding.left.dp,
                            top = if (isVisualMedia) mediaInset else geometry.contentPadding.top.dp,
                            end = if (isVisualMedia) mediaInset else geometry.contentPadding.right.dp,
                            bottom = if (isVisualMedia) mediaInset else geometry.contentPadding.bottom.dp,
                        ),
                    horizontalAlignment = Alignment.Start,
                ) {
                    if (!isMe && senderName != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                senderName,
                                color = Color(
                                    participantNameColor,
                                ),
                                fontSize = (11.5 * theme.fontScale).sp,
                                fontWeight = FontWeight.W700,
                            )
                            // Dart message_bubble.dart:443: admin badge next to the sender name.
                            if (isSenderAdmin && !hideAdminNameIcon) {
                                Box(Modifier.width(4.dp))
                                Icon(
                                    when (groupAdminIcon) {
                                        "Star" -> Icons.Rounded.Star
                                        "Shield" -> Icons.Rounded.Shield
                                        "Crown" -> Icons.Rounded.MilitaryTech
                                        "Badge" -> Icons.Rounded.WorkspacePremium
                                        else -> Icons.Rounded.VerifiedUser
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = Color(
                                        participantNameColor,
                                    ),
                                )
                            }
                        }
                        Box(Modifier.height(3.dp))
                    }
                    if (message.isDeletedForEveryone && showDeletedContent) {
                        Row(
                            Modifier
                                .padding(bottom = 7.dp)
                                .background(
                                    Color.Black.copy(alpha = 0.12f),
                                    RoundedCornerShape(10.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close,
                                semanticLabel = null,
                                color = Color(
                                    colorOverrides?.deletedMessageIconColor
                                        ?: argbWithAlpha(textColor, 0.8),
                                ),
                                modifier = Modifier.size(14.dp),
                            )
                            Box(Modifier.width(5.dp))
                            Text(
                                "Deleted message",
                                color = Color(argbWithAlpha(textColor, 0.8)),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.W700,
                            )
                        }
                    }
                    if (message.replyToMessageId != null) {
                        Column(
                            Modifier
                                .padding(bottom = 6.dp)
                                .background(
                                    Color(
                                        colorOverrides?.quotedBackgroundColor
                                            ?: argbWithAlpha(0xFF000000L, 0.13),
                                    ),
                                    RoundedCornerShape(8.dp),
                                )
                                .drawBehind {
                                    // 3dp left quote divider bar.
                                    drawRect(
                                        color = Color(
                                            colorOverrides?.quotedDividerColor
                                                ?: (if (isMe) 0xB3FFFFFFL else theme.accentColor),
                                        ),
                                        size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height),
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .padding(start = 4.dp),
                        ) {
                            Text(
                                message.replyToSenderName ?: "Reply",
                                color = Color(
                                    colorOverrides?.quotedNameColor
                                        ?: (if (isMe) 0xFFFFFFFFL else theme.accentColor),
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                message.replyToPreviewText ?: "",
                                color = Color(
                                    colorOverrides?.quotedMessageColor
                                        ?: argbWithAlpha(textColor, 0.8),
                                ),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (message.metadata["forwarded"] == true) {
                        Row(
                            Modifier.padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.forward,
                                semanticLabel = null,
                                color = Color(argbWithAlpha(textColor, 0.6)),
                                modifier = Modifier.size(11.dp),
                            )
                            Box(Modifier.width(3.dp))
                            Text(
                                "Forwarded",
                                color = Color(argbWithAlpha(textColor, 0.6)),
                                fontSize = 10.sp,
                                fontStyle = FontStyle.Italic,
                            )
                        }
                    }
                    // GB/stock parity: view-once covers photo, video AND voice notes.
                    // Voice expires after the first completed playback; image/video
                    // expire after the viewer closes. Enforcement is local to this
                    // device: consumption is persisted per account
                    // (ViewOnceConsumedStore), there is no server-side consume or
                    // revocation, and the pre-existing host retainViewOnce flag
                    // (anti-view-once preference, on by default) keeps an opened
                    // in-session image/video view visible. Rules live in
                    // ViewOnceStatePolicy (JVM-tested).
                    val isViewOnceVoice = message.metadata["view_once"] == true &&
                        (message.attachment?.type == "audio" || message.type == MessageType.audio)
                    val isViewOnceMedia = message.metadata["view_once"] == true &&
                        (message.attachment?.type == "image" || message.attachment?.type == "video")
                    val viewOnceSurface = when {
                        isViewOnceMedia -> com.example.chat.core.messages.ViewOnceStatePolicy.surface(
                            com.example.chat.core.messages.ViewOnceStatePolicy.Kind.MEDIA,
                            opened = viewOnceOpened,
                            retainOpenedMedia = retainViewOnce,
                            playbackCompleted = false,
                        )
                        isViewOnceVoice -> com.example.chat.core.messages.ViewOnceStatePolicy.surface(
                            com.example.chat.core.messages.ViewOnceStatePolicy.Kind.VOICE,
                            opened = viewOnceOpened,
                            retainOpenedMedia = retainViewOnce,
                            playbackCompleted = viewOncePlaybackCompleted,
                        )
                        else -> null
                    }
                    if (viewOnceSurface != null && !isMe &&
                        viewOnceSurface == com.example.chat.core.messages.ViewOnceStatePolicy.Surface.LOCKED
                    ) {
                        ViewOnceLockedCard(
                            isVideo = message.attachment?.type == "video",
                            isVoice = isViewOnceVoice,
                            textColor = Color(textColor),
                            accentColor = Color(theme.accentColor),
                            surfaceColor = Color(theme.surfaceColor),
                            onTap = onViewOnceOpen,
                            retainAfterOpen = retainViewOnce,
                        )
                    } else if (viewOnceSurface != null && !isMe &&
                        viewOnceSurface == com.example.chat.core.messages.ViewOnceStatePolicy.Surface.EXPIRED
                    ) {
                        var expiredDialogOpen by remember(message.id) { mutableStateOf(false) }
                        ViewOnceExpiredCard(
                            textColor = Color(textColor),
                            onTap = { expiredDialogOpen = true },
                        )
                        if (expiredDialogOpen) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { expiredDialogOpen = false },
                                confirmButton = {
                                    androidx.compose.material3.TextButton(onClick = { expiredDialogOpen = false }) {
                                        Text("OK")
                                    }
                                },
                                title = {
                                    Text(
                                        when {
                                            isViewOnceVoice -> "Voice message expired"
                                            message.attachment?.type == "video" -> "Video expired"
                                            else -> "Photo expired"
                                        },
                                    )
                                },
                                text = { Text("This view-once message has expired. Ask the sender to send it again.") },
                            )
                        }
                    } else {
                        when (message.attachment?.type) {
                            "image" -> if (mediaContent != null) Box(Modifier.testTag("message_bubble_media")) { mediaContent() } else {
                                val attachment = message.attachment
                                if (attachment != null) {
                                    val tap: () -> Unit = { val bounds = bubbleRect; if (bounds != null && onMediaTapWithBounds != null) onMediaTapWithBounds(bounds) else onMediaTap?.invoke(); Unit }
                                    if (attachment.url?.startsWith("chaty://transfer/") == true && message.metadata["p2p_invite_ciphertext"]?.toString()?.isNotBlank() == true) P2pFileInviteCard(attachment, isMe, Color(textColor), Color(theme.accentColor), tap, p2pTransferState)
                                    else ImageAttachmentPreview(attachment = attachment, remoteImage = remoteImage, message = message, binding = attachmentBinding, resolveUrl = voiceUrlResolver, onTap = tap)
                                }
                            }
                            "video" -> {
                                val attachment = message.attachment
                                if (attachment != null) {
                                    val tap: () -> Unit = { val bounds = bubbleRect; if (bounds != null && onMediaTapWithBounds != null) onMediaTapWithBounds(bounds) else onMediaTap?.invoke(); Unit }
                                    if (attachment.url?.startsWith("chaty://transfer/") == true &&
                                        message.metadata["p2p_invite_ciphertext"]?.toString()?.isNotBlank() == true
                                    ) {
                                        P2pFileInviteCard(attachment, isMe, Color(textColor), Color(theme.accentColor), tap, p2pTransferState)
                                    } else {
                                        VideoAttachmentPreview(
                                            attachment = attachment,
                                            textColor = Color(textColor),
                                            accentColor = Color(theme.accentColor),
                                            remoteImage = remoteImage,
                                            message = message, binding = attachmentBinding,
                                            resolveUrl = voiceUrlResolver,
                                            onTap = tap,
                                        )
                                    }
                                }
                            }
                            "audio" -> {
                                val attachment = message.attachment
                                if (attachment != null) {
                                    VoiceNoteCard(
                                        attachment = attachment,
                                        textColor = Color(textColor),
                                        accentColor = Color(theme.accentColor),
                                        playButtonColor = voicePlayButtonColor,
                                        playingBarColor = voicePlayingBarColor,
                                        playbackSpeed = voicePlaybackSpeed,
                                        urlResolver = voiceUrlResolver,
                                        message = message, binding = attachmentBinding,
                                        onPlay = onVoicePlay,
                                        onPlaybackCompleted = {
                                            onVoicePlaybackCompleted?.invoke()
                                            if (isViewOnceVoice) onViewOncePlaybackCompleted?.invoke()
                                        },
                                    )
                                }
                            }
                            "document" -> {
                                val attachment = message.attachment
                                if (attachment != null) {
                                    val tap: () -> Unit = { val bounds = bubbleRect; if (bounds != null && onMediaTapWithBounds != null) onMediaTapWithBounds(bounds) else onMediaTap?.invoke(); Unit }
                                    if (attachment.url?.startsWith("chaty://transfer/") == true && message.metadata["p2p_invite_ciphertext"]?.toString()?.isNotBlank() == true) P2pFileInviteCard(attachment, isMe, Color(textColor), Color(theme.accentColor), tap, p2pTransferState)
                                    else DocumentPreview(attachment = attachment, textColor = Color(textColor), accentColor = Color(theme.accentColor), onTap = tap)
                                }
                            }
                        }
                        if (message.type == MessageType.location) {
                            LocationCard(
                                message = message,
                                textColor = Color(textColor),
                                accentColor = Color(theme.accentColor),
                            )
                        }
                        if (message.type == MessageType.contact) {
                            ContactCard(
                                message = message,
                                textColor = Color(textColor),
                                accentColor = Color(theme.accentColor),
                            )
                        }
                        if (message.type == MessageType.taskCard) {
                            TaskCardChip(
                                message = message,
                                task = task,
                                textColor = Color(textColor),
                                theme = theme,
                                onTaskTap = onTaskTap,
                                onTaskToggle = onTaskToggle,
                                onTaskMenu = onTaskMenu,
                            )
                        }
                    }
                    if (message.type != MessageType.taskCard &&
                        message.type != MessageType.location &&
                        message.type != MessageType.contact &&
                        message.text.isNotEmpty()
                    ) {
                        Column(Modifier.testTag("message_bubble_text").padding(horizontal = if (isVisualMedia) 8.dp else 0.dp, vertical = if (isVisualMedia) 4.dp else 0.dp)) {
                            // Dart: convPrefs.makeTextSelectable (default true) wraps
                            // the body text in a selectable region.
                            // Dart message_bubble.dart:1103-1120: the body text
                            // widget is AnimatedEmojiText when the pref is on,
                            // plain text otherwise; makeTextSelectable wraps
                            // whichever text widget the pref produced.
                            val bodyText: @Composable (Modifier) -> Unit = { mod ->
                                if (enableAnimatedEmojis) {
                                    AnimatedEmojiText(
                                        text = message.text,
                                        fontSize = (messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).toFloat(),
                                        color = Color(textColor),
                                        height = 1.35f,
                                        messageId = message.id,
                                        emojiStyle = emojiStyle,
                                    )
                                } else {
                                    // Chaty #34: in-text links render underlined in the theme
                                    // accent and open on tap (Compose LinkAnnotation); long-press
                                    // text selection still works. Plain text keeps the original
                                    // render; the animated-emoji path is unchanged.
                                    val linkSpans = remember(message.text) {
                                        MessageLinkPolicy.linkSpans(message.text)
                                    }
                                    val bodyStyle = TextStyle(
                                        color = Color(textColor),
                                        fontSize = (messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current).sp,
                                        lineHeight = (messageTextSize * theme.fontScale * com.example.chat.ui.kit.LocalChatFontScale.current * 1.35).sp,
                                    )
                                    if (linkSpans.isEmpty()) {
                                        BasicText(
                                            text = message.text,
                                            style = bodyStyle,
                                            modifier = mod,
                                        )
                                    } else {
                                        // Previous annotation key: remember(message.text, theme.accentColor)
                                        val linkedText = remember(message.text, resolvedLinkColor) {
                                            buildAnnotatedString {
                                                append(message.text)
                                                linkSpans.forEach { span ->
                                                    addLink(
                                                        LinkAnnotation.Url(
                                                            url = span.url,
                                                            styles = TextLinkStyles(
                                                                style = SpanStyle(
                                                                    // Previous link tint: Color(theme.accentColor)
                                                                    color = Color(resolvedLinkColor),
                                                                    textDecoration = TextDecoration.Underline,
                                                                ),
                                                            ),
                                                        ),
                                                        span.start,
                                                        span.end,
                                                    )
                                                }
                                            }
                                        }
                                        BasicText(
                                            text = linkedText,
                                            style = bodyStyle,
                                            modifier = mod,
                                        )
                                    }
                                }
                            }
                            if (makeTextSelectable) {
                                SelectionContainer {
                                    bodyText(Modifier)
                                }
                            } else {
                                bodyText(Modifier)
                            }
                        }
                    }
                    if (!isVisualMedia && message.attachment == null && message.type == MessageType.text) {
                        MessageLinkPolicy.extractUrls(message.text).forEach { link ->
                            LinkPreviewCard(
                                url = link,
                                theme = theme,
                                textColor = Color(textColor),
                                service = linkPreviewService,
                            )
                        }
                    }
                    Row(
                        Modifier.align(Alignment.End).padding(horizontal = if (isVisualMedia) 8.dp else 0.dp, vertical = if (isVisualMedia) 4.dp else 0.dp),
                    ) {
                        MessageMetaRow(message, isMe, textColor, timestampColor, theme,
                            showEditedLabel, bubbleBg, onRetry)
                    }
                }
                if (message.reactions.isNotEmpty()) {
                    Row(
                        Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        message.reactions.forEach { reaction ->
                            ReactionBadge(
                                emoji = reaction.emoji,
                                count = reaction.userIds.size,
                                isSelected = isMe,
                                backgroundColor = Color(theme.cardColor),
                                activeBorderColor = Color(theme.accentColor),
                                textColor = Color(theme.primaryTextColor),
                                onTap = {
                                    if (onReactionBadgeTap != null) onReactionBadgeTap(reaction)
                                    else onReactionTap?.invoke(reaction.emoji)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Ticks must contrast with the ACTUAL bubble fill they sit on (Dart:
 *  ThemeData.estimateBrightnessForColor(surface)). */
/** Exact port of the task-card block in lib/features/messages/message_bubble.dart
 *  (message.type == MessageType.taskCard, lines ~586-918). Dart parity notes:
 *  - Container margin vertical 4 / padding 12 / radius 12, 1.2px state border.
 *  - Toggle circle: Dart AnimatedContainer 200ms -> animateColorAsState(tween(200)).
 *  - Dart strikethrough decorationColor (textColor a0.6) has no Compose TextStyle
 *    equivalent; LineThrough renders in text color (framework limitation).
 *  - Menu anchor = chip bounds in window px (Dart: taskCtx RenderBox localToGlobal). */
@Composable
private fun TaskCardChip(
    message: ChatMessage,
    task: ChatTask?,
    textColor: Color,
    theme: ThemeConfig,
    onTaskTap: (() -> Unit)?,
    onTaskToggle: (() -> Unit)?,
    onTaskMenu: ((Rect) -> Unit)?,
) {
    val isCompleted = task?.status == TaskStatus.completed
    val isBlocked = task?.status == TaskStatus.blocked
    val isOverdue = task?.isOverdue == true
    var chipRect by remember { mutableStateOf(Rect.Zero) }

    val toggleBg by animateColorAsState(
        targetValue = if (isCompleted) Color(theme.successColor) else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "taskToggleBg",
    )
    val toggleBorder by animateColorAsState(
        targetValue = if (isCompleted) {
            Color(theme.successColor)
        } else if (isOverdue) {
            Color(theme.dangerColor)
        } else {
            Color(theme.accentColor)
        },
        animationSpec = tween(durationMillis = 200),
        label = "taskToggleBorder",
    )

    Column(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .onGloballyPositioned { chipRect = it.boundsInWindow() }
            .background(
                color = if (isCompleted) {
                    Color.Black.copy(alpha = 0.1f)
                } else {
                    Color(theme.surfaceColor).copy(alpha = 0.85f)
                },
                shape = RoundedCornerShape(12.dp),
            )
            .border(
                width = 1.2.dp,
                color = if (isCompleted) {
                    Color(theme.successColor).copy(alpha = 0.4f)
                } else if (isBlocked) {
                    Color(theme.dangerColor).copy(alpha = 0.5f)
                } else if (isOverdue) {
                    Color(theme.dangerColor).copy(alpha = 0.4f)
                } else {
                    Color(theme.accentColor).copy(alpha = 0.35f)
                },
                shape = RoundedCornerShape(12.dp),
            )
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).then(
                    if (onTaskToggle != null) Modifier.clickable(
                        role = androidx.compose.ui.semantics.Role.Checkbox,
                        onClickLabel = if (isCompleted) "Mark task incomplete" else "Complete task",
                        onClick = onTaskToggle,
                    ).semantics {
                        contentDescription = "Task completion"
                        stateDescription = if (isCompleted) "Completed" else "Incomplete"
                    } else Modifier,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(22.dp).background(toggleBg, CircleShape)
                        .border(2.dp, toggleBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isCompleted) com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.check, semanticLabel = null,
                        color = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = task?.title ?: message.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = textColor,
                    fontWeight = FontWeight.W700,
                    fontSize = (14 * theme.fontScale).sp,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else null,
                ),
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (onTaskTap != null) {
                            Modifier.clickable { onTaskTap() }
                        } else {
                            Modifier
                        },
                    ),
            )
            if (onTaskMenu != null) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.moreOptions,
                    semanticLabel = null,
                    color = textColor.copy(alpha = 0.6f),
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(18.dp)
                        .clickable { onTaskMenu(chipRect) },
                )
            }
        }
        if (task != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val priorityColor = when (task.priority) {
                    TaskPriority.urgent -> Color(theme.dangerColor)
                    TaskPriority.high -> Color(0xFFFF9800)
                    else -> Color(0xFF2196F3)
                }
                Text(
                    text = task.priority.name.uppercase(),
                    style = TextStyle(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.W700,
                        color = priorityColor,
                    ),
                    modifier = Modifier
                        .background(priorityColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Spacer(Modifier.width(6.dp))
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.schedule,
                    semanticLabel = null,
                    color = if (isOverdue) Color(theme.dangerColor) else textColor.copy(alpha = 0.65f),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    task.dueRelativeText,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = if (isOverdue) FontWeight.W700 else FontWeight.W500,
                        color = if (isOverdue) Color(theme.dangerColor) else textColor.copy(alpha = 0.75f),
                    ),
                )
                if (task.checklistItems.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.Checklist,
                        contentDescription = null,
                        tint = textColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "${task.completedChecklistCount}/${task.checklistItems.size}",
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.W600,
                            color = textColor.copy(alpha = 0.75f),
                        ),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "View details →",
            style = TextStyle(
                color = Color(theme.accentColor),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.W600,
            ),
            modifier = if (onTaskTap != null) Modifier.clickable { onTaskTap() } else Modifier,
        )
    }
}

private fun tickContrast(first: Color, second: Color): Float {
    val a = first.luminance()
    val b = second.luminance()
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}

private fun tickUnreadColor(surface: Color, secondaryText: Color): Color {
    val preferred = secondaryText.copy(alpha = 1f)
    if (tickContrast(surface, preferred) >= 3f) return preferred
    val light = Color(0xFFF1F3F7)
    val dark = Color(0xFF252B35)
    return if (tickContrast(surface, light) >= tickContrast(surface, dark)) light else dark
}

private fun tickReadColor(surface: Color): Color =
    if (surface.luminance() > 0.5f) Color(0xFF34B7F1) else Color(0xFF53BDEB)

@Composable
private fun MessageMetaRow(
    message: ChatMessage,
    isMe: Boolean,
    textColor: Long,
    timestampColor: Long,
    theme: ThemeConfig,
    showEditedLabel: Boolean,
    bubbleBg: Long,
    onRetry: (() -> Unit)?,
) {
    Row(Modifier.defaultMinSize(minWidth = 42.dp), verticalAlignment = Alignment.CenterVertically) {
        if (message.editedAt != null && showEditedLabel) {
            Text(
                "edited",
                color = Color(argbWithAlpha(textColor, 0.58)),
                fontSize = 9.5.sp,
            )
            Box(Modifier.width(4.dp))
        }
        if (message.isPinned) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.pin,
                semanticLabel = null,
                color = Color(argbWithAlpha(textColor, 0.7)),
                modifier = Modifier.size(11.dp),
            )
            Box(Modifier.width(3.dp))
        }
        if (message.isStarred) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.starFilled,
                semanticLabel = null,
                color = Color(0xFFFFC107),
                modifier = Modifier.size(11.dp),
            )
            Box(Modifier.width(3.dp))
        }
        Text(
            bubbleMetaTimeFormatter.format(message.createdAt.atZone(ZoneId.systemDefault())),
            color = Color(timestampColor),
            fontSize = (10.5 * theme.fontScale).sp,
            maxLines = 1,
            softWrap = false,
        )
        if (isMe) {
            Box(Modifier.width(4.dp))
            Box(
                Modifier.testTag("message_delivery_status").then(
                    if (message.deliveryState == DeliveryState.failed && onRetry != null) {
                        Modifier.size(48.dp)
                            .semantics(mergeDescendants = true) { }
                            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Retry message") { onRetry() }
                    } else Modifier,
                ),
                contentAlignment = Alignment.Center,
            ) {
                DeliveryStatusIcon(
                    style = theme.deliveryTickStyle,
                    state = message.deliveryState,
                    unreadColor = tickUnreadColor(Color(bubbleBg), Color(theme.secondaryTextColor)),
                    readColor = tickReadColor(Color(bubbleBg)),
                    size = 15.dp,
                )
            }
        }
    }
}

@Composable
private fun ReactionBadge(
    emoji: String,
    count: Int,
    isSelected: Boolean,
    backgroundColor: Color,
    activeBorderColor: Color,
    textColor: Color,
    onTap: () -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(backgroundColor)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) activeBorderColor
                else activeBorderColor.copy(alpha = 0.25f),
                shape = RoundedCornerShape(14.dp),
            )
            .pointerInput(emoji) { detectTapGestures(onTap = { onTap() }) }
            .padding(horizontal = 7.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, fontSize = 19.sp)
        if (count > 0) {
            Box(Modifier.width(4.dp))
            Text("$count", color = textColor, fontSize = 11.sp, fontWeight = FontWeight.W700)
        }
    }
}

@Composable
private fun ImageAttachmentPreview(
    attachment: MessageAttachment,
    remoteImage: RemoteImageSlot?,
    message: ChatMessage, binding: AttachmentConsumerBinding?,
    resolveUrl: (suspend (String) -> String)?,
    onTap: (() -> Unit)?,
) = MediaAttachmentPreview(attachment, remoteImage, resolveUrl, onTap, false, message, binding)

@Composable
private fun VideoAttachmentPreview(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    remoteImage: RemoteImageSlot?,
    message: ChatMessage, binding: AttachmentConsumerBinding?,
    resolveUrl: (suspend (String) -> String)?,
    onTap: (() -> Unit)?,
) = MediaAttachmentPreview(attachment, remoteImage, resolveUrl, onTap, true, message, binding)

/** Port of _VoiceNotePlayer (message_bubble.dart:1578-1730): signed-url load on first play,
 *  pause/resume, restart after completion, live speed apply while playing, progress bar
 *  (playingBarColor override) and "pos / total" label. Playback engine is android.media.MediaPlayer
 *  (Dart: just_audio); runtime audio behaviour is not hardware-verified. */
@Composable
private fun VoiceNoteCard(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    playButtonColor: Color? = null,
    playingBarColor: Color? = null,
    playbackSpeed: Double = 1.0,
    urlResolver: (suspend (String) -> String)? = null,
    onPlay: ((MessageAttachment) -> Unit)?,
    message: ChatMessage,
    binding: AttachmentConsumerBinding?,
    onPlaybackCompleted: (() -> Unit)? = null,
) {
    val preferences = com.example.chat.ServiceLocator.preferencesController
    var generation by remember(preferences) { androidx.compose.runtime.mutableLongStateOf(preferences.scopeGeneration) }
    androidx.compose.runtime.DisposableEffect(preferences) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        val listener: () -> Unit = {
            main.post { if (alive.get()) generation = preferences.scopeGeneration }
        }
        preferences.addListener(listener); listener()
        onDispose { alive.set(false); preferences.removeListener(listener) }
    }
    val originalGeneration = generation
    androidx.compose.runtime.key(attachment.id, binding?.session, originalGeneration) {
        GuardedVoiceNoteCard(attachment, textColor, accentColor, playButtonColor, playingBarColor,
            playbackSpeed, urlResolver, onPlay, message, binding, onPlaybackCompleted,
            ownerCurrent = { preferences.scopeGeneration == originalGeneration &&
                (binding == null || binding.currentSession() == binding.session) })
    }
}

@Composable
private fun GuardedVoiceNoteCard(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    playButtonColor: Color? = null,
    playingBarColor: Color? = null,
    playbackSpeed: Double = 1.0,
    urlResolver: (suspend (String) -> String)? = null,
    onPlay: ((MessageAttachment) -> Unit)?,
    message: ChatMessage,
    binding: AttachmentConsumerBinding?,
    onPlaybackCompleted: (() -> Unit)? = null,
    ownerCurrent: () -> Boolean,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val audioContext = androidx.compose.ui.platform.LocalContext.current
    val player = remember { android.media.MediaPlayer() }
    var waveform by remember { mutableStateOf<List<Float>?>(null) }
    var waveformJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var totalMs by remember { mutableStateOf<Int?>(null) }
    var positionMs by remember { mutableStateOf(0) }
    var playbackSource by remember { mutableStateOf<com.example.chat.data.media.ResolvedSource?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    val completedCallback by androidx.compose.runtime.rememberUpdatedState(onPlaybackCompleted)
    val ownerAlive = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    val voiceLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    fun releasePlaybackLeaseAfterReader() {
        val source = playbackSource; playbackSource = null
        val reader = waveformJob; waveformJob = null
        com.example.chat.core.audio.releaseAfterReader(reader) { releaseConsumerSource(source) }
    }
    val guard = remember(player) {
        com.example.chat.core.audio.CommunicationPlaybackGuard(
            arbiter = com.example.chat.ServiceLocator.communicationMediaArbiter,
            pauseNative = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    if (prepared && player.isPlaying) player.pause()
                    playing = false
                }
            },
            disposeNative = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    player.setOnPreparedListener(null); player.setOnErrorListener(null)
                    player.setOnCompletionListener(null); player.release()
                    prepared = false; playing = false
                    releasePlaybackLeaseAfterReader()
                }
            },
            isOwnerCurrent = { ownerAlive.get() && ownerCurrent() &&
                voiceLifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) },
            nativeOperationTimeoutMillis = 30_000L,
            onCallSuspended = {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    playing = false
                    playbackError = "Playback paused for a call. Tap to play again afterward."
                }
            },
        )
    }
    suspend fun resetNativeAndRelease() {
        guard.serializeNativeCleanup {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                player.setOnPreparedListener(null); player.setOnErrorListener(null); player.setOnCompletionListener(null)
                player.reset(); prepared = false; playing = false
                releasePlaybackLeaseAfterReader()
            }
        }
    }
    // Handler posts guarantee the native callback has returned before cleanup starts.
    val nativeCallbackQueue = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    androidx.compose.runtime.DisposableEffect(player, guard) {
        onDispose {
            ownerAlive.set(false); guard.markClosing()
            // Independent of the composition scope, which is being cancelled now.
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate).launch {
                try { guard.dispose() } catch (_: Exception) {
                    // Guard cleanup is retryable and holds its reservation until successful.
                    try { guard.dispose() } catch (_: Exception) {
                        android.util.Log.w("VoiceNoteCard", "Native audio cleanup could not be confirmed")
                    }
                }
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(voiceLifecycleOwner, guard) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) scope.launch {
                guard.pause(); playing = false
            }
        }
        voiceLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { voiceLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    androidx.compose.runtime.LaunchedEffect(playing, playbackSpeed, guard) {
        if (playing && prepared) {
            try {
                val accepted = guard.runNative {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        player.playbackParams = player.playbackParams.setSpeed(playbackSpeed.toFloat())
                    }
                }
                if (!accepted) { playing = false; playbackError = "Playback is unavailable during a call or account change." }
            } catch (e: kotlinx.coroutines.CancellationException) {
                resetNativeAndRelease(); throw e
            } catch (_: Exception) {
                resetNativeAndRelease(); playbackError = "Playback speed could not be applied."
            }
        }
        while (playing && ownerAlive.get() && ownerCurrent()) {
            try { positionMs = player.currentPosition } catch (_: IllegalStateException) { playing = false }
            kotlinx.coroutines.delay(100)
        }
    }
    fun fmt(ms: Int): String {
        val sec = ms / 1000
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    }
    fun toggle() {
        if (loading || !ownerAlive.get() || !ownerCurrent()) return
        onPlay?.invoke(attachment)
        scope.launch {
            if (playing) { guard.pause(); playing = false; return@launch }
            loading = true; playbackError = null
            try {
                if (!prepared) {
                    val path = attachment.url
                    check(!path.isNullOrEmpty()) { "Audio is unavailable." }
                    val url = if (binding != null) {
                        val source = binding.resolve(message, true)
                        try {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            check(binding.deliver(source) { playbackSource = source }) { "Session changed" }
                        } catch (e: kotlinx.coroutines.CancellationException) { releaseConsumerSource(source); throw e }
                        source.consumerUri() ?: throw IllegalStateException(source.audioUnavailableMessage())
                    } else urlResolver?.invoke(path) ?: path
                    val accepted = guard.runNative {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                                // MediaPlayer callbacks run on its main-thread creation Looper.
                                // They complete native state only, never reenter guard/arbiter.
                                player.setOnPreparedListener { if (cont.isActive) cont.resumeWith(Result.success(Unit)) }
                                player.setOnErrorListener { _, _, _ ->
                                    if (cont.isActive) cont.resumeWith(Result.failure(IllegalStateException("Audio unavailable")))
                                    true
                                }
                                if (binding != null) player.setDataSource(audioContext, android.net.Uri.parse(url))
                                else player.setDataSource(url)
                                player.prepareAsync()
                            }
                            totalMs = player.duration; prepared = true
                            player.setOnErrorListener { _, _, _ ->
                                nativeCallbackQueue.post {
                                    scope.launch {
                                        resetNativeAndRelease()
                                        if (ownerAlive.get()) playbackError = "Audio could not be played."
                                    }
                                }
                                true
                            }
                            player.setOnCompletionListener {
                                nativeCallbackQueue.post {
                                    scope.launch {
                                        resetNativeAndRelease()
                                        if (ownerAlive.get() && ownerCurrent()) {
                                            positionMs = totalMs ?: 0; completedCallback?.invoke()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    check(accepted) { "Playback blocked" }
                    val source = playbackSource
                    if (waveform == null && source is com.example.chat.data.media.ResolvedSource.Leased) {
                        waveformJob = scope.launch {
                            val peaks = decodeVoiceWaveform(source.lease.file)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            if (ownerAlive.get() && ownerCurrent()) binding?.deliverIfCurrent { waveform = peaks }
                        }
                    }
                }
                val accepted = guard.runNative {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        // playbackParams can implicitly start native audio, so it belongs here too.
                        player.playbackParams = player.playbackParams.setSpeed(playbackSpeed.toFloat())
                        if (binding == null) player.start()
                        else check(binding.deliverIfCurrent { player.start() }) { "Session changed" }
                        playing = true
                    }
                }
                if (!accepted) {
                    playing = false
                    playbackError = "Playback is unavailable during a call or account change."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                resetNativeAndRelease(); throw e
            } catch (_: Exception) {
                resetNativeAndRelease()
                playbackError = "Audio could not be played. Try again when no call is active."
            } finally { loading = false }
        }
    }
    val fallbackMs = (attachment.durationSeconds.toLong() * 1000).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    val total = totalMs?.takeIf { it > 0 } ?: fallbackMs
    val progress = if (total <= 0) 0f else (positionMs.toFloat() / total).coerceIn(0f, 1f)
    Row(
        Modifier
            .widthIn(max = 250.dp)
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(Color.Black.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(playButtonColor ?: accentColor, CircleShape)
                .testTag("voice-note-toggle-" + message.id)
                .clickable(enabled = !loading, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (playing) "Pause voice note" else "Play voice note") { toggle() },
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(16.dp), strokeWidth = 2.dp,
                    // Previous fixed tint: Color.White
                    color = com.example.chat.ui.kit.themeGlyphColor(playButtonColor ?: accentColor, com.example.chat.ui.theme.LocalThemeConfig.current),
                )
            } else {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "Pause voice note" else "Play voice note",
                    // Previous fixed tint: Color.White
                    tint = com.example.chat.ui.kit.themeGlyphColor(playButtonColor ?: accentColor, com.example.chat.ui.theme.LocalThemeConfig.current),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Box(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            val peaks = waveform
            if (peaks != null) androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(25.dp)) {
                val step = size.width / peaks.size
                peaks.forEachIndexed { index, amplitude ->
                    val height = (amplitude * size.height).coerceAtLeast(1f)
                    val x = step * index + step / 2
                    drawLine((playingBarColor ?: accentColor).copy(alpha = if (index.toFloat() / peaks.size <= progress) 1f else 0.35f),
                        androidx.compose.ui.geometry.Offset(x, (size.height - height) / 2),
                        androidx.compose.ui.geometry.Offset(x, (size.height + height) / 2), strokeWidth = (step * 0.55f).coerceAtLeast(1f))
                }
            } else androidx.compose.material3.LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(3.dp)),
                color = playingBarColor ?: MaterialTheme.colorScheme.primary,
                trackColor = (playingBarColor ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.24f),
            )
            Box(Modifier.height(5.dp))
            playbackError?.let { Text(it, color = textColor, fontSize = 10.sp) }
            Text("${fmt(positionMs)} / ${if (total > 0) fmt(total) else "--:--"}", color = textColor.copy(alpha = 0.75f), fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun DocumentPreview(
    attachment: MessageAttachment,
    textColor: Color,
    accentColor: Color,
    onTap: (() -> Unit)?,
) {
    val extension = if (attachment.name.contains('.')) {
        attachment.name.substringAfterLast('.').uppercase()
    } else "FILE"
    Row(
        Modifier
            .widthIn(max = 270.dp)
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .background(Color.Black.copy(alpha = 0.13f), RoundedCornerShape(12.dp))
            .pointerInput(attachment.id) { detectTapGestures(onTap = { onTap?.invoke() }) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .width(44.dp)
                .height(48.dp)
                .background(accentColor.copy(alpha = 0.2f), RoundedCornerShape(10.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Rounded.Description,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(22.dp),
            )
            Text(
                extension,
                color = accentColor,
                fontSize = 8.sp,
                fontWeight = FontWeight.W800,
                maxLines = 1,
            )
        }
        Box(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                attachment.name,
                color = textColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.W800,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.height(3.dp))
            Text(
                "${attachment.size} • $extension",
                color = textColor.copy(alpha = 0.7f),
                fontSize = 10.5.sp,
            )
        }
        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.chevronRight,
            semanticLabel = null,
            color = textColor.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun LocationCard(message: ChatMessage, textColor: Color, accentColor: Color) {
    val latitude = (message.metadata["latitude"] as? Number)?.toDouble()
        ?: message.metadata["latitude"]?.toString()?.toDoubleOrNull()
    val longitude = (message.metadata["longitude"] as? Number)?.toDouble()
        ?: message.metadata["longitude"]?.toString()?.toDoubleOrNull()
    Column(
        Modifier
            .widthIn(max = 270.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.12f)),
    ) {
        Box(
            Modifier.fillMaxWidth().height(142.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(46.dp),
            )
        }
        Row(
            Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp),
            )
            Box(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Shared location", color = textColor, fontWeight = FontWeight.W800)
                Text(
                    if (latitude == null || longitude == null) "Tap to open location"
                    else "%.5f, %.5f".format(latitude, longitude),
                    color = textColor.copy(alpha = 0.72f),
                    fontSize = 10.5.sp,
                )
            }
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.openInNew,
                semanticLabel = null,
                color = textColor.copy(alpha = 0.7f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun ContactCard(message: ChatMessage, textColor: Color, accentColor: Color) {
    val name = message.metadata["contact_name"]?.toString()?.trim()
    val phones = (message.metadata["phones"] as? List<*>)?.map { it.toString() }?.filter { it.isNotEmpty() }
        ?: emptyList()
    val emails = (message.metadata["emails"] as? List<*>)?.map { it.toString() }?.filter { it.isNotEmpty() }
        ?: emptyList()
    val fallbackName = message.text.split("\n").first().replaceFirst("👤", "").trim()
    val displayName = if (!name.isNullOrEmpty()) name
    else if (fallbackName.isEmpty()) "Shared contact" else fallbackName
    val initials = displayName.split(Regex("\\s+")).filter { it.isNotEmpty() }
        .take(2).joinToString("") { it[0].toString() }.uppercase()
    Column(
        Modifier
            .widthIn(max = 270.dp)
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(accentColor.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (initials.isEmpty()) "C" else initials,
                    color = accentColor,
                    fontWeight = FontWeight.W800,
                )
            }
            Box(Modifier.width(10.dp))
            Text(
                displayName,
                color = textColor,
                fontWeight = FontWeight.W800,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (phones.isNotEmpty()) {
            Box(Modifier.height(8.dp))
            Text(phones.first(), color = textColor.copy(alpha = 0.78f), fontSize = 11.5.sp)
        }
        if (emails.isNotEmpty()) {
            Box(Modifier.height(3.dp))
            Text(
                emails.first(),
                color = textColor.copy(alpha = 0.72f),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun P2pFileInviteCard(
    attachment: MessageAttachment,
    isMe: Boolean,
    textColor: Color,
    accentColor: Color,
    onTap: () -> Unit,
    transferState: P2pFileTransferService.TransferState? = null,
) {
    val transferLabel = when (transferState?.status) {
        "Sending" -> "Sending · ${(transferState.progress * 100).toInt().coerceAtMost(99)}%"
        "Receiving" -> "Receiving · ${(transferState.progress * 100).toInt().coerceAtMost(99)}%"
        "Waiting for recipient" -> "Waiting for recipient"
        "Secure channel connected", "Secure channel ready" -> "Secure connection · ready"
        "Connecting", "Waiting for secure data channel" -> "Connecting securely"
        "Paused by network backpressure", "Network backpressure — waiting" -> "Weak signal · safely queued"
        "Connection interrupted — retrying", "Requesting secure reconnect", "Reconnecting directly…" -> "Reconnecting securely"
        "Waiting for sender / network" -> "Waiting for sender"
        "Peer paused" -> "Recipient paused"
        "Connection could not recover" -> "Connection lost · retry available"
        "Received and verified" -> "Received · ready to play"
        "Sent" -> "Sent securely · verified"
        "Channel closed" -> "Direct connection closed · tap to retry"
        "Waiting for recipient — resuming", "Paused — source ready to resume" -> "Waiting · tap to resume"
        "Failed" -> "Transfer failed · tap to retry/cancel"
        "Cancelled" -> "Transfer cancelled"
        else -> if (isMe) "Waiting for recipient" else "Tap to receive original"
    }
    if (attachment.type == "video") {
        // Keep the invitation looking like a native video message, not a pasted URL.
        // The real media bytes stay peer-to-peer and are never embedded in chat metadata.
        Column(
            Modifier
                .widthIn(min = 220.dp, max = 290.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF111820))
                .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                .clickable(onClick = onTap),
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .background(Color(0xFF18232E)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.callVideoOff,
                        semanticLabel = "Video transfer",
                        color = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(38.dp),
                    )
                    Text("SECURE VIDEO", color = Color.White.copy(alpha = 0.70f), fontSize = 9.sp, fontWeight = FontWeight.W800)
                }
                Box(
                    Modifier.align(Alignment.Center).size(48.dp)
                        .clip(CircleShape).background(accentColor.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center,
                ) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.playArrow, semanticLabel = "Receive video", color = Color.White, modifier = Modifier.size(30.dp))
                }
                Text(
                    "END-TO-END ENCRYPTED",
                    modifier = Modifier.align(Alignment.BottomStart).padding(9.dp),
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.W800,
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(attachment.name, color = Color.White, fontWeight = FontWeight.W700, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(attachment.size, color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        transferLabel,
                        color = accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.W700,
                    )
                }
            }
        }
        return
    }

    Row(
        Modifier
            .widthIn(min = 220.dp, max = 290.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(accentColor.copy(alpha = 0.10f))
            .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .clickable(onClick = onTap)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(accentColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            val fileIcon = if (attachment.type == "image") Icons.Outlined.ImageNotSupported else Icons.Rounded.Description
            Icon(fileIcon, contentDescription = null, tint = accentColor, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(attachment.name, color = textColor, fontWeight = FontWeight.W700, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(attachment.size, color = textColor.copy(alpha = 0.68f), fontSize = 11.sp)
            Text(
                transferLabel,
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.W700,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun ViewOnceLockedCard(
    isVideo: Boolean,
    textColor: Color,
    accentColor: Color,
    surfaceColor: Color,
    onTap: (() -> Unit)?,
    isVoice: Boolean = false,
    retainAfterOpen: Boolean = false,
) {
    Column(
        Modifier
            .width(210.dp)
            .height(130.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceColor.copy(alpha = 0.55f))
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(
                role = androidx.compose.ui.semantics.Role.Button,
                onClickLabel = if (isVoice) "Play view-once voice message" else "Open view-once message",
            ) { onTap?.invoke() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            if (isVoice) Icons.Rounded.MicOff else if (isVideo) Icons.Rounded.VideocamOff else Icons.Outlined.ImageNotSupported,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(30.dp),
        )
        Box(Modifier.height(8.dp))
        Text(
            if (isVoice) "View once voice message" else "View once",
            color = textColor.copy(alpha = 0.85f),
            fontSize = 12.sp,
            fontWeight = FontWeight.W700,
        )
        Box(Modifier.height(2.dp))
        Text(
            // Voice still plays once while retention is on; only image/video
            // stay visible after opening (ViewOnceStatePolicy).
            if (isVoice) "Tap to listen • plays only once"
            else if (retainAfterOpen) "Tap to open"
            else "Tap to open • opens only once",
            color = textColor.copy(alpha = 0.5f),
            fontSize = 9.5.sp,
        )
    }
}

@Composable
private fun ViewOnceExpiredCard(textColor: Color, onTap: (() -> Unit)? = null) {
    Row(
        Modifier
            .width(210.dp)
            .height(64.dp)
            .background(textColor.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
            .clickable(
                role = androidx.compose.ui.semantics.Role.Button,
                onClickLabel = "View-once message expired. Details",
            ) { onTap?.invoke() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.eyeOff,
            semanticLabel = null,
            color = textColor.copy(alpha = 0.55f),
            modifier = Modifier.size(16.dp),
        )
        Box(Modifier.width(7.dp))
        Text(
            "Opened • view-once media expired",
            color = textColor.copy(alpha = 0.6f),
            fontSize = 11.sp,
        )
    }
}

/** Port of _SwipeToReplyContainer: progressive swipe-to-reply with a haptic
 *  threshold at 48dp and a 68dp max drag; the reply icon fades/scales in. */
@Composable
private fun SwipeToReplyContainer(
    onSwipeReply: (() -> Unit)?,
    accentColor: Color,
    surfaceColor: Color,
    content: @Composable () -> Unit,
) {
    if (onSwipeReply == null) {
        content()
        return
    }
    val density = LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val reduceMotion = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val reply by androidx.compose.runtime.rememberUpdatedState(onSwipeReply)
    val thresholdPx = with(density) { 48.dp.toPx() }
    val maxDragPx = with(density) { 68.dp.toPx() }
    var dragOffset by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val resistedOffset = SwipeReplyMotionPolicy.offset(dragOffset, thresholdPx, maxDragPx)
    val animatedOffset by animateFloatAsState(
        targetValue = resistedOffset,
        animationSpec = if (dragging || reduceMotion) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "swipeReply",
    )
    val progress = (animatedOffset / thresholdPx).coerceIn(0f, 1f)

    Box(
        Modifier.pointerInput(thresholdPx, maxDragPx, view) {
            var thresholdHapticSent = false
            detectHorizontalDragGestures(
                onDragStart = { dragging = true; thresholdHapticSent = false },
                onDragEnd = {
                    if (dragOffset >= thresholdPx) reply?.invoke()
                    dragOffset = 0f
                    dragging = false
                },
                onDragCancel = { dragOffset = 0f; dragging = false },
                onHorizontalDrag = { change, dragAmount ->
                    if (!(dragOffset <= 0f && dragAmount < 0f)) {
                        change.consume()
                        dragOffset = (dragOffset + dragAmount).coerceIn(0f, maxDragPx * 4f)
                        if (dragOffset >= thresholdPx && !thresholdHapticSent) {
                            thresholdHapticSent = true
                            com.example.chat.ui.kit.ChatyHapticsPort.threshold(view)
                        }
                    }
                },
            )
        },
    ) {
        if (progress > 0.05f) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset { androidx.compose.ui.unit.IntOffset((animatedOffset * 0.45f - with(density) { 24.dp.toPx() }).toInt(), 0) }
                    .size(32.dp)
                    .background(surfaceColor.copy(alpha = progress), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.reply,
                    semanticLabel = "Reply",
                    color = accentColor.copy(alpha = progress),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(animatedOffset.toInt(), 0) }) {
            content()
        }
    }
}


*/


/** Decoded voice-note shapes, kept per message so a note shows its real waveform again after it was played once. */
internal object VoiceWaveCache {
    private val memory = android.util.LruCache<String, List<Float>>(256)
    fun get(context: android.content.Context, id: String): List<Float>? {
        memory.get(id)?.let { return it }
        val raw = context.getSharedPreferences("chaty_voice_waves", android.content.Context.MODE_PRIVATE).getString(id, null) ?: return null
        val list = raw.map { (it.code - 48).coerceIn(0, 40) / 40f }
        memory.put(id, list); return list
    }
    fun put(context: android.content.Context, id: String, peaks: List<Float>) {
        val bars = 48
        val reduced = List(bars) { i ->
            val from = i * peaks.size / bars
            val to = ((i + 1) * peaks.size / bars).coerceAtLeast(from + 1).coerceAtMost(peaks.size)
            if (from >= peaks.size) 0f else peaks.subList(from, to).maxOrNull()?.coerceIn(0f, 1f) ?: 0f
        }
        memory.put(id, reduced)
        val encoded = reduced.joinToString("") { (48 + (it * 40).toInt()).toChar().toString() }
        context.getSharedPreferences("chaty_voice_waves", android.content.Context.MODE_PRIVATE).edit().putString(id, encoded).apply()
    }
}

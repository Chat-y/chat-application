package com.example.chat.ui.settings.conversation

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.IntrinsicSize.Min
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.PersonPin
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.ReadMore
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.kit.GbSwitchTile
import com.example.chat.ui.kit.rememberGbPickers
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.core.theme.BubbleStyleId
import com.example.chat.core.theme.DeliveryIconStyle
import com.example.chat.core.theme.bubbleStyleIdFromString
import com.example.chat.core.theme.deliveryIconStyleFromString
import com.example.chat.core.theme.gbBubbleVectorInterpretations
import com.example.chat.core.theme.gbTickVectorInterpretations
import com.example.chat.domain.models.DeliveryState
import com.example.chat.ui.chats.detail.DeliveryStatusIcon
import com.example.chat.ui.kit.ChatyBackButton
import com.example.chat.ui.kit.ChatyBubbleContainer
import com.example.chat.ui.kit.ChatyOptionGallery
import com.example.chat.ui.kit.GbCardContainer
import com.example.chat.ui.kit.GbLivePreviewCard
import com.example.chat.ui.kit.GbSliderTile
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalThemeConfig
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.stateDescription

/** Resolved preview values only, no controller or preference snapshot. */
@androidx.compose.runtime.Immutable
internal data class BubblePreviewState(
    val bubbleStyle: BubbleStyleId,
    val tickStyle: DeliveryIconStyle,
    val convBg: Color,
    val rightBubbleBg: Color,
    val rightTextCol: Color,
    val rightTimeCol: Color,
    val leftBubbleBg: Color,
    val leftTextCol: Color,
    val leftTimeCol: Color,
    val quotedBg: Color,
    val quotedDivider: Color,
    val quotedName: Color,
    val quotedMsg: Color,
    val deletedIconColor: Color,
    val textSize: Float,
    val makeTextSelectable: Boolean,
    val removeReadMore: Boolean,
)

@Composable
internal fun BubblePreview(state: BubblePreviewState, groupedCorners: Boolean = false, messageGapDp: Int? = null) {
    fun groupClip(first: Boolean, last: Boolean): Modifier {
        if (!groupedCorners) return Modifier
        val corners = conversationGroupedCorners(isMe = false, isFirst = first, isLast = last)
        return Modifier.clip(RoundedCornerShape(topStart = corners.topStart.dp, topEnd = corners.topEnd.dp,
            bottomStart = corners.bottomStart.dp, bottomEnd = corners.bottomEnd.dp))
    }
    val strings = androidx.compose.ui.platform.LocalContext.current.resources
    val config = LocalThemeConfig.current
    val fs = config.fontScale.toFloat().let { if (it.isFinite()) it.coerceIn(0.8f, 2f) else 1f }
    val accent = Color(config.accentColor)
    val sampleContext = androidx.compose.ui.platform.LocalContext.current
    val sampleTime = android.text.format.DateFormat.getTimeFormat(sampleContext).format(java.util.Date(0))
    val textSize = state.textSize
    val convBg = state.convBg
    val rightBubbleBg = state.rightBubbleBg
    val rightTextCol = state.rightTextCol
    val rightTimeCol = state.rightTimeCol
    val leftBubbleBg = state.leftBubbleBg
    val leftTextCol = state.leftTextCol
    val leftTimeCol = state.leftTimeCol
    val quotedBg = state.quotedBg
    val quotedDivider = state.quotedDivider
    val quotedName = state.quotedName
    val quotedMsg = state.quotedMsg
    // Owner, 2026-12-25: the preview must look like the chat screen itself. Previous: a GB-style list of samples
    // ("Alex: Hello", "Do you like my theme", a deleted line, a long read-more text and a quoted reply) on a plain card
    // with the clock at midnight. Now a small chat screen: top bar, today chip, a grouped pair, a reply, a short reply
    // with ticks, a deleted message and the message box, all drawn with the chosen bubble, tick, colours and text size.
    val colors = LocalAppColors.current
    val clock = remember(sampleContext) {
        val f = android.text.format.DateFormat.getTimeFormat(sampleContext)
        fun at(h: Int, m: Int) = f.format(java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m) }.time)
        listOf(at(10, 38), at(10, 39), at(10, 41), at(10, 42))
    }
    val peer = "Maya"
    val gap = (com.example.chat.ui.chats.detail.conversationMessageGap(messageGapDp) ?: if (groupedCorners) 3 else 6).dp
    @Composable fun timeRow(time: String, col: Color, tick: DeliveryState? = null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(time, color = col, fontSize = (11 * fs).sp, lineHeight = (13 * fs).sp, maxLines = 1)
            if (tick != null) DeliveryStatusIcon(style = state.tickStyle, state = tick, unreadColor = col, readColor = if (tick == DeliveryState.read) accent else col, size = 15.dp)
        }
    }
    GbLivePreviewCard(modifier = Modifier.semantics { contentDescription = strings.getString(com.example.chat.R.string.conv_ui_sample_conversation_with_inc_d78404) }, padding = PaddingValues(0.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.clip(RoundedCornerShape(22.dp))) {
            val sampleBubbleWidth = maxWidth * config.bubbleMaxWidthFactor.toFloat().coerceIn(0.6f, 0.9f)
            Column(Modifier.fillMaxWidth().background(convBg)) {
                // Top bar
                Row(Modifier.fillMaxWidth().background(colors.surface.copy(alpha = 0.94f)).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.back, semanticLabel = null, color = colors.foreground, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                        Text(peer.take(1), color = accent, fontSize = 15.sp, fontWeight = FontWeight.W700)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(peer, color = colors.foreground, fontSize = 15.sp, fontWeight = FontWeight.W600, maxLines = 1)
                        Text("online", color = colors.primary, fontSize = 12.sp, maxLines = 1)
                    }
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.videoCam, semanticLabel = null, color = colors.foreground, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(16.dp))
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.voiceCall, semanticLabel = null, color = colors.foreground, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Today", Modifier.clip(RoundedCornerShape(10.dp)).background(colors.surface.copy(alpha = 0.85f)).padding(horizontal = 10.dp, vertical = 3.dp),
                            color = colors.foregroundSecondary, fontSize = 11.sp, fontWeight = FontWeight.W600)
                    }
                    Spacer(Modifier.height(10.dp))
                    // Incoming pair, grouped
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        ChatyBubbleContainer(styleId = state.bubbleStyle, isMe = false, fillColor = leftBubbleBg, accentColor = accent,
                            modifier = groupClip(first = true, last = false).testTag("bubble-preview-incoming").semantics { stateDescription = state.bubbleStyle.name }.widthIn(max = sampleBubbleWidth)) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Hey! Are we still on for tonight?", color = leftTextCol, fontSize = textSize.sp, lineHeight = (textSize * 1.3f).sp)
                                timeRow(clock[0], leftTimeCol)
                            }
                        }
                    }
                    Spacer(Modifier.height(gap))
                    val longSample = "I found a quiet place by the lake with a garden table, live music after eight and the best filter coffee in town. They hold tables until 7:45."
                    val sample: @Composable () -> Unit = {
                        Text(longSample, color = leftTextCol, fontSize = textSize.sp, lineHeight = (textSize * 1.3f).sp,
                            maxLines = if (state.removeReadMore) Int.MAX_VALUE else 3,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        ChatyBubbleContainer(styleId = state.bubbleStyle, isMe = false, fillColor = leftBubbleBg, accentColor = accent,
                            modifier = groupClip(first = false, last = true).testTag("bubble-preview-group-last").widthIn(max = sampleBubbleWidth)) {
                            Column {
                                if (state.makeTextSelectable) androidx.compose.foundation.text.selection.SelectionContainer { sample() } else sample()
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    if (!state.removeReadMore) Text(strings.getString(com.example.chat.R.string.conv_ui_read_more_ad086c), color = accent, fontSize = (12 * fs).sp, fontWeight = FontWeight.W600)
                                    Spacer(Modifier.weight(1f))
                                    timeRow(clock[1], leftTimeCol)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // Outgoing reply with a quote
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        ChatyBubbleContainer(styleId = state.bubbleStyle, isMe = true, fillColor = rightBubbleBg, accentColor = accent,
                            modifier = Modifier.testTag("bubble-preview-outgoing").semantics { stateDescription = state.bubbleStyle.name }.widthIn(max = sampleBubbleWidth)) {
                            Column(horizontalAlignment = Alignment.End) {
                                Column(
                                    Modifier.fillMaxWidth().padding(bottom = 5.dp).clip(RoundedCornerShape(10.dp)).background(quotedBg)
                                        .drawBehind { drawRect(quotedDivider, Offset.Zero, androidx.compose.ui.geometry.Size(3.5.dp.toPx(), size.height)) }
                                        .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                ) {
                                    Text(peer, color = quotedName, fontSize = (12 * fs).sp, fontWeight = FontWeight.W700, maxLines = 1)
                                    Text("Hey! Are we still on for tonight?", color = quotedMsg, fontSize = (12 * fs).sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                }
                                Text("Yes! 7:30 works for me", Modifier.fillMaxWidth(), color = rightTextCol, fontSize = textSize.sp, lineHeight = (textSize * 1.3f).sp)
                                timeRow(clock[2], rightTimeCol, DeliveryState.read)
                            }
                        }
                    }
                    Spacer(Modifier.height(gap))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        ChatyBubbleContainer(styleId = state.bubbleStyle, isMe = true, fillColor = rightBubbleBg, accentColor = accent, modifier = Modifier.widthIn(max = sampleBubbleWidth)) {
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("See you there", color = rightTextCol, fontSize = textSize.sp, lineHeight = (textSize * 1.3f).sp)
                                timeRow(clock[3], rightTimeCol, DeliveryState.delivered)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        ChatyBubbleContainer(styleId = state.bubbleStyle, isMe = false, fillColor = leftBubbleBg, accentColor = accent, modifier = Modifier.widthIn(max = sampleBubbleWidth)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close, semanticLabel = null, color = state.deletedIconColor, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.getString(com.example.chat.R.string.conv_ui_deleted_message_5426bd), color = leftTimeCol, fontSize = (12.5f * fs).sp,
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                            }
                        }
                    }
                }
                // Message box
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(21.dp)).background(colors.surface.copy(alpha = 0.95f)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.emoji, semanticLabel = null, color = colors.foregroundSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Message", Modifier.weight(1f), color = colors.foregroundSecondary, fontSize = 15.sp, maxLines = 1)
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.attachment, semanticLabel = null, color = colors.foregroundSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.camera, semanticLabel = null, color = colors.foregroundSecondary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(42.dp).clip(androidx.compose.foundation.shape.CircleShape).background(accent), contentAlignment = Alignment.Center) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.microphone, semanticLabel = null, color = conversationOnColor(accent, Color.Black, Color.White), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConversationTickPreview(id: DeliveryIconStyle, color: Color) {
    val accent = Color(LocalThemeConfig.current.accentColor)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ConversationStyleRegistry.tick(id).previewStates.forEach { state ->
            DeliveryStatusIcon(style = id, state = state, unreadColor = color, readColor = accent, size = 16.dp)
        }
    }
}

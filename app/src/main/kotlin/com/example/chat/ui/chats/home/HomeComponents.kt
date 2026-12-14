package com.example.chat.ui.chats.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import com.example.chat.ui.theme.ChatyAsyncImage
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times

/** Small design-system ports from chaty_kit.dart used by the home list. */

/** ChatyAvatarCore.parseColorHex: accepts '#RRGGBB', '#AARRGGBB' and
 *  '0xAARRGGBB' (Conversation.fromApi emits the latter); falls back when the
 *  value is missing or malformed. */
fun parseAvatarColorHex(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    val raw = hex.trim()
    return try {
        when {
            raw.startsWith("0x") || raw.startsWith("0X") ->
                Color(raw.substring(2).toLong(16))
            raw.startsWith("#") -> {
                val h = raw.substring(1)
                when (h.length) {
                    6 -> Color(0xFF000000L or h.toLong(16))
                    8 -> Color(h.toLong(16))
                    else -> fallback
                }
            }
            else -> fallback
        }
    } catch (_: NumberFormatException) {
        fallback
    }
}

/** ChatyAvatar shape radii (chaty_kit.dart): squircle 35%, roundedSquare
 *  22%, circle half. */
fun avatarShapeFor(shape: String, sizeDp: Float): androidx.compose.ui.graphics.Shape = when (shape) {
    "squircle" -> RoundedCornerShape(sizeDp * 0.35f)
    "roundedSquare" -> RoundedCornerShape(sizeDp * 0.22f)
    else -> CircleShape
}

/** ChatyAvatar + ChatyNetworkAvatar merged port: initials tile, white w600
 *  label at 38% of size. When [url] is non-blank the remote photo renders
 *  through the shared ChatyAsyncImage wrapper, clipped to the same shape,
 *  with the initials tile as loading placeholder AND error fallback (the
 *  Dart network avatar falls back to initials the same way). */
@Composable
fun HomeAvatar(
    initials: String,
    color: Color,
    size: Float,
    shape: String,
    modifier: Modifier = Modifier,
    url: String? = null,
) {
    if (!url.isNullOrBlank()) {
        val initialsTile: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .size(size.dp)
                    .background(color, avatarShapeFor(shape, size)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    initials,
                    maxLines = 1,
                    color = Color(com.example.chat.ui.auth.AuthPresentationPolicy.readableText(android.graphics.Color.WHITE,color.toArgb())) ,
                    fontWeight = FontWeight.W600,
                    fontSize = (size * 0.38f).sp,
                )
            }
        }
        ChatyAsyncImage(
            url = url,
            contentDescription = null,
            modifier = modifier
                .size(size.dp)
                .clip(avatarShapeFor(shape, size)),
            contentScale = ContentScale.Crop,
            placeholder = initialsTile,
            error = initialsTile,
        )
        return
    }
    Box(
        modifier = modifier
            .size(size.dp)
            .background(color, avatarShapeFor(shape, size)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials,
            maxLines = 1,
            color = Color(com.example.chat.ui.auth.AuthPresentationPolicy.readableText(android.graphics.Color.WHITE,color.toArgb())) ,
            fontWeight = FontWeight.W600,
            fontSize = (size * 0.38f).sp,
        )
    }
}

/** ChatyOnlineDot: diameter = (avatarSize * 0.28).clamp(10, 14), 2dp ring. */
@Composable
fun HomeOnlineDot(active: Boolean, avatarSize: Float, color: Color, ringColor: Color) {
    if (!active) return
    val diameter = (avatarSize * 0.28f).coerceIn(10f, 14f)
    Box(
        modifier = Modifier
            .size(diameter.dp)
            .background(ringColor, CircleShape)
            .padding(2.dp)
            .background(color, CircleShape),
    )
}

/** ChatyCountBadge: full-round pill, min 20x20, bold 12pt digits. */
@Composable
fun HomeCountBadge(count: Int, color: Color, textColor: Color) {
    // 14 Dec 2026: delegates to the kit's unread pill, which is this same geometry
    // (20 dp minimum edge, 12 sp bold, 99 cap) in one place. The old body is kept below.
    com.example.chat.ui.kit.ChatyUnreadBadge(count = count, color = color, textColor = textColor)
}

/** Previous body retained inactive. */
@Composable
private fun HomeCountBadgePreviousBody(count: Int, color: Color, textColor: Color) {
    Box(
        modifier = Modifier
            .widthIn(min = 20.dp)
            .heightIn(min = 20.dp)
            .background(color, RoundedCornerShape(999.dp))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if(count>99) "99+" else count.toString(),
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.W700,
            lineHeight = 12.sp,
        )
    }
}

/** ChatyTimeLabel: 12pt, w700 highlighted / w500 otherwise. */
@Composable
fun HomeTimeLabel(text: String, highlight: Boolean, color: Color, highlightColor: Color) {
    // 14 Dec 2026: delegates to the kit's timestamp label, whose own default is the value
    // this row wants. The audit's finding was that the row timestamp sat at 11 sp, under the
    // 12 sp floor for content; 12 sp clears the floor and stays subordinate to the preview
    // above it, which is the caption role at 13.5 sp. No role is passed here on purpose: the
    // timestamp role is 11 sp and is chrome-only, and caption would make the time as large as
    // the message preview.
    com.example.chat.ui.kit.ChatyTimestampLabel(
        text = text,
        highlighted = highlight,
        color = color,
        highlightColor = highlightColor,
    )
}

/** Previous body retained inactive. */
@Composable
private fun HomeTimeLabelPreviousBody(text: String, highlight: Boolean, color: Color, highlightColor: Color) {
    Text(
        text,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        color = if (highlight) highlightColor else color,
        fontSize = 12.sp,
        fontWeight = if (highlight) FontWeight.W700 else FontWeight.W500,
        lineHeight = 12.sp,
    )
}

/** ChatySectionHeader: uppercase, w800, letterSpacing 0.8. */
@Composable
fun HomeSectionHeader(text: String, color: Color, fontSize: Float = 11.5f) {
    Text(
        text.uppercase(),
        // A11Y: lets TalkBack heading navigation jump between Home sections.
        modifier = Modifier.semantics { heading() },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = color,
        fontSize = fontSize.sp,
        fontWeight = FontWeight.W800,
        letterSpacing = 0.8.sp,
        lineHeight = fontSize.sp,
    )
}

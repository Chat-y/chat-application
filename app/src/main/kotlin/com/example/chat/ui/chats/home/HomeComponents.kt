package com.example.chat.ui.chats.home

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.drawBehind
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
    val tone = com.example.chat.ui.theme.chatyAvatarToneOrNull(color, initials, com.example.chat.ui.theme.LocalThemeConfig.current.isDark)
    val fill = tone?.container ?: color
    val ink = tone?.content ?: Color(com.example.chat.ui.auth.AuthPresentationPolicy.readableText(android.graphics.Color.WHITE, color.toArgb()))
    // "circle" is the stored default, so it follows the theme's form. Other choices are kept.
    // The owner wants Home portraits round in every style; other stored shapes are kept.
    val outline = if (shape == "circle") androidx.compose.foundation.shape.CircleShape else avatarShapeFor(shape, size)
    if (!url.isNullOrBlank()) {
        val initialsTile: @Composable () -> Unit = {
            ChatyDefaultAvatarTile(initials, fill, ink, size, outline, generative = tone != null)
        }
        // Root cause (owner, 2026-12-25: tapping a photo avatar on Home opened the chat). While the photo loads, or
        // when it fails, the letters tile was drawn without this modifier, so the avatar's own tap, its bounds and
        // its flight source were missing and the tap fell through to the row. The modifier now sits on a box that
        // holds whichever of the two is showing.
        Box(modifier.size(size.dp).clip(outline)) {
            ChatyAsyncImage(
                url = url,
                contentDescription = null,
                modifier = Modifier.size(size.dp).clip(outline),
                contentScale = ContentScale.Crop,
                placeholder = initialsTile,
                error = initialsTile,
            )
        }
        return
    }
    ChatyDefaultAvatarTile(initials, fill, ink, size, outline, generative = tone != null, modifier = modifier)
}

/**
 * Default avatar (owner, 2026-12-25: "unique default avatars"). When the person has no photo and no colour of their
 * own, the tile gets a soft two-tone gradient and a small pattern, both picked from their letters, so two people
 * rarely share a look. A colour they chose stays a plain tile in that colour.
 */
@Composable
fun ChatyDefaultAvatarTile(
    initials: String,
    fill: Color,
    ink: Color,
    size: Float,
    outline: androidx.compose.ui.graphics.Shape,
    generative: Boolean,
    modifier: Modifier = Modifier,
) {
    val seed = remember(initials) { initials.trim().uppercase().fold(17) { h, c -> h * 31 + c.code } }
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(outline)
            .background(fill)
            .then(if (!generative) Modifier else Modifier.drawBehind {
                val r = java.util.Random(seed.toLong())
                val deep = androidx.compose.ui.graphics.lerp(fill, ink, 0.28f)
                drawRect(androidx.compose.ui.graphics.Brush.linearGradient(listOf(fill, deep),
                    androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(this.size.width, this.size.height)))
                val w = this.size.width
                when (Math.floorMod(seed, 4)) {
                    0 -> { // two soft circles
                        drawCircle(ink.copy(alpha = 0.14f), w * (0.35f + r.nextFloat() * 0.2f), androidx.compose.ui.geometry.Offset(w * r.nextFloat(), 0f))
                        drawCircle(Color.White.copy(alpha = 0.16f), w * 0.3f, androidx.compose.ui.geometry.Offset(w * (0.6f + r.nextFloat() * 0.4f), w))
                    }
                    1 -> { // diagonal band
                        rotate(30f + r.nextFloat() * 60f) {
                            drawRect(ink.copy(alpha = 0.12f), androidx.compose.ui.geometry.Offset(-w, w * 0.55f), androidx.compose.ui.geometry.Size(w * 3, w * 0.22f))
                        }
                    }
                    2 -> { // rings
                        val c = androidx.compose.ui.geometry.Offset(w * r.nextFloat(), w * (0.7f + r.nextFloat() * 0.3f))
                        for (k in 1..3) drawCircle(ink.copy(alpha = 0.10f), w * 0.2f * k, c, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.04f))
                    }
                    else -> { // dot grid corner
                        for (i in 0..3) for (j in 0..3) if ((i + j + seed) % 2 == 0)
                            drawCircle(ink.copy(alpha = 0.16f), w * 0.035f, androidx.compose.ui.geometry.Offset(w * (0.58f + i * 0.13f), w * (0.08f + j * 0.13f)))
                    }
                }
                // A light along the top.
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), 0f, this.size.height * 0.5f))
            }),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials,
            maxLines = 1,
            color = ink,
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

/** Section label in sentence case, sized for reading rather than decoration. */
@Composable
fun HomeSectionHeader(text: String, color: Color, fontSize: Float = 11.5f) {
    Text(
        text,
        // A11Y: lets TalkBack heading navigation jump between Home sections.
        modifier = Modifier.semantics { heading() },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = color,
        fontSize = (fontSize + 2f).sp,
        fontWeight = FontWeight.W700,
        lineHeight = (fontSize + 6f).sp,
    )
}

package com.example.chat.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.auth.AuthPresentationPolicy
import com.example.chat.ui.theme.ChatyAsyncImage

/**
 * The one avatar for the Chaty UI system: an initials tile, or the remote photo when there is one,
 * clipped to the requested shape, with the initials tile doubling as the loading placeholder and
 * the error fallback.
 *
 * Behaviour is the row avatar the conversation list already draws, unchanged: initials at 38% of
 * the edge, weight 600, and a label colour chosen for contrast against the tile rather than a
 * fixed white. The difference is that the edge is a [Dp] the caller resolves from
 * [ChatyDimens] instead of a raw Float, so a size cannot be invented at a call site.
 */
enum class ChatyAvatarShape { Circle, Squircle, RoundedSquare }

fun chatyAvatarShape(shape: ChatyAvatarShape, edge: Dp): Shape = when (shape) {
    ChatyAvatarShape.Squircle -> RoundedCornerShape(edge * 0.35f)
    ChatyAvatarShape.RoundedSquare -> RoundedCornerShape(edge * 0.22f)
    ChatyAvatarShape.Circle -> CircleShape
}

@Composable
fun ChatyAvatar(
    initials: String,
    color: Color,
    edge: Dp,
    modifier: Modifier = Modifier,
    shape: ChatyAvatarShape = ChatyAvatarShape.Circle,
    url: String? = null,
    contentDescription: String? = null,
) {
    val resolvedShape = chatyAvatarShape(shape, edge)
    val label = Color(AuthPresentationPolicy.readableText(android.graphics.Color.WHITE, color.toArgb()))
    val initialsTile: @Composable () -> Unit = {
        Box(
            modifier = Modifier.size(edge).background(color, resolvedShape),
            contentAlignment = Alignment.Center,
        ) {
            ChatyText(
                text = initials,
                color = label,
                size = (edge.value * 0.38f).sp,
                weight = FontWeight.W600,
                maxLines = 1,
            )
        }
    }
    if (url.isNullOrBlank()) {
        Box(modifier = modifier.size(edge).background(color, resolvedShape), contentAlignment = Alignment.Center) {
            ChatyText(
                text = initials,
                color = label,
                size = (edge.value * 0.38f).sp,
                weight = FontWeight.W600,
                maxLines = 1,
            )
        }
        return
    }
    ChatyAsyncImage(
        url = url,
        contentDescription = contentDescription,
        modifier = modifier.size(edge).clip(resolvedShape),
        contentScale = ContentScale.Crop,
        placeholder = initialsTile,
        error = initialsTile,
    )
}

/**
 * Presence dot for an avatar. Diameter follows the avatar (28% of the edge, clamped 10..14dp)
 * and the ring is the surface behind it, so the dot reads on any avatar colour.
 */
@Composable
fun ChatyPresenceDot(
    active: Boolean,
    avatarEdge: Dp,
    color: Color,
    ringColor: Color,
    modifier: Modifier = Modifier,
) {
    if (!active) return
    val diameter = (avatarEdge.value * 0.28f).coerceIn(10f, 14f)
    Box(
        modifier = modifier
            .size(diameter.dp)
            .background(ringColor, CircleShape)
            .padding(2.dp)
            .background(color, CircleShape),
    )
}

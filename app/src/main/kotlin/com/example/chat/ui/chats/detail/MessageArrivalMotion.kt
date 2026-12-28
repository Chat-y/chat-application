package com.example.chat.ui.chats.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.spec

/**
 * One short approach for a message that just arrived. Outgoing rises from the composer's end edge,
 * incoming from the start edge. It is decoration on a row that is already in place: measured
 * geometry, scrolling, receipts and sending are unaffected. [played] stops a recycled row replaying.
 */
@Composable
fun Modifier.messageArrival(
    messageId: String,
    arriving: Boolean,
    isMine: Boolean,
    reduceMotion: Boolean,
    played: MutableSet<String>,
): Modifier {
    val play = remember(messageId) { arriving && !reduceMotion && played.add(messageId) }
    if (!play || reduceMotion) return this
    // Redesign (owner, 2026-12-25: "sent text flying into the bubble, and an incoming animation"). A sent message
    // flies up out of the composer, narrow and small, then lands with a little squash and settles. An incoming one
    // glides in from its side with a slight tilt that straightens as it lands.
    val progress = remember(messageId) { Animatable(0f) }
    LaunchedEffect(messageId) {
        progress.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = if (isMine) 0.62f else 0.78f, stiffness = if (isMine) 260f else 320f))
    }
    val atEnd = isMine == (LocalLayoutDirection.current == LayoutDirection.Ltr)
    return graphicsLayer {
        val p = progress.value
        val q = p.coerceIn(0f, 1f)
        if (isMine) {
            translationY = (1f - p) * 96.dp.toPx()
            translationX = (1f - q) * (if (atEnd) 18.dp.toPx() else -18.dp.toPx())
            // Narrow while flying, a small squash as it lands (p overshoots past 1 with the spring).
            scaleX = 0.5f + 0.5f * p
            scaleY = 0.72f + 0.28f * p + (p - 1f).coerceAtLeast(0f) * -0.6f
            alpha = (q * 3f).coerceIn(0f, 1f)
        } else {
            translationX = (1f - p) * (if (atEnd) 40.dp.toPx() else -40.dp.toPx())
            translationY = (1f - q) * 10.dp.toPx()
            rotationZ = (1f - p) * (if (atEnd) 4f else -4f)
            val s = 0.86f + 0.14f * p
            scaleX = s; scaleY = s
            alpha = (q * 2.2f).coerceIn(0f, 1f)
        }
        transformOrigin = TransformOrigin(if (atEnd) 1f else 0f, 1f)
    }
    /* Previous motion retained:
    LaunchedEffect(messageId) { progress.animateTo(1f, ChatySprings.message.spec(0.001f)) }
    translationY = (1f - p) * rise.dp.toPx(); scale from MessageArrivalMotionPolicy.START_SCALE; alpha = p * 2
    */
}

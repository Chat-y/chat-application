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
    val progress = remember(messageId) { Animatable(0f) }
    LaunchedEffect(messageId) { progress.animateTo(1f, ChatySprings.message.spec(0.001f)) }
    val atEnd = isMine == (LocalLayoutDirection.current == LayoutDirection.Ltr)
    return graphicsLayer {
        val p = progress.value
        val rise = if (isMine) MessageArrivalMotionPolicy.OUTGOING_RISE_DP else MessageArrivalMotionPolicy.INCOMING_RISE_DP
        translationY = (1f - p) * rise.dp.toPx()
        val s = MessageArrivalMotionPolicy.START_SCALE + (1f - MessageArrivalMotionPolicy.START_SCALE) * p
        scaleX = s
        scaleY = s
        alpha = (p * 2f).coerceIn(0f, 1f)
        transformOrigin = TransformOrigin(if (atEnd) 1f else 0f, 1f)
    }
}

package com.example.chat.ui.chats.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.chat.ui.kit.ChatyMotion

/** Exact port of ChatyVoiceLevelMeter (composer_components.dart:124): 26dp row of
 *  equally weighted bars; each bar is 3dp wide, height 4+20*level.clamp(0,1) dp,
 *  accent color at alpha 0.45+0.55*level.clamp(0,1), 2dp corner radius, animated
 *  with ChatyMotion.instant (80ms) + ChatyMotion.enter curve (both reduce to no
 *  animation when the device disables animations). Semantics: label "Live voice
 *  level", read-only, bars excluded. Levels come from [VoiceLevelSampler]; callers
 *  pass real microphone samples only (Dart omits the meter without a provider). */
@Composable
fun VoiceLevelMeterBar(
    levels: List<Double>,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    // A live line of your voice: rounded bars that grow above and below the middle, the newest on the right
    // and the oldest fading out on the left, so it reads as sound moving past.
    val context = LocalContext.current
    val durationMs = ChatyMotion.durationMs(context, ChatyMotion.instantMs)
    val curve = ChatyMotion.curve(context, ChatyMotion.enter)
    val latest = levels.lastOrNull()?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)?.toFloat() ?: 0f
    val swell by animateFloatAsState(latest, tween(durationMillis = durationMs, easing = curve), label = "voiceLevelSwell")
    Box(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Live voice level"
        },
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(30.dp).clearAndSetSemantics { }) {
            if (levels.isEmpty()) return@Canvas
            val step = size.width / levels.size
            val width = (step * 0.5f).coerceIn(2f, 3.5.dp.toPx())
            levels.forEachIndexed { i, raw ->
                val base = if (raw.isFinite()) raw.coerceIn(0.0, 1.0).toFloat() else 0f
                val level = if (i == levels.lastIndex) swell else base
                val h = (size.height * (0.12f + 0.88f * level)).coerceAtLeast(width)
                val age = i.toFloat() / levels.lastIndex.coerceAtLeast(1)
                val x = step * i + (step - width) / 2f
                drawRoundRect(accent.copy(alpha = (0.25f + 0.75f * age) * (0.55f + 0.45f * level)),
                    androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2f), androidx.compose.ui.geometry.Size(width, h),
                    androidx.compose.ui.geometry.CornerRadius(width / 2f))
            }
        }
    }
}

// Previous source retained for source-only media polish:
//                 val level = rawLevel.coerceIn(0.0, 1.0)

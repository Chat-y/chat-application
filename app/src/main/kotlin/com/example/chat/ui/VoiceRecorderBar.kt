package com.example.chat.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.chats.detail.VoiceUiState
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.theme.LocalAppColors

/**
 * The voice recorder, rebuilt (owner, 2026-12-25). Two shapes of one bar:
 *  - While holding: a slim bar with a breathing red dot and the timer on the left, a "Slide to cancel" hint that
 *    drifts left, and a lock capsule floating up above the mic that bobs to show you can slide up to lock.
 *  - Once locked: a card with the live sound drawn as bars that scroll in from the right, the timer, and below it
 *    Delete, Pause or Resume, View once and a large Send.
 * The recording itself (start, lock, pause, cancel, send) is unchanged; only how it looks and moves is new.
 */
@Composable
fun VoiceRecordingCardPremium(
    state: VoiceUiState,
    levels: List<Double>,
    onDelete: () -> Unit,
    onPause: () -> Unit,
    onSend: () -> Boolean,
    viewOnce: Boolean = false,
    onToggleViewOnce: () -> Unit = {},
) {
    val colors = LocalAppColors.current
    val still = rememberChatyReduceMotion()
    var sendSnapshot by remember { mutableStateOf<Pair<Int, List<Double>>?>(null) }
    val sendRequested = sendSnapshot != null
    LaunchedEffect(state.busy) { if (!state.busy) sendSnapshot = null }
    val controlsEnabled = !state.busy && !sendRequested
    val shownSeconds = sendSnapshot?.first ?: state.seconds
    val shownLevels = sendSnapshot?.second ?: levels
    val elapsed = "%d:%02d".format(shownSeconds / 60, shownSeconds % 60)
    val motion = rememberInfiniteTransition(label = "recorder")
    val breathe by motion.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "recDot")
    val drift by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "recDrift")
    val red = colors.error
    val live = !state.paused && !state.interruptedForCall && !sendRequested && !state.busy

    AnimatedContent(targetState = state.locked, label = "recorderShape",
        transitionSpec = { (fadeIn(tween(180)) + scaleIn(spring(0.7f, 420f), initialScale = 0.92f)) togetherWith fadeOut(tween(120)) }) { locked ->
        if (!locked) {
            // Holding: bar plus floating lock capsule above the right edge, where the finger is.
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(end = 76.dp).height(56.dp).shadow(6.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp)).background(chatyTileColor()).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).graphicsLayer { alpha = if (still || !live) 1f else breathe }.background(red, CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(elapsed, color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.W600, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Recording, $elapsed" })
                    Spacer(Modifier.width(12.dp))
                    RecorderLiveWave(shownLevels, red, live, still, Modifier.weight(1f).height(26.dp))
                    Spacer(Modifier.width(12.dp))
                    val hint = if (state.busy) "Processing…" else "‹  Slide to cancel"
                    Text(hint, color = colors.foregroundSecondary, fontSize = 14.sp,
                        modifier = Modifier.graphicsLayer { translationX = if (still || state.busy) 0f else -10.dp.toPx() * kotlin.math.sin(drift * 2f * Math.PI.toFloat()) })
                    Spacer(Modifier.weight(0.3f))
                }
                // Lock capsule over the mic, bobbing upward.
                Column(Modifier.align(Alignment.BottomEnd).offset(x = (-14).dp, y = (-64).dp)
                    .graphicsLayer { translationY = if (still) 0f else -6.dp.toPx() * kotlin.math.abs(kotlin.math.sin(drift * Math.PI.toFloat())) }
                    .shadow(4.dp, CircleShape).clip(RoundedCornerShape(24.dp)).background(chatyTileColor()).padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    ChatyIcon(ChatyIconId.lock, size = 18.dp, semanticLabel = "Slide up to lock", color = colors.foregroundSecondary)
                    Spacer(Modifier.height(4.dp))
                    ChatyIcon(ChatyIconId.arrowUp, size = 14.dp, semanticLabel = null, color = colors.foregroundSecondary)
                }
            }
        } else {
            // Locked recorder, rebuilt again (owner, 2026-12-25): one bar that never changes into another screen. Pause
            // keeps you here with the wave held still and a mic button to carry on recording from that point; Send
            // keeps the wave on screen while it goes. Layout, left to right: Delete, a capsule with the live dot,
            // time and the wave, Pause or Resume, and Send. Previous: the stop button opened a separate review card.
            val accent = colors.primary
            val livePulse = if (still || !live) 1f else breathe
            Row(Modifier.fillMaxWidth().height(64.dp).shadow(10.dp, RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp))
                .background(chatyTileColor()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RecorderRound(ChatyIconId.deleteOutline, "Delete recording", red.copy(alpha = 0.12f), red, controlsEnabled, onDelete)
                Spacer(Modifier.width(8.dp))
                Row(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(colors.foreground.copy(alpha = 0.05f)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).graphicsLayer { alpha = livePulse; val g = if (live && !still) 0.85f + 0.3f * breathe else 1f; scaleX = g; scaleY = g }
                        .background(if (live) red else colors.foregroundSecondary, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(elapsed, color = colors.foreground, fontSize = 14.sp, fontWeight = FontWeight.W600, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite
                            contentDescription = when { sendRequested -> "Sending"; state.interruptedForCall -> "Paused for a call"; state.paused -> "Paused at $elapsed"; else -> "Recording, $elapsed" } })
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                        RecorderLiveWave(shownLevels, if (live) accent else colors.foregroundSecondary, live, still, Modifier.fillMaxWidth().height(30.dp))
                        if (state.paused || state.interruptedForCall || sendRequested) Text(
                            when { sendRequested -> "Sending…"; state.interruptedForCall -> "Paused for a call"; else -> "Paused" },
                            Modifier.clip(RoundedCornerShape(10.dp)).background(chatyTileColor().copy(alpha = 0.92f)).padding(horizontal = 8.dp, vertical = 2.dp),
                            color = colors.foregroundSecondary, fontSize = 11.sp, fontWeight = FontWeight.W600)
                    }
                }
                Spacer(Modifier.width(8.dp))
                // Pause and Resume in place (no review screen).
                RecorderRound(if (state.paused || state.interruptedForCall) ChatyIconId.microphone else ChatyIconId.pause,
                    if (state.paused || state.interruptedForCall) "Resume recording" else "Pause recording",
                    colors.foreground.copy(alpha = 0.08f), if (state.paused) red else colors.foreground, controlsEnabled, onPause)
                Spacer(Modifier.width(8.dp))
                val sendScale by animateFloatAsState(if (sendRequested) 0.86f else 1f, spring(0.5f, 500f), label = "recSend")
                Box(Modifier.size(48.dp).graphicsLayer { scaleX = sendScale; scaleY = sendScale }.clip(CircleShape)
                    .background(accent)
                    .clickable(enabled = controlsEnabled && !state.interruptedForCall, role = Role.Button) {
                        if (sendSnapshot == null) { val snap = state.seconds to levels.toList(); if (onSend()) sendSnapshot = snap }
                    }.semantics { contentDescription = if (sendRequested) "Sending recording" else "Send recording" },
                    contentAlignment = Alignment.Center) {
                    if (sendRequested) androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), color = colors.onPrimary, strokeWidth = 2.5.dp)
                    else ChatyIcon(ChatyIconId.send, size = 22.dp, semanticLabel = null, color = colors.onPrimary)
                }
            }
            /* Previous locked card: timer row with bars, a status line, and Delete, Pause, View once and Send below. */
        }
    }
}

@Composable
private fun RecorderRound(icon: ChatyIconId, label: String, fill: androidx.compose.ui.graphics.Color, tint: androidx.compose.ui.graphics.Color,
                          enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(fill).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        ChatyIcon(icon, size = 22.dp, semanticLabel = null, color = tint)
    }
}


/** Live sound as rounded bars across the full width: newest on the right, resting bars where nothing was heard yet. */
@Composable
private fun RecorderLiveWave(levels: List<Double>, color: androidx.compose.ui.graphics.Color, live: Boolean, still: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val barW = 3.dp.toPx()
        val gap = 2.5.dp.toPx()
        val step = barW + gap
        val bars = (size.width / step).toInt().coerceAtLeast(1)
        val recent = levels.takeLast(bars)
        for (i in 0 until bars) {
            val index = i - (bars - recent.size)
            val v = if (index >= 0) recent[index].toFloat().coerceIn(0f, 1f) else 0f
            val x = i * step + (size.width - bars * step + gap) / 2f
            val alpha = if (index >= 0) 0.55f + 0.45f * (i.toFloat() / bars) else 0.3f
            if (v < 0.08f) {
                // Quiet: a small dot, as in the reference.
                drawCircle(color.copy(alpha = alpha * 0.8f), barW * 0.45f, Offset(x + barW / 2f, size.height / 2f))
            } else {
                val h = (size.height * (0.18f + 0.82f * kotlin.math.sqrt(v))).coerceAtLeast(barW)
                drawRoundRect(color.copy(alpha = alpha), Offset(x, (size.height - h) / 2f), Size(barW, h), CornerRadius(barW / 2f))
            }
        }
    }
}

package com.example.chat.island.engine

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.chat.island.core.Blink
import com.example.chat.island.core.WeatherEffect
import kotlin.math.cos
import kotlin.math.sin

/**
 * Omni parity (batch 9, 2026-12-09): capsule decorations observed in the Omni
 * Island v1.5 capture (docs/dynamic-island-omni/OMNI_CAPTURE_OBSERVATIONS.md) -
 * the island face ("eyes") and the weather effects drawn over the capsule.
 * Independent Chaty renderers; behavior parity only, no Omni code or assets.
 * The time math lives in the JVM-tested core (Blink, WeatherEffect; see
 * IslandEffectsTest), these composables only draw it.
 */

/** Two eyes on the compact capsule that blink on the Blink cadence. */
@Composable
fun IslandFaceOverlay(modifier: Modifier = Modifier, tint: Color = Color(0xFFE8EAF2)) {
    val transition = rememberInfiniteTransition(label = "islandFace")
    val cycle by transition.animateFloat(
        initialValue = 0f,
        targetValue = Blink.PERIOD_MS.toFloat(),
        animationSpec = infiniteRepeatable(tween(Blink.PERIOD_MS.toInt(), easing = LinearEasing)),
        label = "blink",
    )
    val open = Blink.openFraction(cycle.toLong())
    Canvas(modifier) {
        val eyeR = size.height * 0.16f
        val cy = size.height / 2f
        val cx = size.width / 2f
        val dx = size.width * 0.12f
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * dx
            // The eyelid is the eye's vertical extent collapsing and reopening.
            drawOval(
                color = tint,
                topLeft = Offset(ex - eyeR, cy - eyeR * open),
                size = Size(eyeR * 2f, eyeR * 2f * open.coerceAtLeast(0.08f)),
            )
        }
    }
}

/** Weather effect drawn over the capsule. Deterministic pseudo-random particle
 *  layout (stable per frame from the loop index, no per-frame allocation of
 *  random state). Progress p cycles 0..1. */
@Composable
fun WeatherOverlay(effect: WeatherEffect, modifier: Modifier = Modifier) {
    if (effect == WeatherEffect.None) return
    val transition = rememberInfiniteTransition(label = "weatherFx")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "fall",
    )
    Canvas(modifier) {
        when (effect) {
            WeatherEffect.Rain -> {
                for (i in 0 until 14) {
                    val x = ((i * 37) % 100) / 100f * size.width
                    val speed = 0.7f + ((i * 13) % 10) / 25f
                    val y = ((p * speed + i * 0.618f) % 1f) * size.height
                    drawLine(
                        color = Color(0x8899C1FF),
                        start = Offset(x, y),
                        end = Offset(x - 2f, y + size.height * 0.08f),
                        strokeWidth = 2f,
                    )
                }
            }
            WeatherEffect.Snow -> {
                for (i in 0 until 12) {
                    val drift = sin((p * 2 * Math.PI + i).toFloat()) * size.width * 0.03f
                    val x = ((i * 53) % 100) / 100f * size.width + drift
                    val y = ((p * (0.5f + ((i * 7) % 10) / 30f) + i * 0.377f) % 1f) * size.height
                    drawCircle(color = Color(0xCCFFFFFF), radius = 2.5f, center = Offset(x, y))
                }
            }
            WeatherEffect.Lightning -> {
                // Two short flashes per cycle plus a zigzag bolt.
                if (p in 0.08f..0.14f || p in 0.18f..0.22f) {
                    drawRect(Color(0x33FFF6B0))
                }
                val bx = size.width * 0.5f
                var prev: Offset? = null
                for (point in listOf(0f to 0f, .05f to .3f, -.03f to .45f, .04f to .75f, -.02f to 1f)) {
                    val pt = Offset(bx + point.first * size.width, point.second * size.height)
                    prev?.let { drawLine(Color(0x99FFEB3B), it, pt, strokeWidth = 3f) }
                    prev = pt
                }
            }
            WeatherEffect.Sun -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.height * 0.2f
                drawCircle(color = Color(0x66FFD54F), radius = r, center = Offset(cx, cy))
                for (i in 0 until 8) {
                    val a = (p * 360f + i * 45f) * (Math.PI / 180f)
                    val inner = r * 1.3f
                    val outer = r * 1.8f
                    drawLine(
                        color = Color(0x66FFD54F),
                        start = Offset(cx + (inner * cos(a)).toFloat(), cy + (inner * sin(a)).toFloat()),
                        end = Offset(cx + (outer * cos(a)).toFloat(), cy + (outer * sin(a)).toFloat()),
                        strokeWidth = 2f,
                    )
                }
            }
            WeatherEffect.None -> Unit
        }
    }
}

/** Omni parity (batch 18, 2026-12-09): fan menu - quick actions fanned under
 *  the capsule (Omni drawer/fan menu). Independent Chaty renderer; actions
 *  route through IslandController. */
@Composable
fun IslandFanMenu(
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xF2090B10))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconButton(onClick = onExpand) {
            Icon(Icons.Rounded.UnfoldMore, contentDescription = "Expand", tint = Color(0xFFE8EAF2))
        }
        IconButton(onClick = onPlayPause) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play or pause", tint = Color(0xFFE8EAF2))
        }
        IconButton(onClick = onNext) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next track", tint = Color(0xFFE8EAF2))
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Color(0xFFE8EAF2))
        }
    }
}

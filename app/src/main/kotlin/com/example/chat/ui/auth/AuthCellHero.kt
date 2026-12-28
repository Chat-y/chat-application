package com.example.chat.ui.auth

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.theme.LocalAppColors
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Chaty's living-cell backdrop for the welcome and sign-in pages: soft cells in the theme's colours drift, touch and
 * join with a liquid neck, then part again, around the brand mark. Decorative only, so it is hidden from screen readers
 * and holds still when the phone asks for reduced motion.
 */
@Composable
fun AuthCellHero(modifier: Modifier = Modifier, markSize: Dp = 88.dp, showChatter: Boolean = true) {
    val colors = LocalAppColors.current
    val still = rememberChatyReduceMotion()
    val motion = rememberInfiniteTransition(label = "authCells")
    val t by motion.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "authCellPhase")
    val phase = if (still) 0.6f else t
    val primary = colors.primary
    val accent = colors.accent
    BoxWithConstraints(modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        // Redesign (owner, 2026-12-25: the drifting cells looked messy): a calm halo behind the root icon, a pulse
        // ring that ripples out from it every few seconds, and three small dots travelling a faint orbit.
        val markPx = with(androidx.compose.ui.platform.LocalDensity.current) { markSize.toPx() }
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val base = size.minDimension
            drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = 0.28f), primary.copy(alpha = 0.06f), Color.Transparent), c, base * 0.46f), base * 0.46f, c)
            // Orbit ring, travelling dots and pulse rings removed (owner, 2026-12-25); only the soft halo stays.
        }
        /* Previous drifting cells retained:
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val base = size.minDimension
            // Five cells on slow, different orbits; each pair close enough is joined by a neck, like cells dividing.
            data class Cell(val at: Offset, val r: Float, val color: Color)
            val cells = listOf(
                Cell(c, base * 0.20f, primary.copy(alpha = 0.20f)),
                Cell(c + Offset(cos(phase) * base * 0.30f, sin(phase * 2f) * base * 0.10f), base * 0.11f, accent.copy(alpha = 0.26f)),
                Cell(c + Offset(cos(phase + 2.1f) * base * 0.34f, sin(phase + 2.1f) * base * 0.22f), base * 0.08f, primary.copy(alpha = 0.30f)),
                Cell(c + Offset(cos(-phase + 4.2f) * base * 0.38f, sin(-phase * 1.5f + 4.2f) * base * 0.18f), base * 0.06f, accent.copy(alpha = 0.34f)),
                Cell(c + Offset(sin(phase * 0.7f) * base * 0.42f, cos(phase * 0.7f) * base * 0.26f), base * 0.045f, primary.copy(alpha = 0.40f)),
            )
            // Necks first, under the cells.
            for (i in cells.indices) for (j in i + 1 until cells.size) {
                val a = cells[i]; val b = cells[j]
                val d = hypot(b.at.x - a.at.x, b.at.y - a.at.y)
                val reach = (a.r + b.r) * 1.55f
                if (d < reach && d > 1f) {
                    val k = 1f - d / reach
                    val nx = (b.at.x - a.at.x) / d; val ny = (b.at.y - a.at.y) / d
                    val w = minOf(a.r, b.r) * (0.35f + 0.6f * k)
                    val px = -ny * w; val py = nx * w
                    val mid = Offset((a.at.x + b.at.x) / 2f, (a.at.y + b.at.y) / 2f)
                    val pinch = 1f - k * 0.5f
                    val path = Path().apply {
                        moveTo(a.at.x + px, a.at.y + py)
                        quadraticBezierTo(mid.x + px * pinch, mid.y + py * pinch, b.at.x + px, b.at.y + py)
                        lineTo(b.at.x - px, b.at.y - py)
                        quadraticBezierTo(mid.x - px * pinch, mid.y - py * pinch, a.at.x - px, a.at.y - py)
                        close()
                    }
                    drawPath(path, a.color.copy(alpha = a.color.alpha * k))
                }
            }
            cells.forEach { cell ->
                drawCircle(Brush.radialGradient(listOf(cell.color, cell.color.copy(alpha = cell.color.alpha * 0.55f)), cell.at, cell.r), cell.r, cell.at)
            }
        }
        */
        // The brand mark breathes gently in the main cell.
        val breathe = if (still) 1f else 1f + 0.03f * sin(phase * 3f)
        AuthBrandMark(markSize, Modifier.graphicsLayer { scaleX = breathe; scaleY = breathe })
        if (showChatter) {
            val w = maxWidth; val h = maxHeight
            // Two small message chips float beside the mark: a greeting and someone typing.
            val bob = if (still) 0f else sin(phase * 4f)
            Box(Modifier.align(Alignment.Center).offset(x = -(w * 0.26f), y = -(h * 0.22f) + (bob * 4f).dp)
                .clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)).background(colors.surface).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text("Hi there", color = colors.foreground, fontSize = com.example.chat.ui.core.components.auth.ChatyUiTokens.text13, fontWeight = FontWeight.W600)
            }
            Row(Modifier.align(Alignment.Center).offset(x = w * 0.27f, y = h * 0.24f - (bob * 4f).dp)
                .clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)).background(primary).padding(horizontal = 12.dp, vertical = 10.dp)) {
                repeat(3) { i ->
                    val lift = if (still) 0f else ((sin(phase * 12f - i * 0.9f) + 1f) / 2f)
                    Box(Modifier.padding(horizontal = 2.dp).offset(y = (-3f * lift).dp).size(6.dp)
                        .background(colors.onPrimary.copy(alpha = 0.55f + 0.45f * lift), CircleShape))
                }
            }
        }
    }
}

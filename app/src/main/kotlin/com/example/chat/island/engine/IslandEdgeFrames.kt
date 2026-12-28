package com.example.chat.island.engine

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.sin

/**
 * Animated coloured frames around the island (owner's island spec, 2026-12-25). A light runs round the edge of the
 * pill and the open card. Off by default. Drawn in the draw phase only, so the loop never recomposes anything.
 */
internal enum class IslandEdgeFrame(val label: String) {
    Off("Off"), Gradient("Gradient"), Rainbow("Rainbow"), Neon("Neon"), Fire("Fire"), Ice("Ice"),
    Ocean("Ocean"), Sunset("Sunset"), Gold("Gold"), Dashed("Dashed line");
    companion object { fun of(value: Int) = entries.getOrElse(value) { Off } }
}

private fun colorsOf(frame: IslandEdgeFrame): List<Color> = when (frame) {
    IslandEdgeFrame.Gradient -> listOf(Color(0xFFFF5FA2), Color(0xFF8E5CFF), Color(0xFFFF5FA2))
    IslandEdgeFrame.Rainbow -> listOf(Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF0A84FF), Color(0xFFAF52DE), Color(0xFFFF3B30))
    IslandEdgeFrame.Neon -> listOf(Color(0xFFFF2D95), Color(0xFF00E5FF), Color(0xFFFF2D95))
    IslandEdgeFrame.Fire -> listOf(Color(0xFFFF3D00), Color(0xFFFFB300), Color(0xFFFF6D00), Color(0xFFFF3D00))
    IslandEdgeFrame.Ice -> listOf(Color(0xFFBFEFFF), Color(0xFFFFFFFF), Color(0xFF7FD3FF), Color(0xFFBFEFFF))
    IslandEdgeFrame.Ocean -> listOf(Color(0xFF0A84FF), Color(0xFF30D5C8), Color(0xFF0A84FF))
    IslandEdgeFrame.Sunset -> listOf(Color(0xFFFF5F6D), Color(0xFFFFC371), Color(0xFFFF2D6F), Color(0xFFFF5F6D))
    IslandEdgeFrame.Gold -> listOf(Color(0xFFB8860B), Color(0xFFFFE08A), Color(0xFFD4AF37), Color(0xFFB8860B))
    IslandEdgeFrame.Dashed -> listOf(Color(0xFF0A84FF), Color(0xFFFF2D6F))
    IslandEdgeFrame.Off -> emptyList()
}

/** [t] runs 0 to 1 and repeats; [thickness] in pixels; [intensity] 0 to 1. */
internal fun DrawScope.drawIslandEdgeFrame(frame: IslandEdgeFrame, left: Float, top: Float, width: Float, height: Float,
                                           corner: Float, t: Float, thickness: Float, intensity: Float, alpha: Float) {
    if (frame == IslandEdgeFrame.Off || width <= 0f || height <= 0f || alpha <= 0.01f) return
    val colors = colorsOf(frame)
    val inset = thickness / 2f
    val topLeft = Offset(left + inset, top + inset)
    val size = Size(width - thickness, height - thickness)
    val radius = CornerRadius((corner - inset).coerceAtLeast(0f))
    val center = Offset(left + width / 2f, top + height / 2f)
    val a = (alpha * intensity).coerceIn(0f, 1f)
    if (frame == IslandEdgeFrame.Dashed) {
        val dash = thickness * 5f
        val effect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), -t * dash * 4f)
        drawRoundRect(colors[0].copy(alpha = a), topLeft, size, radius, style = Stroke(thickness, cap = StrokeCap.Round, pathEffect = effect))
        drawRoundRect(colors[1].copy(alpha = a), topLeft, size, radius,
            style = Stroke(thickness, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), -t * dash * 4f + dash)))
        return
    }
    // Rotate the colour stops round the centre so the light travels along the edge.
    val n = colors.size - 1
    val stops = (0..n).map { i -> (((i.toFloat() / n) + t) % 1f) to colors[i] }.sortedBy { it.first }
    val withEnds = buildList {
        add(0f to stops.last().second)
        addAll(stops)
        add(1f to stops.first().second)
    }.distinctBy { it.first }
    val brush = Brush.sweepGradient(*withEnds.toTypedArray(), center = center)
    val breathe = if (frame == IslandEdgeFrame.Neon || frame == IslandEdgeFrame.Fire) 0.7f + 0.3f * sin(t * 2f * PI.toFloat() * (if (frame == IslandEdgeFrame.Fire) 6f else 2f)) else 1f
    // A soft glow under a crisp line.
    drawRoundRect(brush, topLeft, size, radius, alpha = a * 0.35f * breathe, style = Stroke(thickness * 3f))
    drawRoundRect(brush, topLeft, size, radius, alpha = a * breathe, style = Stroke(thickness))
}

package com.example.chat.ui.kit

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * A festival drawn as a scene that loops without a seam (owner, 2026-12-25: "continuous animation when expanded,
 * no emoji spam"). Every scene is drawn by hand on a canvas from the festival's own colours: kites on strings for
 * Sankranti, snow and twinkling lights for Christmas, flickering diyas for Diwali, colour clouds for Holi, swinging
 * lanterns and a crescent for Ramadan and Eid, bursting fireworks for the new year. It holds still with reduced
 * motion. The phase runs on one 12-second loop, and each element uses whole turns of it, so the loop has no jump.
 */
@Composable
fun ChatyFestivalScene(festival: ChatyFestivals.Festival, modifier: Modifier = Modifier, intensity: Float = 1f) {
    val still = rememberChatyReduceMotion()
    val loop = rememberInfiniteTransition(label = "festivalScene")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "festivalSceneT")
    Canvas(modifier) {
        val phase = if (still) 0.3f else t
        when (festival.particles) {
            ChatyFestivals.Particles.Kites -> kites(phase, festival.colors, intensity)
            ChatyFestivals.Particles.Snow -> christmas(phase, festival.colors, intensity)
            ChatyFestivals.Particles.Diyas -> diyas(phase, festival.colors, intensity)
            ChatyFestivals.Particles.Colors -> colourClouds(phase, festival.colors, intensity)
            ChatyFestivals.Particles.Lanterns -> lanterns(phase, festival.colors, intensity)
            ChatyFestivals.Particles.Fireworks -> fireworks(phase, festival.colors, intensity)
            ChatyFestivals.Particles.Stars -> stars(phase, festival.colors, intensity)
            ChatyFestivals.Particles.Candles -> candles(phase, festival.colors, intensity)
            ChatyFestivals.Particles.Hearts -> hearts(phase, festival.colors, intensity)
            else -> petals(phase, festival.colors, intensity)
        }
    }
}

private fun wave(phase: Float, turns: Int, offset: Float = 0f) = sin((phase * turns + offset) * 2f * PI.toFloat())

private fun DrawScope.kites(p: Float, colors: List<Color>, k: Float) {
    val n = (3 * k).toInt().coerceAtLeast(2)
    for (i in 0 until n) {
        val baseX = size.width * (0.18f + 0.64f * i / (n - 1).coerceAtLeast(1))
        val baseY = size.height * (0.30f + 0.12f * (i % 2))
        val x = baseX + size.width * 0.04f * wave(p, 1, i * 0.37f)
        val y = baseY + size.height * 0.05f * wave(p, 2, i * 0.21f)
        val tilt = 14f * wave(p, 2, i * 0.5f)
        val s = size.minDimension * (0.11f + 0.02f * (i % 2))
        // The string, curving down to the bottom edge.
        val str = Path().apply {
            moveTo(x, y + s * 0.9f)
            cubicTo(x - s * 0.6f, y + s * 2.2f, baseX + s * 0.8f, size.height * 0.85f, baseX - s * 0.3f + s * wave(p, 1, i.toFloat()), size.height * 1.05f)
        }
        drawPath(str, Color.White.copy(alpha = 0.35f), style = Stroke(1.dp(this)))
        rotate(tilt, Offset(x, y)) {
            val c = colors[i % colors.size]; val c2 = colors[(i + 1) % colors.size]
            val diamond = Path().apply { moveTo(x, y - s); lineTo(x + s * 0.72f, y); lineTo(x, y + s * 0.9f); lineTo(x - s * 0.72f, y); close() }
            drawPath(diamond, Brush.linearGradient(listOf(c, c2), Offset(x - s, y - s), Offset(x + s, y + s)))
            drawLine(Color.White.copy(alpha = 0.55f), Offset(x, y - s), Offset(x, y + s * 0.9f), 1.2f.dp(this))
            drawLine(Color.White.copy(alpha = 0.55f), Offset(x - s * 0.72f, y), Offset(x + s * 0.72f, y), 1.2f.dp(this))
            // A ribbon tail that waves.
            for (j in 1..4) {
                val ty = y + s * 0.9f + j * s * 0.32f
                val tx = x + s * 0.18f * wave(p, 3, j * 0.25f + i)
                drawCircle(colors[(i + j) % colors.size].copy(alpha = 0.9f), s * 0.09f, Offset(tx, ty))
            }
        }
    }
}

private fun DrawScope.christmas(p: Float, colors: List<Color>, k: Float) {
    // Snow drifting down, each flake on its own lane and sway.
    val flakes = (34 * k).toInt()
    for (i in 0 until flakes) {
        val lane = (i * 0.618034f) % 1f
        val speed = 1 + i % 2
        val y = ((p * speed + lane * 1.7f) % 1f) * size.height
        val x = size.width * lane + size.width * 0.02f * wave(p, 2, i * 0.13f)
        drawCircle(Color.White.copy(alpha = 0.35f + 0.45f * ((i % 5) / 4f)), (1.2f + (i % 3)) * density / 1.4f, Offset(x, y))
    }
    // A string of lights hanging across the top, each bulb twinkling in turn.
    val bulbs = 11
    val sag = size.height * 0.12f
    val path = Path().apply { moveTo(0f, size.height * 0.06f); quadraticBezierTo(size.width / 2f, size.height * 0.06f + sag * 2f, size.width, size.height * 0.06f) }
    drawPath(path, Color.White.copy(alpha = 0.25f), style = Stroke(1.dp(this)))
    for (b in 0 until bulbs) {
        val f = (b + 0.5f) / bulbs
        val bx = size.width * f
        val by = size.height * 0.06f + sag * 2f * 2f * f * (1f - f)
        val glow = 0.45f + 0.55f * ((wave(p, 3, b * 0.17f) + 1f) / 2f)
        val c = listOf(Color(0xFFFF5252), Color(0xFFFFD740), Color(0xFF69F0AE), Color(0xFF40C4FF))[b % 4]
        drawCircle(c.copy(alpha = 0.25f * glow), 7.dp(this), Offset(bx, by + 4.dp(this)))
        drawCircle(c.copy(alpha = glow), 2.6f.dp(this), Offset(bx, by + 4.dp(this)))
    }
}

private fun DrawScope.diyas(p: Float, colors: List<Color>, k: Float) {
    val n = (5 * k).toInt().coerceAtLeast(3)
    for (i in 0 until n) {
        val cx = size.width * (i + 0.5f) / n
        val cy = size.height * 0.82f
        val w = size.minDimension * 0.15f
        // The clay lamp.
        val lamp = Path().apply {
            moveTo(cx - w, cy); quadraticBezierTo(cx, cy + w * 0.9f, cx + w, cy); lineTo(cx + w * 1.15f, cy - w * 0.1f)
            lineTo(cx - w * 1.15f, cy - w * 0.1f); close()
        }
        drawPath(lamp, Brush.verticalGradient(listOf(Color(0xFFD84315), Color(0xFF6D2A0C)), cy - w * 0.1f, cy + w))
        // The flame, flickering at its own pace.
        val flick = 1f + 0.12f * wave(p, 7 + i, i * 0.3f)
        val fx = cx + w * 0.06f * wave(p, 5, i * 0.7f)
        val fh = w * 1.15f * flick
        drawCircle(Color(0xFFFFB300).copy(alpha = 0.18f), fh * 1.4f, Offset(fx, cy - w * 0.1f - fh * 0.5f))
        val flame = Path().apply {
            moveTo(fx, cy - w * 0.1f - fh)
            cubicTo(fx + w * 0.42f, cy - w * 0.1f - fh * 0.45f, fx + w * 0.3f, cy - w * 0.1f, fx, cy - w * 0.1f)
            cubicTo(fx - w * 0.3f, cy - w * 0.1f, fx - w * 0.42f, cy - w * 0.1f - fh * 0.45f, fx, cy - w * 0.1f - fh)
        }
        drawPath(flame, Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFF9800)), cy - w * 0.1f - fh, cy - w * 0.1f))
    }
    // Sparks rising.
    for (i in 0 until (16 * k).toInt()) {
        val lane = (i * 0.618034f) % 1f
        val y = size.height * (0.75f - ((p * (1 + i % 2) + lane) % 1f) * 0.75f)
        drawCircle(colors[i % colors.size].copy(alpha = 0.7f * (y / size.height)), 1.4f.dp(this), Offset(size.width * lane, y))
    }
}

private fun DrawScope.colourClouds(p: Float, colors: List<Color>, k: Float) {
    val n = (6 * k).toInt().coerceAtLeast(4)
    for (i in 0 until n) {
        val life = (p * 2f + i / n.toFloat()) % 1f
        val cx = size.width * ((i * 0.37f + 0.12f) % 1f)
        val cy = size.height * (0.25f + 0.5f * ((i * 0.61f) % 1f))
        val r = size.minDimension * (0.12f + 0.38f * life)
        drawCircle(Brush.radialGradient(listOf(colors[i % colors.size].copy(alpha = 0.55f * (1f - life)), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
    }
    for (i in 0 until (26 * k).toInt()) {
        val lane = (i * 0.618034f) % 1f
        val y = ((p * 2 + lane) % 1f) * size.height
        drawCircle(colors[i % colors.size].copy(alpha = 0.85f), 1.6f.dp(this), Offset(size.width * ((lane + 0.03f * wave(p, 2, i.toFloat())) % 1f), y))
    }
}

private fun DrawScope.lanterns(p: Float, colors: List<Color>, k: Float) {
    // A crescent with a star.
    val mx = size.width * 0.8f; val my = size.height * 0.28f; val mr = size.minDimension * 0.16f
    drawCircle(Color(0xFFFFE082), mr, Offset(mx, my))
    drawCircle(Color(0xFF0B1020).copy(alpha = 0.92f), mr * 0.86f, Offset(mx + mr * 0.38f, my - mr * 0.18f))
    star(Offset(mx - mr * 1.5f, my - mr * 0.4f), mr * 0.28f * (0.85f + 0.15f * wave(p, 4)), Color(0xFFFFF8E1))
    // Lanterns swinging on their cords.
    val n = (3 * k).toInt().coerceAtLeast(2)
    for (i in 0 until n) {
        val ax = size.width * (0.14f + 0.22f * i); val ay = 0f
        val len = size.height * (0.32f + 0.12f * (i % 2))
        val swing = 8f * wave(p, 2, i * 0.33f)
        rotate(swing, Offset(ax, ay)) {
            drawLine(Color.White.copy(alpha = 0.4f), Offset(ax, ay), Offset(ax, len), 1.dp(this))
            val w = size.minDimension * 0.08f; val h = w * 1.6f
            val body = Rect(ax - w, len, ax + w, len + h)
            drawRoundRect(colors[i % colors.size], body.topLeft, body.size, androidx.compose.ui.geometry.CornerRadius(w * 0.6f))
            drawCircle(Color(0xFFFFF59D).copy(alpha = 0.55f + 0.35f * ((wave(p, 6, i.toFloat()) + 1f) / 2f)), w * 0.45f, body.center)
            drawLine(Color(0xFF5D4037), Offset(ax - w * 0.6f, len), Offset(ax + w * 0.6f, len), 2.dp(this))
        }
    }
    stars(p, listOf(Color.White), 0.6f * k)
}

private fun DrawScope.fireworks(p: Float, colors: List<Color>, k: Float) {
    val bursts = (4 * k).toInt().coerceAtLeast(3)
    for (b in 0 until bursts) {
        val life = (p * 3f + b / bursts.toFloat()) % 1f
        val cx = size.width * (0.2f + 0.6f * ((b * 0.53f) % 1f)); val cy = size.height * (0.25f + 0.3f * ((b * 0.31f) % 1f))
        val c = colors[b % colors.size]
        if (life < 0.25f) {
            // Rising trail.
            val y = size.height - (size.height - cy) * (life / 0.25f)
            drawLine(c.copy(alpha = 0.8f), Offset(cx, y + 10.dp(this)), Offset(cx, y), 2.dp(this), StrokeCap.Round)
        } else {
            val q = (life - 0.25f) / 0.75f
            val r = size.minDimension * 0.28f * (1f - (1f - q) * (1f - q))
            for (s in 0 until 14) {
                val a = s / 14f * 2f * PI.toFloat()
                val end = Offset(cx + r * cos(a), cy + r * sin(a) + q * q * 18.dp(this))
                drawLine(c.copy(alpha = (1f - q) * 0.9f), Offset(cx + r * 0.7f * cos(a), cy + r * 0.7f * sin(a) + q * q * 14.dp(this)), end, 1.6f.dp(this), StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.stars(p: Float, colors: List<Color>, k: Float) {
    for (i in 0 until (22 * k).toInt()) {
        val x = size.width * ((i * 0.618034f) % 1f); val y = size.height * ((i * 0.3819f) % 1f)
        val tw = (wave(p, 3 + i % 3, i * 0.21f) + 1f) / 2f
        drawCircle(colors[i % colors.size].copy(alpha = 0.25f + 0.65f * tw), (0.8f + 1.4f * tw).dp(this), Offset(x, y))
    }
}

private fun DrawScope.candles(p: Float, colors: List<Color>, k: Float) {
    val n = (5 * k).toInt().coerceAtLeast(3)
    for (i in 0 until n) {
        val cx = size.width * (i + 0.5f) / n; val base = size.height * 0.9f
        val h = size.height * (0.22f + 0.08f * (i % 3)); val w = size.minDimension * 0.05f
        drawRoundRect(Color(0xFFFFF8E1), Offset(cx - w, base - h), Size(w * 2, h), androidx.compose.ui.geometry.CornerRadius(w * 0.4f))
        val fh = w * 2.4f * (1f + 0.1f * wave(p, 8 + i, i * 0.4f))
        drawCircle(Color(0xFFFFCA28).copy(alpha = 0.2f), fh * 1.3f, Offset(cx, base - h - fh * 0.5f))
        drawOval(Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFF9800))), Offset(cx - w * 0.6f, base - h - fh), Size(w * 1.2f, fh))
    }
}

private fun DrawScope.hearts(p: Float, colors: List<Color>, k: Float) {
    for (i in 0 until (12 * k).toInt()) {
        val lane = (i * 0.618034f) % 1f
        val y = size.height * (1.05f - ((p * (1 + i % 2) + lane) % 1f) * 1.1f)
        val x = size.width * lane + 10.dp(this) * wave(p, 2, i.toFloat())
        val s = (6 + 4 * (i % 3)).dp(this)
        val c = colors[i % colors.size].copy(alpha = 0.8f)
        val heart = Path().apply {
            moveTo(x, y + s * 0.35f)
            cubicTo(x - s, y - s * 0.3f, x - s * 0.4f, y - s, x, y - s * 0.45f)
            cubicTo(x + s * 0.4f, y - s, x + s, y - s * 0.3f, x, y + s * 0.35f)
        }
        drawPath(heart, c)
    }
}

private fun DrawScope.petals(p: Float, colors: List<Color>, k: Float) {
    for (i in 0 until (20 * k).toInt()) {
        val lane = (i * 0.618034f) % 1f
        val y = ((p * (1 + i % 2) + lane * 1.3f) % 1f) * size.height
        val x = size.width * lane + size.width * 0.05f * wave(p, 2, i * 0.27f)
        val s = (4 + 2 * (i % 3)).dp(this)
        rotate(p * 360f * (1 + i % 3) + i * 40f, Offset(x, y)) {
            drawOval(colors[i % colors.size].copy(alpha = 0.85f), Offset(x - s, y - s * 0.45f), Size(s * 2f, s * 0.9f))
        }
    }
}

private fun DrawScope.star(c: Offset, r: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
        val rr = if (i % 2 == 0) r else r * 0.45f
        val pt = Offset(c.x + rr * cos(a), c.y + rr * sin(a))
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close(); drawPath(path, color)
}

private fun Float.dp(scope: DrawScope) = this * scope.density
private fun Int.dp(scope: DrawScope) = this * scope.density

/**
 * The festival as a small drawn mark for the closed island, next to the time (a kite for Sankranti, a tree for
 * Christmas, a diya for Diwali, a crescent for Eid and Ramadan), instead of an emoji.
 */
@Composable
fun ChatyFestivalMark(festival: ChatyFestivals.Festival, modifier: Modifier = Modifier) {
    val still = rememberChatyReduceMotion()
    val loop = rememberInfiniteTransition(label = "festivalMark")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "festivalMarkT")
    Canvas(modifier) {
        val ph = if (still) 0f else t
        val c = center; val s = size.minDimension / 2f
        val col = festival.colors
        when (festival.particles) {
            ChatyFestivals.Particles.Kites -> rotate(10f * wave(ph, 1), c) {
                val d = Path().apply { moveTo(c.x, c.y - s); lineTo(c.x + s * 0.7f, c.y); lineTo(c.x, c.y + s * 0.85f); lineTo(c.x - s * 0.7f, c.y); close() }
                drawPath(d, Brush.linearGradient(listOf(col[0], col[1 % col.size])))
                drawLine(Color.White.copy(alpha = 0.7f), Offset(c.x, c.y - s), Offset(c.x, c.y + s * 0.85f), s * 0.08f)
            }
            ChatyFestivals.Particles.Snow -> {
                val tree = Path().apply { moveTo(c.x, c.y - s); lineTo(c.x + s * 0.75f, c.y + s * 0.6f); lineTo(c.x - s * 0.75f, c.y + s * 0.6f); close() }
                drawPath(tree, Color(0xFF43A047))
                drawRect(Color(0xFF6D4C41), Offset(c.x - s * 0.12f, c.y + s * 0.6f), Size(s * 0.24f, s * 0.35f))
                star(Offset(c.x, c.y - s), s * 0.28f, Color(0xFFFFD740))
                drawCircle(Color(0xFFFF5252).copy(alpha = 0.6f + 0.4f * wave(ph, 1)), s * 0.1f, Offset(c.x - s * 0.2f, c.y + s * 0.15f))
                drawCircle(Color(0xFF40C4FF).copy(alpha = 0.6f - 0.4f * wave(ph, 1)), s * 0.1f, Offset(c.x + s * 0.25f, c.y + s * 0.35f))
            }
            ChatyFestivals.Particles.Diyas, ChatyFestivals.Particles.Candles -> {
                drawArc(Color(0xFFD84315), 0f, 180f, true, Offset(c.x - s * 0.8f, c.y - s * 0.1f), Size(s * 1.6f, s * 1.0f))
                val fh = s * 0.8f * (1f + 0.1f * wave(ph, 3))
                drawOval(Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFF9800))), Offset(c.x - s * 0.22f, c.y - s * 0.1f - fh), Size(s * 0.44f, fh))
            }
            ChatyFestivals.Particles.Lanterns, ChatyFestivals.Particles.Stars -> {
                drawCircle(Color(0xFFFFE082), s * 0.85f, c)
                drawCircle(Color(0xFF101418), s * 0.72f, Offset(c.x + s * 0.35f, c.y - s * 0.15f))
            }
            ChatyFestivals.Particles.Fireworks -> for (i in 0 until 8) {
                val a = i / 8f * 2f * PI.toFloat(); val r = s * (0.5f + 0.4f * abs(wave(ph, 1)))
                drawLine(col[i % col.size], Offset(c.x + r * 0.4f * cos(a), c.y + r * 0.4f * sin(a)), Offset(c.x + r * cos(a), c.y + r * sin(a)), s * 0.14f, StrokeCap.Round)
            }
            else -> for (i in 0 until 5) {
                val a = i / 5f * 2f * PI.toFloat() + ph * 2f * PI.toFloat() / 5f
                drawCircle(col[i % col.size], s * 0.32f, Offset(c.x + s * 0.5f * cos(a), c.y + s * 0.5f * sin(a)))
            }
        }
    }
}

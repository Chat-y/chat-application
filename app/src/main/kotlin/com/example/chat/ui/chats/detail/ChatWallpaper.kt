package com.example.chat.ui.chats.detail

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.ui.theme.ChatyAsyncImage
import java.io.File
import kotlin.math.floor
import kotlin.math.sin

/** Exact port of lib/ui/core/widgets/chat_wallpaper.dart. Rendered behind the
 *  message list; every branch maps to a real visual driven by persisted
 *  settings:
 *  - Solid       flat tint blended from the active theme surfaces.
 *  - Gradient    three-stop diagonal gradient from theme surfaces.
 *  - Pattern     deterministic vector pattern chosen by [patternId]
 *                ('subtle_dots' Doodles, 'geometric' Waves, 'gradient_mesh'
 *                Aurora, 'constellation' Night sky; 'none' = plain).
 *  - Image       the user-picked picture stored at [imagePath]; falls back to
 *                the gradient when the file is missing or unreadable.
 *  - ProfileBlur soft blurred color fields derived from the contact's avatar
 *                color. */
@Composable
fun ChatWallpaper(
    theme: ThemeConfig,
    wallpaperType: String,
    patternId: String = "subtle_dots",
    profileColorHex: String? = null,
    imagePath: String? = null,
    profilePicWallpaper: Boolean = false,
    avatarUrl: String? = null,
    modifier: Modifier = Modifier,
) {
    val gradientColors = listOf(
        Color(theme.surfaceColor),
        Color(theme.backgroundColor),
        lerpColor(theme.backgroundColor, theme.cardColor, 0.6f),
    )
    val gradientBox: @Composable () -> Unit = {
        // Dart: LinearGradient(topLeft -> bottomRight, stops 0 / 0.55 / 1).
        Box(
            modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.linearGradient(
                        0f to gradientColors[0],
                        0.55f to gradientColors[1],
                        1f to gradientColors[2],
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                )
            },
        )
    }

    if (profilePicWallpaper && !avatarUrl.isNullOrEmpty()) {
        if (avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://")) {
            ChatyAsyncImage(
                url = avatarUrl,
                contentDescription = null,
                modifier = modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                error = gradientBox,
            )
            return
        }
        val fileBitmap = remember(avatarUrl) {
            if (File(avatarUrl).exists()) {
                BitmapFactory.decodeFile(avatarUrl)?.asImageBitmap()
            } else {
                null
            }
        }
        if (fileBitmap != null) {
            Image(
                bitmap = fileBitmap,
                contentDescription = null,
                modifier = modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            return
        }
    }

    when (wallpaperType) {
        "Solid" -> Box(
            modifier
                .fillMaxSize()
                .background(lerpColor(theme.backgroundColor, theme.surfaceColor, 0.5f)),
        )
        "Gradient" -> gradientBox()
        "Image" -> {
            val bitmap = remember(imagePath) {
                val path = imagePath
                if (!path.isNullOrEmpty() && File(path).exists()) {
                    BitmapFactory.decodeFile(path)?.asImageBitmap()
                } else {
                    null
                }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                // Nothing picked yet, or the file vanished: honest fallback.
                gradientBox()
            }
        }
        "ProfileBlur" -> {
            val profile = parseWallpaperHex(profileColorHex) ?: Color(theme.accentColor)
            Box(
                modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(Color(theme.backgroundColor))
                        profileGlow(Offset(size.width * 0.5f, size.height * 0.22f),
                            size.width * 0.42f, profile)
                        profileGlow(Offset(size.width * 0.12f, size.height * 0.78f),
                            size.width * 0.30f,
                            lerpColorLong(profile, theme.accentColor, 0.5f))
                        profileGlow(Offset(size.width * 0.88f, size.height * 0.62f),
                            size.width * 0.26f,
                            lerpColorLong(profile, theme.surfaceColor, 0.55f))
                    },
            )
        }
        "Pattern" -> {
            if (patternId == "none") {
                Box(modifier.fillMaxSize().background(Color(theme.backgroundColor)))
            } else {
                Box(
                    modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawWallpaperPattern(
                                patternId = patternId,
                                ink = Color(theme.primaryTextColor),
                                accent = Color(theme.accentColor),
                                success = Color(theme.successColor),
                                bubble = Color(theme.incomingBubbleColor),
                            )
                        },
                )
            }
        }
        else -> {
            if (patternId == "none") {
                Box(modifier.fillMaxSize().background(Color(theme.backgroundColor)))
            } else {
                Box(
                    modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawWallpaperPattern(
                                patternId = patternId,
                                ink = Color(theme.primaryTextColor),
                                accent = Color(theme.accentColor),
                                success = Color(theme.successColor),
                                bubble = Color(theme.incomingBubbleColor),
                            )
                        },
                )
            }
        }
    }
}

private fun parseWallpaperHex(hex: String?): Color? {
    if (hex.isNullOrEmpty()) return null
    val value = hex.removePrefix("0x").removePrefix("0X").removePrefix("#").toLongOrNull(16)
        ?: return null
    return if (hex.removePrefix("0x").removePrefix("0X").removePrefix("#").length <= 6) {
        Color(0xFF000000L or value)
    } else {
        Color(value)
    }
}

/** Dart Color.lerp over ARGB longs. */
private fun lerpColor(a: Long, b: Long, t: Float): Color = lerpColorLong(Color(a), b, t)

private fun lerpColorLong(a: Color, b: Long, t: Float): Color {
    val bc = Color(b)
    return Color(
        red = a.red + (bc.red - a.red) * t,
        green = a.green + (bc.green - a.green) * t,
        blue = a.blue + (bc.blue - a.blue) * t,
        alpha = a.alpha + (bc.alpha - a.alpha) * t,
    )
}

/** Dart _ProfileGlowPainter glow(): alpha 0.30, BlurStyle.normal sigma 60.
 *  Blur goes through the framework paint (Compose Paint has no maskFilter). */
private fun DrawScope.profileGlow(center: Offset, radius: Float, color: Color) {
    drawIntoCanvas { canvas ->
        val frameworkPaint = android.graphics.Paint().apply {
            this.color = color.copy(alpha = 0.30f).toArgb()
            maskFilter = android.graphics.BlurMaskFilter(
                60f,
                android.graphics.BlurMaskFilter.Blur.NORMAL,
            )
        }
        canvas.nativeCanvas.drawCircle(center.x, center.y, radius, frameworkPaint)
    }
}

/** Deterministic hash in [0, 1) so the constellation layout never flickers. */
private fun hash2(x: Int, y: Int): Float {
    val value = sin(x * 127.1 + y * 311.7) * 43758.5453
    return (value - floor(value)).toFloat()
}

/** Dart _WallpaperPatternPainter. */
private fun DrawScope.drawWallpaperPattern(
    patternId: String,
    ink: Color,
    accent: Color,
    success: Color,
    bubble: Color,
) {
    // Owner, 2026-12-25: the patterns were replaced with new ones, Telegram style. Saved IDs stay the same:
    // subtle_dots = Doodles, geometric = Waves, gradient_mesh = Aurora, constellation = Night sky.
    when (patternId) {
        "subtle_dots" -> {
            drawRect(Brush.linearGradient(listOf(accent.copy(alpha = 0.10f), bubble.copy(alpha = 0.14f), success.copy(alpha = 0.07f)),
                Offset.Zero, Offset(size.width, size.height)))
            val line = ink.copy(alpha = 0.075f)
            val cell = 86f
            var cy = 0
            while (cy * cell < size.height + cell) {
                var cx = 0
                while (cx * cell < size.width + cell) {
                    val h = hash2(cx, cy)
                    val c = Offset((cx + 0.2f + hash2(cy, cx) * 0.6f) * cell - (cy % 2) * cell * 0.5f,
                        (cy + 0.2f + hash2(cx + 31, cy) * 0.6f) * cell)
                    rotate((h - 0.5f) * 70f, c) { drawDoodle((h * 8).toInt(), c, 15f + hash2(cx * 3, cy * 5) * 7f, line) }
                    cx++
                }
                cy++
            }
        }
        "geometric" -> {
            drawRect(Brush.verticalGradient(listOf(bubble.copy(alpha = 0.10f), accent.copy(alpha = 0.10f))))
            val bands = 7
            for (b in 0 until bands) {
                val baseY = size.height * (b + 1) / (bands + 1)
                val amp = 26f + b * 4f
                val path = androidx.compose.ui.graphics.Path()
                path.moveTo(0f, size.height)
                var x = 0f
                while (x <= size.width + 8f) {
                    path.lineTo(x, baseY + kotlin.math.sin((x / size.width) * 6.283f * 1.3f + b * 0.9f).toFloat() * amp)
                    x += 8f
                }
                path.lineTo(size.width, size.height); path.close()
                drawPath(path, (if (b % 2 == 0) accent else bubble).copy(alpha = 0.035f))
            }
        }
        "gradient_mesh" -> {
            val rect = Rect(Offset.Zero, size)
            fun blob(center: Offset, radius: Float, color: Color, alpha: Float) {
                val paint = Paint().apply {
                    shader = RadialGradientShader(colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), center = center, radius = radius)
                }
                drawIntoCanvas { canvas -> canvas.drawRect(rect.left, rect.top, rect.right, rect.bottom, paint) }
            }
            blob(Offset(size.width * 0.1f, size.height * 0.05f), size.maxDimension * 0.55f, accent, 0.22f)
            blob(Offset(size.width * 0.95f, size.height * 0.3f), size.maxDimension * 0.5f, bubble, 0.30f)
            blob(Offset(size.width * 0.2f, size.height * 0.65f), size.maxDimension * 0.45f, success, 0.14f)
            blob(Offset(size.width * 0.85f, size.height * 0.98f), size.maxDimension * 0.5f, accent, 0.18f)
        }
        "constellation" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF0E1A2B).copy(alpha = 0.55f), Color(0xFF241B3A).copy(alpha = 0.45f))))
            val cell = 54f
            var cy = 0
            while (cy * cell < size.height) {
                var cx = 0
                while (cx * cell < size.width) {
                    val h = hash2(cx * 7, cy * 13)
                    val p = Offset((cx + hash2(cx, cy)) * cell, (cy + hash2(cy, cx)) * cell)
                    if (h > 0.93f) {
                        val r = 5f
                        drawLine(Color.White.copy(alpha = 0.55f), p - Offset(r, 0f), p + Offset(r, 0f), 1.4f)
                        drawLine(Color.White.copy(alpha = 0.55f), p - Offset(0f, r), p + Offset(0f, r), 1.4f)
                        drawCircle(Color.White.copy(alpha = 0.8f), 1.6f, p)
                    } else {
                        drawCircle(Color.White.copy(alpha = 0.18f + h * 0.35f), 0.7f + h * 1.3f, p)
                    }
                    cx++
                }
                cy++
            }
        }
        else -> Unit
    }
}


/** Small line drawings for the Doodles pattern: bubble, heart, star, plane, note, smile, moon, spark. */
private fun DrawScope.drawDoodle(kind: Int, c: Offset, r: Float, color: Color) {
    val st = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round,
        join = androidx.compose.ui.graphics.StrokeJoin.Round)
    val p = androidx.compose.ui.graphics.Path()
    when (kind) {
        0 -> { // chat bubble
            drawRoundRect(color, Offset(c.x - r, c.y - r * 0.7f), androidx.compose.ui.geometry.Size(r * 2, r * 1.4f),
                androidx.compose.ui.geometry.CornerRadius(r * 0.5f), style = st)
            p.moveTo(c.x - r * 0.4f, c.y + r * 0.7f); p.lineTo(c.x - r * 0.7f, c.y + r * 1.1f); p.lineTo(c.x - r * 0.05f, c.y + r * 0.7f)
            drawPath(p, color, style = st)
        }
        1 -> { // heart
            p.moveTo(c.x, c.y + r * 0.8f)
            p.cubicTo(c.x - r * 1.4f, c.y - r * 0.1f, c.x - r * 0.6f, c.y - r * 1.1f, c.x, c.y - r * 0.35f)
            p.cubicTo(c.x + r * 0.6f, c.y - r * 1.1f, c.x + r * 1.4f, c.y - r * 0.1f, c.x, c.y + r * 0.8f)
            drawPath(p, color, style = st)
        }
        2 -> { // star
            for (k in 0 until 10) {
                val a = Math.toRadians(-90.0 + k * 36.0)
                val rr = if (k % 2 == 0) r else r * 0.45f
                val x = c.x + (kotlin.math.cos(a) * rr).toFloat(); val y = c.y + (kotlin.math.sin(a) * rr).toFloat()
                if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close(); drawPath(p, color, style = st)
        }
        3 -> { // paper plane
            p.moveTo(c.x - r, c.y); p.lineTo(c.x + r, c.y - r * 0.8f); p.lineTo(c.x + r * 0.2f, c.y + r * 0.9f); p.close()
            p.moveTo(c.x + r, c.y - r * 0.8f); p.lineTo(c.x - r * 0.1f, c.y + r * 0.2f)
            drawPath(p, color, style = st)
        }
        4 -> { // music note
            drawCircle(color, r * 0.32f, Offset(c.x - r * 0.35f, c.y + r * 0.6f), style = st)
            p.moveTo(c.x - r * 0.03f, c.y + r * 0.6f); p.lineTo(c.x - r * 0.03f, c.y - r * 0.8f); p.lineTo(c.x + r * 0.6f, c.y - r * 0.5f)
            drawPath(p, color, style = st)
        }
        5 -> { // smile
            drawCircle(color, r * 0.9f, c, style = st)
            drawCircle(color, 1.6f, Offset(c.x - r * 0.32f, c.y - r * 0.2f)); drawCircle(color, 1.6f, Offset(c.x + r * 0.32f, c.y - r * 0.2f))
            drawArc(color, 20f, 140f, false, Offset(c.x - r * 0.5f, c.y - r * 0.4f), androidx.compose.ui.geometry.Size(r, r), style = st)
        }
        6 -> { // moon
            drawArc(color, 60f, 240f, false, Offset(c.x - r * 0.8f, c.y - r * 0.8f), androidx.compose.ui.geometry.Size(r * 1.6f, r * 1.6f), style = st)
            drawArc(color, 110f, 140f, false, Offset(c.x - r * 0.25f, c.y - r * 0.6f), androidx.compose.ui.geometry.Size(r * 1.2f, r * 1.2f), style = st)
        }
        else -> { // spark
            drawLine(color, Offset(c.x - r * 0.8f, c.y), Offset(c.x + r * 0.8f, c.y), 2.2f, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y - r * 0.8f), Offset(c.x, c.y + r * 0.8f), 2.2f, androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(color, 1.8f, Offset(c.x + r * 0.9f, c.y - r * 0.9f))
        }
    }
}

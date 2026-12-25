package com.example.chat.ui.settings.appicon

import com.example.chat.ui.core.controllers.BrandIconSource
import com.example.chat.ui.core.controllers.LauncherIconVariant
import com.example.chat.ui.core.controllers.title

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File

/** Exact port of lib/ui/core/widgets/app_brand_icon.dart and
 *  lib/ui/core/widgets/flying_bird_icon.dart (CustomPainter geometry). */

enum class ChatyBrandIconVariant { OUTLINE, FILLED }

/** ChatyBrandGlyphPainter.paint - canonical Chaty communication brand glyph.
 *  Rounded conversation mark with signature dynamic tail and 3-dot motif. */
fun DrawScope.drawChatyBrandGlyph(
    variant: ChatyBrandIconVariant,
    color: Color,
    strokeWidth: Float = 3f,
) {
    val w = size.width
    val h = size.height

    val cx = w * 0.52f
    val cy = h * 0.44f
    val radius = w * 0.36f

    val bubblePath = Path().apply {
        addOval(Rect(center = Offset(cx, cy), radius = radius))
    }
    // Signature tapered triangular dynamic tail at bottom-left.
    val tailPath = Path().apply {
        moveTo(cx - radius * 0.72f, cy + radius * 0.65f)
        lineTo(w * 0.16f, h * 0.88f)
        lineTo(cx - radius * 0.10f, cy + radius * 0.95f)
        close()
    }
    val combinedPath = Path.combine(PathOperation.Union, bubblePath, tailPath)

    when (variant) {
        ChatyBrandIconVariant.FILLED -> drawPath(combinedPath, color)
        ChatyBrandIconVariant.OUTLINE -> drawPath(
            combinedPath,
            color,
            style = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
        )
    }

    // 3-dot communicative face / connection motif.
    val dotRadius = w * 0.052f
    val dotColor = if (variant == ChatyBrandIconVariant.FILLED) {
        if (color.luminance() > 0.6f) Color(0xFF1E1E1E) else Color.White
    } else {
        color
    }
    drawCircle(dotColor, dotRadius, Offset(cx, cy + h * 0.04f))
    drawCircle(dotColor, dotRadius, Offset(cx - w * 0.12f, cy - h * 0.02f))
    drawCircle(dotColor, dotRadius, Offset(cx + w * 0.12f, cy - h * 0.02f))
}

/** FlyingBirdPainter.paint - aerodynamic bird silhouette, normalized
 *  100x100 coordinate space. */
fun DrawScope.drawFlyingBird(color: Color) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.18f, h * 0.42f)
        cubicTo(w * 0.36f, h * 0.46f, w * 0.48f, h * 0.52f, w * 0.53f, h * 0.57f)
        cubicTo(w * 0.49f, h * 0.58f, w * 0.45f, h * 0.58f, w * 0.40f, h * 0.59f)
        cubicTo(w * 0.48f, h * 0.56f, w * 0.52f, h * 0.54f, w * 0.55f, h * 0.52f)
        cubicTo(w * 0.62f, h * 0.58f, w * 0.70f, h * 0.57f, w * 0.74f, h * 0.53f)
        lineTo(w * 0.82f, h * 0.53f)
        lineTo(w * 0.75f, h * 0.51f)
        cubicTo(w * 0.70f, h * 0.50f, w * 0.67f, h * 0.47f, w * 0.66f, h * 0.44f)
        cubicTo(w * 0.67f, h * 0.41f, w * 0.70f, h * 0.38f, w * 0.74f, h * 0.41f)
        cubicTo(w * 0.69f, h * 0.46f, w * 0.64f, h * 0.48f, w * 0.60f, h * 0.50f)
        cubicTo(w * 0.54f, h * 0.47f, w * 0.42f, h * 0.43f, w * 0.18f, h * 0.42f)
        close()
    }
    drawPath(path, color)
}

/** _LauncherStyle from app_brand_icon.dart. */
class LauncherStyle(
    val bgColor: Color,
    val brush: Brush,
    val glyphColor: Color,
    val accentColor: Color,
)

/** Dart _compositionFor variant table (colors verbatim). */
fun launcherStyleFor(variant: LauncherIconVariant): LauncherStyle = when (variant) {
    LauncherIconVariant.bird -> LauncherStyle(
        bgColor = Color(0xFFFFFFFF),
        brush = Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3F4F6)), start = Offset.Zero, end = Offset.Infinite),
        glyphColor = Color(0xFF111827),
        accentColor = Color(0xFF1F2937),
    )
    LauncherIconVariant.warm -> LauncherStyle(
        bgColor = Color(0xFFF4EFE6),
        brush = Brush.linearGradient(listOf(Color(0xFFFAF7F2), Color(0xFFE8E0D2)), start = Offset.Zero, end = Offset.Infinite),
        glyphColor = Color(0xFFF9F6F0),
        accentColor = Color(0xFF8C6239),
    )
    LauncherIconVariant.outline -> LauncherStyle(
        bgColor = Color(0xFF141414),
        brush = Brush.linearGradient(listOf(Color(0xFF1E1E1E), Color(0xFF0F0F0F)), start = Offset.Zero, end = Offset(0f, Float.POSITIVE_INFINITY)),
        glyphColor = Color(0xFFFAF7F2),
        accentColor = Color(0xFF7D756D),
    )
    LauncherIconVariant.obsidian -> LauncherStyle(
        bgColor = Color(0xFF141414),
        brush = Brush.linearGradient(listOf(Color(0xFF1E1E1E), Color(0xFF0F0F0F)), start = Offset.Zero, end = Offset.Infinite),
        glyphColor = Color(0xFFFAF7F2),
        accentColor = Color(0xFF8C6239),
    )
    LauncherIconVariant.glass -> LauncherStyle(
        bgColor = Color(0xFF1C1917),
        brush = Brush.radialGradient(listOf(Color(0xFF292524), Color(0xFF141210))),
        glyphColor = Color.White,
        accentColor = Color(0xFFD4A373),
    )
    LauncherIconVariant.signal -> LauncherStyle(
        bgColor = Color(0xFF0D1D33),
        brush = Brush.linearGradient(listOf(Color(0xFF142A47), Color(0xFF07111F)), start = Offset.Zero, end = Offset.Infinite),
        glyphColor = Color(0xFFF8FBFF),
        accentColor = Color(0xFF60A5FA),
    )
    LauncherIconVariant.fold -> LauncherStyle(
        bgColor = Color(0xFF1C1917),
        brush = Brush.linearGradient(listOf(Color(0xFF292524), Color(0xFF1C1917)), start = Offset.Zero, end = Offset.Infinite),
        glyphColor = Color(0xFFD4A373),
        accentColor = Color(0xFF8C5E3C),
    )
    LauncherIconVariant.dots -> LauncherStyle(Color(0xFF2563EB),
        Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8)), start = Offset.Zero, end = Offset.Infinite), Color.White, Color(0xFF2563EB))
    LauncherIconVariant.ring -> LauncherStyle(Color(0xFF0F172A),
        Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0B1120)), start = Offset.Zero, end = Offset.Infinite), Color(0xFFF8FAFC), Color(0xFF38BDF8))
    LauncherIconVariant.santa -> LauncherStyle(Color(0xFFB91C1C),
        Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFF991B1B)), start = Offset.Zero, end = Offset.Infinite), Color.White, Color(0xFF16A34A))
    LauncherIconVariant.diya -> LauncherStyle(Color(0xFF7C2D12),
        Brush.linearGradient(listOf(Color(0xFF9A3412), Color(0xFF431407)), start = Offset.Zero, end = Offset.Infinite), Color(0xFFF59E0B), Color(0xFFFB923C))
}

/** _LauncherCompositionPainter.paint. */
fun DrawScope.drawLauncherComposition(
    variant: LauncherIconVariant,
    iconColor: Color,
    accentColor: Color,
) {
    val w = size.width
    val h = size.height
    when (variant) {
        LauncherIconVariant.bird -> drawFlyingBird(iconColor)

        LauncherIconVariant.warm -> {
            // Drop shadow
            withTransform({ translate(0f, h * 0.05f) }) {
                drawChatyBrandGlyph(ChatyBrandIconVariant.FILLED, Color(0x332B2219))
            }
            // 3D base bevel
            withTransform({ translate(0f, h * 0.02f) }) {
                drawChatyBrandGlyph(ChatyBrandIconVariant.FILLED, accentColor)
            }
            // Metallic outer stroke rim
            drawChatyBrandGlyph(ChatyBrandIconVariant.OUTLINE, Color(0xFFC89666), strokeWidth = w * 0.08f)
            // Warm ivory front face
            drawChatyBrandGlyph(ChatyBrandIconVariant.FILLED, iconColor)
        }

        LauncherIconVariant.outline -> {
            drawChatyBrandGlyph(ChatyBrandIconVariant.OUTLINE, iconColor, strokeWidth = w * 0.09f)
        }

        LauncherIconVariant.obsidian -> {
            withTransform({ translate(0f, h * 0.05f) }) {
                drawChatyBrandGlyph(ChatyBrandIconVariant.FILLED, Color(0x66000000))
            }
            withTransform({ translate(0f, h * 0.02f) }) {
                drawChatyBrandGlyph(ChatyBrandIconVariant.FILLED, accentColor)
            }
            drawChatyBrandGlyph(ChatyBrandIconVariant.FILLED, iconColor)
        }

        LauncherIconVariant.glass -> {
            drawRoundRect(
                color = accentColor.copy(alpha = 0.25f),
                topLeft = Offset(w * 0.1f, h * 0.1f),
                size = Size(w * 0.8f, h * 0.8f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.28f, w * 0.28f),
            )
            drawChatyBrandGlyph(ChatyBrandIconVariant.OUTLINE, Color.White.copy(alpha = 0.85f), strokeWidth = w * 0.07f)
        }

        LauncherIconVariant.signal -> {
            drawCircle(
                color = accentColor.copy(alpha = 0.35f),
                radius = w * 0.44f,
                center = Offset(w * 0.5f, h * 0.44f),
                style = Stroke(width = w * 0.07f),
            )
            drawChatyBrandGlyph(ChatyBrandIconVariant.FILLED, iconColor)
        }

        LauncherIconVariant.fold -> {
            val foldPath1 = Path().apply {
                moveTo(w * 0.18f, h * 0.22f); lineTo(w * 0.82f, h * 0.22f); lineTo(w * 0.5f, h * 0.54f); close()
            }
            val foldPath2 = Path().apply {
                moveTo(w * 0.18f, h * 0.22f); lineTo(w * 0.5f, h * 0.54f); lineTo(w * 0.18f, h * 0.74f); close()
            }
            val foldPath3 = Path().apply {
                moveTo(w * 0.82f, h * 0.22f); lineTo(w * 0.5f, h * 0.54f); lineTo(w * 0.82f, h * 0.74f); close()
            }
            val foldPath4 = Path().apply {
                moveTo(w * 0.18f, h * 0.74f); lineTo(w * 0.5f, h * 0.54f); lineTo(w * 0.82f, h * 0.74f); lineTo(w * 0.30f, h * 0.90f); close()
            }
            drawPath(foldPath1, iconColor)
            drawPath(foldPath2, accentColor.copy(alpha = 0.65f))
            drawPath(foldPath3, accentColor.copy(alpha = 0.85f))
            drawPath(foldPath4, iconColor)
        }

        // Drawn from the notification icon designs (owner, 2026-12-25).
        LauncherIconVariant.dots, LauncherIconVariant.ring, LauncherIconVariant.santa -> {
            val r = w * 0.36f
            val c = Offset(w * 0.5f, h * (if (variant == LauncherIconVariant.santa) 0.56f else 0.48f))
            val tail = Path().apply { moveTo(c.x - r * 0.62f, c.y + r * 0.55f); lineTo(c.x - r * 0.85f, c.y + r * 1.08f); lineTo(c.x - r * 0.18f, c.y + r * 0.86f); close() }
            if (variant == LauncherIconVariant.ring) {
                drawCircle(iconColor, r, c, style = Stroke(w * 0.07f))
                drawPath(tail, iconColor, style = Stroke(w * 0.05f))
            } else {
                drawCircle(iconColor, r, c); drawPath(tail, iconColor)
            }
            val dot = if (variant == LauncherIconVariant.ring) accentColor else launcherStyleFor(variant).bgColor
            for (i in -1..1) drawCircle(dot, w * 0.05f, Offset(c.x + i * r * 0.5f, c.y))
            if (variant == LauncherIconVariant.santa) {
                drawPath(Path().apply { moveTo(w * 0.52f, h * 0.30f); lineTo(w * 0.80f, h * 0.27f); lineTo(w * 0.70f, h * 0.10f); close() }, accentColor)
                drawRoundRect(Color.White, Offset(w * 0.49f, h * 0.27f), Size(w * 0.34f, h * 0.07f), androidx.compose.ui.geometry.CornerRadius(w * 0.04f))
                drawCircle(Color.White, w * 0.045f, Offset(w * 0.70f, h * 0.10f))
            }
        }
        LauncherIconVariant.diya -> {
            drawPath(Path().apply { moveTo(w * 0.2f, h * 0.56f); quadraticTo(w * 0.5f, h * 0.62f, w * 0.8f, h * 0.56f); quadraticTo(w * 0.75f, h * 0.84f, w * 0.5f, h * 0.86f); quadraticTo(w * 0.25f, h * 0.84f, w * 0.2f, h * 0.56f); close() }, iconColor)
            drawPath(Path().apply { moveTo(w * 0.5f, h * 0.14f); quadraticTo(w * 0.66f, h * 0.36f, w * 0.56f, h * 0.50f); quadraticTo(w * 0.5f, h * 0.55f, w * 0.44f, h * 0.50f); quadraticTo(w * 0.34f, h * 0.36f, w * 0.5f, h * 0.14f); close() }, accentColor)
            drawCircle(Color(0xFFFEF3C7), w * 0.05f, Offset(w * 0.5f, h * 0.44f))
        }
    }
}

/** ChatyBrandMark: glyph painter inside a square box. */
@Composable
fun ChatyBrandMark(
    modifier: Modifier = Modifier,
    variant: ChatyBrandIconVariant = ChatyBrandIconVariant.FILLED,
    size: Dp = 28.dp,
    color: Color = com.example.chat.ui.theme.LocalAppColors.current.primary,
) {
    // Chaty's one root mark everywhere (owner, 2026-12-25): the chat bubble with two lines from the app icon.
    // Previous: drawChatyBrandGlyph(variant, color, strokeWidth = this.size.width * 0.08f)
    Canvas(modifier.size(size)) { drawChatyRootMark(color, if (variant == ChatyBrandIconVariant.OUTLINE) this.size.width * 0.07f else null) }
}

private val rootBubblePath by lazy {
    androidx.compose.ui.graphics.vector.PathParser().parsePathString(
        "M54,26c-15.46,0 -28,10.4 -28,23.2c0,7.3 3.6,13.8 9.4,18.1L34,82l15.5,-8.1c1.5,0.2 2.9,0.3 4.5,0.3c15.46,0 28,-10.4 28,-23.2c0,-12.8 -12.54,-25 -28,-25z"
    ).toPath()
}
private val rootLinesPath by lazy { androidx.compose.ui.graphics.vector.PathParser().parsePathString("M42,47h24v4h-24zM42,55h16v4h-16z").toPath() }

private val outlineBubblePath by lazy { androidx.compose.ui.graphics.vector.PathParser().parsePathString("M4.27,13.57A8,8 0 1,1 7.41,18.05L3.6,20.2L4.27,13.57Z").toPath() }

/**
 * Draws Chaty's mark filling the area (owner, 2026-12-25): the outline chat bubble with three dots from the
 * owner's picture. It is always an outline; [outlineWidth] sets the line, otherwise it scales with the size.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChatyRootMark(color: Color, outlineWidth: Float? = null) {
    val s = minOf(size.width, size.height) / 19.5f
    withTransform({ translate(size.width / 2f - 12f * s, size.height / 2f - 11.9f * s); scale(s, s, Offset.Zero) }) {
        val line = (outlineWidth ?: (minOf(size.width, size.height) * 0.085f)) / s
        drawPath(outlineBubblePath, color, style = Stroke(line, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        for (x in listOf(8.5f, 12f, 15.5f)) drawCircle(color, 1.15f, Offset(x, 11.5f))
    }
    /* Previous root mark (bubble with two lines, rootBubblePath / rootLinesPath) retained above. */
}

/** LauncherIconPreview: gradient tile + composition painter at 62% size. */
@Composable
fun LauncherIconPreview(
    variant: LauncherIconVariant,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    borderRadius: Dp = 14.dp,
) {
    val style = launcherStyleFor(variant)
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(borderRadius))
            .background(style.brush),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.62f)) {
            drawLauncherComposition(variant, style.glyphColor, style.accentColor)
        }
    }
}

/** ChatyBrandIcon: custom image when a custom brand icon is active,
 *  otherwise the bundled launcher preview (Dart Image.file with
 *  errorBuilder fallback). */
@Composable
fun ChatyBrandIcon(
    controller: AppIconController,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    borderRadius: Dp = 14.dp,
) {
    val customPath = controller.customBrandIconPath
    val useCustom = controller.brandIconSource == BrandIconSource.custom &&
        !customPath.isNullOrEmpty() && File(customPath).exists()
    Box(modifier.size(size)) {
        if (useCustom) {
            coil.compose.AsyncImage(
                model = File(customPath!!),
                contentDescription = "Chaty app icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(RoundedCornerShape(borderRadius)),
            )
        } else {
            LauncherIconPreview(
                variant = controller.launcherIcon,
                size = size,
                borderRadius = borderRadius,
            )
        }
    }
}

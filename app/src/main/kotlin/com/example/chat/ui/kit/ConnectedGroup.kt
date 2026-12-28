package com.example.chat.ui.kit

import com.example.chat.ui.kit.liquidglass.drawLiquidGlassInline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import com.example.chat.ui.theme.LocalThemeConfig
import com.example.chat.ui.theme.chatyTileArgb

@Composable
fun chatyTileColor(): Color = Color(chatyTileArgb(LocalThemeConfig.current))

/**
 * Rows of one group as separate tiles that read as a set: full corners at the ends, tight ones
 * where tiles meet. Each direct child becomes a tile. Hairline dividers between rows are dropped,
 * since the gap already separates them, and small spacers stay as plain space.
 */
@Composable
fun ConnectedGroup(
    modifier: Modifier = Modifier,
    containerColor: Color = chatyTileColor(),
    content: @Composable () -> Unit,
) {
    val form = LocalChatyForm.current
    val glass = chatyGlassOn()
    val dark = LocalThemeConfig.current.isDark
    val glassTokens = com.example.chat.ui.kit.liquidglass.LocalLiquidGlassTokens.current
    val glassReduced = com.example.chat.ui.kit.liquidglass.LocalLiquidGlassAccessibility.current.reducedTransparency
    var tiles by remember { mutableStateOf(emptyList<Pair<Int, Int>>()) }
    Layout(
        content = content,
        modifier = modifier.fillMaxWidth().clip(form.tileShape(first = true, last = true)).drawBehind {
            val outer = CornerRadius(form.groupOuter.toPx())
            val inner = CornerRadius(form.groupInner.toPx())
            tiles.forEachIndexed { i, (top, bottom) ->
                val t = if (i == 0) outer else inner
                val b = if (i == tiles.lastIndex) outer else inner
                val tile = Path().apply {
                    addRoundRect(RoundRect(Rect(0f, top.toFloat(), size.width, bottom.toFloat()), t, t, b, b))
                }
                if (glass) {
                    // Liquid Glass tiles come from the central template (Inline tier).
                    translate(0f, top.toFloat()) {
                        val local = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, size.width, (bottom - top).toFloat()), t, t, b, b)) }
                        drawLiquidGlassInline(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.ListSurface, androidx.compose.ui.graphics.Outline.Generic(local),
                            glassTokens, glassTokens.isDark(dark), containerColor.copy(alpha = 1f), glassReduced)
                    }
                } else drawPath(tile, containerColor)
            }
        },
    ) { measurables, constraints ->
        val hairline = 2.dp.roundToPx()
        val spacer = 14.dp.roundToPx()
        val gap = form.groupGap.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)) }
        val next = ArrayList<Pair<Int, Int>>(placeables.size)
        val ys = IntArray(placeables.size) { -1 }
        var y = 0
        placeables.forEachIndexed { i, p ->
            when {
                p.height <= hairline -> Unit
                p.height < spacer -> { ys[i] = y; y += p.height }
                else -> {
                    if (next.isNotEmpty()) y += gap
                    ys[i] = y
                    next += y to y + p.height
                    y += p.height
                }
            }
        }
        if (tiles != next) tiles = next
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeables.maxOfOrNull { it.width } ?: 0
        layout(width, y.coerceAtLeast(constraints.minHeight)) {
            placeables.forEachIndexed { i, p -> if (ys[i] >= 0) p.placeRelative(0, ys[i]) }
        }
    }
}

/** Group heading: sentence case, aligned with the text inside the tiles below it. */
@Composable
fun ConnectedGroupHeading(text: String, modifier: Modifier = Modifier, color: Color = LocalAppColors.current.primary) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 8.dp)) {
        Text(text, Modifier.semantics { heading() }, color = color, fontSize = 14.sp, fontWeight = FontWeight.W700)
    }
}

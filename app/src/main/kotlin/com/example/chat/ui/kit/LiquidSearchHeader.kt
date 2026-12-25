package com.example.chat.ui.kit

import androidx.compose.ui.graphics.luminance
import com.example.chat.ui.kit.liquidglass.drawLiquidGlassInline
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import kotlin.math.roundToInt

private val Cell = 48.dp

/**
 * A page header whose search cell is joined to the cells beside it. Opening search pulls that cell away like a
 * drop, the liquid between them thins and lets go, and the drop stretches into the search bar. Closing runs
 * the same move backwards until the drop touches the cells and becomes part of them again.
 *
 * [cells] are the [cellCount] controls that stay where they are, each 48 dp wide.
 */
@Composable
fun LiquidSearchHeader(
    open: Boolean,
    onToggle: () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    focusRequester: FocusRequester,
    cellCount: Int,
    height: Dp,
    modifier: Modifier = Modifier,
    showSearch: Boolean = true,
    onSearchIconPosition: (Offset) -> Unit = {},
    cells: @Composable RowScope.() -> Unit,
    title: @Composable RowScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val form = LocalChatyForm.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduceMotion = rememberChatyReduceMotion()
    val fill = chatyTileColor()
    val headerGlass = CHATY_APP_WIDE_GLASS && form.id == com.example.chat.ui.theme.ChatyFormId.Glass
    val glassTokens = com.example.chat.ui.kit.liquidglass.LocalLiquidGlassTokens.current
    val glassReduced = com.example.chat.ui.kit.liquidglass.LocalLiquidGlassAccessibility.current.reducedTransparency
    val glassDark = colors.background.luminance() < 0.5f
    val focus = LocalFocusManager.current
    val progress = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open, reduceMotion) {
        if (!open) focus.clearFocus()
        progress.animateTo(if (open) 1f else 0f, ChatySprings.liquidDrop.specOrSnap(reduceMotion))
    }
    val fieldPresent by remember { derivedStateOf { progress.value > 0.02f } }
    val showField = open || fieldPresent

    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = height)) {
        val width = constraints.maxWidth.toFloat()
        val cell = with(density) { Cell.toPx() }
        val edge = with(density) { 12.dp.toPx() }
        val restGap = with(density) { 8.dp.toPx() }
        val peakGap = with(density) { 18.dp.toPx() }
        val cellSpan by androidx.compose.animation.core.animateFloatAsState(cellCount.toFloat(), ChatySprings.expand.specOrSnap(reduceMotion), label = "headerCells")
        val corner = remember(form, density) {
            val outline = form.wellShape(Cell).createOutline(Size(cell, cell), LayoutDirection.Ltr, density)
            (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
        }
        fun cellsLeft() = width - edge - cell * cellSpan
        fun frame() = LiquidSearchPolicy.frame(progress.value, cellsLeft() - cell, cellsLeft(), edge, restGap, peakGap)
        val path = remember { Path() }

        // The page's own title, under the bar.
        Row(
            Modifier.align(Alignment.CenterStart).fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp + Cell * (cellCount + if (showSearch) 1 else 0) + 8.dp)
                .graphicsLayer { alpha = frame().titleAlpha }
                .then(if (open) Modifier.clearAndSetSemantics { } else Modifier),
            verticalAlignment = Alignment.CenterVertically, content = title,
        )
        // Covers the title while open, so a tap beside the text never reaches the hidden avatar.
        if (open) Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) {
            runCatching { focusRequester.requestFocus() }
        }.clearAndSetSemantics { })

        Box(
            Modifier.align(Alignment.Center).fillMaxWidth().heightIn(min = Cell).drawBehind {
                val f = frame()
                val top = (size.height - cell) / 2f
                val cellsLeft = cellsLeft()
                scale(if (rtl) -1f else 1f, 1f) {
                    // One path, wound one way, so a translucent fill never doubles where the parts overlap.
                    path.rewind()
                    if (cellCount > 0) path.addRoundRect(RoundRect(Rect(cellsLeft, top, width - edge, top + cell), CornerRadius(corner)),
                        Path.Direction.CounterClockwise)
                    if (showSearch) path.addDrop(f, cellsLeft, top, cell, corner, cellCount > 0)
                    // With Liquid Glass chosen, the header's cells are glass too, like the rest of the app.
                    if (headerGlass) drawLiquidGlassInline(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.Pill,
                        androidx.compose.ui.graphics.Outline.Generic(path), glassTokens, glassDark, null, glassReduced)
                    else drawPath(path, fill)
                }
            },
        )
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).heightIn(min = Cell), verticalAlignment = Alignment.CenterVertically,
            content = cells)

        if (showSearch) {
            if (showField) Row(
                Modifier.align(Alignment.CenterStart)
                    .padding(start = 12.dp, end = 12.dp + Cell * cellCount + 8.dp).fillMaxWidth().heightIn(min = Cell)
                    .graphicsLayer { alpha = frame().fieldAlpha }
                    .drawWithContent {
                        // Reveal exactly as far as the bar has reached.
                        val from = (frame().dropLeft - edge).coerceAtLeast(0f)
                        clipRect(left = if (rtl) 0f else from, right = if (rtl) size.width - from else size.width) { this@drawWithContent.drawContent() }
                    }
                    .padding(start = Cell),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = query, onValueChange = onQueryChange, singleLine = true,
                    textStyle = TextStyle(color = colors.foreground, fontSize = 16.sp, lineHeight = 22.sp,
                        fontFamily = androidx.compose.material3.LocalTextStyle.current.fontFamily),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester).semantics { contentDescription = hint },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(hint, color = colors.foregroundSecondary, fontSize = 16.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics { })
                            inner()
                        }
                    },
                )
                Box(Modifier.size(Cell).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                    if (query.isNotEmpty()) onQueryChange("") else onToggle()
                }, contentAlignment = Alignment.Center) {
                    ChatyIcon(ChatyIconId.close, semanticLabel = if (query.isNotEmpty()) "Clear search" else "Close search",
                        color = colors.foregroundSecondary, modifier = Modifier.size(18.dp))
                }
            }
            // The magnifier rides inside the drop from its cell to the start of the bar.
            Box(
                Modifier.align(Alignment.CenterStart)
                    .offset { IntOffset(frame().dropLeft.roundToInt(), 0) }
                    .size(Cell)
                    .onGloballyPositioned { if (!open) onSearchIconPosition(it.boundsInRoot().center) }
                    .springInteractiveScale(0.92f, enableHaptic = false)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                ChatyIcon(if (open) ChatyIconId.back else ChatyIconId.search,
                    semanticLabel = if (open) "Close search" else "Search chats", color = colors.foreground)
            }
        }
    }
}

/** The drop, and either the liquid still joining it to the cells or the two tails left by the break. */
private fun Path.addDrop(f: LiquidSearchFrame, cellsLeft: Float, top: Float, cell: Float, corner: Float, joined: Boolean) {
    val centre = top + cell / 2f
    val half = cell * f.dropScaleY / 2f
    val radius = (corner + (half - corner) * f.roundness).coerceIn(0f, half)
    addRoundRect(RoundRect(Rect(f.dropLeft, centre - half, f.dropRight, centre + half), CornerRadius(radius)), Path.Direction.CounterClockwise)
    if (!joined) return
    val gap = cellsLeft - f.dropRight
    val dropStart = f.dropRight - radius
    val cellStart = cellsLeft + corner
    val middle = f.dropRight + gap / 2f
    if (f.neck > 0f) {
        val waist = half * f.neck
        moveTo(dropStart, centre + half)
        bend(dropStart, centre + half, middle, centre + waist)
        bend(middle, centre + waist, cellStart, top + cell)
        lineTo(cellStart, top)
        bend(cellStart, top, middle, centre - waist)
        bend(middle, centre - waist, dropStart, centre - half)
        close()
    } else if (f.tail > 0f) {
        val reach = gap / 2f * f.tail
        val root = half * 0.62f
        val tip = half * 0.06f * f.tail
        val fromDrop = f.dropRight - radius * 0.35f
        moveTo(fromDrop, centre + root)
        bend(fromDrop, centre + root, f.dropRight + reach, centre + tip)
        lineTo(f.dropRight + reach, centre - tip)
        bend(f.dropRight + reach, centre - tip, fromDrop, centre - root)
        close()
        val fromCells = cellsLeft + corner * 0.35f
        moveTo(fromCells, centre - root)
        bend(fromCells, centre - root, cellsLeft - reach, centre - tip)
        lineTo(cellsLeft - reach, centre + tip)
        bend(cellsLeft - reach, centre + tip, fromCells, centre + root)
        close()
    }
}

/** An S-curve that leaves and arrives level, the way a surface film does. */
private fun Path.bend(x0: Float, y0: Float, x1: Float, y1: Float) {
    val dx = x1 - x0
    cubicTo(x0 + dx * 0.55f, y0, x1 - dx * 0.45f, y1, x1, y1)
}

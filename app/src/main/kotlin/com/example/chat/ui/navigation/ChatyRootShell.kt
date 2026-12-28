package com.example.chat.ui.navigation

import com.example.chat.ui.kit.liquidglass.liquidGlassSurface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.core.theme.ChatyColors
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.chatyDepth
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.kit.liquidGlass
import com.example.chat.ui.kit.liquidIndicator
import com.example.chat.ui.kit.liquidIndicatorHost
import com.example.chat.ui.kit.liquidIndicatorItem
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.rememberLiquidIndicatorState
import com.example.chat.ui.kit.specOrSnap
import com.example.chat.ui.theme.ChatyFormId
import com.example.chat.ui.theme.LocalChatyForm

private val PageBarHeight = 64.dp

/** Pages whose own title row is replaced by [ChatyPageBar]. Home and Settings draw their own. */
internal fun chatyFramesDestination(id: String): Boolean = id == "calls" || id == "updates" || id == "tasks"

/**
 * Title and actions that belong to the page, not to the shell. They travel with the pager, so a
 * swipe never swaps the header after the page has landed.
 */
@Composable
internal fun ChatyPageFrame(id: String, colors: ChatyColors, actions: @Composable (String) -> Unit, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        // Calls and Tasks use Home's own liquid search header in this layout too (owner, 2026-12-25: the search there
        // opened a different box, and on Tasks the field did not show at all).
        if (id in RootSearchDestinations) {
            Box(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp)) {
                RootDestinationHeader(colors, NavigationCatalog.labelFor(id), id, height = PageBarHeight, actions = actions)
            }
        } else
        Row(Modifier.fillMaxWidth().height(PageBarHeight).padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(NavigationCatalog.labelFor(id), Modifier.weight(1f).semantics { heading() }, color = colors.foreground,
                fontSize = 26.sp, fontWeight = FontWeight.W800, letterSpacing = (-0.5).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions(id)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            androidx.compose.runtime.CompositionLocalProvider(LocalDestinationTitlePresentation provides id) { content() }
        }
    }
}

/**
 * Bottom row of the root screens: the destinations and the page's own action side by side. The
 * action used to float over the last rows; here it has its own space, and the dock takes that
 * space back on pages without one.
 */
@Composable
internal fun ChatyRootShell(
    colors: ChatyColors,
    navItemIds: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    unreadCounts: Map<String, Int>,
    dockTravel: (() -> com.example.chat.ui.kit.LiquidTravel?)?,
    animationsDisabled: Boolean,
    leftHanded: Boolean,
    centerAction: (() -> Unit)?,
    fab: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val form = LocalChatyForm.current
    val glass = form.id == ChatyFormId.Glass
    // In the glass form the page runs under the bar, and the bar bends what is really behind it.
    com.example.chat.ui.kit.LiquidGlassScene(Modifier.fillMaxSize().background(colors.background), sampled = glass, backdrop = {
        // A floating dock floats over the page with nothing behind it (owner, 2026-12-25): the page runs under it and
        // keeps its last rows clear with LocalDockClearance, instead of stopping above a plain band.
        val underDock = glass || form.dockFloating
        Box(Modifier.fillMaxSize().background(colors.background).padding(bottom = if (underDock) 0.dp else form.dockReserve)) {
            androidx.compose.runtime.CompositionLocalProvider(
                com.example.chat.ui.theme.LocalDockClearance provides if (underDock) form.dockReserve else 0.dp) { content() }
        }
    }) {
        val bar = Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth()
        DockRow(
            if (form.dockFloating) bar.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
            else bar.background(chatyTileColor()).padding(horizontal = 8.dp),
            actionFirst = leftHanded,
            dock = { ChatyDock(colors, navItemIds, selectedIndex, onSelect, unreadCounts, dockTravel, animationsDisabled, centerAction) },
            action = fab,
        )
    }
}

/** Two slots: the action at its own size, then the dock in what is left. An empty action leaves no gap. */
@Composable
private fun DockRow(modifier: Modifier, actionFirst: Boolean, dock: @Composable () -> Unit, action: @Composable () -> Unit) {
    val height = LocalChatyForm.current.dockHeight
    Layout({
        Box { dock() }
        Box(Modifier.animateContentSize(ChatySprings.expand.specOrSnap(rememberChatyReduceMotion()))) { action() }
    }, modifier) { (dockItem, actionItem), constraints ->
        val h = height.roundToPx()
        val side = actionItem.measure(Constraints(maxWidth = constraints.maxWidth / 2))
        val gap = minOf(side.width, 10.dp.roundToPx())
        val main = dockItem.measure(Constraints.fixed((constraints.maxWidth - side.width - gap).coerceAtLeast(0), h))
        layout(constraints.maxWidth, h) {
            val y = (h - side.height) / 2
            if (actionFirst) { side.place(0, y); main.place(side.width + gap, 0) }
            else { main.placeRelative(0, 0); side.placeRelative(main.width + gap, y) }
        }
    }
}

@Composable
private fun ChatyDock(
    colors: ChatyColors,
    ids: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    unread: Map<String, Int>,
    travel: (() -> com.example.chat.ui.kit.LiquidTravel?)?,
    animationsDisabled: Boolean,
    centerAction: (() -> Unit)?,
) {
    val form = LocalChatyForm.current
    val still = animationsDisabled || rememberChatyReduceMotion()
    val shape = RoundedCornerShape(if (form.id == ChatyFormId.Soft) 26.dp else 32.dp)
    // The dock looks as it did in the review build the owner liked: the earlier glass tint and the bubble pill.
    val surface = if (form.id == ChatyFormId.Glass) Modifier.liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.Dock, shape)
        else if (form.dockFloating) Modifier.chatyDepth(8.dp, shape).clip(shape).background(chatyTileColor())
        .border(1.dp, colors.foreground.copy(alpha = if (colors.isDark) 0.08f else 0.05f), shape) else Modifier
    val measurer = rememberTextMeasurer()
    val labelStyle = LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.W700)
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().then(surface).padding(horizontal = 6.dp)) {
        // On a festival day the dock wears it: light particles drift across it and the festival's mark sits at its edge.
        val festivalContext = androidx.compose.ui.platform.LocalContext.current
        val festival = androidx.compose.runtime.remember { if (com.example.chat.ui.kit.festivalDecorationsOn(festivalContext)) com.example.chat.ui.kit.ChatyFestivals.on() else null }
        // Festival decorations moved to the island (owner, 2026-12-25); the dock stays plain.
        if (false && festival != null) {
            com.example.chat.ui.kit.ChatyFestivalParticles(festival!!, Modifier.matchParentSize().clip(shape))
            androidx.compose.material3.Text(festival.emoji, fontSize = 14.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 10.dp)
                    .semantics { contentDescription = festival.greeting })
        }
        val slots = ids.size + if (centerAction != null) 1 else 0
        val grow = 0.9f
        val unit = maxWidth / (slots + grow)
        val widest = with(density) { ids.maxOfOrNull { measurer.measure(NavigationCatalog.labelFor(it), labelStyle, maxLines = 1, softWrap = false).size.width }?.toDp() ?: 0.dp }
        val labelled = unit >= 42.dp && unit * (1f + grow) >= widest + 24.dp + 7.dp + 14.dp
        val scrolls = !labelled && maxWidth / slots.coerceAtLeast(1) < 44.dp
        val mark = rememberLiquidIndicatorState(ids, labelled, scrolls)
        val accent = colors.primary
        val tint = if (colors.isDark) 0.22f else 0.13f
        val tile = chatyTileColor()
        // Light accents are too faint as text on their own tint, so those fall back to the text colour.
        val ink = com.example.chat.ui.kit.chatyReadableOn(androidx.compose.ui.graphics.lerp(tile, accent, tint), accent, colors.foreground)
        Row(
            Modifier.then(if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()).fillMaxHeight()
                .liquidIndicatorHost(mark)
                .liquidIndicator(mark, selectedIndex, travel) { bounds, thickness ->
                    val tall = minOf(bounds.height, 48.dp.toPx()) * thickness
                    val top = bounds.center.y - tall / 2f
                    val round = CornerRadius(when (form.id) {
                        ChatyFormId.Crisp -> 10.dp.toPx()
                        ChatyFormId.Soft -> 20.dp.toPx()
                        else -> tall / 2f
                    })
                    val pill = Path().apply {
                        addRoundRect(RoundRect(Rect(bounds.left, top, bounds.right, top + tall), round, round, round, round))
                    }
                    drawPath(pill, accent.copy(alpha = tint))
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val middle = if (centerAction != null) ids.size / 2 else -1
            ids.forEachIndexed { index, id ->
                if (index == middle) CenterAction(colors, scrolls, centerAction!!)
                val selected = index == selectedIndex
                val weight by animateFloatAsState(if (selected && labelled) 1f + grow else 1f,
                    ChatySprings.expand.specOrSnap(still), label = "dockSlot")
                val label = NavigationCatalog.labelFor(id)
                val count = unread[id] ?: 0
                Row(
                    (if (scrolls) Modifier.width(48.dp) else Modifier.weight(weight.coerceAtLeast(0.1f))).fillMaxHeight()
                        .padding(horizontal = 2.dp).liquidIndicatorItem(mark, index)
                        .clip(RoundedCornerShape(24.dp))
                        .selectable(selected, role = Role.Tab) { onSelect(index) }
                        .semantics { contentDescription = if (count > 0) "$label, $count unread" else label },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        NavDestinationIcon(id, size = 24, tint = if (selected) ink else colors.foregroundSecondary, selected = selected)
                        if (count > 0) Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-7).dp).clip(CircleShape).background(accent)
                                .widthIn(min = 16.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center,
                        ) { Text(if (count > 99) "99+" else count.toString(), color = colors.onPrimary, fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.W700) }
                    }
                    AnimatedVisibility(selected && labelled,
                        enter = expandHorizontally(ChatySprings.expand.specOrSnap(still), clip = false) + fadeIn(ChatySprings.release.specOrSnap(still)),
                        exit = shrinkHorizontally(ChatySprings.expand.specOrSnap(still)) + fadeOut(ChatySprings.release.specOrSnap(still))) {
                        Text(label, Modifier.padding(start = if (count > 0) 13.dp else 7.dp), color = ink, style = labelStyle, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.CenterAction(colors: ChatyColors, scrolls: Boolean, onClick: () -> Unit) {
    Box(if (scrolls) Modifier.width(48.dp) else Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Box(Modifier.size(44.dp).clip(LocalChatyForm.current.wellShape(44.dp)).background(colors.primary)
            .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.camera, semanticLabel = "Quick action",
                color = colors.onPrimary, modifier = Modifier.size(22.dp))
        }
    }
}

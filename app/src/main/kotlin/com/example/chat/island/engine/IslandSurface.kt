package com.example.chat.island.engine

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.chat.R
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.KindStyle
import com.example.chat.island.core.SwipeDir
import com.example.chat.island.core.kindOf
import com.example.chat.ui.kit.ChatyHapticsPort
import com.example.chat.ui.kit.ChatySpringToken
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.spec
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Everything the person can change about how the island looks and moves. */
@Immutable
internal data class IslandLook(
    val scale: Float = 1f, val width: Float = 1f, val height: Float = 1f, val corner: Float = 1f,
    val motion: IslandMotionStyle = IslandMotionStyle.Natural, val speed: Float = 1f,
    val outline: Boolean = true, val haptics: Boolean = false, val accent: Color? = null,
    val styles: Map<String, KindStyle> = emptyMap(),
    val detail: IslandMessageDetail = IslandMessageDetail.Full, val musicControls: Boolean = true,
) {
    fun styleOf(content: IslandMode): KindStyle = kindOf(content)?.let { styles[it.key] } ?: KindStyle()
}

@Composable
internal fun rememberIslandLook(): IslandLook {
    val scale by IslandSettings.scale.collectAsState()
    val width by IslandSettings.widthScale.collectAsState()
    val height by IslandSettings.heightScale.collectAsState()
    val corner by IslandSettings.corner.collectAsState()
    val motion by IslandSettings.motionStyle.collectAsState()
    val speed by IslandSettings.animSpeed.collectAsState()
    val outline by IslandSettings.glow.collectAsState()
    val haptics by IslandSettings.haptics.collectAsState()
    val ownAccent by IslandSettings.islandAppAccent.collectAsState()
    val seed by IslandSettings.accentSeed.collectAsState()
    val styles by IslandSettings.kindStyles.collectAsState()
    val detail by IslandSettings.messageDetail.collectAsState()
    val musicControls by IslandSettings.musicControls.collectAsState()
    return IslandLook(scale, width, height, corner, IslandMotionStyle.of(motion), speed, outline, haptics,
        if (ownAccent) Color(seed) else null, styles, IslandMessageDetail.of(detail), musicControls)
}

/** What touches lead to. The settings preview has its own, so it never acts on real activities. */
@Stable
internal class IslandHandlers(
    val tap: () -> Unit = {},
    val hold: () -> Unit = {},
    val tapSecondary: () -> Unit = {},
    val touched: () -> Unit = {},
    val settled: () -> Unit = {},
    val swipe: (SwipeDir) -> Boolean = { false },
    val swipeRemoves: (SwipeDir) -> Boolean = { false },
    val actions: (String) -> IslandActions = { IslandActions.None },
    val markRead: (String) -> Unit = {},
    val startReply: () -> Unit = {},
    val cancelReply: () -> Unit = {},
    val sendReply: (String) -> Boolean = { false },
)

internal val LiveIslandHandlers = IslandHandlers(
    tap = IslandController::tap, hold = IslandController::hold, tapSecondary = IslandController::tapSecondary,
    touched = IslandController::touched, settled = IslandController::settled,
    swipe = IslandController::swipe, swipeRemoves = IslandController::swipeRemoves,
    actions = IslandController::actionsFor, markRead = IslandController::markRead,
    startReply = IslandController::startReply, cancelReply = IslandController::cancelReply,
    sendReply = IslandController::sendReply,
)

internal enum class IslandForm { Pill, Banner, Card }

private fun formOf(phase: IslandPhase): IslandForm = when (phase) {
    IslandPhase.Arriving -> IslandForm.Banner
    IslandPhase.Expanded -> IslandForm.Card
    else -> IslandForm.Pill
}

private data class IslandSlot(val activity: IslandActivity, val form: IslandForm, val stack: List<IslandActivity>, val waiting: Int)

/** Where the shape is going, in pixels. */
private data class IslandTarget(
    val width: Float, val height: Float, val corner: Float,
    val pair: Boolean, val leaving: Boolean, val edges: Int,
)

private class IslandShapeMotion(start: Float) {
    val width = Animatable(start)
    val height = Animatable(start)
    val corner = Animatable(start / 2f)
    val split = Animatable(0f)
    val presence = Animatable(0f)
    val drag = Animatable(Offset.Zero, Offset.VectorConverter)
}

private fun ChatySpringToken.pixels(reduce: Boolean): AnimationSpec<Float> = if (reduce) snap() else spec(0.5f)
private fun ChatySpringToken.fraction(reduce: Boolean): AnimationSpec<Float> = if (reduce) snap() else spec(0.002f)

/**
 * The island: one black shape whose width, height and corner follow springs, with the content
 * cross-fading inside it. It draws from the top centre of whatever space it is given and never asks
 * for a size, so a host can keep its window still while the shape moves.
 *
 * [onBounds] tells the host which area the shape needs: once before a movement, large enough for
 * all of it, once after it, and null when nothing is drawn.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun IslandSurface(
    state: IslandState,
    look: IslandLook,
    handlers: IslandHandlers,
    availableWidth: Dp,
    modifier: Modifier = Modifier,
    replying: Boolean = false,
    /** How far the camera hole reaches down into the island, in pixels. */
    cameraDepth: Float = 0f,
    draggable: Boolean = true,
    onBounds: ((IslandBounds?) -> Unit)? = null,
) {
    val hiddenTitle = stringResource(R.string.isl_new_message)
    val arrangement = remember(state.arrangement, look.detail, hiddenTitle) { state.arrangement.masked(look.detail, hiddenTitle) }
    val primary = arrangement.primary?.takeIf { state.phase != IslandPhase.Hidden }
    val report by rememberUpdatedState(onBounds)
    LaunchedEffect(primary == null) { if (primary == null) report?.invoke(null) }
    if (primary == null) return

    val base = LocalDensity.current
    val zoom = look.scale.coerceIn(.5f, 1.8f)
    val style = look.styleOf(primary.content)
    val density = remember(base, zoom, style.text) { Density(base.density * zoom, base.fontScale * style.text) }
    CompositionLocalProvider(LocalDensity provides density) {
        val reduce = rememberChatyReduceMotion()
        val palette = rememberIslandPalette(look.accent ?: (primary.content as? IslandMode.Media)?.accent?.let { Color(it) })
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        val latest by rememberUpdatedState(handlers)

        val pillHeight = ISLAND_COMPACT_HEIGHT * style.h * look.height
        val room = availableWidth.value / zoom - 16f
        val form = formOf(state.phase)
        val pill = form == IslandForm.Pill
        val leaving = state.phase == IslandPhase.Dismissing
        val pillPx = with(density) { pillHeight.dp.toPx() }
        val motion = remember { IslandShapeMotion(pillPx) }
        // Measured heights by picture. Until a new one is measured the shape keeps the height it had.
        val heights = remember { mutableStateMapOf<Pair<IslandForm, String>, Float>() }
        var lastHeight by remember { mutableFloatStateOf(pillPx) }
        val cardHeight = heights[form to primary.key] ?: lastHeight
        SideEffect {
            if (!pill) lastHeight = cardHeight
            if (heights.size > 8) heights.keys.removeAll { it.second != primary.key }
        }

        fun widthOf(content: IslandMode, of: IslandForm): Float {
            val phase = when (of) {
                IslandForm.Pill -> IslandPhase.Compact
                IslandForm.Banner -> IslandPhase.Arriving
                IslandForm.Card -> IslandPhase.Expanded
            }
            return islandWidth(content, phase, look.styleOf(content), look.width, room)
        }

        val messageStack = !pill && islandRank(primary.content) == IslandRank.Message
        val target = with(density) {
            IslandTarget(
                width = if (leaving) pillPx else widthOf(primary.content, form).dp.toPx(),
                height = if (pill) pillPx else cardHeight,
                corner = islandCorner(!pill, pillHeight, look.corner, style).dp.toPx(),
                pair = state.phase == IslandPhase.MinimalPair,
                leaving = leaving,
                edges = if (messageStack) arrangement.stack.size.coerceAtMost(2) else 0,
            )
        }
        val goal by rememberUpdatedState(target)
        val gap = with(density) { ISLAND_PAIR_GAP.dp.toPx() }
        val edgeStep = with(density) { 6.dp.toPx() }

        fun boundsOf(width: Float, height: Float, of: IslandTarget) = IslandBounds(
            left = width / 2f, right = width / 2f + if (of.pair) gap + pillPx else 0f, height = height + of.edges * edgeStep)

        // One collector starts every movement. A new target starts while the old one still runs, and
        // that is what lets the springs keep their speed. Restarting an effect would lose it.
        LaunchedEffect(motion, reduce, look.motion, look.speed) {
            snapshotFlow { goal }.collect { to ->
                launch {
                    val opening = to.width * to.height >= motion.width.value * motion.height.value
                    val spring = islandSpring(opening, look.motion, look.speed).pixels(reduce)
                    report?.invoke(boundsOf(motion.width.value, motion.height.value, to.copy(pair = to.pair || motion.split.value > 0f))
                        .union(boundsOf(to.width, to.height, to)))
                    joinAll(
                        launch { motion.width.animateTo(to.width, spring) },
                        launch { motion.height.animateTo(to.height, spring) },
                        launch { motion.corner.animateTo(to.corner, spring) },
                        launch {
                            motion.split.animateTo(if (to.pair) 1f else 0f,
                                (if (to.pair) ChatySprings.liquidLead else ChatySprings.liquidTrail).fraction(reduce))
                        },
                    )
                    if (goal == to) report?.invoke(boundsOf(to.width, to.height, to))
                }
            }
        }
        LaunchedEffect(motion, reduce) {
            snapshotFlow { goal.leaving }.collect { goes ->
                launch {
                    if (!goes) launch { motion.drag.animateTo(Offset.Zero, if (reduce) snap() else ChatySprings.swipeReturn.spec()) }
                    motion.presence.animateTo(if (goes) 0f else 1f, when {
                        reduce -> snap()
                        goes -> tween(150, delayMillis = 70)
                        else -> tween(130)
                    })
                    if (goes && goal.leaving) latest.settled()
                }
            }
        }
        LaunchedEffect(state.phase, primary.key) {
            if (look.haptics && !pill) ChatyHapticsPort.light(view)
        }

        // The second activity is remembered while it flows back into the pill.
        val beside = arrangement.secondary.takeIf { state.phase == IslandPhase.MinimalPair }
        var lastBeside by remember { mutableStateOf(beside) }
        SideEffect { if (beside != null) lastBeside = beside }
        val bubbleDrawn by remember { derivedStateOf { motion.split.value > 0.02f } }
        val edges = animateFloatAsState(target.edges.toFloat(), ChatySprings.message.fraction(reduce), label = "islandStack")

        Box(
            modifier.fillMaxSize().drawBehind {
                drawIsland(motion, edges.value, pillPx, gap, edgeStep, palette, look.outline)
            },
        ) {
            Box(Modifier.fillMaxSize().wrapContentSize(Alignment.TopCenter, unbounded = true)) {
                Box(
                    Modifier
                        // Touch modifiers sit outside the translated layer. Inside it, the layer
                        // moving under the finger would feed back into the distance.
                        .then(if (!draggable) Modifier else Modifier.pointerInput(motion, reduce) {
                            val tracker = VelocityTracker()
                            var travelled = Offset.Zero
                            var sideways: Boolean? = null
                            fun along() = if (sideways == true) travelled.x else travelled.y
                            fun direction(distance: Float) = when {
                                sideways == true -> if (distance > 0f) SwipeDir.Right else SwipeDir.Left
                                else -> if (distance > 0f) SwipeDir.Down else SwipeDir.Up
                            }
                            fun onAxis(distance: Float) = if (sideways == true) Offset(distance, 0f) else Offset(0f, distance)
                            fun home(speed: Offset = Offset.Zero) {
                                scope.launch {
                                    if (reduce) motion.drag.snapTo(Offset.Zero)
                                    else motion.drag.animateTo(Offset.Zero, ChatySprings.swipeReturn.spec(), speed)
                                }
                            }
                            detectDragGestures(
                                onDragStart = {
                                    travelled = Offset.Zero
                                    sideways = null
                                    tracker.resetTracking()
                                    latest.touched()
                                },
                                onDragCancel = { home() },
                                onDragEnd = {
                                    val distance = along()
                                    val speed = tracker.calculateVelocity().let { if (sideways == true) it.x else it.y }
                                    val flung = abs(distance) > 12.dp.toPx() && abs(speed) > 600.dp.toPx() && speed * distance > 0f
                                    if (abs(distance) < 56.dp.toPx() && !flung) home(onAxis(speed))
                                    else {
                                        val way = direction(distance)
                                        val removes = latest.swipeRemoves(way)
                                        if (latest.swipe(way) && removes && !reduce) scope.launch {
                                            val out = (if (distance > 0f) 1f else -1f) * 260.dp.toPx()
                                            motion.drag.animateTo(onAxis(out), ChatySprings.swipeReturn.spec(), onAxis(speed))
                                        } else home(if (removes) Offset.Zero else onAxis(speed))
                                    }
                                },
                            ) { change, amount ->
                                change.consume()
                                travelled += amount
                                if (sideways == null) sideways = abs(travelled.x) > abs(travelled.y)
                                tracker.addPosition(change.uptimeMillis, travelled)
                                val distance = along()
                                val shift = if (latest.swipeRemoves(direction(distance))) distance else islandRubber(distance, 10.dp.toPx())
                                scope.launch { motion.drag.snapTo(onAxis(shift)) }
                            }
                        })
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                            onClickLabel = stringResource(if (pill) R.string.swipe_act_expand else R.string.swipe_act_open),
                            onLongClick = { latest.hold() }, onClick = { latest.tap() },
                        )
                        .graphicsLayer {
                            translationX = motion.drag.value.x
                            translationY = motion.drag.value.y
                            alpha = motion.presence.value.coerceIn(0f, 1f) * carried(motion.drag.value)
                            clip = true
                            shape = RoundedCornerShape(motion.corner.value.coerceAtLeast(0f))
                        }
                        .layout { measurable, _ ->
                            val width = motion.width.value.roundToInt().coerceAtLeast(1)
                            val height = motion.height.value.roundToInt().coerceAtLeast(1)
                            // Content is laid out at its final width from the start, so text never rewraps on the way.
                            val placeable = measurable.measure(Constraints())
                            layout(width, height) { placeable.place((width - placeable.width) / 2, 0) }
                        },
                ) {
                    val slot = IslandSlot(primary, form, arrangement.stack, arrangement.waiting)
                    AnimatedContent(
                        targetState = slot,
                        contentKey = { it.form to it.activity.key },
                        contentAlignment = Alignment.TopCenter,
                        transitionSpec = {
                            val nextInStack = initialState.form == targetState.form && targetState.form != IslandForm.Pill &&
                                islandRank(initialState.activity.content) == IslandRank.Message &&
                                islandRank(targetState.activity.content) == IslandRank.Message
                            when {
                                reduce -> (fadeIn(snap()) togetherWith fadeOut(snap())) using null
                                // A new message comes down over the one before it, which steps back into the stack.
                                nextInStack -> ((fadeIn(tween(150, delayMillis = 60)) +
                                    slideInVertically(ChatySprings.message.spec()) { -it / 3 } + scaleIn(ChatySprings.message.spec(), .96f)) togetherWith
                                    (fadeOut(tween(90)) + scaleOut(tween(140), .92f) + slideOutVertically(tween(140)) { it / 6 })) using null
                                // The old content is gone before the new one is readable.
                                else -> (fadeIn(tween(170, delayMillis = 90)) togetherWith fadeOut(tween(80))) using null
                            }
                        },
                        label = "islandContent",
                    ) { shown ->
                        val width = widthOf(shown.activity.content, shown.form)
                        val current = shown.form == form && shown.activity.key == primary.key
                        if (shown.form == IslandForm.Pill) {
                            Box(Modifier.requiredWidth(width.dp).requiredHeight(pillHeight.dp), contentAlignment = Alignment.Center) {
                                IslandPill(shown.activity.content, shown.waiting, palette)
                            }
                        } else {
                            Box(
                                Modifier.requiredWidth(width.dp).wrapContentHeight(Alignment.Top, unbounded = true)
                                    .onSizeChanged { heights[shown.form to shown.activity.key] = it.height.toFloat() },
                            ) {
                                IslandCard(
                                    activity = shown.activity, banner = shown.form == IslandForm.Banner, stack = shown.stack,
                                    waiting = shown.waiting, palette = palette, handlers = latest,
                                    musicControls = look.musicControls, replying = replying && current, cameraDepth = cameraDepth,
                                    padding = (14f * look.styleOf(shown.activity.content).cardH * look.height).coerceAtLeast(8f),
                                )
                            }
                        }
                    }
                }
            }
            val second = beside ?: lastBeside
            if (bubbleDrawn && second != null) {
                val label = islandTitle(second.content)
                Box(
                    Modifier.fillMaxSize().wrapContentSize(Alignment.TopCenter, unbounded = true)
                        .offset { IntOffset((bubbleCentre(motion, pillPx, gap) + motion.drag.value.x).roundToInt(), motion.drag.value.y.roundToInt()) }
                        .size(pillHeight.dp)
                        .graphicsLayer { alpha = (motion.split.value * 2f - 1f).coerceIn(0f, 1f) * motion.presence.value.coerceIn(0f, 1f) }
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { latest.tapSecondary() }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) { IslandBubble(second.content, palette) }
            }
        }
    }
}

/** A shape on its way out under the finger grows fainter. */
private fun Density.carried(drag: Offset): Float = (1f - drag.getDistance() / 300.dp.toPx()).coerceIn(.35f, 1f)

/** From the middle of the island. At rest inside the pill the second shape hides behind its right end. */
private fun bubbleCentre(motion: IslandShapeMotion, diameter: Float, gap: Float): Float =
    motion.width.value / 2f - diameter / 2f + motion.split.value * (gap + diameter)

private fun DrawScope.drawIsland(
    motion: IslandShapeMotion, edges: Float, diameter: Float, gap: Float, edgeStep: Float,
    palette: IslandPalette, outline: Boolean,
) {
    val width = motion.width.value
    val height = motion.height.value
    val corner = CornerRadius(motion.corner.value.coerceIn(0f, minOf(width, height) / 2f))
    val alpha = motion.presence.value.coerceIn(0f, 1f) * carried(motion.drag.value)
    val centre = size.width / 2f + motion.drag.value.x
    val top = motion.drag.value.y
    val left = centre - width / 2f

    // The messages underneath show as edges below the card, never as text on top of each other.
    for (i in 2 downTo 1) {
        val out = (edges - (i - 1)).coerceIn(0f, 1f)
        if (out <= 0f) continue
        val inset = edgeStep * 2f * i
        drawRoundRect(lerp(palette.ink, palette.text, .26f - .08f * i), Offset(left + inset, top + (i - 1 + out) * edgeStep),
            Size((width - inset * 2f).coerceAtLeast(0f), height), corner, alpha = alpha * out)
    }
    drawRoundRect(palette.ink, Offset(left, top), Size(width, height), corner, alpha = alpha)

    val split = motion.split.value
    if (split > 0.02f) {
        val radius = diameter / 2f
        val middle = top + radius
        val from = centre + width / 2f - radius
        val to = centre + bubbleCentre(motion, diameter, gap)
        drawCircle(palette.ink, radius, Offset(to, middle), alpha = alpha)
        val neck = islandNeck(to - from, diameter, ISLAND_NECK_BREAK.dp.toPx())
        if (neck > 0.5f && to > from) {
            // A quadratic passes half way to its control point, so this makes the middle exactly `neck` high.
            val pull = neck * 2f - radius
            drawPath(Path().apply {
                moveTo(from, middle - radius)
                quadraticTo((from + to) / 2f, middle - pull, to, middle - radius)
                lineTo(to, middle + radius)
                quadraticTo((from + to) / 2f, middle + pull, from, middle + radius)
                close()
            }, palette.ink, alpha = alpha)
        }
    }
    if (outline) {
        // Two joined shapes have no single edge to trace, so the line waits until they are apart or one.
        val line = maxOf(1f - split * 8f, (split - .92f) * 12f).coerceIn(0f, 1f) * alpha * .4f
        if (line > 0f) {
            val stroke = 1.dp.toPx()
            drawRoundRect(palette.accent, Offset(left + stroke / 2f, top + stroke / 2f), Size(width - stroke, height - stroke),
                corner, Stroke(stroke), alpha = line)
            if (split > .92f) drawCircle(palette.accent, diameter / 2f - stroke / 2f,
                Offset(centre + bubbleCentre(motion, diameter, gap), top + diameter / 2f), style = Stroke(stroke), alpha = line)
        }
    }
}

package com.example.chat.island.engine

import androidx.compose.animation.core.animateFloat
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
import androidx.compose.animation.core.spring
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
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
    val ink: Color = Color.Black, val still: Boolean = false, val depth: Boolean = true,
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
    val tone by IslandSettings.fillTone.collectAsState()
    val opacity by IslandSettings.fillOpacity.collectAsState()
    val saverOption by IslandSettings.batterySaver.collectAsState()
    val saving = saverOption && rememberPhoneBatterySaver()
    val depth by IslandSettings.depth.collectAsState()
    return IslandLook(scale, width, height, corner, IslandMotionStyle.of(motion), speed, outline && !saving, haptics,
        if (ownAccent) Color(seed) else null, styles, IslandMessageDetail.of(detail), musicControls,
        islandInk(tone, opacity), saving, depth && !saving)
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
        val palette = rememberIslandPalette(look.accent ?: (primary.content as? IslandMode.Media)?.accent?.let { Color(it) }, look.ink, look.still)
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
        // Your picture on the pill (owner, 2026-12-25): with a picture set, the open island grows to the picture's own
        // shape, so a square photo opens a square island and a wide one a wide card. Content still sets the least height.
        val pictureShapeOn by IslandSettings.customImage.collectAsState()
        val pictureAspect by IslandSettings.customImageAspect.collectAsState()
        val target = with(density) {
            val openWidth = if (leaving) pillPx else widthOf(primary.content, form).dp.toPx()
            IslandTarget(
                width = openWidth,
                height = if (pill) pillPx else if (pictureShapeOn && form == IslandForm.Card)
                    maxOf(cardHeight, openWidth / pictureAspect.coerceIn(0.8f, 3f)).coerceAtMost(openWidth * 1.15f) else cardHeight,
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
                    val (widthWait, heightWait) = if (reduce) 0L to 0L else islandAxisDelays(look.motion, opening)
                    joinAll(
                        launch { if (widthWait > 0) kotlinx.coroutines.delay(widthWait); motion.width.animateTo(to.width, spring) },
                        launch { if (heightWait > 0) kotlinx.coroutines.delay(heightWait); motion.height.animateTo(to.height, spring) },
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
        // On unlock the island grows out of the camera hole (owner, 2026-12-25): it starts as a small circle where
        // the camera sits, swells into a round drop, then stretches out to both sides, instead of arriving from
        // anywhere else.
        val unlockScope = rememberCoroutineScope()
        val unlockContext = androidx.compose.ui.platform.LocalContext.current
        DisposableEffect(unlockContext, reduce) {
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                    if (reduce) return
                    unlockScope.launch {
                        val hole = pillPx * 0.62f
                        motion.width.snapTo(hole); motion.height.snapTo(hole); motion.corner.snapTo(hole / 2f)
                        motion.presence.snapTo(1f)
                        // First the circle swells to the pill's height, still round.
                        joinAll(
                            launch { motion.width.animateTo(pillPx, spring(dampingRatio = 0.55f, stiffness = 520f)) },
                            launch { motion.height.animateTo(pillPx, spring(dampingRatio = 0.55f, stiffness = 520f)) },
                            launch { motion.corner.animateTo(pillPx / 2f, spring(dampingRatio = 0.55f, stiffness = 520f)) },
                        )
                        // Then it stretches sideways into the island it should be.
                        val to = goal
                        joinAll(
                            launch { motion.width.animateTo(to.width, spring(dampingRatio = 0.68f, stiffness = 300f)) },
                            launch { motion.height.animateTo(to.height, spring(dampingRatio = 0.72f, stiffness = 300f)) },
                            launch { motion.corner.animateTo(to.corner, spring(dampingRatio = 0.72f, stiffness = 300f)) },
                        )
                    }
                }
            }
            val filter = android.content.IntentFilter(android.content.Intent.ACTION_USER_PRESENT)
            runCatching { androidx.core.content.ContextCompat.registerReceiver(unlockContext, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED) }
            onDispose { runCatching { unlockContext.unregisterReceiver(receiver) } }
        }

        // The second activity is remembered while it flows back into the pill.
        val beside = arrangement.secondary.takeIf { state.phase == IslandPhase.MinimalPair }
        var lastBeside by remember { mutableStateOf(beside) }
        SideEffect { if (beside != null) lastBeside = beside }
        val bubbleDrawn by remember { derivedStateOf { motion.split.value > 0.02f } }
        val edges = animateFloatAsState(target.edges.toFloat(), ChatySprings.message.fraction(reduce), label = "islandStack")

        val customImageOn by IslandSettings.customImage.collectAsState()
        val customImageRev by IslandSettings.customImageRev.collectAsState()
        val islandContext = androidx.compose.ui.platform.LocalContext.current
        val islandPicture = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, customImageOn, customImageRev) {
            value = if (!customImageOn) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { android.graphics.BitmapFactory.decodeFile(java.io.File(islandContext.filesDir, "island_bg.png").path)?.asImageBitmap() }.getOrNull()
            }
        }
        // Festival decorations on the pill itself, swaying slowly (owner, 2026-12-25). Read in the draw phase only.
        val festivalNow = rememberIslandFestival()
        val festivalLoop = androidx.compose.animation.core.rememberInfiniteTransition(label = "islandFestival")
        val festivalSway = festivalLoop.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(if (festivalNow != null && !reduce) 3600 else 600_000, easing = androidx.compose.animation.core.LinearEasing)), label = "islandFestivalT")
        val frameId by IslandSettings.edgeFrame.collectAsState()
        val frameThick by IslandSettings.frameThickness.collectAsState()
        val frameLight by IslandSettings.frameIntensity.collectAsState()
        val frameSpeed by IslandSettings.frameSpeed.collectAsState()
        val frame = if (look.still) IslandEdgeFrame.Off else IslandEdgeFrame.of(frameId)
        val frameLoop = androidx.compose.animation.core.rememberInfiniteTransition(label = "islandFrame")
        val frameT = frameLoop.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(if (frame != IslandEdgeFrame.Off && !reduce) (3200 / frameSpeed.coerceIn(0.2f, 3f)).toInt() else 600_000,
                easing = androidx.compose.animation.core.LinearEasing)), label = "islandFrameT")
        val framePx = with(density) { frameThick.dp.toPx() }
        val liquidOn by IslandSettings.batteryLiquid.collectAsState()
        val charging = (primary.content as? IslandMode.Charging)?.takeIf { liquidOn && it.connected && !look.still }
        val liquidT = frameLoop.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(if (charging != null && !reduce) 2400 else 600_000, easing = androidx.compose.animation.core.LinearEasing)), label = "islandLiquidT")
        // Notification arrival (owner's island spec): the island swells briefly as it takes a new message in, and/or a
        // soft ring spreads out from it. Off by default; still under battery saver and reduced motion.
        val arrival by IslandSettings.arrivalEffect.collectAsState()
        val swell = remember { Animatable(0f) }
        val ring = remember { Animatable(1f) }
        val arrivalKey = (primary.content as? IslandMode.Notification)?.let { primary.key + ":" + primary.since }
        LaunchedEffect(arrivalKey) {
            if (arrivalKey == null || arrival == 0 || reduce || look.still) return@LaunchedEffect
            if (arrival == 1 || arrival == 3) launch {
                swell.snapTo(0f)
                swell.animateTo(1f, androidx.compose.animation.core.tween(140))
                swell.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 380f))
            }
            if (arrival == 2 || arrival == 3) launch { ring.snapTo(0f); ring.animateTo(1f, androidx.compose.animation.core.tween(900)) }
        }
        val ringReach = with(density) { 26.dp.toPx() }
        Box(
            modifier.fillMaxSize()
                .graphicsLayer {
                    val g = swell.value
                    scaleX = 1f + g * 0.05f; scaleY = 1f + g * 0.14f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }
                .drawBehind {
                if (ring.value < 1f) {
                    val w = motion.width.value; val h = motion.height.value
                    val grow = ring.value * ringReach
                    val left = size.width / 2f + motion.drag.value.x - w / 2f - grow
                    drawRoundRect(palette.accent.copy(alpha = (1f - ring.value) * 0.45f), androidx.compose.ui.geometry.Offset(left, motion.drag.value.y - grow * 0.4f),
                        androidx.compose.ui.geometry.Size(w + grow * 2f, h + grow * 1.4f),
                        androidx.compose.ui.geometry.CornerRadius(motion.corner.value + grow),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx() * (1f - ring.value * 0.6f)))
                }
                drawIsland(motion, edges.value, pillPx, gap, edgeStep, palette, look.outline, look.depth, islandPicture.value)
                if (charging != null) {
                    // Battery liquid: the pill fills from the bottom to the battery level, with a gentle wave on top.
                    val w = motion.width.value; val h = motion.height.value
                    val left = size.width / 2f + motion.drag.value.x - w / 2f; val top = motion.drag.value.y
                    val level = (charging.percent / 100f).coerceIn(0.04f, 1f)
                    val tint = when { charging.percent >= 50 -> Color(0xFF34C759); charging.percent >= 20 -> Color(0xFFFFB020); else -> Color(0xFFFF453A) }
                    val clip = androidx.compose.ui.graphics.Path().apply {
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, left + w, top + h, androidx.compose.ui.geometry.CornerRadius(motion.corner.value.coerceIn(0f, minOf(w, h) / 2f))))
                    }
                    clipPath(clip) {
                        val surface = top + h * (1f - level)
                        val amp = h * 0.06f
                        val wave = androidx.compose.ui.graphics.Path().apply {
                            moveTo(left, top + h); lineTo(left, surface)
                            var x = 0f
                            while (x <= w) {
                                lineTo(left + x, surface + amp * kotlin.math.sin((x / w) * 4f * Math.PI.toFloat() + liquidT.value * 2f * Math.PI.toFloat()))
                                x += 4f
                            }
                            lineTo(left + w, top + h); close()
                        }
                        drawPath(wave, tint.copy(alpha = 0.32f * motion.presence.value.coerceIn(0f, 1f)))
                    }
                }
                if (frame != IslandEdgeFrame.Off) {
                    val w = motion.width.value; val h = motion.height.value
                    val a = motion.presence.value.coerceIn(0f, 1f) * carried(motion.drag.value)
                    drawIslandEdgeFrame(frame, size.width / 2f + motion.drag.value.x - w / 2f, motion.drag.value.y, w, h,
                        motion.corner.value.coerceIn(0f, minOf(w, h) / 2f), frameT.value, framePx, frameLight, a)
                }
                if (festivalNow != null) {
                    val w = motion.width.value; val h = motion.height.value
                    val a = motion.presence.value.coerceIn(0f, 1f) * carried(motion.drag.value)
                    drawIslandFestival(festivalNow.id, size.width / 2f + motion.drag.value.x - w / 2f, motion.drag.value.y, w, h, a, festivalSway.value)
                }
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
    palette: IslandPalette, outline: Boolean, depth: Boolean = true, picture: androidx.compose.ui.graphics.ImageBitmap? = null,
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
    if (depth && alpha > 0.01f) {
        // A soft shadow under the pill, offset down, so it reads as floating above the screen.
        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.TRANSPARENT
                setShadowLayer(14.dp.toPx(), 0f, 6.dp.toPx(), android.graphics.Color.argb((110 * alpha).toInt(), 0, 0, 0))
            }
            canvas.nativeCanvas.drawRoundRect(left + 4.dp.toPx(), top + 2.dp.toPx(), left + width - 4.dp.toPx(), top + height,
                corner.x, corner.y, paint)
        }
    }
    drawRoundRect(palette.ink, Offset(left, top), Size(width, height), corner, alpha = alpha)
    if (picture != null && alpha > 0.01f && height > 4f) {
        // The person's picture fills the island, centred and cropped like CSS cover, with a dark veil so the white
        // text stays readable. As the island opens, the same picture grows with it.
        val path = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, left + width, top + height, corner)) }
        clipPath(path) {
            val scale = maxOf(width / picture.width, height / picture.height)
            val w = picture.width * scale; val h = picture.height * scale
            drawImage(picture, srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                srcSize = androidx.compose.ui.unit.IntSize(picture.width, picture.height),
                dstOffset = androidx.compose.ui.unit.IntOffset((centre - w / 2f).roundToInt(), (top + (height - h) / 2f).roundToInt()),
                dstSize = androidx.compose.ui.unit.IntSize(w.roundToInt(), h.roundToInt()), alpha = alpha)
            drawRect(Color.Black.copy(alpha = .42f * alpha), Offset(left, top), Size(width, height))
        }
    }
    if (depth && alpha > 0.01f && height > 4f) {
        // Light from above on the upper half, a darker lower edge, and a thin bright rim along the top: a raised pill.
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.White.copy(alpha = .03f), Color.Transparent),
            startY = top, endY = top + height * .6f), Offset(left, top), Size(width, height), corner, alpha = alpha)
        drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .35f)),
            startY = top + height * .55f, endY = top + height), Offset(left, top), Size(width, height), corner, alpha = alpha)
        val rim = .8.dp.toPx()
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .38f), Color.White.copy(alpha = .04f), Color.White.copy(alpha = .10f)),
            startY = top, endY = top + height), Offset(left + rim / 2f, top + rim / 2f), Size(width - rim, height - rim), corner, style = Stroke(rim), alpha = alpha)
    }

    val split = motion.split.value
    if (split > 0.02f) {
        val full = diameter / 2f
        val middle = top + full
        val from = centre + width / 2f - full
        val to = centre + bubbleCentre(motion, diameter, gap)
        // The new cell starts smaller inside the island's end and swells to full size as it pulls away.
        val radius = full * (0.62f + 0.38f * split.coerceIn(0f, 1f))
        drawCircle(palette.ink, radius, Offset(to, middle), alpha = alpha)
        val neck = islandNeck(to - from, diameter, ISLAND_NECK_BREAK.dp.toPx())
        if (neck > 0.5f && to > from) {
            // A quadratic passes half way to its control point, so this makes the middle exactly `neck` high.
            val pull = neck * 2f - (full + radius) / 2f
            drawPath(Path().apply {
                moveTo(from, middle - full)
                quadraticTo((from + to) / 2f, middle - pull, to, middle - radius)
                lineTo(to, middle + radius)
                quadraticTo((from + to) / 2f, middle + pull, from, middle + full)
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

package com.example.chat.ui.calls

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyHapticsPort
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.specOrSnap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Share of the travel that counts as meant. Below it the control returns home. */
internal const val CALL_COMMIT_SHARE = 0.72f

/** Which end a release belongs to: 1, -1, or 0 for neither. */
internal fun callCommitSide(offset: Float, start: Float, end: Float): Int = when {
    end > 0f && offset >= end * CALL_COMMIT_SHARE -> 1
    start < 0f && offset <= start * CALL_COMMIT_SHARE -> -1
    else -> 0
}

/** Position of one answer control. Written by the finger and by one settling animation, never both. */
@Stable
internal class CommitDragState {
    var offset by mutableFloatStateOf(0f)
        internal set
    /** True from a committed release until the control has gone home, so one gesture answers once. */
    var committed by mutableStateOf(false)
        internal set
    internal var held by mutableStateOf(false)
    internal var settling: Job? = null
}

/**
 * Follows the finger 1:1 along one axis between [start] and [end]. A release past the threshold calls
 * [onCommit] once with the side; anything else springs home with the finger's velocity. Attach it to
 * the part that does not move, and use [canStart] to say where the handle is.
 */
@Composable
internal fun Modifier.commitDrag(
    state: CommitDragState, orientation: Orientation, start: Float, end: Float, enabled: Boolean,
    canStart: (Offset) -> Boolean = { true }, onCommit: (Int) -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val reduce = callMotion().reduce
    val commit by rememberUpdatedState(onCommit)
    val allowed by rememberUpdatedState(enabled)
    val starts by rememberUpdatedState(canStart)
    return pointerInput(state, orientation, start, end, reduce) {
        val horizontal = orientation == Orientation.Horizontal
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!allowed || state.committed || !starts(down.position)) return@awaitEachGesture
            state.settling?.cancel()
            state.held = true
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var past = false
            fun follow(change: PointerInputChange, delta: Float) {
                tracker.addPosition(change.uptimeMillis, change.position)
                change.consume()
                state.offset = (state.offset + delta).coerceIn(start, end)
                val now = callCommitSide(state.offset, start, end) != 0
                if (now && !past) ChatyHapticsPort.threshold(view)
                past = now
            }
            val first = if (horizontal) awaitHorizontalTouchSlopOrCancellation(down.id) { c, over -> follow(c, over) }
                else awaitVerticalTouchSlopOrCancellation(down.id) { c, over -> follow(c, over) }
            val finished = first != null && if (horizontal) horizontalDrag(first.id) { follow(it, it.positionChange().x) }
                else verticalDrag(first.id) { follow(it, it.positionChange().y) }
            state.held = false
            val side = if (finished && allowed) callCommitSide(state.offset, start, end) else 0
            val speed = tracker.calculateVelocity().let { if (horizontal) it.x else it.y }
            if (side != 0) { state.committed = true; commit(side) }
            state.settling = scope.launch {
                val goal = if (side > 0) end else if (side < 0) start else 0f
                animate(state.offset, goal, speed, ChatySprings.swipeReturn.specOrSnap(reduce)) { v, _ ->
                    state.offset = v.coerceIn(start, end)
                }
                if (side != 0) {
                    // The screen normally leaves first. If answering was refused, the control comes back.
                    delay(900)
                    animate(state.offset, 0f, 0f, ChatySprings.swipeReturn.specOrSnap(reduce)) { v, _ -> state.offset = v }
                    state.committed = false
                }
            }
        }
    }
}

/** The spoken form of an answer gesture: a button, plus a named action for the other choice. */
private fun Modifier.answerSemantics(label: String, enabled: Boolean, onAnswer: () -> Unit, onDecline: (() -> Unit)?): Modifier =
    clearAndSetSemantics {
        contentDescription = label
        role = Role.Button
        if (!enabled) disabled() else {
            onClick("Answer call") { onAnswer(); true }
            customActions = listOfNotNull(
                CustomAccessibilityAction("Answer call") { onAnswer(); true },
                onDecline?.let { CustomAccessibilityAction("Decline call") { it(); true } },
            )
        }
    }

/** Light travelling through the words. Still, and fully legible, with reduced motion. */
@Composable
private fun Modifier.hintShimmer(active: Boolean): Modifier {
    if (!active || !callMotion().loops) return this
    val sweep = rememberInfiniteTransition(label = "answer-hint").animateFloat(
        -0.4f, 1.4f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "answer-hint-x",
    )
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val x = sweep.value * size.width
        val half = size.width * 0.28f
        // Keeps the words, dims them away from the light.
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Black.copy(alpha = 0.62f), Color.Black, Color.Black.copy(alpha = 0.62f)), startX = x - half, endX = x + half,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
}

/** Slide to answer. A visible track, a green handle, and words that make room for it. */
@Composable
internal fun AnswerSlider(
    palette: CallPalette, enabled: Boolean, onAnswer: () -> Unit, onDecline: () -> Unit,
    modifier: Modifier = Modifier, track: Modifier = Modifier.clip(CircleShape).background(palette.track),
) {
    val state = remember { CommitDragState() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxWidth().height(80.dp).then(track).testTag("answer_slider"), contentAlignment = Alignment.CenterStart) {
            val density = LocalDensity.current
            val travel = with(density) { (maxWidth - 80.dp).coerceAtLeast(40.dp).toPx() }
            val handle = with(density) { 96.dp.toPx() }
            Box(Modifier.matchParentSize().drawBehind {
                // The passed part of the track fills with the answer colour.
                val r = size.height / 2f
                drawRoundRect(palette.accept.copy(alpha = 0.55f * (state.offset / travel).coerceIn(0f, 1f)),
                    size = Size(state.offset + size.height, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            })
            Text(
                "Slide to answer",
                Modifier.fillMaxWidth().padding(start = 84.dp, end = 24.dp)
                    .graphicsLayer { alpha = (1f - 1.8f * state.offset / travel).coerceIn(0f, 1f) }
                    .hintShimmer(active = enabled && !state.held).clearAndSetSemantics { },
                color = palette.ink, fontSize = 19.sp, fontWeight = FontWeight.W500, textAlign = TextAlign.Center, maxLines = 2,
            )
            Box(
                Modifier.padding(start = 6.dp).offset { IntOffset(state.offset.roundToInt(), 0) }.size(68.dp)
                    .clip(CircleShape).background(palette.accept),
                contentAlignment = Alignment.Center,
            ) { ChatyIcon(ChatyIconId.callAudio, size = 32.dp, color = palette.onAccept) }
            Box(
                Modifier.matchParentSize()
                    .commitDrag(state, Orientation.Horizontal, 0f, travel, enabled, { it.x <= handle }) { onAnswer() }
                    .answerSemantics("Slide to answer", enabled, onAnswer, onDecline),
            )
        }
    }
}

/** One pill, two ends: right answers, left declines. The handle takes the colour of the end it nears. */
@Composable
internal fun AnswerPill(palette: CallPalette, enabled: Boolean, onAnswer: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    val state = remember { CommitDragState() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxWidth().height(96.dp).clip(CircleShape).background(palette.panel).testTag("answer_pill"), contentAlignment = Alignment.Center) {
            val density = LocalDensity.current
            val travel = with(density) { ((maxWidth - 104.dp) / 2).coerceAtLeast(32.dp).toPx() }
            val grab = with(density) { 64.dp.toPx() }
            val centre = with(density) { (maxWidth / 2).toPx() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Decline", Modifier.graphicsLayer { alpha = (1f + state.offset / travel * 1.4f).coerceIn(0f, 1f) },
                    color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.W600, maxLines = 1)
                Text("Answer", Modifier.graphicsLayer { alpha = (1f - state.offset / travel * 1.4f).coerceIn(0f, 1f) },
                    color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.W600, maxLines = 1)
            }
            Box(
                Modifier.offset { IntOffset(state.offset.roundToInt(), 0) }.size(width = 88.dp, height = 72.dp).clip(CircleShape).drawBehind {
                    val p = (state.offset / travel).coerceIn(-1f, 1f)
                    drawRect(lerp(palette.controlOn, if (p < 0f) palette.decline else palette.accept, abs(p)))
                },
                contentAlignment = Alignment.Center,
            ) { ChatyIcon(ChatyIconId.callAudio, Modifier.graphicsLayer { rotationZ = 135f * (-state.offset / travel).coerceIn(0f, 1f) }, size = 32.dp, color = palette.controlOnInk) }
            Box(
                Modifier.matchParentSize()
                    .commitDrag(state, Orientation.Horizontal, -travel, travel, enabled, { abs(it.x - centre) <= grab }) { if (it > 0) onAnswer() else onDecline() }
                    .answerSemantics("Swipe right to answer, left to decline", enabled, onAnswer, onDecline),
            )
        }
    }
}

/** Swipe up to answer, down to decline. The button lifts now and then while the phone rings. */
@Composable
internal fun AnswerLift(palette: CallPalette, enabled: Boolean, onAnswer: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    val state = remember { CommitDragState() }
    val motion = callMotion()
    val travel = with(LocalDensity.current) { 104.dp.toPx() }
    var lift by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(motion, enabled, state.held) {
        lift = 0f
        if (motion.loops && enabled && !state.held) while (true) {
            delay(1800)
            animate(0f, -0.16f * travel, 0f, tween(260)) { v, _ -> lift = v }
            animate(lift, 0f, 0f, ChatySprings.reaction.specOrSnap(false)) { v, _ -> lift = v }
        }
    }
    Box(modifier.fillMaxWidth().height(248.dp).testTag("answer_lift"), contentAlignment = Alignment.Center) {
        Text("Swipe up to answer", Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = (1f + 2f * state.offset / travel).coerceIn(0f, 1f) }.clearAndSetSemantics { },
            color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.W500)
        Text("Swipe down to decline", Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = (1f - 2f * state.offset / travel).coerceIn(0f, 1f) }.clearAndSetSemantics { },
            color = palette.inkSoft, fontSize = 14.sp)
        Box(
            Modifier.offset { IntOffset(0, (state.offset + lift).roundToInt()) }.size(76.dp).clip(CircleShape).drawBehind {
                val p = (state.offset / travel).coerceIn(-1f, 1f)
                drawRect(lerp(palette.controlOn, if (p > 0f) palette.decline else palette.accept, abs(p)))
            },
            contentAlignment = Alignment.Center,
        ) { ChatyIcon(ChatyIconId.callAudio, Modifier.graphicsLayer { rotationZ = 135f * (state.offset / travel).coerceIn(0f, 1f) }, size = 34.dp, color = palette.controlOnInk) }
        Box(
            Modifier.size(width = 160.dp, height = 248.dp)
                .commitDrag(state, Orientation.Vertical, -travel, travel, enabled, { abs(it.y - size124(travel)) <= travel }) { if (it < 0) onAnswer() else onDecline() }
                .answerSemantics("Swipe up to answer, down to decline", enabled, onAnswer, onDecline),
        )
    }
}

/** Middle of the 248 dp lane, from the 104 dp travel already in pixels. */
private fun size124(travel: Float): Float = travel / 104f * 124f

/** The caller's portrait is the handle: pull it down to answer, up to decline. The ring fills on the way. */
@Composable
internal fun AnswerRing(
    person: CallPerson, palette: CallPalette, enabled: Boolean, onAnswer: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier,
) {
    val state = remember { CommitDragState() }
    val density = LocalDensity.current
    val travel = with(density) { 112.dp.toPx() }
    val middle = with(density) { 200.dp.toPx() }
    val reach = with(density) { 72.dp.toPx() }
    Box(modifier.fillMaxWidth().height(400.dp).testTag("answer_ring"), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().drawBehind {
            val step = 14.dp.toPx()
            for (dir in listOf(-1, 1)) for (i in 0..2) drawCircle(
                palette.ink.copy(alpha = 0.55f - 0.12f * i), 2.5.dp.toPx(), Offset(size.width / 2, size.height / 2 + dir * (92.dp.toPx() + i * step)),
            )
        })
        RingTarget("Decline", ChatyIconId.callEnd, palette.decline, palette.onDecline, palette, Modifier.align(Alignment.TopCenter)) { (-state.offset / travel) }
        RingTarget("Answer", ChatyIconId.callAudio, palette.accept, palette.onAccept, palette, Modifier.align(Alignment.BottomCenter)) { (state.offset / travel) }
        Box(
            Modifier.offset { IntOffset(0, state.offset.roundToInt()) }.size(144.dp).drawBehind {
                val stroke = 5.dp.toPx()
                val inset = stroke / 2
                val box = Size(size.width - stroke, size.height - stroke)
                drawArc(palette.ink.copy(alpha = 0.22f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
                val p = state.offset / (travel * CALL_COMMIT_SHARE)
                drawArc(if (p < 0f) palette.decline else palette.accept, -90f, 360f * p.coerceIn(-1f, 1f), false,
                    Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Round))
            },
            contentAlignment = Alignment.Center,
        ) { CallPortrait(person, 124.dp, palette, ringing = !state.held) }
        Box(
            Modifier.size(width = 200.dp, height = 400.dp)
                .commitDrag(state, Orientation.Vertical, -travel, travel, enabled, { abs(it.y - middle) <= reach }) { if (it > 0) onAnswer() else onDecline() }
                .answerSemantics("Pull down to answer, up to decline", enabled, onAnswer, onDecline),
        )
    }
}

@Composable
private fun RingTarget(label: String, icon: ChatyIconId, fill: Color, ink: Color, palette: CallPalette, modifier: Modifier, near: () -> Float) {
    Row(modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.graphicsLayer { val s = 1f + 0.18f * near().coerceIn(0f, 1f); scaleX = s; scaleY = s }.size(52.dp).clip(CircleShape).background(fill),
            contentAlignment = Alignment.Center,
        ) { ChatyIcon(icon, size = 26.dp, color = ink) }
        Spacer(Modifier.width(10.dp))
        Text(label, color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.W600)
    }
}

/** Swipe out of the circle in any direction. The halo grows under the finger until it counts. */
@Composable
internal fun SwipeOutAction(
    label: String, icon: ChatyIconId, fill: Color, ink: Color, palette: CallPalette, enabled: Boolean, onCommit: () -> Unit, modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val motion = callMotion()
    val commit by rememberUpdatedState(onCommit)
    val allowed by rememberUpdatedState(enabled)
    var reach by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val spent = remember { booleanArrayOf(false) }
    val need = with(LocalDensity.current) { 76.dp.toPx() }
    val pulse = if (motion.loops && enabled && !held) rememberInfiniteTransition(label = "swipe-out").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1900)), label = "swipe-out-halo",
    ) else null
    Column(
        modifier.width(120.dp).clearAndSetSemantics {
            contentDescription = "$label call"
            role = Role.Button
            if (enabled) onClick("$label call") { commit(); true } else disabled()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(120.dp).pointerInput(need, motion) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!allowed || spent[0]) return@awaitEachGesture
                    var travelled = Offset.Zero
                    var past = false
                    held = true
                    fun follow(change: PointerInputChange, delta: Offset) {
                        change.consume()
                        travelled += delta
                        reach = (travelled.getDistance() / need).coerceIn(0f, 1.25f)
                        if (reach >= 1f && !past) ChatyHapticsPort.threshold(view)
                        past = reach >= 1f
                    }
                    val first = awaitTouchSlopOrCancellation(down.id) { c, over -> follow(c, over) }
                    val finished = first != null && drag(first.id) { follow(it, it.positionChange()) }
                    held = false
                    val answered = finished && past && allowed
                    if (answered) { spent[0] = true; commit() }
                    scope.launch {
                        if (answered) delay(900)
                        animate(reach, 0f, 0f, ChatySprings.swipeReturn.specOrSnap(motion.reduce)) { v, _ -> if (!held) reach = v.coerceAtLeast(0f) }
                        if (answered) spent[0] = false
                    }
                }
            }.drawBehind {
                val r = 36.dp.toPx()
                val t = pulse?.value
                if (t != null) drawCircle(fill.copy(alpha = 0.30f * (1f - t)), r * (1f + 0.6f * t))
                drawCircle(fill.copy(alpha = 0.26f), r + 6.dp.toPx() + reach * need)
                drawCircle(fill, r)
            },
            contentAlignment = Alignment.Center,
        ) { ChatyIcon(icon, size = 34.dp, color = ink) }
        Text(label, color = palette.ink, fontSize = 14.sp, fontWeight = FontWeight.W500)
    }
}

/** A full-width lane that is swiped along its own arrows. Words and arrows only. */
@Composable
internal fun AnswerLane(
    label: String, towardsEnd: Boolean, color: Color, palette: CallPalette, enabled: Boolean, onCommit: () -> Unit, modifier: Modifier = Modifier,
) {
    val state = remember { CommitDragState() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = 72.dp).testTag("answer_lane_$label"), contentAlignment = if (towardsEnd) Alignment.CenterStart else Alignment.CenterEnd) {
            val travel = with(LocalDensity.current) { (maxWidth * 0.5f).toPx() }
            Row(
                Modifier.offset { IntOffset(state.offset.roundToInt(), 0) }.padding(vertical = 12.dp).clearAndSetSemantics { },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val arrows: @Composable () -> Unit = {
                    for (i in 0..2) ChatyIcon(
                        ChatyIconId.chevronRight,
                        Modifier.graphicsLayer {
                            rotationZ = if (towardsEnd) 0f else 180f
                            val step = if (towardsEnd) i else 2 - i
                            alpha = (0.95f - 0.28f * step + abs(state.offset) / travel).coerceIn(0f, 1f)
                        },
                        size = 26.dp, color = color,
                    )
                }
                val word: @Composable () -> Unit = { Text(label, color = palette.ink, fontSize = 28.sp, fontWeight = FontWeight.W300, maxLines = 1) }
                if (towardsEnd) { word(); Spacer(Modifier.width(14.dp)); arrows() } else { arrows(); Spacer(Modifier.width(14.dp)); word() }
            }
            Box(
                Modifier.matchParentSize()
                    .commitDrag(state, Orientation.Horizontal, if (towardsEnd) 0f else -travel, if (towardsEnd) travel else 0f, enabled) { onCommit() }
                    .clearAndSetSemantics {
                        contentDescription = if (towardsEnd) "$label, swipe right" else "$label, swipe left"
                        role = Role.Button
                        if (enabled) onClick("$label call") { onCommit(); true } else disabled()
                    },
            )
        }
    }
}

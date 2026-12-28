package com.example.chat.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.launch

/**
 * Measured positions of the items one moving indicator travels between. Measuring keeps the
 * indicator right for uneven widths, a centre action, right-to-left layouts and scaled previews.
 */
@Stable
class LiquidIndicatorState internal constructor() {
    private var host: LayoutCoordinates? = null
    private val items = HashMap<Int, LayoutCoordinates>()
    private var revision by mutableIntStateOf(0)

    internal fun placeHost(coordinates: LayoutCoordinates) {
        host = coordinates
        bump()
    }

    internal fun placeItem(index: Int, coordinates: LayoutCoordinates) {
        items[index] = coordinates
        bump()
    }

    private fun bump() = Snapshot.withoutReadObservation { revision += 1 }

    /** Bounds of [index] in the host's own coordinates, or null while either is unplaced. */
    fun bounds(index: Int): Rect? {
        @Suppress("UNUSED_EXPRESSION") revision
        val h = host?.takeIf { it.isAttached } ?: return null
        val item = items[index]?.takeIf { it.isAttached } ?: return null
        return h.localBoundingBoxOf(item, clipBounds = false)
    }
}

@Composable
fun rememberLiquidIndicatorState(vararg keys: Any?): LiquidIndicatorState = remember(*keys) { LiquidIndicatorState() }

fun Modifier.liquidIndicatorHost(state: LiquidIndicatorState): Modifier = onGloballyPositioned(state::placeHost)

fun Modifier.liquidIndicatorItem(state: LiquidIndicatorState, index: Int): Modifier =
    onGloballyPositioned { state.placeItem(index, it) }

/**
 * Draws one indicator behind the host's content. [travel] is read in the draw phase only, so
 * following a finger never recomposes the dock. Null or absent travel rests on [selectedIndex].
 */
fun Modifier.liquidIndicator(
    state: LiquidIndicatorState,
    selectedIndex: Int,
    travel: (() -> LiquidTravel?)? = null,
    draw: DrawScope.(bounds: Rect, thickness: Float) -> Unit,
): Modifier = drawBehind {
    val move = travel?.invoke() ?: LiquidTravel(selectedIndex, selectedIndex, 0f)
    val from = state.bounds(move.fromIndex) ?: return@drawBehind
    val to = state.bounds(move.toIndex) ?: from
    val span = LiquidIndicatorPolicy.span(LiquidSpan(from.left, from.right), LiquidSpan(to.left, to.right), move.fraction)
    val resting = from.width + (to.width - from.width) * move.fraction
    draw(
        Rect(span.left, from.top + (to.top - from.top) * move.fraction, span.right, from.bottom + (to.bottom - from.bottom) * move.fraction),
        LiquidIndicatorPolicy.thickness(span, resting),
    )
}

/**
 * Spring-driven span for controls with no drag behind them. Each edge has its own spring; a new
 * target takes over from the current position and velocity. The first placement does not animate.
 */
@Composable
fun rememberLiquidSpan(target: LiquidSpan?, reduceMotion: Boolean): State<LiquidSpan?> {
    val left = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(target, reduceMotion) {
        val end = target ?: return@LaunchedEffect
        if (!placed || reduceMotion) {
            left.snapTo(end.left)
            right.snapTo(end.right)
            placed = true
            return@LaunchedEffect
        }
        val movingRight = end.left + end.right >= left.value + right.value
        val (leftSpring, rightSpring) =
            if (movingRight) ChatySprings.liquidTrail to ChatySprings.liquidLead
            else ChatySprings.liquidLead to ChatySprings.liquidTrail
        launch { left.animateTo(end.left, leftSpring.spec(0.5f)) }
        launch { right.animateTo(end.right, rightSpring.spec(0.5f)) }
    }
    return remember {
        derivedStateOf {
            if (!placed) null else LiquidSpan(minOf(left.value, right.value), maxOf(left.value, right.value))
        }
    }
}

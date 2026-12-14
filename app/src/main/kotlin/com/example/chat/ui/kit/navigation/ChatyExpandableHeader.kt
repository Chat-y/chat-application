package com.example.chat.ui.kit.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.example.chat.ui.kit.ChatyDimens
import com.example.chat.ui.kit.ChatyMotionSpec
import com.example.chat.ui.kit.motionDurationMs
import com.example.chat.ui.navigation.referenceHeaderScrollOffset

/**
 * The mechanism behind an expanding header, with no design in it.
 *
 * The app has had three attempts at this and every one was switched off: the One UI shell pins
 * the fraction to zero, the iOS shell pins it to zero, and the identity region of the third
 * header is commented out. What was missing is a state holder that is not owned by a shell, so
 * the page that actually scrolls can drive it.
 *
 * [offsetPx] is the collapsed distance, always zero or negative. [collapse] is the 0..1 fraction
 * the header draws from. The scroll math is the existing, tested
 * [referenceHeaderScrollOffset], so the behaviour that HeaderScrollPolicyTest pins is reused
 * rather than re-derived.
 *
 * Nothing constructs this yet; the Home header migrates in the next step.
 */
@Stable
class ChatyHeaderState(
    /** Distance the header can collapse over, in pixels. Zero means it cannot collapse. */
    val collapseRangePx: Float,
    initialOffsetPx: Float = 0f,
) {
    var offsetPx by mutableFloatStateOf(initialOffsetPx.coerceIn(-collapseRangePx.coerceAtLeast(0f), 0f))
        private set

    /** 0 when fully expanded, 1 when fully collapsed. */
    val collapse: Float
        get() = if (collapseRangePx <= 0f) 0f else (-offsetPx / collapseRangePx).coerceIn(0f, 1f)

    /** True while any part of the header is still expanded. */
    val isExpanded: Boolean get() = collapse < 1f

    /**
     * Feed a vertical scroll delta; returns the amount this header consumed so the caller can
     * report it back to the scroll system and the list does not also move by that amount.
     */
    fun scrollBy(availableY: Float): Float {
        if (collapseRangePx <= 0f) return 0f
        val before = offsetPx
        offsetPx = referenceHeaderScrollOffset(before, availableY, collapseRangePx)
        return offsetPx - before
    }

    /** Drive the header directly, for a tab tap or a restored position. */
    fun snapTo(collapse: Float) {
        offsetPx = -(collapse.coerceIn(0f, 1f) * collapseRangePx)
    }
}

/**
 * Remembered header state for one page.
 *
 * Not saved: the collapse is derived from where the list is scrolled, and the list state that
 * survives configuration change already restores that. Saving the fraction too would let the two
 * disagree after a rotation, with the header collapsed over a list at the top.
 */
@Composable
fun rememberChatyHeaderState(collapseRangePx: Float): ChatyHeaderState =
    remember(collapseRangePx) { ChatyHeaderState(collapseRangePx) }

/**
 * A header that gives up its height as the page scrolls, drawn as two layers rather than one
 * scaled layer: the expanded content fades and is clipped away, and the collapsed content fades
 * in. A layer that is fully transparent is not composed, so an invisible control can never take
 * a tap.
 *
 * Heights come from the dimension tokens and are passed in, because the recording decides the
 * real numbers and this must not guess them.
 */
@Composable
fun ChatyExpandableHeader(
    state: ChatyHeaderState,
    expanded: @Composable () -> Unit,
    collapsed: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    expandedHeight: Dp = ChatyDimens.compactIdentityHeightDp.dp,
    collapsedHeight: Dp = ChatyDimens.actionBarHeightDp.dp,
    animated: Boolean = true,
) {
    val target = state.collapse
    val collapse by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = if (animated) motionDurationMs(ChatyMotionSpec.FAST_MS) else 0),
        label = "chatyHeaderCollapse",
    )
    val headerHeight = lerp(expandedHeight, collapsedHeight, collapse)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeight)
            .clipToBounds(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (collapse < 1f) {
            // unbounded: the expanded layer keeps its full height while the container shrinks, so
            // it is clipped from the top instead of being squeezed into the space that is left.
            Box(
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(Alignment.Bottom, unbounded = true)
                    .height(expandedHeight)
                    .alpha(1f - collapse),
                contentAlignment = Alignment.Center,
            ) {
                expanded()
            }
        }
        if (collapse > 0f) {
            Box(Modifier.fillMaxWidth().height(collapsedHeight).alpha(collapse), contentAlignment = Alignment.Center) {
                collapsed()
            }
        }
    }
}

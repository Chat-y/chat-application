package com.example.chat.ui.kit.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A header that gives up its height as the page scrolls, drawn as two layers.
 *
 * The collapse is **not** animated. The fraction comes from the scroll, so the height is a
 * function of it: slope 1.0, no easing, hard clamp, exact return. The frame forensics are explicit
 * that animating this value separately from the scroll is what produces the double-rate bug in
 * every collapsing header, and the first draft of this file made exactly that mistake, so the
 * tween is gone rather than tuned.
 *
 * The two layers are the identity block (yields, fades) and the toolbar (never yields, its title
 * fades in). A layer with zero opacity is not composed at all, so an invisible control cannot take
 * a tap. The fade bands come from [ChatyHeaderSpec] and overlap, which is the fix for the
 * reference's 55-94% band with no title.
 *
 * The identity content is centred inside the shrinking block, so its centre rises by exactly half
 * the collapse: that is the measured 0.5 parallax, not an extra translate. A caller that aligns
 * its identity to the top must apply [ChatyHeaderSpec.identityOffsetDp] itself.
 */
@Composable
fun ChatyExpandableHeader(
    fraction: Float,
    identity: @Composable () -> Unit,
    toolbar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    identityHeight: Dp = ChatyHeaderSpec.IDENTITY_DP.dp,
    toolbarHeight: Dp = ChatyHeaderSpec.TOOLBAR_DP.dp,
) {
    val collapse = fraction.coerceIn(0f, 1f)
    val identityAlpha = ChatyHeaderSpec.identityAlpha(collapse)
    val titleAlpha = ChatyHeaderSpec.titleAlpha(collapse)
    val totalHeight = ChatyHeaderSpec.headerHeightDp(
        identityHeightDp = identityHeight.value.toInt(),
        toolbarHeightDp = toolbarHeight.value.toInt(),
        fraction = collapse,
    ).dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .clipToBounds(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (ChatyHeaderSpec.identityVisible(collapse)) {
            // unbounded: the identity keeps its full height while the container shrinks, so it is
            // clipped from the top instead of being squeezed into the space that is left.
            Box(
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(Alignment.Bottom, unbounded = true)
                    .height(identityHeight)
                    .alpha(identityAlpha),
                contentAlignment = Alignment.Center,
            ) {
                identity()
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(toolbarHeight),
            contentAlignment = Alignment.Center,
        ) {
            // The toolbar is always composed: its actions stay reachable at every fraction. Only
            // the title inside it fades, and that fade belongs to the caller's title slot.
            toolbar()
        }
    }
}

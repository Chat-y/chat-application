package com.example.chat.ui.kit

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing: a 4 dp base with an 8 dp rhythm, ten steps from 0 to 48.
 *
 * Measured state before this: 9,722 dp literals, 36.9% off any grid, with 6, 10, 14, 18 and 22 dp all
 * common. Those are hand-tuned layouts, and they are why two settings screens that should feel
 * identical do not.
 *
 * Values that must not sit on the scale, stated so nobody "fixes" them into it:
 *  - odd dp used for layout (hairlines, dividers, a 1 dp rule);
 *  - 10 dp and 14 dp as spacing steps: they are not steps, whatever a screen currently uses;
 *  - fixed horizontal bubble indents: bubble width is a fraction of the pane, capped at
 *    [BUBBLE_MAX_WIDTH_PHONE_DP] on phones and [BUBBLE_MAX_WIDTH_TABLET_DP] on tablets, not an indent.
 */
object ChatySpacing {
    val none: Dp = 0.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val base: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val xxxl: Dp = 40.dp
    val huge: Dp = 48.dp

    /** Ten steps, in order. */
    val steps: List<Dp> = listOf(none, xs, sm, md, base, lg, xl, xxl, xxxl, huge)

    /** The same steps as integers, for tests and a scale preview. */
    val values: List<Int> = steps.map { it.value.toInt() }

    /** Bubble width is a share of the pane, capped rather than indented. */
    const val BUBBLE_FRACTION = 0.80f
    const val BUBBLE_MAX_WIDTH_PHONE_DP = 340
    const val BUBBLE_MAX_WIDTH_TABLET_DP = 420
}

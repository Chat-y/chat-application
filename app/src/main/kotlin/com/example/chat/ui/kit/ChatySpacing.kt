package com.example.chat.ui.kit

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The spacing scale: one 4 dp rhythm with a single 2 dp step for hairlines.
 *
 * Measured state before this: 9,722 dp literals, 36.9% of them off a 4 dp grid, with 6, 10, 14, 18
 * and 22 dp all common. Those values are the fingerprints of hand-tuned layouts, and they are why
 * two settings screens that should feel identical do not.
 *
 * Rules:
 *  - use a step, never a number;
 *  - [hairline] is only for dividers, borders and 1 dp separation, never for padding;
 *  - if a layout needs 14, it needs 12 or 16. There is no 14.
 *
 * `ChatyUiTokens` in the auth package keeps its own `space*` names for one release as an alias;
 * this object is the one new code should read.
 */
object ChatySpacing {
    /** Dividers and borders only. */
    const val hairline = 2

    const val xs = 4
    const val sm = 8
    const val md = 12
    const val base = 16
    const val lg = 20
    const val xl = 24
    const val xxl = 32
    const val xxxl = 40
    const val huge = 48
    const val giant = 56
    const val colossal = 64

    /** Every step, in order, for tests and for a settings preview. */
    val steps: List<Int> = listOf(hairline, xs, sm, md, base, lg, xl, xxl, xxxl, huge, giant, colossal)

    fun dp(step: Int): Dp = step.dp
}

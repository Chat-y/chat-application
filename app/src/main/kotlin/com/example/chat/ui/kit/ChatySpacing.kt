package com.example.chat.ui.kit

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The spacing scale: one 4 dp rhythm with a single 2 dp step for hairlines.
 *
 * Measured state before this: 9,722 dp literals, 36.9% of them off a 4 dp grid, with 6, 10, 14, 18
 * and 22 dp all common. Those values are the fingerprints of hand-tuned layouts, and they are why two
 * settings screens that should feel identical do not.
 *
 * Rules:
 *  - use a step, never a number;
 *  - [hairline] is only for dividers, borders and 1 dp separation, never for padding;
 *  - if a layout needs 14, it needs 12 or 16. There is no 14.
 *
 * The properties are [Dp] so a call site reads `padding(ChatySpacing.base)` and no `.dp` is needed.
 * [values] carries the same steps as integers for tests and for a preview that has to show the scale.
 */
object ChatySpacing {
    /** Dividers and borders only. */
    val hairline: Dp = 2.dp

    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val base: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val xxxl: Dp = 40.dp
    val huge: Dp = 48.dp
    val giant: Dp = 56.dp
    val colossal: Dp = 64.dp

    /** Every step in dp, in order. */
    val steps: List<Dp> = listOf(hairline, xs, sm, md, base, lg, xl, xxl, xxxl, huge, giant, colossal)

    /** The same steps as integers, for tests and for a scale preview. */
    val values: List<Int> = steps.map { it.value.toInt() }
}

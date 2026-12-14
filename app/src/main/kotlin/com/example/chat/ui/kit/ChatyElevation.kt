package com.example.chat.ui.kit

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Four elevation levels, replacing five shadow mechanisms and no documented levels.
 *
 * Depth exists to tell the user what sits above what, so it is a level, not a number: a row is flat,
 * the dock and a collapsed header are raised, sheets and dialogs float, a full-screen overlay covers.
 * Every level draws through [chatyDepth], which already tints from the theme's shadow token and
 * raises its alpha to a floor so light themes still show depth.
 */
enum class ChatyElevation(val dp: Int) {
    /** Page background, list rows, anything inside a scrolling column. */
    flat(0),

    /** Cards, the dock, a collapsed header. */
    raised(2),

    /** Sheets, dialogs, context menus, the floating action. */
    floating(8),

    /** Full-screen overlay: call screen, media viewer, modal scrim. */
    overlay(16);

    fun toDp(): Dp = dp.dp
}

/** Draw a surface at a level. The only elevation call a screen should make. */
fun Modifier.chatyElevation(
    level: ChatyElevation,
    shape: Shape = RoundedCornerShape(ChatyRadius.cardDp.dp),
): Modifier = if (level == ChatyElevation.flat) this else chatyDepth(level.toDp(), shape)

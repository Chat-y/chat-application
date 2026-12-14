package com.example.chat.ui.chats.detail

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * P-13 (performance audit): the bubble, tile and album path built its corner shapes inline,
 * `RoundedCornerShape(14.dp)` alone on twenty call sites, so every composition of a row
 * allocated them again. Rows compose continuously while a list flings, and at a 144 Hz budget
 * (6.9 ms a frame) allocation churn on the frame path is what there is no room for.
 *
 * These are constants, so they are built once here and shared. Shapes are value types with
 * equals(), so a shared instance is interchangeable with a freshly built one and nothing about
 * layout, clipping or drawing changes. Radii that depend on the theme stay where they are, since
 * those genuinely differ per composition.
 */
internal object BubbleShapes {
    val R3 = RoundedCornerShape(3.dp)
    val R4 = RoundedCornerShape(4.dp)
    val R6 = RoundedCornerShape(6.dp)
    val R8 = RoundedCornerShape(8.dp)
    val R9 = RoundedCornerShape(9.dp)
    val R10 = RoundedCornerShape(10.dp)
    val R12 = RoundedCornerShape(12.dp)
    val R14 = RoundedCornerShape(14.dp)
    val R16 = RoundedCornerShape(16.dp)
}

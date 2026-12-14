package com.example.chat.ui.kit

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * The seven type roles the app actually draws, replacing 37 hand-set font sizes.
 *
 * Each role reuses a size the app already uses most at that rank (15 sp body, 13.5 sp body small,
 * 12 sp label), so the first migration commit moves as little text as possible. The scale is
 * deliberately not Material's: the app must not inherit Material's type language, and Material has
 * no role for what Chaty draws (conversation title, message preview, presence, unread count).
 *
 * Rules that come with it:
 *  - line height is always set by the role, never inherited, because 1,374 font sizes had only 64
 *    line heights between them;
 *  - 12 sp is the floor for any text that carries information. [caption] is 12 sp for that reason;
 *  - a screen passes a role, not a size. [ChatyText] takes the role; `ChatyText.raw` remains for the
 *    handful of genuinely bespoke cases (the call timer, the QR caption).
 *
 * Sizes are scaled by the theme's font scale at read time ([scaledSize]), so a user theme that sets
 * fontScale still works, and the clamp matches [ChatyDimens] so geometry and type cannot disagree.
 */
enum class ChatyTypeRole(
    val sizeSp: Float,
    val lineHeightSp: Float,
    val weight: Int,
    val trackingSp: Float = 0f,
) {
    /** Home identity wordmark, empty-state headline. */
    display(28f, 34f, 700, -0.5f),

    /** Screen titles, dialog titles. */
    title(22f, 28f, 600, -0.3f),

    /** Section headers, settings group titles. */
    heading(18f, 24f, 600, 0f),

    /** Message text, row subtitle, paragraph copy. */
    body(15f, 22f, 400, 0.15f),

    /** Secondary rows, settings subtitles. */
    bodySmall(13.5f, 20f, 400, 0.1f),

    /** Buttons, chips, dock labels, tab labels. */
    label(12f, 16f, 500, 0.4f),

    /** Timestamps, presence, badges. 12 sp, not 11: this is the information floor. */
    caption(12f, 16f, 500, 0.4f);

    /** Size after the theme and system font scale, clamped the same way geometry is. */
    fun scaledSize(fontScale: Float): Float = sizeSp * fontScale.coerceIn(MIN_SCALE, MAX_SCALE)

    fun scaledLineHeight(fontScale: Float): Float = lineHeightSp * fontScale.coerceIn(MIN_SCALE, MAX_SCALE)

    fun size(fontScale: Float): TextUnit = scaledSize(fontScale).sp

    fun lineHeight(fontScale: Float): TextUnit = scaledLineHeight(fontScale).sp

    fun weight(): FontWeight = FontWeight(weight)

    fun tracking(): TextUnit = trackingSp.sp

    companion object {
        const val MIN_SCALE = 0.85f
        const val MAX_SCALE = 1.6f

        /** The floor for informational text, in sp before scaling. */
        const val INFORMATION_FLOOR_SP = 12f
    }
}

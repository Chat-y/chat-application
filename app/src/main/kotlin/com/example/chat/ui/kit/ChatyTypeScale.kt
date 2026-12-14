package com.example.chat.ui.kit

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * The nine type roles, on a 4 dp rhythm, with the two scaling tiers the font-scale complaint needs.
 *
 * Each role maps to a Compose typography slot, so Material interop survives while no screen reads a
 * Material type style directly. Sizes are Gemini's authoritative set, reconciled before it arrived.
 *
 * The two tiers are the point:
 *  - [Tier.Content] scales raw to whatever the OS asks, up to [MAX_CONTENT_SCALE] (200%), because a
 *    bubble wraps and the composer grows. Message body, input, thread title, sender name, caption.
 *  - [Tier.Chrome] caps at [MAX_CHROME_SCALE] (1.35): anything with a fixed container or a trailing
 *    toggle. That is the case that spilled in the owner's screenshot, and a row with a switch stacks
 *    vertically above 1.35 or below 340 dp width.
 *
 * Two roles sit below the audit's 12 sp floor and are documented exceptions rather than oversights:
 * [timestamp] at 11 sp and [badge] at 10.5 sp are chrome, never content, and both are capped at 1.35.
 */
enum class ChatyTypeRole(
    val sizeSp: Float,
    val lineHeightSp: Float,
    val weight: Int,
    val tier: Tier,
    val composeSlot: String,
    val trackingSp: Float = 0f,
) {
    /** Screen titles. Maps to headlineSmall. */
    screenTitle(20f, 26f, 600, Tier.Chrome, "headlineSmall", -0.2f),

    /** The open thread's title. Maps to titleMedium. */
    threadTitle(16f, 22f, 600, Tier.Content, "titleMedium"),

    /** Sender name in a group thread. Maps to labelLarge. */
    senderName(13f, 18f, 600, Tier.Content, "labelLarge"),

    /** Message body. Maps to bodyLarge. */
    messageBody(15.5f, 21f, 400, Tier.Content, "bodyLarge", 0.1f),

    /** Composer input. Same metrics as the body, separate role so it can diverge. */
    input(15.5f, 21f, 400, Tier.Content, "bodyLarge", 0.1f),

    /** Secondary copy: previews, subtitles, captions. Maps to bodyMedium. */
    caption(13.5f, 18f, 400, Tier.Content, "bodyMedium", 0.1f),

    /** Button and action labels. Maps to labelLarge. */
    buttonLabel(14f, 18f, 600, Tier.Chrome, "labelLarge", 0.1f),

    /** Timestamps. Maps to labelSmall. Exception to the 12 sp floor: chrome, never content. */
    timestamp(11f, 14f, 500, Tier.Chrome, "labelSmall", 0.4f),

    /** Unread and count badges. Exception to the 12 sp floor: numerals in a 16 dp badge. */
    badge(10.5f, 13f, 600, Tier.Chrome, "labelSmall", 0.3f);

    enum class Tier { Content, Chrome }

    /** The scale this role actually uses for a given system and theme font scale. */
    fun scaleFactor(systemScale: Float, themeScale: Float = 1f): Float {
        val requested = systemScale * themeScale
        val max = if (tier == Tier.Content) MAX_CONTENT_SCALE else MAX_CHROME_SCALE
        return requested.coerceIn(MIN_SCALE, max)
    }

    fun size(systemScale: Float, themeScale: Float = 1f): TextUnit =
        (sizeSp * scaleFactor(systemScale, themeScale)).sp

    fun lineHeight(systemScale: Float, themeScale: Float = 1f): TextUnit =
        (lineHeightSp * scaleFactor(systemScale, themeScale)).sp

    fun weight(): FontWeight = FontWeight(weight)

    fun tracking(): TextUnit = trackingSp.sp

    companion object {
        const val MIN_SCALE = 0.85f

        /** Content may grow to 200%: bubbles wrap, the composer grows. */
        const val MAX_CONTENT_SCALE = 2.0f

        /** Chrome caps here: fixed containers and trailing toggles do not grow. */
        const val MAX_CHROME_SCALE = 1.35f

        /** A row with a trailing switch stacks vertically above this scale or below 340 dp. */
        const val STACKING_SCALE = 1.35f
        const val STACKING_MIN_WIDTH_DP = 340

        /** The floor for informational text. Timestamp and badge are the two documented exceptions. */
        const val INFORMATION_FLOOR_SP = 12f
    }
}

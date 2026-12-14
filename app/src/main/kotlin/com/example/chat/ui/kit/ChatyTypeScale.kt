package com.example.chat.ui.kit

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * The ten type roles, on a 4 dp rhythm, with the two scaling tiers the font-scale complaint needs.
 *
 * Each role maps to a Compose typography slot, so Material interop survives while no screen reads a
 * Material type style directly. Sizes are Gemini's authoritative set, reconciled before it arrived.
 *
 * The two tiers are the point:
 *  - [Tier.Content] scales raw to whatever the OS asks, up to [MAX_CONTENT_SCALE] (200%), because a
 *    bubble wraps and the composer grows. Message body, input, thread title, sender name, caption.
 *  - [Tier.Chrome] caps at [MAX_CHROME_SCALE] (1.35): anything with a fixed container or a trailing
 *    toggle, or anything pinned to a viewport edge that overlays active content and gates navigation.
 *    That is the case that spilled in the owner's screenshot, and a row with a switch stacks
 *    vertically above 1.35 or below 340 dp width. The chat header's name ([headerTitle]) is here
 *    rather than in Content for exactly that reason.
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
    /**
     * Top-level destination titles (e.g. "Chaty" on the main chat list, "Settings", "New Chat"),
     * active call screen peer name, and contact/group profile sheet headers. Maps to headlineSmall.
     * The open thread's contact name is not here: that is [headerTitle], 16 sp with the Chrome cap.
     */
    screenTitle(20f, 26f, 600, Tier.Chrome, "headlineSmall", -0.2f),

    /**
     * The open thread's name in the chat header. Maps to titleMedium.
     *
     * Chrome, not content, and the distinction is load-bearing rather than tidy. The header is
     * pinned to the viewport edge, overlays the message list and gates navigation, so it is bounded,
     * single-line and capped at [MAX_CHROME_SCALE]: 16 sp becomes about 21.6 sp at the ceiling,
     * which fits a 56 to 64 dp bar beside a single-line presence subtitle without changing the bar
     * height. Truncating the name here is allowed because the same name is reachable uncapped one
     * tap away: the header opens the contact info screen, which renders the full name with no line
     * limit and no clamp inside a scrolling column. If that screen is ever removed or stops showing
     * the whole name, this role stops being an acceptable truncation and the header has to grow
     * instead.
     */
    headerTitle(16f, 21f, 600, Tier.Chrome, "titleMedium"),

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

    /** The ceiling this role's tier allows, as a multiplier of the user's text size. */
    val maxScale: Float get() = if (tier == Tier.Content) MAX_CONTENT_SCALE else MAX_CHROME_SCALE

    /** The scale this role actually uses for a given system and theme font scale. */
    fun scaleFactor(systemScale: Float, themeScale: Float = 1f): Float =
        (systemScale * themeScale).coerceIn(MIN_SCALE, maxScale)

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

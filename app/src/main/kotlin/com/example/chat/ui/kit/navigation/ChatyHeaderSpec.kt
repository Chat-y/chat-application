package com.example.chat.ui.kit.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.example.chat.ui.navigation.referenceHeaderScrollOffset
import androidx.compose.ui.geometry.Offset

/**
 * The Home header, as measured from the reference recording.
 *
 * Every number here comes from the frame forensics (`02-measurements`, `03-design-tokens`), not
 * from the old layout constants, and every rule is a pure function so the behaviour can be tested
 * without a device. The reference capture is 480 x 1066 px at 1.1667 px per dp on a 411 x 914 dp
 * phone, so the px values divide cleanly into the dp below.
 *
 * The one thing this file refuses to do is animate the collapse. The measurement is
 * `headerHeight = expandedHeight - clamp(scrollOffset, 0, collapseDistance)`, slope 1.000, no
 * easing, hard clamp, exact return, and the forensics are explicit that animating this value
 * independently of the scroll is what produces the double-rate bug in every collapsing header.
 * So the collapse is derived, never tweened.
 *
 * Three reference defects are corrected here rather than copied, each marked below: the title dead
 * zone, the identity fade hysteresis, and the header that never yields height on a short window.
 */
object ChatyHeaderSpec {

    // --- Measured geometry ----------------------------------------------------------------

    /** Expanded header, status bar included. Measured 317 px. */
    const val EXPANDED_DP = 272

    /** Collapsed header, status bar included. Measured 104 px. */
    const val COLLAPSED_DP = 89

    /** Status bar inset inside the header. Estimated at 28 px; the platform default is used. */
    const val STATUS_INSET_DP = 24

    /** Identity block: the collapse distance and the height that yields as the list scrolls. */
    const val IDENTITY_DP = EXPANDED_DP - COLLAPSED_DP

    /** Toolbar lane: title plus actions, pinned to the bottom of the header. */
    const val TOOLBAR_DP = COLLAPSED_DP - STATUS_INSET_DP

    /** Identity travel as a fraction of the collapse. Measured 0.49 to 0.53 over five samples. */
    const val IDENTITY_PARALLAX = 0.5f

    // --- Fade windows ---------------------------------------------------------------------

    /** Identity leaves across this band. */
    const val IDENTITY_FADE_FROM = 0.45f
    const val IDENTITY_FADE_TO = 0.55f

    /**
     * Toolbar title arrives across this band.
     *
     * Reference defect D1/D3: the reference fades the title in at 0.94 and out at 0.69, leaving
     * 0.55 to 0.94 with no title at all, an 83 px band of empty header. Here the title starts as
     * the identity leaves and finishes at 0.65, so the two always overlap and the header is never
     * untitled. This is the fix, not the measurement.
     */
    const val TITLE_FADE_FROM = 0.45f
    const val TITLE_FADE_TO = 0.65f

    // --- Short-window clamp ---------------------------------------------------------------

    /** Identity floor when the window is too short for the measured height. */
    const val IDENTITY_MIN_DP = 120

    /** Identity ceiling as a share of window height, so a short phone keeps a usable list. */
    const val IDENTITY_MAX_HEIGHT_FRACTION = 0.22f

    /** Extra identity height at large type, where the wordmark needs the room. */
    const val IDENTITY_LARGE_FONT_BONUS_DP = 12
    const val LARGE_FONT_THRESHOLD = 1.3f

    /**
     * Identity height for a window.
     *
     * Reference defect D14: 272 dp of a 914 dp screen is 30 %, and on a 640 dp phone it would be
     * 42 %. The reference never yields that height. The clamp is kept, and stated: at 914 dp the
     * result is the measured 183; below roughly 830 dp tall it starts to shrink; at 640 dp it is
     * 141; it never goes below 120. Large type adds 12 dp back, because the wordmark grows and
     * clipping it is the failure this clamp exists to avoid.
     */
    fun identityHeightDp(windowHeightDp: Int, fontScale: Float): Int {
        val ceiling = (windowHeightDp.coerceAtLeast(0) * IDENTITY_MAX_HEIGHT_FRACTION).toInt()
        val clamped = IDENTITY_DP.coerceAtMost(ceiling.coerceAtLeast(IDENTITY_MIN_DP))
        val base = clamped.coerceAtLeast(IDENTITY_MIN_DP)
        return if (fontScale > LARGE_FONT_THRESHOLD) base + IDENTITY_LARGE_FONT_BONUS_DP else base
    }

    /** Total header height for a window, status bar included. */
    fun expandedHeaderDp(windowHeightDp: Int, fontScale: Float): Int =
        STATUS_INSET_DP + identityHeightDp(windowHeightDp, fontScale) + TOOLBAR_DP

    // --- The collapse ---------------------------------------------------------------------

    /**
     * Collapse fraction from how far the list has scrolled.
     *
     * Slope 1.0 by construction: the fraction is the scrolled distance over the distance, with a
     * hard clamp at both ends. No easing, no overshoot, and the same value going up as coming
     * down, because it is a function of the scroll and nothing else.
     */
    fun collapseFraction(scrolledPx: Float, distancePx: Float): Float {
        if (distancePx <= 0f) return if (scrolledPx > 0f) 1f else 0f
        return (scrolledPx / distancePx).coerceIn(0f, 1f)
    }

    /** Header height for a fraction. Linear, so the slope stays 1.0. */
    fun headerHeightDp(identityHeightDp: Int, toolbarHeightDp: Int, fraction: Float): Float =
        identityHeightDp * (1f - fraction.coerceIn(0f, 1f)) + toolbarHeightDp

    /** How far the identity block has travelled: half the collapse, in dp. */
    fun identityOffsetDp(identityHeightDp: Int, fraction: Float): Float =
        -identityHeightDp * fraction.coerceIn(0f, 1f) * IDENTITY_PARALLAX

    /**
     * Identity opacity.
     *
     * Reference defect D2: the identity left at 0.47 to 0.55 but returned at 0.31 to 0.47, so
     * reversing the scroll mid-collapse popped the title at a different point than it left. This
     * is one smoothstep over one band, in both directions.
     */
    fun identityAlpha(fraction: Float): Float = 1f - smoothstep(IDENTITY_FADE_FROM, IDENTITY_FADE_TO, fraction)

    /** Toolbar title opacity, the fix for the dead zone (see [TITLE_FADE_FROM]). */
    fun titleAlpha(fraction: Float): Float = smoothstep(TITLE_FADE_FROM, TITLE_FADE_TO, fraction)

    /**
     * True while the header still owes the list some height. A caller uses it to skip composing
     * the expanded layer, so a fully transparent control cannot take a tap.
     */
    fun identityVisible(fraction: Float): Boolean = identityAlpha(fraction) > 0f

    /** True while the collapsed title is visible at all. */
    fun titleVisible(fraction: Float): Boolean = titleAlpha(fraction) > 0f

    /** Hermite smoothstep, clamped. The standard shape for a fade band. */
    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Integrates the list's consumed vertical scroll into a collapse distance.
 *
 * Why this exists rather than reading the list offset directly: the header sits above the list, so
 * there is no single stateless value that equals "how far the list has scrolled" once the first
 * item has left the viewport. `firstVisibleItemIndex * pitch` drifts, because rows and section
 * headers are different heights. Integrating the deltas the list actually consumed is exact by
 * construction: it is the same arithmetic the list itself performed, so the slope is 1.0 and the
 * return is exact.
 *
 * It never consumes scroll. The header collapses *as* the content moves, one for one, which is
 * what the reference does; a connection that ate the scroll first would collapse the header before
 * the list moved at all.
 *
 * The one resync point is the top of the list, where the truth is unambiguous and [resyncAtTop]
 * makes the header agree. Without it, a programmatic jump (a saved view, a "jump to top" tap) could
 * leave the fraction disagreeing with the list.
 */
@Stable
class ChatyHeaderScrollState(
    private var distancePx: Float,
) {
    /** Collapsed distance, always zero or negative, so it matches the tested scroll helper. */
    private var offsetPx by mutableFloatStateOf(0f)

    /** How much of the header has been given up, in pixels. */
    val collapsedPx: Float get() = -offsetPx

    /** 0 expanded, 1 collapsed. */
    val fraction: Float
        get() = ChatyHeaderSpec.collapseFraction(collapsedPx, distancePx)

    /** True once the header has given up all its height. */
    val isCollapsed: Boolean get() = fraction >= 1f

    /** Re-resolve the distance when the window or font scale changes, keeping the fraction. */
    fun updateDistance(distancePx: Float) {
        val previous = fraction
        this.distancePx = distancePx.coerceAtLeast(0f)
        offsetPx = -previous * this.distancePx
    }

    /** The list reports it is at the top: the fraction is authoritatively zero. */
    fun resyncAtTop() {
        offsetPx = 0f
    }

    /** Direct set, for a restored position. */
    fun snapTo(fraction: Float) {
        offsetPx = -fraction.coerceIn(0f, 1f) * distancePx
    }

    /**
     * Connection to attach to the scrolling list. Never consumes.
     *
     * The clamp is [referenceHeaderScrollOffset], the function HeaderScrollPolicyTest already
     * pins, rather than a second copy of the same arithmetic in a different sign convention.
     */
    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.y != 0f && distancePx > 0f) {
                offsetPx = referenceHeaderScrollOffset(offsetPx, consumed.y, distancePx)
            }
            return Offset.Zero
        }
    }
}

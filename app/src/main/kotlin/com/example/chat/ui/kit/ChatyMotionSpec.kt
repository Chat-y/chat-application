package com.example.chat.ui.kit

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable

/**
 * One motion token set for the Chaty UI system.
 *
 * Before this file the durations and curves lived in two places that disagreed on names:
 * [ChatyMotion] (instant/fast/base/emphasis plus seven curves) and [ChatyMotionTokens]
 * (INSTANT_MS/FAST_MS/BASE_MS plus a single `enter`). Both now read from here, so a duration is
 * edited once. Neither public name changed, so no call site moves in this commit.
 *
 * Reduce-motion is not a token: it is a live platform read. Use [rememberChatyReduceMotion] for
 * the boolean and [motionDurationMs] to fold it into a duration, so a screen that honours the
 * setting cannot forget to zero the animation.
 */
object ChatyMotionSpec {

    // --- Durations ------------------------------------------------------------------------
    /** Immediate feedback: press states, check marks. */
    const val INSTANT_MS = 80
    /** Small transitions: chips, toggles, colour changes. */
    const val FAST_MS = 140
    /** Standard transition: pages, sheets, reveals. */
    const val BASE_MS = 220
    /** Emphasised transition: header expansion, large surface changes. */
    const val EMPHASIS_MS = 320

    // --- Press transforms -----------------------------------------------------------------
    /** Whole-control press scale. Never changes measured layout, only the drawn transform. */
    const val ACTIVE_SCALE = 0.97f
    /** Icon-only press scale. */
    const val ACTIVE_ICON_SCALE = 0.92f
    const val RECORDER_MIC_BASE_SCALE = 1.04f
    const val RECORDER_MIC_LEVEL_SCALE = 0.08f

    // --- Curves ---------------------------------------------------------------------------
    /** Symmetric in-out, for moves that start and end at rest. */
    val standard: Easing = CubicBezierEasing(0.645f, 0.045f, 0.355f, 1.0f)
    /** Enter: fast start, settled end. */
    val enter: Easing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1.0f)
    /** Exit: the mirror of [enter]. */
    val exit: Easing = CubicBezierEasing(0.55f, 0.055f, 0.675f, 0.19f)
    /** Soft overshoot, for a reveal that should feel physical. */
    val springSoft: Easing = CubicBezierEasing(0.175f, 0.885f, 0.32f, 1.275f)
    /** Snappy settle, the default for interactive state. */
    val springSnappy: Easing = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f)
    /** Gentle settle, for large surfaces. */
    val springGentle: Easing = CubicBezierEasing(0.2f, 1.0f, 0.25f, 1.0f)
    /** Micro press, for controls under 48dp. */
    val microPress: Easing = CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)

    // --- Named transitions ----------------------------------------------------------------
    /** Send: a spring, not a tween. Damping and stiffness are the approved pair. */
    val sendSpring: SpringSpec<Float> = spring(dampingRatio = 0.80f, stiffness = 620f)

    /** Receive: slightly softer than send, so an arriving message does not read as a send. */
    val receiveSpring: SpringSpec<Float> = spring(dampingRatio = 0.84f, stiffness = 520f)

    /** Screen push and pop. Asymmetric on purpose: arriving is slower than leaving. */
    const val PUSH_MS = 260
    const val POP_MS = 220

    /** Sheet open and close. Closing is quicker so dismissal feels immediate. */
    const val SHEET_OPEN_MS = 240
    const val SHEET_CLOSE_MS = 180

    /**
     * The damping range these springs live in, and the reason it is narrow.
     *
     * Below 0.74 a spring rings visibly on a 144 Hz OLED; above 0.88 it stops reading as physical.
     * Refresh rate changes no token, only how the tokens are implemented.
     */
    const val MIN_DAMPING = 0.74f
    const val MAX_DAMPING = 0.88f

    // --- Springs --------------------------------------------------------------------------
    /** Follows a finger or a settle with no visible bounce. */
    val settleSpring: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 700f)
    /** Deliberate overshoot for a revealed surface. */
    val expressiveSpring: SpringSpec<Float> = spring(dampingRatio = 0.6f, stiffness = 400f)
}

/**
 * A duration that is zero when the platform asks for reduced motion. Pass the token you would use, get
 * back what to actually animate with.
 *
 * Two behaviours are not durations and have to be handled at the call site, both from the owner's own
 * past complaints: with reduced motion on, the typing indicator draws a static glyph rather than an
 * endless pulse, and a newly arrived message never shifts the viewport while someone is reading
 * history (insert without scrolling to it when the list is not at the bottom).
 */
@Composable
fun motionDurationMs(preferredMs: Int): Int =
    if (rememberChatyReduceMotion()) 0 else preferredMs

/** The curve to use, or a linear pass-through when reduced motion is on. */
@Composable
fun motionEasing(preferred: Easing = ChatyMotionSpec.springSnappy): Easing =
    if (rememberChatyReduceMotion()) androidx.compose.animation.core.LinearEasing else preferred

package com.example.chat.ui.kit

/**
 * The state matrix: what every interactive component looks like in each state.
 *
 * The values are tokens, not suggestions. A component that draws its own pressed alpha or its own
 * focus ring is the drift this file exists to stop. Colours are not here: they resolve from the
 * theme through [SemanticPalette], because a state tint must follow the user's accent.
 *
 * States: default, pressed, focused, selected, disabled, loading, error, empty. Every interactive
 * component in the kit must define all eight, even when a state is "unchanged from default",
 * because the audit found components that simply had no disabled or loading treatment.
 */
object ChatyComponentState {

    /** Press transform for a whole control (button, row, card). Never changes measured layout. */
    const val PRESSED_SCALE = ChatyMotionSpec.ACTIVE_SCALE

    /** Press transform for an icon-only control. */
    const val PRESSED_ICON_SCALE = ChatyMotionSpec.ACTIVE_ICON_SCALE

    /** Press tint over the surface, as an accent alpha. */
    const val PRESSED_TINT_ALPHA = 0.16f

    /** Selected tint, as an accent alpha. */
    const val SELECTED_TINT_ALPHA = 0.14f

    /** Focus ring width in dp. */
    const val FOCUS_RING_DP = 2

    /** Focus ring must clear 3:1 against the surface it sits on. */
    const val FOCUS_RING_TARGET = 3.0f

    /** A spinner must not appear before this delay, so a fast load does not flash. */
    const val LOADING_DELAY_MS = 200

    /** Disabled content keeps a 3:1 floor; below that it stops reading as content at all. */
    const val DISABLED_TARGET = 3.0f

    /** Skeleton shimmer cycle. */
    const val SKELETON_CYCLE_MS = 1400

    /** Every state a component has to answer for. */
    val states: List<String> = listOf(
        "default", "pressed", "focused", "selected", "disabled", "loading", "error", "empty",
    )
}

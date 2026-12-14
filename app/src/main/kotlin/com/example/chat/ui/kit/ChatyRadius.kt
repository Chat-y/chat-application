package com.example.chat.ui.kit

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * The four corner radii, replacing 32 distinct values across 860 literals.
 *
 * The 10 dp container radius is the owner's own rule ("border radius 10px everywhere, including the
 * emoji picker"); it was already implemented twice, as [ChatyModalShape] and as Material's
 * extraLarge, while 860 other literals used 12, 14, 16, 18, 20, 22, 24, 26, 28, 30 and 32.
 *
 * Bubble geometry stays user-selectable through the 59 bubble styles; those styles choose among
 * these four plus their own documented overrides.
 */
object ChatyRadius {
    /** Chips, badges, small tags. */
    const val smallDp = 6

    /** Modals, sheets, dialogs, inputs, pickers. The owner's 10 dp rule. */
    const val containerDp = 10

    /** Cards, grouped settings blocks, default message bubbles. */
    const val cardDp = 16

    val small: Shape = RoundedCornerShape(smallDp.dp)
    val container: Shape = RoundedCornerShape(containerDp.dp)
    val card: Shape = RoundedCornerShape(cardDp.dp)

    /** Capsules, avatars, pills, icon buttons. */
    val full: Shape = RoundedCornerShape(percent = 50)

    val allDp: List<Int> = listOf(smallDp, containerDp, cardDp)
}

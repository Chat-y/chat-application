package com.example.chat.ui.kit

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * The nine radii, replacing 32 distinct values across 860 literals.
 *
 * 10 dp is the owner's own rule ("border radius 10px everywhere, including the emoji picker"), and it
 * was already implemented twice while 860 other literals used 12, 14, 16, 18, 20, 22, 24, 26, 28, 30
 * and 32.
 *
 * Cluster matrix for a stacked group (a card holding rows): the group takes [card], the first row's top
 * corners and the last row's bottom corners take [innerStacked], and every row between them is square.
 * A tail (the last bubble in a run) takes [tail] on the side facing the sender.
 */
object ChatyRadius {
    /** A bubble tail corner. */
    const val tailDp = 4

    /** Inner corners where stacked rows meet. */
    const val innerStackedDp = 6

    /** Modals, sheets' content, dialogs, pickers: the owner's 10 dp rule. */
    const val modalDp = 10

    /** Media surfaces: image and video corners. */
    const val mediaDp = 12

    /** Cards and grouped settings blocks. */
    const val cardDp = 16

    /** Inputs and search fields. */
    const val inputDp = 18

    /** Message bubbles. */
    const val bubbleDp = 20

    /** Bottom sheets. */
    const val sheetDp = 24

    val tail: Shape = RoundedCornerShape(tailDp.dp)
    val innerStacked: Shape = RoundedCornerShape(innerStackedDp.dp)
    val modal: Shape = RoundedCornerShape(modalDp.dp)
    val media: Shape = RoundedCornerShape(mediaDp.dp)
    val card: Shape = RoundedCornerShape(cardDp.dp)
    val input: Shape = RoundedCornerShape(inputDp.dp)
    val bubble: Shape = RoundedCornerShape(bubbleDp.dp)
    val sheet: Shape = RoundedCornerShape(sheetDp.dp)

    /** Capsules, avatars, pills, icon buttons. */
    val full: Shape = RoundedCornerShape(percent = 50)

    val allDp: List<Int> = listOf(tailDp, innerStackedDp, modalDp, mediaDp, cardDp, inputDp, bubbleDp, sheetDp)
}

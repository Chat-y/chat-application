package com.example.chat.ui.kit

/** Where every edge of the search drop is for one moment of the move. Pixels, left-to-right. */
data class LiquidSearchFrame(
    val dropLeft: Float,
    val dropRight: Float,
    /** Height of the drop relative to a cell. It thins slightly as it pulls free. */
    val dropScaleY: Float,
    /** Corner of the drop, 0 = the resting cell's corner, 1 = fully round. */
    val roundness: Float,
    /** Height of the liquid joining the drop to the cells it left, 1 = one solid shape, 0 = separated. */
    val neck: Float,
    /** How far each side's torn tail still reaches into the gap after separating, 1 to 0. */
    val tail: Float,
    /** Search field content. */
    val fieldAlpha: Float,
    /** Title and avatar behind the bar. */
    val titleAlpha: Float,
)

/**
 * The search cell parting from the cells beside it, then stretching into a bar. One progress value drives
 * everything, so closing half way, or tapping twice, reverses from exactly where it is.
 */
object LiquidSearchPolicy {
    /** Progress at which the drop comes free. */
    const val BREAK = 0.34f
    private const val STRETCH_FROM = 0.22f

    fun frame(progress: Float, cellLeft: Float, cellRight: Float, openLeft: Float, restGap: Float, peakGap: Float): LiquidSearchFrame {
        val p = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
        val part = smooth(p / BREAK)
        val stretch = smooth((p - STRETCH_FROM) / (1f - STRETCH_FROM))
        // The gap opens past its resting width as the drop pulls away, then relaxes.
        val gap = if (p <= BREAK) peakGap * part else lerp(peakGap, restGap, smooth((p - BREAK) / 0.3f))
        val right = cellRight - gap
        val left = lerp(cellLeft - gap, openLeft, stretch)
        return LiquidSearchFrame(
            dropLeft = minOf(left, right), dropRight = right,
            dropScaleY = 1f - 0.12f * bump(p / 0.6f),
            roundness = part,
            neck = if (p >= BREAK) 0f else 1f - part * part,
            tail = if (p < BREAK) 0f else (1f - (p - BREAK) / 0.16f).coerceIn(0f, 1f),
            fieldAlpha = smooth((p - 0.55f) / 0.35f),
            titleAlpha = 1f - smooth((p - 0.12f) / 0.4f),
        )
    }

    private fun smooth(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
    /** 0 at both ends, 1 in the middle. */
    private fun bump(t: Float): Float { val x = t.coerceIn(0f, 1f); return 4f * x * (1f - x) }
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}

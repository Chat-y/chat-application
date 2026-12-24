package com.example.chat.ui.kit

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Horizontal extent of one indicator, in the pixels of the surface that draws it. */
data class LiquidSpan(val left: Float, val right: Float) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
}

/** Two destinations and how far the content has moved from [fromIndex] to [toIndex]. */
data class LiquidTravel(val fromIndex: Int, val toIndex: Int, val fraction: Float)

/** Geometry only. Selection, navigation and semantics stay with their existing owners. */
object LiquidIndicatorPolicy {
    /** Largest cross-axis thinning while stretched. */
    const val MAX_THINNING = 0.08f

    /**
     * Resolve a pager position into one move. A drag always travels between its two neighbouring
     * pages. A tap that jumps several pages is a single move, so the indicator does not pulse over
     * every destination it passes.
     */
    fun travel(position: Float, settled: Int, target: Int, count: Int): LiquidTravel? {
        if (count <= 0 || !position.isFinite()) return null
        val last = count - 1
        val p = position.coerceIn(0f, last.toFloat())
        val from = settled.coerceIn(0, last)
        val to = target.coerceIn(0, last)
        if (abs(to - from) > 1) {
            val f = ((p - from) / (to - from)).coerceIn(0f, 1f)
            return LiquidTravel(from, to, f)
        }
        val low = floor(p).toInt()
        val high = ceil(p).toInt().coerceAtMost(last)
        return LiquidTravel(low, high, if (low == high) 0f else p - low)
    }

    /**
     * The edge facing the destination leads and the other catches up. Works in either direction,
     * including right-to-left layouts where the next destination is on the left.
     */
    fun span(from: LiquidSpan, to: LiquidSpan, fraction: Float): LiquidSpan {
        val f = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
        val lead = 1f - (1f - f) * (1f - f)
        val trail = f * f
        val movingRight = to.left + to.right >= from.left + from.right
        val left = lerp(from.left, to.left, if (movingRight) trail else lead)
        val right = lerp(from.right, to.right, if (movingRight) lead else trail)
        return LiquidSpan(minOf(left, right), maxOf(left, right))
    }

    /** Cross-axis scale for a stretched indicator. 1 at rest, never below 1 - [MAX_THINNING]. */
    fun thickness(current: LiquidSpan, resting: Float): Float {
        if (resting <= 0f || current.width <= resting) return 1f
        val stretch = ((current.width - resting) / resting).coerceIn(0f, 1f)
        return 1f - MAX_THINNING * stretch
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}

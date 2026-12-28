package com.example.chat.ui.kit

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One physical spring: unit mass, [dampingRatio] and [stiffness] as Compose's spring() takes them.
 * The closed form below exists so the feel can be tested without a device; the UI animates
 * through Compose, which solves the same equation in elapsed time and keeps velocity on interruption.
 */
data class ChatySpringToken(val dampingRatio: Float, val stiffness: Float) {
    init {
        require(dampingRatio.isFinite() && dampingRatio > 0f) { "dampingRatio must be positive" }
        require(stiffness.isFinite() && stiffness > 0f) { "stiffness must be positive" }
    }

    /** Position at [seconds] for a rest-to-rest move from 0 to 1. */
    fun valueAt(seconds: Double): Double {
        if (seconds <= 0.0) return 0.0
        val w = sqrt(stiffness.toDouble())
        val z = dampingRatio.toDouble()
        return when {
            z < 1.0 -> {
                val wd = w * sqrt(1.0 - z * z)
                1.0 - exp(-z * w * seconds) * (cos(wd * seconds) + (z * w / wd) * sin(wd * seconds))
            }
            z == 1.0 -> 1.0 - exp(-w * seconds) * (1.0 + w * seconds)
            else -> {
                val s = sqrt(z * z - 1.0)
                val r1 = -w * (z - s)
                val r2 = -w * (z + s)
                1.0 - (r2 * exp(r1 * seconds) - r1 * exp(r2 * seconds)) / (r2 - r1)
            }
        }
    }

    /** Largest travel past the target, as a fraction of the move. Zero when critically damped. */
    fun overshoot(): Double {
        val z = dampingRatio.toDouble()
        return if (z >= 1.0) 0.0 else exp(-PI * z / sqrt(1.0 - z * z))
    }

    /** First moment after which the move stays within [tolerance] of its target. */
    fun settleMs(tolerance: Double = 0.01): Int {
        var last = 0
        for (ms in 0..MAX_SETTLE_MS) if (abs(valueAt(ms / 1000.0) - 1.0) > tolerance) last = ms
        return last + 1
    }

    private companion object { const val MAX_SETTLE_MS = 3000 }
}

/**
 * The single motion vocabulary. Each token names what the user did, not where it is drawn, so the
 * same gesture feels the same on every screen. Fades stay on the [ChatyMotion] duration tiers.
 */
object ChatySprings {
    /** A finger lifted off a control. One soft settle. */
    val release = ChatySpringToken(0.82f, 650f)
    /** A two-state control crossing to its other side. */
    val toggle = ChatySpringToken(0.78f, 700f)
    /** A dragged surface let go, returning home. */
    val swipeReturn = ChatySpringToken(0.85f, 520f)
    /** A panel growing out of the edge or control that opened it. */
    val expand = ChatySpringToken(0.88f, 420f)
    /** A menu or floating control arriving at its anchor. */
    val arrive = ChatySpringToken(0.80f, 560f)
    /** A message reaching its place in the timeline. */
    val message = ChatySpringToken(0.86f, 480f)
    /** Reaction and badge changes, the only visibly bouncy token. */
    val reaction = ChatySpringToken(0.60f, 620f)
    /** A full page. Critically damped, because overshoot would show a gap at the screen edge. */
    val page = ChatySpringToken(1f, 600f)
    /** The edge of a liquid indicator facing its destination. */
    val liquidLead = ChatySpringToken(0.90f, 900f)
    /** The edge left behind, which catches up. */
    val liquidTrail = ChatySpringToken(0.92f, 380f)

    /** A drop leaving a surface and stretching. Slow enough to see the break, with no bounce at the far edge. */
    val liquidDrop = ChatySpringToken(0.94f, 170f)

    val all: Map<String, ChatySpringToken> = linkedMapOf(
        "release" to release, "toggle" to toggle, "swipeReturn" to swipeReturn, "expand" to expand,
        "arrive" to arrive, "message" to message, "reaction" to reaction, "page" to page,
        "liquidLead" to liquidLead, "liquidTrail" to liquidTrail, "liquidDrop" to liquidDrop,
    )
}

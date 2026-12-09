package com.example.chat.island.engine

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring

/**
 * One motion factory for every island surface (Omni redesign, batch 2, 2026-12-09).
 * Maps the user's motion knobs (style + speed) to concrete specs so the island,
 * its settings preview and every transition share identical motion. Original
 * Chaty code: a single factory and critically-damped growth are standard Compose
 * practice; no third-party code is used.
 */

enum class IslandMotionStyle(val key: Int) {
    /** Critically damped: settles with no overshoot. */
    Smooth(0),

    /** Lightly under-damped: Chaty's established fluid feel (the default). */
    Expressive(1),

    /** Playful overshoot. */
    Bouncy(2);

    companion object {
        fun from(key: Int): IslandMotionStyle = entries.firstOrNull { it.key == key } ?: Expressive
    }
}

object IslandMotion {
    /** Stiffness that reproduces Chaty's current feel at speed 1.0. */
    private const val BASE_STIFFNESS = 520f

    fun dampingFor(style: IslandMotionStyle): Float = when (style) {
        IslandMotionStyle.Smooth -> 1f
        IslandMotionStyle.Expressive -> .75f
        IslandMotionStyle.Bouncy -> .6f
    }

    /** The one spec every island animation uses. */
    fun <T> spec(
        reducedMotion: Boolean,
        style: IslandMotionStyle,
        speed: Float,
    ): FiniteAnimationSpec<T> =
        if (reducedMotion) snap()
        else spring(dampingRatio = dampingFor(style), stiffness = BASE_STIFFNESS * speed.coerceIn(.5f, 2f))
}

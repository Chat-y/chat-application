package com.example.chat.ui.effects

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer

/**
 * GB-reference list-arrival animations (reference keys key_chats_listanimation for the
 * home chat list and key_chat_animation for the conversation list, both default "0").
 * The reference mapping has fifteen values, 0 Standard, 1 Grow, 2 Cards, 3 Curl, 4 Wave,
 * 5 Flip, 6 Fly, 7 ReverseFly, 8 Helix, 9 Fan, 10 Tilt, 11 Zipper, 12 Fade, 13 Twirl,
 * 14 SlideIn. These are Compose approximations of the named effects, not exact
 * JazzyListView parity: the reference report (v8) confirms the key-to-library wiring
 * but not the rendered motion, so per-style timing/curves here are Chaty's own.
 */
object ListEntranceAnimations {
    /** Display names in the reference's 0..14 order; index 0 ("Standard") means no effect. */
    val styles = listOf(
        "Standard", "Grow", "Cards", "Curl", "Wave", "Flip", "Fly", "Reverse Fly",
        "Helix", "Fan", "Tilt", "Zipper", "Fade", "Twirl", "Slide In",
    )
}

/**
 * Animate this list item in when it arrives. Semantics, stated precisely:
 *  - Plays when an item first enters composition. LazyColumn disposes offscreen
 *    items, so scrolling an item away and back REPLAYS the entrance - this matches
 *    the reference library's per-arrival behavior.
 *  - Recomposition and list reorder do NOT replay: remember(key) state moves with
 *    the keyed item composition.
 *  - Changing the style preference never conceals content: an item that already
 *    arrived renders settled in the new style; a mid-arrival item continues from
 *    its current progress.
 *  - Honors the system animator scale (reduced motion): scale 0 renders settled.
 *  - "Standard" or unknown styles return the modifier unchanged.
 *
 * P-05 (performance audit): the animated value is read only inside the
 * [graphicsLayer] blocks, never during composition. A graphicsLayer block runs in the
 * draw phase and its snapshot reads invalidate that layer alone, so an arrival costs no
 * recomposition per frame. The previous shape read `progress.value` into a local and used
 * it both as a parameter and inside the blocks, which recomposed the whole row on every
 * frame of the 420 ms animation, for every row on screen at the time.
 */
@Composable
fun Modifier.listEntrance(style: String, key: Any): Modifier {
    if (style == "Standard" || style !in ListEntranceAnimations.styles) return this
    // Observe accessibility changes while the list stays mounted, not only its initial value.
    if (com.example.chat.ui.kit.rememberChatyReduceMotion()) return this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        progress.animateTo(1f, tween(durationMillis = 420))
    }
    return when (style) {
        "Fade" -> this.graphicsLayer { alpha = progress.value }
        "Grow" -> this.graphicsLayer {
            val p = progress.value
            val s = 0.5f + 0.5f * p
            scaleX = s; scaleY = s; alpha = p
        }
        "Cards" -> this.graphicsLayer {
            val p = progress.value
            translationX = (1f - p) * 260f
            rotationZ = (1f - p) * 6f
            alpha = p
        }
        "Curl" -> this.graphicsLayer {
            val p = progress.value
            transformOrigin = TransformOrigin(0.5f, 0f)
            rotationX = -90f * (1f - p)
            alpha = p
        }
        "Wave" -> this.graphicsLayer {
            val p = progress.value
            translationY = (1f - p) * 120f
            rotationZ = (1f - p) * 4f
            alpha = p
        }
        "Flip" -> this.graphicsLayer {
            val p = progress.value
            transformOrigin = TransformOrigin(0.5f, 0.5f)
            cameraDistance = 16f
            rotationY = -90f * (1f - p)
            alpha = p
        }
        "Fly" -> this.graphicsLayer {
            val p = progress.value
            translationX = -(1f - p) * size.width
            alpha = p
        }
        "Reverse Fly" -> this.graphicsLayer {
            val p = progress.value
            translationX = (1f - p) * size.width
            alpha = p
        }
        "Helix" -> this.graphicsLayer {
            val p = progress.value
            rotationZ = 360f * (1f - p)
            val s = 0.3f + 0.7f * p
            scaleX = s; scaleY = s
            alpha = p
        }
        "Fan" -> this.graphicsLayer {
            val p = progress.value
            transformOrigin = TransformOrigin(0.5f, 1f)
            rotationZ = -45f * (1f - p)
            alpha = p
        }
        "Tilt" -> this.graphicsLayer {
            val p = progress.value
            transformOrigin = TransformOrigin(0.5f, 0.5f)
            rotationX = 30f * (1f - p)
            val s = 0.7f + 0.3f * p
            scaleX = s; scaleY = s
            alpha = p
        }
        "Zipper" -> this.graphicsLayer {
            val p = progress.value
            translationY = (1f - p) * size.height
            alpha = p
        }
        "Twirl" -> this.graphicsLayer {
            val p = progress.value
            rotationZ = 720f * (1f - p)
            val s = p
            scaleX = s; scaleY = s
            alpha = p
        }
        "Slide In" -> this.graphicsLayer {
            val p = progress.value
            translationY = (1f - p) * size.height
            alpha = 0.3f + 0.7f * p
        }
        else -> this
    }
}

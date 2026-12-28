package com.example.chat.island.engine

import com.example.chat.island.core.KindStyle
import com.example.chat.island.core.SwipeAction
import com.example.chat.island.core.SwipeDir
import com.example.chat.ui.kit.ChatySpringToken
import com.example.chat.ui.kit.ChatySprings
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max

internal const val ISLAND_COMPACT_HEIGHT = 36f
internal const val ISLAND_PAIR_GAP = 8f
/** The liquid neck lets go before the second shape reaches its place. */
// The liquid neck holds on a little longer before it snaps, so the second shape reads as a cell dividing off.
internal const val ISLAND_NECK_BREAK = 12f
private const val ISLAND_CARD_CORNER = 30f

/** Room for the camera is left in the middle, so a resting pill holds one thing at each end. */
private fun restingWidth(content: IslandMode): Float = when (content) {
    is IslandMode.Live -> 196f
    is IslandMode.Call -> 168f
    is IslandMode.Notification, is IslandMode.Device, is IslandMode.Toggle -> 148f
    else -> 132f
}

/** Width in dp, never wider than [available]. */
internal fun islandWidth(content: IslandMode, phase: IslandPhase, style: KindStyle, widthScale: Float, available: Float): Float {
    val base = when (phase) {
        IslandPhase.Expanded -> 356f * style.cardW
        IslandPhase.Arriving -> 328f * style.w
        else -> restingWidth(content) * style.w
    }
    return (base * widthScale).coerceIn(ISLAND_COMPACT_HEIGHT, max(ISLAND_COMPACT_HEIGHT, available))
}

internal fun islandCorner(card: Boolean, compactHeight: Float, cornerFactor: Float, style: KindStyle): Float {
    val roundness = (if (style.corner < 0f) cornerFactor else style.corner).coerceIn(.2f, 1f)
    return (if (card) ISLAND_CARD_CORNER else compactHeight / 2f) * roundness
}

// Owner's island spec (2026-12-25): open and shrink styles. The first three keep their saved positions.
// Natural is the soft spring default. Liquid widens first, then drops; Reverse liquid drops first, then widens.
internal enum class IslandMotionStyle { Natural, Bouncy, Calm, Liquid, ReverseLiquid, Elastic, Fling, SlowMotion;
    companion object { fun of(value: Int) = entries.getOrElse(value) { Natural } }
}

/** Opening uses the shared expand spring. Closing is a little firmer, so the island gets out of the way. */
internal fun islandSpring(opening: Boolean, style: IslandMotionStyle, speed: Float): ChatySpringToken {
    val base = if (opening) ChatySprings.expand else ChatySpringToken(0.94f, 560f)
    val damping = when (style) {
        IslandMotionStyle.Natural, IslandMotionStyle.Liquid, IslandMotionStyle.ReverseLiquid -> base.dampingRatio
        IslandMotionStyle.Bouncy -> 0.68f
        IslandMotionStyle.Calm -> 1f
        IslandMotionStyle.Elastic -> 0.52f
        IslandMotionStyle.Fling -> 0.9f
        IslandMotionStyle.SlowMotion -> 0.9f
    }
    val stiffness = when (style) {
        IslandMotionStyle.Fling -> base.stiffness * 1.8f
        IslandMotionStyle.SlowMotion -> base.stiffness * 0.25f
        IslandMotionStyle.Elastic -> base.stiffness * 0.8f
        else -> base.stiffness
    }
    return ChatySpringToken(damping, stiffness * speed.coerceIn(.5f, 2f))
}

/** Half height of the neck at its thinnest, for two round ends of [diameter] whose centres are [distance] apart. */
internal fun islandNeck(distance: Float, diameter: Float, breakGap: Float): Float {
    val from = diameter * .35f
    val pinch = ((distance - from) / (diameter + breakGap - from)).coerceIn(0f, 1f)
    return diameter / 2f * (1f - pinch)
}

/** Travel of a shape that will not leave: it gives a little and then resists. */
internal fun islandRubber(distance: Float, limit: Float): Float =
    if (distance == 0f || limit <= 0f) 0f
    else (if (distance > 0f) 1f else -1f) * limit * (1f - exp(-abs(distance) / (limit * 2.5f)))

/** Extent of the drawn island in pixels, measured from its centre line and from the top of the window. */
internal data class IslandBounds(val left: Float, val right: Float, val height: Float) {
    fun union(other: IslandBounds) = IslandBounds(max(left, other.left), max(right, other.right), max(height, other.height))
}

internal enum class IslandWindowMode {
    /** The window never changes size. The system is told which part of it takes touches. */
    TouchRegion,
    /** The window is resized once before a movement and once after it, never during it. */
    Stepped,
}

/**
 * A large see-through window is only safe where touches can be limited to a region and where the
 * system trusts the window. Android 13 can limit the region. Accessibility windows are trusted.
 * An ordinary overlay is not: Android 12 and later drop taps that reach another app through it,
 * even where it is transparent. For that one the window has to stay close to the drawing.
 */
internal fun islandWindowMode(accessibility: Boolean, sdk: Int): IslandWindowMode =
    if (accessibility && sdk >= 33) IslandWindowMode.TouchRegion else IslandWindowMode.Stepped

internal data class IslandWindowSize(val width: Int, val height: Int, val touchable: Boolean)

/** [bounds] is null while nothing is drawn. The window is centred, so its width covers the longer side twice. */
internal fun islandWindowSize(
    mode: IslandWindowMode, bounds: IslandBounds?, margin: Float, screenWidth: Int, room: Int,
): IslandWindowSize = when {
    bounds == null -> IslandWindowSize(1, 1, false)
    mode == IslandWindowMode.TouchRegion -> IslandWindowSize(screenWidth, room, true)
    // Owner, 2026-12-28 (screen recording): opening the island jumped right and slid back. When the window got
    // wider, Android drew the new frame before moving the window's left edge, so the shape showed off centre for
    // a moment. The window now always spans the screen width and only its height follows the shape, so the
    // shape grows straight down from the camera and shrinks straight back up. Previous width:
    // ceil((max(bounds.left, bounds.right) + margin) * 2f).toInt().coerceIn(1, max(1, screenWidth))
    else -> IslandWindowSize(
        max(1, screenWidth),
        // A shallow strip below the shape, so the full-width window takes as few taps meant for the app as it can.
        ceil(bounds.height + margin / 3f).toInt().coerceIn(1, max(1, room)),
        true,
    )
}

/** True for activities a swipe may send away. A call is only ever made smaller. */
internal fun islandDismissible(content: IslandMode): Boolean = content !is IslandMode.Call && content != IslandMode.Idle

/**
 * What a swipe does right now. Switching needs a second activity and track actions need music.
 * Without them the swipe does the most useful thing left: next or previous track on music, and
 * removal on a message or a short status.
 */
internal fun islandSwipeAction(configured: SwipeAction, content: IslandMode, dir: SwipeDir, several: Boolean): SwipeAction = when (configured) {
    SwipeAction.Switch, SwipeAction.NextTrack, SwipeAction.PrevTrack, SwipeAction.PlayPause -> when {
        // On the music player a sideways swipe always changes the track. Other activities are reached from the
        // closed island, so the two never fight over one gesture.
        content is IslandMode.Media && (dir == SwipeDir.Left || dir == SwipeDir.Right) && configured == SwipeAction.Switch ->
            if (dir == SwipeDir.Left) SwipeAction.NextTrack else SwipeAction.PrevTrack
        configured == SwipeAction.Switch && several -> SwipeAction.Switch
        content is IslandMode.Media -> when {
            configured != SwipeAction.Switch -> configured
            dir == SwipeDir.Left -> SwipeAction.NextTrack
            dir == SwipeDir.Right -> SwipeAction.PrevTrack
            else -> SwipeAction.None
        }
        content is IslandMode.Notification -> SwipeAction.Dismiss
        else -> SwipeAction.None
    }
    else -> configured
}

/** How much of a message the island may show. Applied where it is drawn, so the preview shows it too. */
internal enum class IslandMessageDetail { Full, NameOnly, Hidden;
    companion object { fun of(value: Int) = entries.getOrElse(value) { Full } }
}

internal fun maskIsland(content: IslandMode, detail: IslandMessageDetail, hiddenTitle: String): IslandMode =
    if (content !is IslandMode.Notification || content.brief) content else when (detail) {
        IslandMessageDetail.Full -> content
        IslandMessageDetail.NameOnly -> content.copy(text = "")
        IslandMessageDetail.Hidden -> content.copy(title = hiddenTitle, text = "")
    }

internal fun IslandArrangement.masked(detail: IslandMessageDetail, hiddenTitle: String): IslandArrangement {
    if (detail == IslandMessageDetail.Full) return this
    fun hide(activity: IslandActivity) = activity.copy(content = maskIsland(activity.content, detail, hiddenTitle))
    return copy(primary = primary?.let(::hide), secondary = secondary?.let(::hide), stack = stack.map(::hide))
}


/** How long width and height wait before moving, in ms, for the liquid styles. Closing runs the order backwards. */
internal fun islandAxisDelays(style: IslandMotionStyle, opening: Boolean): Pair<Long, Long> {
    val lag = 110L
    return when (style) {
        IslandMotionStyle.Liquid -> if (opening) 0L to lag else lag to 0L
        IslandMotionStyle.ReverseLiquid -> if (opening) lag to 0L else 0L to lag
        else -> 0L to 0L
    }
}

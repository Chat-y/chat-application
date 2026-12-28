package com.example.chat.ui.chats.detail

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.spec

/**
 * Carries a portrait, and the name beside it, between the row that was tapped and the chat's header, both ways.
 * The two screens are never on screen together, so the side that leaves records its bounds here and the side that
 * arrives starts from them. A chat opened or closed any other way, from a notification for example, simply appears
 * in place, because nothing fresh was recorded for it.
 */
object AvatarFlight {
    private const val FRESH_MS = 900L

    private class Leg(val bounds: Rect, val at: Long) {
        val fresh: Boolean get() = !bounds.isEmpty && SystemClock.uptimeMillis() - at < FRESH_MS
    }

    private val outbound = HashMap<String, Leg>()
    private val infoRequests = HashSet<String>()
    /** The avatar preview asks for contact info; the chat opens it once on arrival. */
    fun requestInfo(conversationId: String) { infoRequests.add(conversationId) }
    fun takeInfoRequest(conversationId: String): Boolean = infoRequests.remove(conversationId)
    fun hasInfoRequest(conversationId: String): Boolean = conversationId in infoRequests
    private val inbound = HashMap<String, Leg>()
    private val header = HashMap<String, Rect>()

    /** Bumped when a chat closes, so rows that are already on screen look for their way back. */
    internal var returns by mutableIntStateOf(0)
        private set

    fun nameKey(conversationId: String) = "$conversationId#name"

    /** The row was tapped: [avatar] and, when it is known, [name] are where the header starts from. */
    fun depart(conversationId: String, avatar: Rect, name: Rect = Rect.Zero) {
        val now = SystemClock.uptimeMillis()
        outbound[conversationId] = Leg(avatar, now)
        if (!name.isEmpty) outbound[nameKey(conversationId)] = Leg(name, now) else outbound.remove(nameKey(conversationId))
    }

    fun land(key: String): Rect? = outbound.remove(key)?.takeIf { it.fresh }?.bounds

    /** The header reports where it sits, so a later [leave] knows where the way back starts. */
    internal fun seen(key: String, bounds: Rect) {
        header[key] = bounds
    }

    /** The chat is closing back to the list. Call before the route changes. */
    fun leave(conversationId: String) {
        val now = SystemClock.uptimeMillis()
        listOf(conversationId, nameKey(conversationId)).forEach { key ->
            header.remove(key)?.let { inbound[key] = Leg(it, now) }
        }
        returns++
    }

    internal fun comeBack(key: String): Rect? = inbound.remove(key)?.takeIf { it.fresh }?.bounds
}

/** Header side: grows from the row on the way in, and records where it sits for the way back. */
fun Modifier.avatarFlightTarget(key: String, alignStart: Boolean = false): Modifier = composed {
    val reduce = rememberChatyReduceMotion()
    val start = remember(key) { AvatarFlight.land(key) }
    val recorded = this.onGloballyPositioned {
        AvatarFlight.seen(key, Rect(it.positionInWindow(), Size(it.size.width.toFloat(), it.size.height.toFloat())))
    }
    if (start == null || reduce) recorded else recorded.flight(start, alignStart, token = key)
}

/** Row side: flies back from the header when its chat closes. */
fun Modifier.avatarFlightSource(key: String, alignStart: Boolean = false): Modifier = composed {
    val reduce = rememberChatyReduceMotion()
    val version = AvatarFlight.returns
    val from = remember(key, version) { AvatarFlight.comeBack(key) }
    if (from == null || reduce) this else flight(from, alignStart, token = version)
}

/** Draws the element at [from] and lets it settle into its own place. Hidden for the frame before its place is known. */
private fun Modifier.flight(from: Rect, alignStart: Boolean, token: Any): Modifier = composed {
    val progress = remember(token) { Animatable(0f) }
    var home by remember(token) { mutableStateOf(Rect.Zero) }
    LaunchedEffect(token) { progress.animateTo(1f, ChatySprings.expand.spec()) }
    this
        .onGloballyPositioned { home = Rect(it.positionInWindow(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        .graphicsLayer {
            if (progress.value >= 1f && !progress.isRunning) return@graphicsLayer
            if (home.isEmpty) { alpha = 0f; return@graphicsLayer }
            val left = 1f - progress.value
            val ratio = if (alignStart) from.height / home.height else from.width / home.width
            val scale = 1f + (ratio - 1f) * left
            scaleX = scale; scaleY = scale
            val travel: Offset = if (alignStart) {
                transformOrigin = TransformOrigin(0f, 0.5f)
                Offset(from.left - home.left, from.center.y - home.center.y)
            } else {
                from.center - home.center
            }
            translationX = travel.x * left; translationY = travel.y * left
        }
}

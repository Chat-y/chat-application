package com.example.chat.ui.chats.detail

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.spec

/**
 * Carries a portrait from the row that was tapped to the chat's header. The two screens are never on screen
 * together, so the row leaves its bounds here and the header starts from them. A chat opened any other way,
 * from a notification for example, simply appears in place.
 */
object AvatarFlight {
    private const val FRESH_MS = 900L
    private var id: String? = null
    private var from = Rect.Zero
    private var at = 0L

    fun depart(conversationId: String, bounds: Rect) {
        id = conversationId; from = bounds; at = SystemClock.uptimeMillis()
    }

    fun land(conversationId: String): Rect? {
        val rect = from.takeIf { id == conversationId && !it.isEmpty && SystemClock.uptimeMillis() - at < FRESH_MS }
        id = null
        return rect
    }
}

fun Modifier.avatarFlightTarget(conversationId: String): Modifier = composed {
    val start = remember(conversationId) { AvatarFlight.land(conversationId) }
    if (start == null || rememberChatyReduceMotion()) return@composed this
    val progress = remember(conversationId) { Animatable(0f) }
    var home by remember(conversationId) { mutableStateOf(Rect.Zero) }
    LaunchedEffect(conversationId) { progress.animateTo(1f, ChatySprings.expand.spec()) }
    this
        // Measured above the layer, so the flight never feeds back into its own target.
        .onGloballyPositioned { home = Rect(it.positionInWindow(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        .graphicsLayer {
            if (home.isEmpty || progress.value >= 1f && !progress.isRunning) return@graphicsLayer
            val left = 1f - progress.value
            val scale = 1f + (start.width / home.width - 1f) * left
            scaleX = scale; scaleY = scale
            val travel: Offset = start.center - home.center
            translationX = travel.x * left; translationY = travel.y * left
        }
}

package com.example.chat.ui.chats.detail

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Softens a message that is not the one being answered. Read in the layer, so typing and scrolling do not
 * recompose the list. Blur needs Android 12; older versions fade only.
 */
fun Modifier.replyFocusDim(amount: () -> Float): Modifier = graphicsLayer {
    val a = amount().coerceIn(0f, 1f)
    if (a < 0.01f) return@graphicsLayer
    alpha = 1f - 0.62f * a
    if (Build.VERSION.SDK_INT >= 31) {
        val radius = 5.dp.toPx() * a
        if (radius > 0.5f) renderEffect = BlurEffect(radius, radius, TileMode.Decal)
    }
}

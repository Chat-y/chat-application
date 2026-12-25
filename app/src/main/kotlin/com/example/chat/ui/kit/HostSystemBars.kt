package com.example.chat.ui.kit

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * The status bar and gesture bar sizes of the screen that opens a full-screen dialog (owner, 2026-12-25: buttons sat
 * under the gesture bar). A dialog drawn edge to edge often gets no insets of its own, so its padding read zero. Call
 * this before the Dialog, where the view is still the app's own window, and pad the dialog's content with it.
 */
@Composable
fun rememberHostSystemBars(): PaddingValues {
    val view = LocalView.current
    val density = LocalDensity.current
    return remember(view, density) {
        val bars = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        with(density) {
            PaddingValues(top = (bars?.top ?: 0).toDp().coerceAtLeast(24.dp), bottom = (bars?.bottom ?: 0).toDp().coerceAtLeast(16.dp))
        }
    }
}

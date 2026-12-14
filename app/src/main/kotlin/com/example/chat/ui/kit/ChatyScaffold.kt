package com.example.chat.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.chat.ui.theme.LocalAppColors

/**
 * The one page scaffold for the Chaty UI system.
 *
 * The chat screens use Material's Scaffold only for slots: a container colour, a top bar, a
 * bottom bar, a snackbar host and a floating action. This keeps those slots and nothing else,
 * so no Material surface elevation, no content-window inset guessing and no Material colour
 * role can reach a screen through it.
 *
 * Insets stay the caller's business on purpose: the app root already consumes top and horizontal
 * safe-drawing insets once (AppRoot), and each route owns its bottom and IME padding. A scaffold
 * that also applied insets would double-count them, which is the bug the root comment warns about.
 */
@Composable
fun ChatyScaffold(
    modifier: Modifier = Modifier,
    backgroundColor: Color = LocalAppColors.current.background,
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    snackbarHost: (@Composable () -> Unit)? = null,
    floatingAction: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(modifier.fillMaxSize().background(backgroundColor)) {
        Column(Modifier.fillMaxSize()) {
            if (topBar != null) topBar()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                content(PaddingValues(0.dp))
            }
            if (bottomBar != null) bottomBar()
        }
        if (snackbarHost != null) {
            Box(Modifier.align(Alignment.BottomCenter)) { snackbarHost() }
        }
        if (floatingAction != null) {
            Box(Modifier.align(Alignment.BottomEnd)) { floatingAction() }
        }
    }
}

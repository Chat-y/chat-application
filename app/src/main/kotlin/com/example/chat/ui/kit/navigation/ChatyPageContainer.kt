package com.example.chat.ui.kit.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier

/**
 * One root page of the navigation shell.
 *
 * The shell already scopes each destination's saved state by destination id, so a page that
 * leaves the pager's viewport keeps its scroll position, its open dialogs and its query. That
 * behaviour is right and easy to lose by accident: any new page wrapper that forgets the state
 * holder silently resets a screen every time the user swipes away and back.
 *
 * This is the single place that scoping happens, so the page wrapper is one call and cannot be
 * built without it. The holder is passed in rather than created here, because the shell owns one
 * holder for all pages and the account key that resets it.
 */
@Composable
fun ChatyPageContainer(
    pageKey: String,
    stateHolder: SaveableStateHolder,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        stateHolder.SaveableStateProvider(pageKey) { content() }
    }
}

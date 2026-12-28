package com.example.chat.ui.kit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.TransformOrigin
import com.example.chat.ui.chats.home.HomeSearchField
import com.example.chat.ui.theme.LocalThemeConfig

/**
 * The shared search for a screen's header: it buds out of the header's search button (top right) as a small cell,
 * swells to full width, and fuses back into the button when closed. The same field and motion as Home and Tasks.
 */
@Composable
fun ChatyHeaderSearchBud(
    open: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    focusRequester: FocusRequester,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    origin: TransformOrigin = TransformOrigin(0.70f, 0f),
) {
    val reduce = rememberChatyReduceMotion()
    AnimatedVisibility(
        visible = open || query.isNotEmpty(),
        modifier = modifier,
        enter = expandVertically(ChatySprings.expand.specOrSnap(reduce), expandFrom = Alignment.Top) + fadeIn(tween(if (reduce) 0 else 180)),
        exit = shrinkVertically(ChatySprings.expand.specOrSnap(reduce), shrinkTowards = Alignment.Top) + fadeOut(tween(if (reduce) 0 else 140)),
    ) {
        val bud by transition.animateFloat(transitionSpec = { ChatySprings.liquidDrop.specOrSnap(reduce) }, label = "headerSearchBud") {
            if (it == EnterExitState.Visible) 1f else 0f
        }
        Box(Modifier.chatyBudReveal({ bud }, origin)) {
            HomeSearchField(theme = LocalThemeConfig.current, value = query, onValueChange = onQueryChange, hint = hint,
                focusRequester = focusRequester, onClose = onClose)
        }
        LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    }
}

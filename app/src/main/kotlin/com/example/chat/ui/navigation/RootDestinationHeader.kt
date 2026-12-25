package com.example.chat.ui.navigation

import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.core.theme.ChatyColors

/** Search text typed in the Calls and Tasks headers, read by those pages to filter their lists. */
object RootHeaderSearch {
    val open = mutableStateOf<String?>(null)
    val queries = mutableStateMapOf<String, String>()
    fun query(id: String): String = queries[id].orEmpty()
    fun close() { open.value?.let { queries[it] = "" }; open.value = null }
}

/** Set while root actions render inside [RootDestinationHeader]: only the avatar cell is drawn there. */
val LocalRootActionsAvatarOnly = staticCompositionLocalOf { false }

/** Destinations whose header uses Home's own search (owner, 2026-12-25: "copy the Home component"). */
val RootSearchDestinations = setOf("calls", "tasks")

/**
 * The Calls and Tasks header: the very same liquid search header as Home, with the page title, the search drop
 * and the account avatar as the joined cell. Tapping search pulls the drop out into the field, as on Home.
 */
@Composable
fun RootDestinationHeader(colors: ChatyColors, title: String, activeId: String, height: Dp = 56.dp, actions: @Composable (String) -> Unit) {
    val focus = remember(activeId) { FocusRequester() }
    val open = RootHeaderSearch.open.value == activeId
    LaunchedEffect(open) { if (open) { withFrameNanos { }; runCatching { focus.requestFocus() } } }
    androidx.activity.compose.BackHandler(open) { RootHeaderSearch.close() }
    com.example.chat.ui.kit.LiquidSearchHeader(
        open = open,
        onToggle = { if (open) RootHeaderSearch.close() else RootHeaderSearch.open.value = activeId },
        query = RootHeaderSearch.query(activeId),
        onQueryChange = { RootHeaderSearch.queries[activeId] = it },
        hint = "Search " + title.lowercase(),
        focusRequester = focus,
        cellCount = 1,
        height = height,
        modifier = Modifier.height(height),
        cells = { CompositionLocalProvider(LocalRootActionsAvatarOnly provides true) { actions(activeId) } },
        title = {
            Text(title, color = colors.foreground, fontSize = 22.sp, fontWeight = FontWeight.W800, maxLines = 1,
                overflow = TextOverflow.Ellipsis, letterSpacing = (-0.4).sp)
        },
    )
}

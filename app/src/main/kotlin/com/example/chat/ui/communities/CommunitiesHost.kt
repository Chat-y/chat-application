package com.example.chat.ui.communities

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.chat.ServiceLocator
import com.example.chat.domain.models.Conversation

/**
 * Wires the Communities destination to the groups the app already has.
 *
 * The data is the same conversation list the Chats and Groups destinations read, filtered to
 * groups, so there is no second source and no new backend call. It listens for the same change
 * events ChatsHomeHost listens for, so a group created or renamed elsewhere shows up here without
 * a manual refresh.
 */
@Composable
fun CommunitiesHost(
    onOpenCommunity: (Conversation) -> Unit,
    onNewCommunity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val api = ServiceLocator.apiBackend
    var rev by remember { mutableIntStateOf(0) }
    DisposableEffect(api) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        val listener: () -> Unit = { main.post { if (alive.get()) rev++ } }
        api.addListener(listener)
        onDispose {
            alive.set(false)
            api.removeListener(listener)
        }
    }
    LaunchedEffect(api.isAuthenticated, api.currentUser?.id) {
        if (api.isAuthenticated) api.ensureInitialSyncIfNeeded()
    }
    @Suppress("UNUSED_EXPRESSION") rev
    val rows = remember(rev, api.conversations) { CommunitiesLogic.rows(api.conversations) }
    CommunitiesScreen(
        rows = rows,
        onOpenCommunity = { row ->
            api.conversations.firstOrNull { it.id == row.id }?.let(onOpenCommunity)
        },
        onNewCommunity = onNewCommunity,
        modifier = modifier,
    )
}

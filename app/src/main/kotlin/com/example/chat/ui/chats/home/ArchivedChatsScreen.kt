package com.example.chat.ui.chats.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Unarchive
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.R
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.core.theme.argbWithAlpha
import com.example.chat.domain.models.Conversation
import com.example.chat.domain.models.HomePreferences
import androidx.compose.foundation.ExperimentalFoundationApi

/** Port of _ArchivedChatsScreen: archived list with selection mode,
 *  unarchive + delete (confirm dialog copy from the Dart source) and its own
 *  simpler timestamp rules. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun ArchivedChatsScreen(
    conversations: List<Conversation>,
    theme: ThemeConfig,
    homePrefs: HomePreferences,
    onBack: () -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onToggleArchive: (String) -> Unit,
    onDeleteConversations: (List<String>) -> Unit,
    isConversationHidden: (String) -> Boolean = { false },
    /** HOME-RET-003: locked archived chats stay listed but masked and not bulk-actionable. Default false keeps the current call site compiling. */
    isConversationLocked: (String) -> Boolean = { false },
    listState: LazyListState = rememberLazyListState(),
) {
    val noMessages = stringResource(R.string.home_archived_chats_screen_no_messages)
    val lockedPreview = stringResource(R.string.home_ret_locked_preview)
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val archived = ArchiveVisibilityPolicy.visible(conversations, isConversationHidden)
    val hiddenOrLocked: (String) -> Boolean = { isConversationHidden(it) || isConversationLocked(it) }
    val actionableIds = ArchiveVisibilityPolicy.actionableIds(selectedIds, conversations, hiddenOrLocked)
    val isSelectionMode = actionableIds.isNotEmpty()

    // Remove stale selections and close a stale confirmation rather than
    // letting a hidden/removed row be acted on from an old selection.
    androidx.compose.runtime.LaunchedEffect(actionableIds) {
        selectedIds = actionableIds.toSet()
        if (actionableIds.isEmpty()) showDeleteConfirm = false
    }

    if (showDeleteConfirm && isSelectionMode) {
        val count = actionableIds.size
        HomeConfirmDialog(
            title = pluralStringResource(R.plurals.home_archive_delete_chats_title, count, count),
            message = stringResource(R.string.home_archived_chats_screen_this_removes_the_selected_conversations_for_this_account),
            confirmLabel = stringResource(R.string.home_archived_chats_screen_delete),
            onConfirm = {
                val ids = ArchiveVisibilityPolicy.actionableIds(selectedIds, conversations, hiddenOrLocked)
                if (ids.isNotEmpty()) onDeleteConversations(ids)
                selectedIds = emptySet()
                showDeleteConfirm = false
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    Scaffold(containerColor = Color(theme.backgroundColor)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(theme.cardColor))
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.back,
                            semanticLabel = stringResource(R.string.home_archived_chats_screen_clear_selection),
                            color = Color(theme.primaryTextColor),
                        )
                    }
                    Text(
                        actionableIds.size.toString(),
                        color = Color(theme.primaryTextColor),
                        fontWeight = FontWeight.W800,
                        fontSize = 19.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        ArchiveVisibilityPolicy.actionableIds(selectedIds, conversations, hiddenOrLocked)
                            .forEach(onToggleArchive)
                        selectedIds = emptySet()
                    }) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.unarchive, semanticLabel = stringResource(R.string.home_archived_chats_screen_unarchive), color = Color(theme.primaryTextColor))
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.delete, semanticLabel = stringResource(R.string.home_archived_chats_screen_delete), color = Color(theme.primaryTextColor))
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(theme.surfaceColor))
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.back,
                            semanticLabel = stringResource(R.string.home_archived_chats_screen_back),
                            color = Color(theme.primaryTextColor),
                        )
                    }
                    Text(
                        stringResource(R.string.home_archived_chats_screen_archived),
                        modifier = Modifier.semantics { heading() },
                        color = Color(theme.primaryTextColor),
                        fontSize = 19.sp,
                    )
                }
            }
            if (archived.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.archive,
                        semanticLabel = null,
                        color = Color(theme.secondaryTextColor),
                        modifier = Modifier.width(56.dp).height(56.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.home_archived_chats_screen_no_archived_chats),
                        modifier = Modifier.semantics { heading() },
                        color = Color(theme.primaryTextColor),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.W700,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.home_archived_chats_screen_chats_you_archive_will_appear_here),
                        color = Color(theme.secondaryTextColor),
                        fontSize = 13.5.sp,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.padding(vertical = 8.dp), state = listState) {
                    items(archived, key = { it.id }) { conversation ->
                        val isSelected = selectedIds.contains(conversation.id)
                        val isLocked = isConversationLocked(conversation.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSelected) Color(argbWithAlpha(theme.accentColor, 0.12))
                                    else Color.Transparent,
                                )
                                .semantics { selected = isSelected }
                                .combinedClickable(
                                    role = Role.Button,
                                    onClick = {
                                        if (isSelectionMode && !isLocked) {
                                            selectedIds = if (isSelected) selectedIds - conversation.id
                                            else selectedIds + conversation.id
                                        } else {
                                            onOpenConversation(conversation)
                                        }
                                    },
                                    onLongClick = {
                                        if (isLocked) return@combinedClickable
                                        selectedIds = if (isSelected) selectedIds - conversation.id
                                        else selectedIds + conversation.id
                                    },
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HomeAvatar(
                                initials = conversation.avatarInitials
                                    ?: conversation.title.take(2).uppercase(),
                                color = parseAvatarColorHex(conversation.avatarColorHex, Color(theme.accentColor)),
                                size = 48f,
                                shape = homePrefs.avatarShape,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        conversation.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = Color(theme.primaryTextColor),
                                        fontSize = (16 * theme.fontScale).sp,
                                        fontWeight = if (conversation.unreadCount > 0) FontWeight.W800 else FontWeight.W600,
                                        modifier = Modifier.weight(1f),
                                    )
                                    HomeTimeLabel(
                                        text = HomeFormatters.formatArchivedTime(conversation.lastMessageTime),
                                        highlight = conversation.unreadCount > 0,
                                        color = Color(theme.secondaryTextColor),
                                        highlightColor = Color(theme.accentColor),
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (isLocked) lockedPreview else conversation.lastMessageText.ifEmpty { noMessages },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (conversation.unreadCount > 0) {
                                            Color(theme.primaryTextColor)
                                        } else {
                                            Color(theme.secondaryTextColor)
                                        },
                                        fontSize = (12.5 * theme.fontScale).sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (conversation.unreadCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .padding(start = 6.dp)
                                                .background(Color(theme.accentColor), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                conversation.unreadCount.toString(),
                                                color = Color(theme.onAccentColor),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.W800,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

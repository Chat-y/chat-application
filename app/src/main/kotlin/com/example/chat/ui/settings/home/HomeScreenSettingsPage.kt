package com.example.chat.ui.settings.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.domain.models.HomePreferences
import com.example.chat.ui.chats.home.HOME_GROUP_CHATS_BY_DATE
import com.example.chat.ui.chats.home.homeDateGroupingEnabled
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyHapticsPort
import com.example.chat.ui.kit.ChatyPredictiveBackHandler
import com.example.chat.ui.kit.ChatyPredictiveBackSurface
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.kit.springInteractiveScale
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.rememberPreferencesVersion
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm

private enum class HomeSection { ChatList, Menu, Forwarding }

private class HomeTile(val icon: ChatyIconId, val title: String, val description: String, val onOpen: () -> Unit)

/**
 * Home screen customisation as named tiles. Header, rows and button open pages owned by the
 * caller; the smaller sections open here.
 */
@Composable
fun HomeScreenSettingsPage(
    preferences: ChatyPreferencesController,
    onOpenHeader: () -> Unit,
    onOpenRows: () -> Unit,
    onOpenFab: () -> Unit,
    onBack: () -> Unit,
) {
    rememberPreferencesVersion(preferences)
    var section by rememberSaveable { mutableStateOf<HomeSection?>(null) }
    ChatyPredictiveBackSurface(resetKey = section) {
        ChatyPredictiveBackHandler(enabled = section != null) { section = null }
        when (section) {
            null -> HomeTiles(
                buildList {
                    add(HomeTile(ChatyIconId.alignTop, "Header", "Layout, name, search and tabs", onOpenHeader))
                    add(HomeTile(ChatyIconId.list, "Chat rows", "Text size, colours and status dots", onOpenRows))
                    add(HomeTile(ChatyIconId.chats, "Chat list", "Date headings, dividers and names") { section = HomeSection.ChatList })
                    add(HomeTile(ChatyIconId.fabChat, "Floating button", "Colours and its quick actions", onOpenFab))
                    add(HomeTile(ChatyIconId.menu, "Menu", "What the home menu shows") { section = HomeSection.Menu })
                    add(HomeTile(ChatyIconId.forward, "Forwarding", "Who is listed when you forward") { section = HomeSection.Forwarding })
                },
                onBack,
            )
            HomeSection.ChatList -> ChatListSettings(preferences) { section = null }
            HomeSection.Menu -> MenuSettings(preferences) { section = null }
            HomeSection.Forwarding -> ForwardingSettings(preferences) { section = null }
        }
    }
}

@Composable
private fun HomeTiles(tiles: List<HomeTile>, onBack: () -> Unit) {
    // Large text gets one column, so descriptions never break into slivers.
    val config = LocalConfiguration.current
    val columns = when {
        config.fontScale > 1.4f || config.screenWidthDp < 320 -> 1
        config.screenWidthDp >= 720 -> 3
        else -> 2
    }
    ChatySettingsPage("Home screen", "Choose a part to change", onBack = onBack) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { HomeSectionTile(it, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }
}

@Composable
private fun HomeSectionTile(tile: HomeTile, modifier: Modifier) {
    val colors = LocalAppColors.current
    val form = LocalChatyForm.current
    val view = LocalView.current
    Column(
        modifier.springInteractiveScale(0.97f, enableHaptic = false).heightIn(min = 132.dp)
            .clip(form.tileShape(first = true, last = true)).background(chatyTileColor())
            .clickable(role = Role.Button, onClickLabel = "Open ${tile.title}") { ChatyHapticsPort.selection(view); tile.onOpen() }
            .padding(16.dp),
    ) {
        Box(Modifier.size(44.dp).background(colors.primary.copy(alpha = 0.15f), form.wellShape(44.dp)), contentAlignment = Alignment.Center) {
            ChatyIcon(tile.icon, size = 22.dp, color = colors.primary)
        }
        Spacer(Modifier.height(14.dp))
        Text(tile.title, color = colors.foreground, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.W700)
        Text(tile.description, Modifier.padding(top = 2.dp), color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun ToggleRow(icon: ChatyIconId, title: String, subtitle: String, value: Boolean, onChanged: (Boolean) -> Unit) = GbSettingRow(
    title = title, subtitle = subtitle, switchValue = value, onSwitchChanged = onChanged,
    iconContent = { ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.primary) },
)

/** Changes the latest saved home preferences, so two quick taps never undo each other. */
private fun ChatyPreferencesController.editHome(title: String, change: (HomePreferences) -> HomePreferences) =
    updateHome(change(home), logTitle = title)

@Composable
private fun ChatListSettings(preferences: ChatyPreferencesController, onBack: () -> Unit) {
    val home = preferences.home
    ChatySettingsPage("Chat list", onBack = onBack) {
        ConnectedGroup {
            ToggleRow(ChatyIconId.calendar, "Group chats by date", "Adds Today, Yesterday and Earlier headings", homeDateGroupingEnabled(preferences.gbFeatures)) {
                preferences.updateGbFeature(HOME_GROUP_CHATS_BY_DATE, it)
            }
            ToggleRow(ChatyIconId.minus, "Hide dividers", "Removes the line between chats, in styles that have one", home.hideChatsDivider) { on ->
                preferences.editHome("Hide Chats Divider") { it.copy(hideChatsDivider = on) }
            }
            ToggleRow(ChatyIconId.personOff, "Hide unsaved numbers", "Shows a general name instead of the number", home.hideUnsavedNumbers) { on ->
                preferences.editHome("Hide unsaved numbers") { it.copy(hideUnsavedNumbers = on) }
            }
        }
    }
}

@Composable
private fun MenuSettings(preferences: ChatyPreferencesController, onBack: () -> Unit) {
    val home = preferences.home
    ChatySettingsPage("Menu", "What the home menu shows", onBack = onBack) {
        ConnectedGroup {
            ToggleRow(ChatyIconId.groupAdd, "New group, chat and call", "Actions that start something new", home.menuShowNewActions) { on ->
                preferences.editHome("Home menu new actions") { it.copy(menuShowNewActions = on) }
            }
            ToggleRow(ChatyIconId.star, "Starred and archived", "Shortcuts to messages and chats you kept", home.menuShowSavedChats) { on ->
                preferences.editHome("Home menu saved chats") { it.copy(menuShowSavedChats = on) }
            }
            ToggleRow(ChatyIconId.markRead, "Mark all as read", "Clears every unread count", home.menuShowMarkRead) { on ->
                preferences.editHome("Home menu mark read") { it.copy(menuShowMarkRead = on) }
            }
            ToggleRow(ChatyIconId.share, "Share Chaty", "Send someone the download link", home.menuShowShare) { on ->
                preferences.editHome("Home menu share") { it.copy(menuShowShare = on) }
            }
            ToggleRow(ChatyIconId.dialpad, "Message a number", "Write to someone who is not in your contacts", home.menuShowMessageNumber) { on ->
                preferences.editHome("Home menu message number") { it.copy(menuShowMessageNumber = on) }
            }
        }
    }
}

@Composable
private fun ForwardingSettings(preferences: ChatyPreferencesController, onBack: () -> Unit) {
    val home = preferences.home
    ChatySettingsPage("Forwarding", "Who is listed when you forward a message", onBack = onBack) {
        ConnectedGroup {
            ToggleRow(ChatyIconId.speed, "Frequent contacts", "People you message most", !home.hideFrequentlyContacted) { on ->
                preferences.editHome("Hide Frequently contacted") { it.copy(hideFrequentlyContacted = !on) }
            }
            ToggleRow(ChatyIconId.history, "Recent chats", "Chats you used lately", !home.hideRecentChats) { on ->
                preferences.editHome("Hide Recent chats") { it.copy(hideRecentChats = !on) }
            }
            ToggleRow(ChatyIconId.contacts, "Other contacts", "Everyone else", !home.hideOtherContacts) { on ->
                preferences.editHome("Hide Other contacts") { it.copy(hideOtherContacts = !on) }
            }
        }
    }
}

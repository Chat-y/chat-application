package com.example.chat.ui.settings.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ReleaseFeatures
import com.example.chat.ServiceLocator
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.domain.models.ConversationPreferences
import com.example.chat.ui.icons.ChatyGlyphVectors
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.kit.rememberGbPickers
import com.example.chat.ui.settings.ChatyChoiceTile
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.rememberPreferencesVersion
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import kotlin.math.abs

private val textScales = listOf(0.85f to "Small", 1.0f to "Default", 1.15f to "Large")

/** Chat screen settings: four detail pages, text size, and the options that change how a chat behaves. */
@Composable
fun ConversationSettingsPage(
    preferences: ChatyPreferencesController,
    onBack: () -> Unit,
    onOpenActionBar: () -> Unit,
    onOpenBubbleAndTicks: () -> Unit,
    onOpenEntryStyle: () -> Unit,
    onOpenMoreOptions: () -> Unit,
) {
    rememberPreferencesVersion(preferences)
    val colors = LocalAppColors.current
    val pickers = rememberGbPickers()
    val c = preferences.conversation
    // Edits start from the latest saved value, so two quick changes never undo each other.
    fun edit(title: String, change: (ConversationPreferences) -> ConversationPreferences) =
        preferences.updateConversation(change(preferences.conversation), logTitle = title)

    ChatySettingsPage("Chat screen", "How your conversations look and behave", onBack = onBack) {
        ConnectedGroupHeading("Appearance")
        ConnectedGroup {
            OpenRow(ChatyIconId.conversationActionBar, "Top bar", "Name, photo and call buttons", onOpenActionBar)
            OpenRow(ChatyIconId.chats, "Bubbles and ticks", "Shapes, colours and message status", onOpenBubbleAndTicks)
            OpenRow(ChatyIconId.entry, "Message box", "Where you type, record and send", onOpenEntryStyle)
            OpenRow(ChatyIconId.palette, "More colours", "Emoji, links, names and notices", onOpenMoreOptions)
        }

        ConnectedGroupHeading("Text size")
        ConnectedGroup {
            val scale = ServiceLocator.chatFontScale.value
            val selected = textScales.minBy { abs(it.first - scale) }
            ChatyChoiceTile(
                title = "Message text", options = textScales, selectedOption = selected, optionLabel = { it.second },
                onSelected = { ServiceLocator.setChatFontScale(it.first) },
            )
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
                Column(
                    Modifier.widthIn(max = 260.dp).background(colors.primary.copy(alpha = 0.15f), RoundedCornerShape(LocalChatyForm.current.bubbleOuter)).padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text("This is how your messages will look", color = colors.foreground, fontSize = (15f * scale).sp, lineHeight = (20f * scale).sp)
                    Text("10:42", color = colors.foregroundSecondary, fontSize = (12f * scale).sp)
                }
            }
        }

        ConnectedGroupHeading("Messages")
        ConnectedGroup {
            if (ReleaseFeatures.MESSAGE_REACTIONS) ToggleRow(ChatyIconId.reactionAdd, "Double tap to react", "Adds your quick reaction to a message", !c.disableDoubleTapReaction) { on ->
                edit("Disable double tap reaction") { it.copy(disableDoubleTapReaction = !on) }
            }
            ToggleRow(ChatyIconId.moreOptions, "Tap a message for options", "Holding a message always opens them", !c.disableMoreOptionsFromBubble) { on ->
                edit("Disable bubble options dialog") { it.copy(disableMoreOptionsFromBubble = !on) }
            }
            ToggleRow(ChatyIconId.copy, "Copy messages without names", "Leaves out the date and name when you copy more than one", c.hideDateAndName) { on ->
                edit("Hide date and name on copy") { it.copy(hideDateAndName = on) }
            }
            ToggleRow(ChatyIconId.attachment, "Large attachment menu", "Opens the full menu at once", c.newAttachmentPickerUi) { on ->
                edit("Attachment picker") { it.copy(newAttachmentPickerUi = on) }
            }
            ToggleRow(ChatyIconId.profileWallpaper, "Photo as wallpaper", "Uses the person's profile photo behind the chat", c.profilePicWallpaper) { on ->
                edit("Profile Pic Wallpaper") { it.copy(profilePicWallpaper = on) }
            }
        }

        ConnectedGroupHeading("Groups")
        ConnectedGroup {
            ToggleRow(ChatyIconId.badge, "Mark group admins", "Shows a symbol next to their name", !c.hideAdminNameIcon) { on ->
                edit("Hide admin icon") { it.copy(hideAdminNameIcon = !on) }
            }
            if (!c.hideAdminNameIcon) ChatyChoiceTile(
                title = "Admin symbol", options = listOf("Default", "Star", "Shield", "Crown", "Badge"),
                selectedOption = c.groupAdminIcon.ifEmpty { "Default" }, optionLabel = { it },
                onSelected = { icon -> edit("Group admin icon") { it.copy(groupAdminIcon = icon) } },
            )
        }

        // The bar only fits beside a chat on wide screens, so phones do not list it.
        if (LocalConfiguration.current.screenWidthDp >= 720) {
        ConnectedGroupHeading("Quick contacts")
        ConnectedGroup {
            ToggleRow(ChatyIconId.sidebar, "Contact bar in chats", "Switch to another chat without going back", c.enableQuickContactSidebar) { on ->
                edit("Quick Contact Sidebar") { it.copy(enableQuickContactSidebar = on) }
            }
            if (c.enableQuickContactSidebar) {
                ChatyChoiceTile(
                    title = "Position", options = listOf("Top", "Bottom"), selectedOption = c.quickContactSidebarPosition, optionLabel = { it },
                    onSelected = { position -> edit("Quick Contact Sidebar Position") { it.copy(quickContactSidebarPosition = position) } },
                )
                GbSettingRow(
                    title = "Background colour", icon = ChatyGlyphVectors.of(ChatyIconId.paintFill), colorValue = c.quickContactBgColor,
                    onColorTap = { pickers.showColor("Background colour", c.quickContactBgColor) { color -> edit("Quick Contact Background") { it.copy(quickContactBgColor = color) } } },
                )
                GbSettingRow(
                    title = "Text colour", icon = ChatyGlyphVectors.of(ChatyIconId.textFormat), colorValue = c.quickContactTextColor,
                    onColorTap = { pickers.showColor("Text colour", c.quickContactTextColor) { color -> edit("Quick Contact Text Color") { it.copy(quickContactTextColor = color) } } },
                )
            }
        }
        }
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
    pickers.Host()
}

@Composable
private fun OpenRow(icon: ChatyIconId, title: String, subtitle: String, onOpen: () -> Unit) = GbSettingRow(
    title = title, subtitle = subtitle, hasSubScreen = true, onTap = onOpen,
    iconContent = { ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.primary) },
)

@Composable
private fun ToggleRow(icon: ChatyIconId, title: String, subtitle: String, value: Boolean, onChanged: (Boolean) -> Unit) = GbSettingRow(
    title = title, subtitle = subtitle, switchValue = value, onSwitchChanged = onChanged,
    iconContent = { ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.primary) },
)

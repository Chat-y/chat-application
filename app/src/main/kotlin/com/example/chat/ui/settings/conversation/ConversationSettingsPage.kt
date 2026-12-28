package com.example.chat.ui.settings.conversation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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
            // Text size preview drawn with the chosen bubble and colours (owner, 2026-12-25). Previous: one plain tinted box.
            val accent = colors.primary
            val style = com.example.chat.core.theme.bubbleStyleIdFromString(c.bubbleStyle)
            val outFill = c.rightBubbleColor?.let { androidx.compose.ui.graphics.Color(it) } ?: accent
            val outText = c.rightChatBubbleTextColor?.let { androidx.compose.ui.graphics.Color(it) } ?: conversationOnColor(outFill, colors.foreground, colors.background)
            val inFill = c.leftBubbleColor?.let { androidx.compose.ui.graphics.Color(it) } ?: colors.surfaceSecondary
            val inText = c.leftChatBubbleTextColor?.let { androidx.compose.ui.graphics.Color(it) } ?: colors.foreground
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                    com.example.chat.ui.kit.ChatyBubbleContainer(styleId = style, isMe = false, fillColor = inFill, accentColor = accent, modifier = Modifier.widthIn(max = 260.dp)) {
                        Text("How does this size read?", color = inText, fontSize = (15f * scale).sp, lineHeight = (20f * scale).sp)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    com.example.chat.ui.kit.ChatyBubbleContainer(styleId = style, isMe = true, fillColor = outFill, accentColor = accent, modifier = Modifier.widthIn(max = 260.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("This is how your messages will look", color = outText, fontSize = (15f * scale).sp, lineHeight = (20f * scale).sp)
                            Text("10:42", color = outText.copy(alpha = 0.7f), fontSize = (11f * scale).sp)
                        }
                    }
                }
            }
        }

        ConnectedGroupHeading("Messages")
        ConnectedGroup {
            // One setting for double tap (owner, 2026-12-25): pick the emoji, or Off. Double-tapping a bubble adds it
            // with the pop animation. Before, the on/off switch lived here and the emoji choice lived in the chat menu.
            if (ReleaseFeatures.MESSAGE_REACTIONS) {
                var morePicker by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                val current = if (c.disableDoubleTapReaction) null else c.doubleTapReactionEmoji
                GbSettingRow(title = "Double tap to react",
                    subtitle = if (current == null) "Off. Double tap does nothing." else "Double-tap any message to add $current",
                    iconContent = { ChatyIcon(ChatyIconId.reactionAdd, size = 20.dp, color = colors.primary) })
                Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Composable fun choice(label: String, selected: Boolean, onPick: () -> Unit) {
                        androidx.compose.foundation.layout.Box(Modifier.height(44.dp).widthIn(min = 44.dp)
                            .background(if (selected) colors.primary.copy(alpha = 0.18f) else colors.foreground.copy(alpha = 0.06f), RoundedCornerShape(22.dp))
                            .then(if (selected) Modifier.border(1.5.dp, colors.primary, RoundedCornerShape(22.dp)) else Modifier)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onPick)
                            .padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text(label, fontSize = if (label.length <= 2) 20.sp else 14.sp, color = colors.foreground)
                        }
                    }
                    choice("Off", current == null) { edit("Double tap reaction") { it.copy(disableDoubleTapReaction = true) } }
                    val quick = listOf("❤️", "👍", "😂", "🔥", "😮", "😢", "🙏", "🎉")
                    (if (current != null && current !in quick) listOf(current) + quick else quick).forEach { e ->
                        choice(e, current == e) { edit("Double tap reaction") { it.copy(disableDoubleTapReaction = false, doubleTapReactionEmoji = e) } }
                    }
                    choice("More…", false) { morePicker = true }
                }
                if (morePicker) {
                    androidx.compose.material3.ModalBottomSheet(onDismissRequest = { morePicker = false }, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                        com.example.chat.ui.chats.detail.ChatyEmojiPickerSheet(theme = com.example.chat.ui.theme.LocalThemeConfig.current, reactionMode = true, composerMode = false,
                            onEmojiPicked = { e ->
                                if (e.isNotEmpty()) edit("Double tap reaction") { it.copy(disableDoubleTapReaction = false, doubleTapReactionEmoji = e) }
                                morePicker = false
                            })
                    }
                }
            }
            ToggleRow(ChatyIconId.moreOptions, "Tap a message for options", "Holding a message always opens them", !c.disableMoreOptionsFromBubble) { on ->
                edit("Disable bubble options dialog") { it.copy(disableMoreOptionsFromBubble = !on) }
            }
            ToggleRow(ChatyIconId.copy, "Copy messages without names", "Leaves out the date and name when you copy more than one", c.hideDateAndName) { on ->
                edit("Hide date and name on copy") { it.copy(hideDateAndName = on) }
            }
// Removed on the owner's ask (2026-12-25): the paperclip always opens the gallery sheet.
            // ToggleRow(ChatyIconId.attachment, "Large attachment menu", "Opens the full menu at once", c.newAttachmentPickerUi) { on ->
            // edit("Attachment picker") { it.copy(newAttachmentPickerUi = on) }
            // }
            ToggleRow(ChatyIconId.profileWallpaper, "Photo as wallpaper", "Uses the person's profile photo behind the chat", c.profilePicWallpaper) { on ->
                edit("Profile Pic Wallpaper") { it.copy(profilePicWallpaper = on) }
            }
            // Whose photo (owner, 2026-12-25): the other person's, your own, or a custom picture set in Wallpaper.
            if (c.profilePicWallpaper) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val store = remember { ctx.getSharedPreferences("chaty_wallpaper", android.content.Context.MODE_PRIVATE) }
                var source by remember { mutableStateOf(store.getString("photo_source", "theirs") ?: "theirs") }
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    listOf("theirs" to "Their photo", "mine" to "My photo").forEach { (id, label) ->
                        com.example.chat.ui.kit.ChatyChoiceTile(label = label, onClick = { source = id; store.edit().putString("photo_source", id).apply() },
                            selected = source == id, modifier = Modifier.weight(1f), compact = true)
                    }
                }
                Text("For a picture of your own, turn this off and choose Image in Wallpaper.", color = LocalAppColors.current.foregroundSecondary,
                    fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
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

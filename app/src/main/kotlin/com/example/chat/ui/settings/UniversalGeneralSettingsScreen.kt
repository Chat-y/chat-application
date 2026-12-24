package com.example.chat.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.domain.models.UniversalPreferences
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.theme.LocalAppColors

private const val SERVER = "Server"
private const val IN_APP = "In-app"

/** Translation, forwarding and gestures. Alerts are in Notifications, and Always online is in Developer options. */
@Composable
fun UniversalGeneralSettingsScreen(preferences: ChatyPreferencesController, onBack: () -> Unit) {
    rememberPreferencesVersion(preferences)
    val prefs = preferences.universal
    fun edit(title: String, change: (UniversalPreferences) -> UniversalPreferences) =
        preferences.updateUniversal(change(preferences.universal), logTitle = title)

    ChatySettingsPage("Chat behaviour", "Translation, forwarding and gestures", onBack = onBack) {
        ConnectedGroupHeading("Translation")
        ConnectedGroup {
            ChatyChoiceTile(
                title = "Translate with", options = listOf(SERVER, IN_APP),
                subtitle = if (prefs.translateOption == IN_APP) "Nothing leaves this phone. Translation is not available on the phone yet."
                else "Chaty asks before a message is sent to the online translator",
                selectedOption = if (prefs.translateOption == IN_APP) IN_APP else SERVER,
                optionLabel = { if (it == IN_APP) "This phone only" else "Online" },
                onSelected = { choice -> edit("Translate with") { it.copy(translateOptionSettings = choice) } },
            )
        }
        ConnectedGroupHeading("Sending")
        ConnectedGroup {
            ToggleRow(ChatyIconId.forward, "Forward to more chats", "Up to 250 chats at once", prefs.increaseForwardLimit) { on ->
                edit("Increase Forward limit") { it.copy(increaseForwardLimit = on) }
            }
        }
        ConnectedGroupHeading("In a chat")
        ConnectedGroup {
            ToggleRow(ChatyIconId.swipe, "Swipe right to go back", "Swipe across a chat to leave it", !prefs.disableSwipeToExit) { on ->
                edit("Swipe to exit conversation") { it.copy(disableSwipeToExitConversation = !on) }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
}

@Composable
private fun ToggleRow(icon: ChatyIconId, title: String, subtitle: String, value: Boolean, onChanged: (Boolean) -> Unit) = GbSettingRow(
    title = title, subtitle = subtitle, switchValue = value, onSwitchChanged = onChanged,
    iconContent = { ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.primary) },
)

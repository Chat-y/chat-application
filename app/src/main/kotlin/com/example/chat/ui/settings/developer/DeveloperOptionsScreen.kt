package com.example.chat.ui.settings.developer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ServiceLocator
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.domain.models.HomePreferences
import com.example.chat.domain.models.PrivacyPreferences
import com.example.chat.domain.models.UniversalPreferences
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.state.collectSettingsState
import com.example.chat.ui.settings.state.settingsSnapshotFlow
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

private data class DeveloperState(
    val generation: Long, val privacy: PrivacyPreferences, val home: HomePreferences,
    val universal: UniversalPreferences, val airplaneFeature: Boolean,
)

/** A question asked before a control that affects other people is switched on. */
private class PendingChoice(val title: String, val body: String, val confirm: String, val apply: () -> Unit)

/**
 * Advanced controls. They keep the preference keys they always had; hiding this page changes none of
 * them. The caller shows this only while [DeveloperMode.enabled].
 */
@Composable
fun DeveloperOptionsScreen(preferences: ChatyPreferencesController, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val flow = remember(preferences, scope) {
        settingsSnapshotFlow(scope, {
            DeveloperState(preferences.scopeGeneration, preferences.privacy, preferences.home, preferences.universal, preferences.gbBool("yo_want_airplanemode"))
        }, preferences::addListener, preferences::removeListener)
    }
    val state by flow.collectSettingsState()
    var pending by remember(state.generation) { mutableStateOf<PendingChoice?>(null) }

    fun say(message: String) { scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(message) } }
    // Ignores a tap that arrives after the account changed.
    fun current() = preferences.scopeGeneration == state.generation
    fun privacy(title: String, change: (PrivacyPreferences) -> PrivacyPreferences) {
        if (current()) preferences.updatePrivacy(change(preferences.privacy), logTitle = title)
    }

    Box(Modifier.fillMaxSize()) {
        ChatySettingsPage("Developer options", "Advanced controls for this phone", onBack = onBack) {
            ConnectedGroup {
                SwitchRow(ChatyIconId.tune, "Developer options", "Turning this off hides this page and switches every option on it off. They stay off until Developer mode is on again.", true) {
                    if (current()) {
                        OfflineModeSwitch.set(context, false)
                        privacy("Freeze last seen") { it.copy(freezeLastSeen = false) }
                        preferences.updateHome(preferences.home.copy(ghostMode = false, airplaneModeSimulator = false), logTitle = "Developer options off")
                        preferences.updateGbFeature("yo_want_airplanemode", false, logTitle = "Developer options off")
                        preferences.updateGbFeature("yo_want_ghostmode", false, logTitle = "Developer options off")
                        preferences.updateUniversal(preferences.universal.copy(enableAlwaysOnline = false), logTitle = "Developer options off")
                        DeveloperMode.set(context, false)
                        // Also the message options and anything an earlier version saved.
                        DeveloperFeatureGuard.enforce(preferences)
                    }
                }
            }

            ConnectedGroupHeading("Presence")
            ConnectedGroup {
                SwitchRow(ChatyIconId.ghost, "Ghost mode", "Stop sending online, typing and read updates from this phone. What others see also depends on the service.", state.home.ghostMode) {
                    if (current()) preferences.updateHome(preferences.home.copy(ghostMode = it), logTitle = "Ghost mode")
                }
                SwitchRow(ChatyIconId.airplane, "Airplane mode in Chaty", "Chaty stops using the internet. Saved chats still open and new messages wait to be sent. Push notifications can still arrive.", OfflineModeSwitch.on) {
                    OfflineModeSwitch.set(context, it)
                }
                SwitchRow(ChatyIconId.freeze, "Freeze last seen", "This phone stops sending your last seen time. The service may still work out when you were active.", state.privacy.freezeLastSeen) {
                    privacy("Freeze last seen") { p -> p.copy(freezeLastSeen = it) }
                }
                SwitchRow(ChatyIconId.online, "Always online", "Stay shown as online while Chaty is running", state.universal.enableAlwaysOnline) {
                    if (current()) preferences.updateUniversal(preferences.universal.copy(enableAlwaysOnline = it), logTitle = "Always online")
                }
                SwitchRow(ChatyIconId.online, "Appear offline", "Stop sharing your online status until you turn this off", state.home.airplaneModeSimulator || state.airplaneFeature) {
                    if (current()) {
                        preferences.updateHome(preferences.home.copy(airplaneModeSimulator = it), logTitle = "Airplane Mode")
                        preferences.updateGbFeature("yo_want_airplanemode", it, logTitle = "Airplane Mode")
                    }
                }
            }

            ConnectedGroupHeading("Liquid Glass tuning")
            com.example.chat.ui.kit.liquidglass.LiquidGlassTuningPanel(onCopied = ::say)

            ConnectedGroupHeading("Messages")
            ConnectedGroup {
                SwitchRow(ChatyIconId.numberOne, "Keep view-once media", "Saves a copy on this phone after it is opened. The sender is not told.", state.privacy.antiViewOnce) { on ->
                    if (!on) privacy("Anti-view once") { it.copy(antiViewOnce = false) }
                    else pending = PendingChoice(
                        "Keep view-once media?",
                        "The sender meant this to disappear. Ask before you keep it. Not every item can be saved.",
                        "Keep copies",
                    ) { privacy("Anti-view once") { it.copy(antiViewOnce = true) } }
                }
                SwitchRow(ChatyIconId.forwardInbox, "Hide the Forwarded tag", "Messages you forward look like new ones", state.privacy.disableForwardedLabel) { on ->
                    if (!on) privacy("Disable forwarded tag") { it.copy(disableForwardedLabel = false) }
                    else pending = PendingChoice(
                        "Hide the Forwarded tag?",
                        "The person you send to will not see that a message was forwarded.",
                        "Hide tag",
                    ) { privacy("Disable forwarded tag") { it.copy(disableForwardedLabel = true) } }
                }
            }

            ConnectedGroupHeading("Diagnostics")
            ConnectedGroup { PushTokenTile(::say) }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
        com.example.chat.ui.kit.ChatyNoticeHost(snackbar)
    }

    pending?.let { choice ->
        ChatyConfirmationDialog(
            onDismissRequest = { pending = null },
            title = { Text(choice.title) },
            text = { Text(choice.body) },
            dismissButton = { ChatyTextButton(onClick = { pending = null }, label = "Cancel") },
            confirmButton = { ChatyTextButton(onClick = { pending = null; choice.apply() }, label = choice.confirm) },
        )
    }
}

@Composable
private fun SwitchRow(icon: ChatyIconId, title: String, subtitle: String, value: Boolean, onChanged: (Boolean) -> Unit) = GbSettingRow(
    title = title, subtitle = subtitle, switchValue = value, onSwitchChanged = onChanged,
    iconContent = { ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.primary) },
)

/** The address push notifications are sent to. Useful for testing delivery by hand. */
@Composable
private fun PushTokenTile(say: (String) -> Unit) {
    val colors = LocalAppColors.current
    val clipboard = LocalClipboardManager.current
    val registrar = ServiceLocator.fcmRegistrar
    var token by remember { mutableStateOf(registrar.currentToken) }
    var loading by remember { mutableStateOf(false) }
    fun load(announce: Boolean) {
        loading = true
        registrar.getOrFetchToken { fetched ->
            token = fetched
            loading = false
            if (announce) say(if (fetched.isNullOrEmpty()) "No push token yet. Check your connection and Google Play services." else "Push token refreshed.")
        }
    }
    LaunchedEffect(Unit) { if (token.isNullOrEmpty()) load(announce = false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text("Push token (FCM)", color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.W600)
        Text("Identifies this phone when testing push notifications. Treat it as private.", Modifier.padding(top = 3.dp), color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        Text(
            when { !token.isNullOrEmpty() -> token.orEmpty(); loading -> "Getting the token…"; else -> "No token yet" },
            Modifier.padding(top = 10.dp), color = if (token.isNullOrEmpty()) colors.foregroundSecondary else colors.foreground,
            fontSize = 12.sp, lineHeight = 16.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
            ChatyTextButton(label = "Refresh", enabled = !loading, onClick = { registrar.fetchAndRegisterToken(); load(announce = true) })
            ChatyTextButton(label = "Copy", enabled = !token.isNullOrEmpty(), onClick = {
                token?.let { clipboard.setText(AnnotatedString(it)); say("Push token copied.") }
            })
        }
    }
}

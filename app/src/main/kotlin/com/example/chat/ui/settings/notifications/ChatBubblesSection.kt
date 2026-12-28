package com.example.chat.ui.settings.notifications

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.chat.ServiceLocator
import com.example.chat.bubbles.ChatBubbleController
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.settings.ChatySettingsTile
import com.example.chat.ui.settings.ChatySwitchTile
import com.example.chat.ui.theme.LocalAppColors

/** Android's own chat bubbles: a switch for the account, then one chat at a time. Nothing is asked for on entry. */
@Composable
internal fun ChatBubblesSection() {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var revision by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        revision++
        status = if (granted) "Notifications are allowed. Now choose a chat." else "Notifications were not allowed, so no bubble can open."
    }
    DisposableEffect(Unit) {
        ChatBubbleController.install(context)
        val listener: () -> Unit = { revision++ }
        ChatBubbleController.addObserver(listener)
        ServiceLocator.apiBackend.addListener(listener)
        ServiceLocator.preferencesController.addListener(listener)
        onDispose {
            ChatBubbleController.removeObserver(listener)
            ServiceLocator.apiBackend.removeListener(listener)
            ServiceLocator.preferencesController.removeListener(listener)
        }
    }
    LifecycleResumeEffect(Unit) { revision++; onPauseOrDispose { } }
    @Suppress("UNUSED_EXPRESSION") revision
    val supported = Build.VERSION.SDK_INT >= 30 && ServiceLocator.apiBackend.currentAccountKey() != null
    val enabled = ChatBubbleController.enabledForCurrentAccount()

    ConnectedGroupHeading("Chat bubbles")
    ConnectedGroup {
        ChatySwitchTile(
            title = "Float chats over other apps", value = enabled, enabled = supported,
            icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(ChatyIconId.bubbleChart),
            subtitle = if (supported) "Only chats you pick below. Protected chats never float." else "Needs Android 11 or newer and a signed-in account",
            onChanged = { on -> if (on) confirm = true else { ChatBubbleController.setEnabled(context, false); revision++ } },
        )
        if (enabled) {
            if (Build.VERSION.SDK_INT >= 33 && !ChatBubbleController.notificationsAllowed()) GbSettingRow(
                title = "Allow notifications", subtitle = "Bubbles need this permission", hasSubScreen = true,
                iconContent = { ChatyIcon(ChatyIconId.notifications, size = 20.dp, color = colors.warning) },
                onTap = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) },
            )
            ServiceLocator.apiBackend.conversations.filterNot {
                ServiceLocator.preferencesController.isConversationProtected(it.id) || ServiceLocator.hiddenVaultController.isConversationLocked(it.id)
            }.forEach { conversation ->
                ChatySettingsTile(
                    title = conversation.title,
                    trailing = { Text("Float", color = colors.primary, fontSize = 14.sp) },
                    onTap = { status = ChatBubbleController.requestBubble(context, conversation.id); revision++ },
                )
            }
            GbSettingRow(
                title = "Android bubble settings", subtitle = "Android controls their size and position", hasSubScreen = true,
                iconContent = { ChatyIcon(ChatyIconId.settings, size = 20.dp, color = colors.primary) },
                onTap = { ChatBubbleController.openSystemSettings(context) },
            )
        }
    }
    status?.let {
        Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = colors.foregroundSecondary, fontSize = 13.sp)
    }

    if (confirm) ChatyConfirmationDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Float chats over other apps?") },
        text = { Text("Chats you pick can show messages and a message box above other apps. Android may ask you to allow notifications and bubbles. Locking the phone, locking Chaty or switching account closes them.") },
        dismissButton = { ChatyTextButton(onClick = { confirm = false }, label = "Cancel") },
        confirmButton = { ChatyTextButton(onClick = { ChatBubbleController.setEnabled(context, true); confirm = false; revision++ }, label = "Turn on") },
    )
}

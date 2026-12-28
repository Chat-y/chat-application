package com.example.chat.ui.settings.notifications

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.ui.icons.ChatyGlyphVectors
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyPredictiveBackHandler
import com.example.chat.ui.kit.ChatyPredictiveBackSurface
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.ChatySwitchTile
import com.example.chat.ui.settings.rememberPreferencesVersion
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/** Notification settings and, one level down, the look of online and typing alerts. */
@Composable
fun UnifiedNotificationSettingsScreen(
    preferences: ChatyPreferencesController,
    onBack: () -> Unit,
    initialActivityTab: Boolean = false,
) {
    var activity by rememberSaveable(preferences.scopeGeneration, initialActivityTab) { mutableStateOf(initialActivityTab) }
    ChatyPredictiveBackSurface(resetKey = activity) {
        ChatyPredictiveBackHandler(enabled = activity && !initialActivityTab) { activity = false }
        if (activity) NotificationToastSettingsScreen(preferences, onBack = { if (initialActivityTab) onBack() else activity = false })
        else NotificationSettingsPage(preferences, onOpenActivityAlerts = { activity = true }, onBack = onBack)
    }
}

/** Android's page for this app: sounds, vibration, lock screen and the main permission. */
private fun androidNotificationSettings(packageName: String): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

@Composable
private fun NotificationSettingsPage(preferences: ChatyPreferencesController, onOpenActivityAlerts: () -> Unit, onBack: () -> Unit) {
    rememberPreferencesVersion(preferences)
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val notif = preferences.notification
    val toasts = preferences.toasts
    val master = notif.enableGlobalNotifications
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
    val allowed = remember(resumes) { NotificationManagerCompat.from(context).areNotificationsEnabled() }

    fun openAndroidSettings() {
        try { context.startActivity(androidNotificationSettings(context.packageName)) }
        catch (_: Exception) { scope.launch { snackbar.showSnackbar("Could not open Android settings. Open them yourself and look for Chaty.") } }
    }

    Box(Modifier.fillMaxSize()) {
        ChatySettingsPage("Notifications", "What Chaty tells you and what it shows", onBack = onBack) {
            if (!allowed) ConnectedGroup {
                GbSettingRow(
                    title = "Notifications are blocked", subtitle = "Android is stopping every Chaty notification. Tap to allow them.", hasSubScreen = true,
                    iconContent = { ChatyIcon(ChatyIconId.warning, size = 20.dp, color = colors.error) }, onTap = ::openAndroidSettings,
                )
            }
            var checking by remember { mutableStateOf(false) }
            ConnectedGroup {
                GbSettingRow(
                    title = "Check message delivery", subtitle = "See whether messages and calls can reach this phone, and fix what stops them",
                    hasSubScreen = true, iconContent = { ChatyIcon(ChatyIconId.checkCircle, size = 20.dp, color = colors.primary) },
                    onTap = { checking = true },
                )
            }
            if (checking) DeliveryCheckDialog(onClose = { checking = false })
            ConnectedGroupHeading("Messages")
            ConnectedGroup {
                ChatySwitchTile(
                    title = "Message notifications", value = master, icon = ChatyGlyphVectors.of(ChatyIconId.notifications),
                    subtitle = "Turning this off stops message and activity alerts, inside Chaty and on your phone",
                    onChanged = { preferences.updateNotification(preferences.notification.copy(enableGlobalNotifications = it), "Notifications") },
                )
                ChatySwitchTile(
                    title = "Show message text", value = notif.showMessagePreview, enabled = master, icon = ChatyGlyphVectors.of(ChatyIconId.subtitles),
                    subtitle = "Off shows only that something arrived",
                    onChanged = { preferences.updateNotification(preferences.notification.copy(showMessagePreview = it), "Show Message Preview") },
                )
                GbSettingRow(
                    title = "Sound, vibration and lock screen", subtitle = "Set for each kind of notification in Android", hasSubScreen = true,
                    iconContent = { ChatyIcon(ChatyIconId.speaker, size = 20.dp, color = colors.primary) }, onTap = ::openAndroidSettings,
                )
            }
            ConnectedGroupHeading("While Chaty is open")
            ConnectedGroup {
                ChatySwitchTile(
                    title = "Pop-up alerts", value = !preferences.universal.disableHeadsUpNotification, enabled = master, icon = ChatyGlyphVectors.of(ChatyIconId.badge),
                    subtitle = "Short alerts that slide over the screen",
                    onChanged = { preferences.updateUniversal(preferences.universal.copy(disableHeadsUpNotification = !it), "Pop-up alerts") },
                )
                val popUps = master && !preferences.universal.disableHeadsUpNotification
                ChatySwitchTile(
                    title = "Show photo", value = notif.showSenderAvatar, enabled = popUps, icon = ChatyGlyphVectors.of(ChatyIconId.profile),
                    subtitle = "The person's photo next to the alert",
                    onChanged = { preferences.updateNotification(preferences.notification.copy(showSenderAvatar = it), "Notification Avatar") },
                )
                ChatySwitchTile(
                    title = "Show name", value = notif.showSenderName, enabled = popUps, icon = ChatyGlyphVectors.of(ChatyIconId.contactLabel),
                    subtitle = "Who the alert is about",
                    onChanged = { preferences.updateNotification(preferences.notification.copy(showSenderName = it), "Notification Name") },
                )
                GbSettingRow(
                    title = "Online and typing alerts",
                    subtitle = when {
                        toasts.onlineToastEnabled && toasts.typingToastEnabled -> "Both on"
                        toasts.onlineToastEnabled -> "Online on"
                        toasts.typingToastEnabled -> "Typing on"
                        else -> "Off"
                    },
                    hasSubScreen = true, iconContent = { ChatyIcon(ChatyIconId.online, size = 20.dp, color = colors.primary) }, onTap = onOpenActivityAlerts,
                )
                ChatySwitchTile(
                    // The alert has always been on until switched off, so an unset value reads as on.
                    title = "Recording alert", value = preferences.gbBool("notify_recording_started", true), enabled = popUps, icon = ChatyGlyphVectors.of(ChatyIconId.microphone),
                    subtitle = "When someone starts recording a voice message for you",
                    onChanged = { preferences.updateGbFeature("notify_recording_started", it, "Recording Alert") },
                )
                ChatySwitchTile(
                    // Owner asked for this to work (2026-12-25), so an unset value reads as on.
                    title = "Read alert", value = preferences.gbBool("notify_message_read", true), enabled = popUps, icon = ChatyGlyphVectors.of(ChatyIconId.checkDouble),
                    subtitle = "When someone reads a message you sent them, while Chaty is in the background",
                    onChanged = { preferences.updateGbFeature("notify_message_read", it, "Read Alert") },
                )
                ChatySwitchTile(
                    title = "Deleted message alert", value = notif.notifyMessageDeleted && preferences.privacy.messageRevokeAlert, icon = ChatyGlyphVectors.of(ChatyIconId.deleteSweep),
                    subtitle = "When someone deletes a message they sent you",
                    onChanged = { on ->
                        // Both saved switches must be on for this alert, so this one control keeps them together.
                        preferences.updateNotification(preferences.notification.copy(notifyMessageDeleted = on), "Message Revoked Alert")
                        if (preferences.privacy.messageRevokeAlert != on) preferences.updatePrivacy(preferences.privacy.copy(messageRevokeAlert = on), "Message revoke alert")
                    },
                )
            }
            ChatBubblesSection()
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
        com.example.chat.ui.kit.ChatyNoticeHost(snackbar)
    }
}

/**
 * Owner, 2026-12-28: messages stayed on one tick and calls did not ring while the other phone had internet. This shows,
 * on the phone that should receive, each thing that has to be right for a message or call to reach it, read now:
 * Android's permissions and battery rules, the live connection to Chaty, and whether the server holds this phone's
 * push address. Run it on the phone that does not receive.
 */
@Composable
private fun DeliveryCheckDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<com.example.chat.data.api.ApiBackendService.DeliveryCheck?>(null) }
    var failed by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
    androidx.compose.runtime.LaunchedEffect(round) {
        result = null; failed = false
        runCatching { com.example.chat.ServiceLocator.apiBackend.deliveryCheck() }.onSuccess { result = it }.onFailure { failed = true }
    }
    val notificationsOn = remember(resumes) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val batteryFree = remember(resumes) {
        runCatching { (context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }
    val backgroundAllowed = remember(resumes) {
        if (android.os.Build.VERSION.SDK_INT < 28) true
        else runCatching { !(context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isBackgroundRestricted }.getOrDefault(true)
    }
    val lastPush = remember(resumes, round) { context.getSharedPreferences("chaty_push_diag", Context.MODE_PRIVATE).getLong("last_at", 0L) }
    fun appSettings() = runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    @Composable
    fun line(ok: Boolean?, title: String, detail: String) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(when (ok) { true -> "✓"; false -> "✗"; null -> "…" }, color = when (ok) { true -> colors.primary; false -> colors.error; null -> colors.foregroundSecondary },
                fontWeight = androidx.compose.ui.text.font.FontWeight.W700, modifier = Modifier.width(22.dp))
            androidx.compose.foundation.layout.Column {
                Text(title, color = colors.foreground, fontWeight = androidx.compose.ui.text.font.FontWeight.W600)
                Text(detail, color = colors.foregroundSecondary, fontSize = 13.sp)
            }
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Message delivery on this phone") },
        text = {
            androidx.compose.foundation.layout.Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                line(notificationsOn, "Notifications", if (notificationsOn) "Allowed" else "Blocked: Android hides every Chaty notification")
                line(batteryFree, "Battery", if (batteryFree) "Unrestricted" else "Restricted: the phone may stop Chaty when it is closed. Set Battery to Unrestricted")
                line(backgroundAllowed, "Background use", if (backgroundAllowed) "Allowed" else "Restricted: Android stops Chaty in the background")
                val r = result
                line(r?.connected, "Live connection to Chaty", when { r == null && !failed -> "Checking"; r?.connected == true -> "Connected now"; else -> "Not connected: messages reach this phone only by push" })
                line(r?.let { it.pushReady && it.registeredHere == true }, "Push to this phone",
                    when {
                        failed -> "Could not reach the server to check"
                        r == null -> "Checking"
                        !r.pushReady -> "This phone has no push address from Google Play services"
                        r.registeredHere == true -> "The server can push to this phone"
                        r.registeredHere == false -> "The server has no push address for this phone (" + (r.serverDevices ?: 0) + " other). Messages and calls cannot wake it"
                        else -> "Could not compare with the server"
                    })
                line(if (lastPush > 0) true else null, "Last push received",
                    if (lastPush > 0) android.text.format.DateUtils.getRelativeTimeSpanString(lastPush).toString() else "None recorded on this build yet")
                Text("On vivo, also turn on Auto-start for Chaty in i Manager or Settings, Apps.", color = colors.foregroundSecondary, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                scope.launch { runCatching { com.example.chat.ServiceLocator.apiBackend.registerThisPhoneForPush() }
                    runCatching { com.example.chat.notifications.PushRegistrationRecoveryWorker.enqueue(context) }
                    kotlinx.coroutines.delay(1500); round++ }
            }) { Text("Register again") }
        },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                androidx.compose.material3.TextButton(onClick = { appSettings() }) { Text("App settings") }
                androidx.compose.material3.TextButton(onClick = onClose) { Text("Close") }
            }
        },
    )
}

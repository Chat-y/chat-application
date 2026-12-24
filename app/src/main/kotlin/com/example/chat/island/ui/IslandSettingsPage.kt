package com.example.chat.island.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.chat.R
import com.example.chat.island.core.AppLanguage
import com.example.chat.island.core.IslandControl
import com.example.chat.island.core.IslandPermissionAccess
import com.example.chat.island.core.IslandPermissionDisclosure
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.Perms
import com.example.chat.island.core.Trigger
import com.example.chat.island.engine.IslandController
import com.example.chat.island.engine.IslandMode
import com.example.chat.island.engine.IslandMotionStyle
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.developer.DeveloperMode
import kotlin.math.roundToInt

private fun Trigger.icon(): ChatyIconId = when (this) {
    Trigger.Notifications -> ChatyIconId.chats
    Trigger.Media -> ChatyIconId.musicNote
    Trigger.Calls -> ChatyIconId.callAudio
    Trigger.Charging -> ChatyIconId.bolt
    Trigger.Timer -> ChatyIconId.timer
    Trigger.Devices -> ChatyIconId.headphones
    Trigger.Battery -> ChatyIconId.warning
    Trigger.Toggles -> ChatyIconId.ringVolume
    Trigger.Navigation -> ChatyIconId.navigation
    Trigger.Tracking -> ChatyIconId.location
    Trigger.Downloads -> ChatyIconId.download
    Trigger.Quiet -> ChatyIconId.notificationsOff
    Trigger.Recording -> ChatyIconId.microphone
}

private fun Trigger.hint(): Int = when (this) {
    Trigger.Notifications -> R.string.hint_notifications
    Trigger.Media -> R.string.hint_media
    Trigger.Calls -> R.string.hint_calls
    Trigger.Charging -> R.string.hint_charging
    Trigger.Timer -> R.string.hint_timer
    Trigger.Devices -> R.string.hint_devices
    Trigger.Battery -> R.string.hint_battery
    Trigger.Toggles -> R.string.hint_toggles
    Trigger.Navigation -> R.string.hint_navigation
    Trigger.Tracking -> R.string.hint_tracking
    Trigger.Downloads -> R.string.isl_hint_transfers
    Trigger.Quiet -> R.string.hint_quiet
    Trigger.Recording -> R.string.isl_hint_recording
}

/** Everything these show comes from other apps' notifications or players. */
private val needsNotificationAccess = setOf(Trigger.Media, Trigger.Timer, Trigger.Navigation, Trigger.Tracking, Trigger.Quiet)
private val mainTriggers = listOf(Trigger.Notifications, Trigger.Media, Trigger.Calls, Trigger.Timer)

@Composable
internal fun IslandSettingsPage(
    access: IslandAccess, requestBluetooth: () -> Unit, onBack: () -> Unit,
    onSetup: () -> Unit, onApps: () -> Unit, onAdvanced: () -> Unit,
) {
    val context = LocalContext.current
    val enabled by IslandSettings.enabled.collectAsState()
    val revoked by IslandControl.turnedOffByPermission.collectAsState()
    val triggers by IslandSettings.triggers.collectAsState()
    var disclosure by remember { mutableStateOf<IslandPermissionAccess?>(null) }
    disclosure?.let { which ->
        IslandPermissionDisclosure(which, onContinue = { disclosure = null; which.open(context) }, onDismiss = { disclosure = null })
    }

    var confirmReset by remember { mutableStateOf(false) }
    if (confirmReset) IslandResetDialog { confirmReset = false }

    @Composable
    fun row(trigger: Trigger) {
        val on = trigger.key in triggers
        val missing = on && !access.notifications && trigger in needsNotificationAccess
        IslandSwitch(trigger.icon(), stringResource(if (trigger == Trigger.Downloads) R.string.isl_trigger_transfers else trigger.label),
            stringResource(if (missing) R.string.isl_needs_listener else trigger.hint()), on) { IslandSettings.setTrigger(trigger, it) }
    }

    ChatySettingsPage(title = stringResource(R.string.home_status_title), onBack = onBack) {
        Column(Modifier.navigationBarsPadding()) {
            IslandPreviewCard()
            Spacer(Modifier.height(12.dp))
            IslandGroup(null, stringResource(R.string.isl_banner_note)) {
                IslandSwitch(ChatyIconId.widgets, stringResource(R.string.home_status_title), stringResource(when {
                    enabled -> R.string.isl_on
                    revoked -> R.string.isl_off_revoked
                    !access.canDraw -> R.string.isl_off_needs_permission
                    else -> R.string.isl_off
                }), enabled) { on ->
                    if (!on) IslandControl.stop(context) else if (!IslandControl.start(context)) onSetup()
                }
                if (enabled) IslandLink(ChatyIconId.playCircle, stringResource(R.string.isl_test_title), stringResource(R.string.isl_test_body)) {
                    IslandController.attach(context.applicationContext)
                    IslandControl.ensureHost(context)
                    IslandController.flash(IslandMode.Notification("Chaty", "Chaty", context.getString(R.string.isl_test_message)))
                }
                IslandLink(ChatyIconId.permissions, stringResource(R.string.isl_permissions), stringResource(when {
                    !access.canDraw -> R.string.isl_permissions_missing
                    access.notifications -> R.string.isl_permissions_all
                    else -> R.string.isl_permissions_basic
                }), onSetup)
            }

            IslandGroup(stringResource(R.string.isl_show_title)) {
                mainTriggers.forEach { row(it) }
                if (!access.notifications) IslandLink(ChatyIconId.notifications, stringResource(R.string.isl_perm_listener_title),
                    stringResource(R.string.isl_perm_listener_short)) { disclosure = IslandPermissionAccess.Notifications }
                IslandLink(ChatyIconId.grid, stringResource(R.string.isl_apps_title), stringResource(R.string.isl_apps_body), onApps)
            }

            val detail by IslandSettings.messageDetail.collectAsState()
            IslandGroup(stringResource(R.string.isl_content_title), stringResource(R.string.isl_lock_note)) {
                IslandChoice(stringResource(R.string.isl_detail), null, listOf(
                    0 to stringResource(R.string.isl_detail_full), 1 to stringResource(R.string.isl_detail_name),
                    2 to stringResource(R.string.isl_detail_hidden),
                ), detail) { IslandSettings.messageDetail.value = it; IslandSettings.save() }
                IslandSwitch(ChatyIconId.playCircle, stringResource(R.string.isl_music_controls), stringResource(R.string.isl_music_controls_body), IslandSettings.musicControls)
            }

            val motion by IslandSettings.motionStyle.collectAsState()
            val onHold by IslandSettings.expandOnHold.collectAsState()
            val alert by IslandSettings.alertSec.collectAsState()
            val collapse by IslandSettings.autoCollapseSec.collectAsState()
            val automatic = stringResource(R.string.isl_automatic)
            val untilClosed = stringResource(R.string.isl_until_closed)
            IslandGroup(stringResource(R.string.isl_behaviour_title)) {
                IslandChoice(stringResource(R.string.isl_motion), null, listOf(
                    IslandMotionStyle.Natural to stringResource(R.string.isl_motion_natural),
                    IslandMotionStyle.Bouncy to stringResource(R.string.isl_motion_bouncy),
                    IslandMotionStyle.Calm to stringResource(R.string.isl_motion_calm),
                ), IslandMotionStyle.of(motion)) { IslandSettings.motionStyle.value = it.ordinal; IslandSettings.save() }
                IslandChoice(stringResource(R.string.isl_expand), stringResource(if (onHold) R.string.isl_expand_hold_body else R.string.isl_expand_tap_body),
                    listOf(false to stringResource(R.string.isl_expand_tap), true to stringResource(R.string.isl_expand_hold)), onHold,
                ) { IslandSettings.expandOnHold.value = it; IslandSettings.save() }
                IslandSlider(stringResource(R.string.isl_alert_time), stringResource(R.string.isl_alert_time_body), alert.toFloat(), 0f, 10f, 10,
                    { if (it.roundToInt() == 0) automatic else "${it.roundToInt()} s" }) { IslandSettings.alertSec.value = it.roundToInt() }
                IslandSlider(stringResource(R.string.isl_card_time), null, collapse.toFloat(), 0f, 15f, 15,
                    { if (it.roundToInt() == 0) untilClosed else "${it.roundToInt()} s" }) { IslandSettings.autoCollapseSec.value = it.roundToInt() }
                IslandSwitch(ChatyIconId.pin, stringResource(R.string.isl_sticky), stringResource(R.string.isl_sticky_body), IslandSettings.stickyNotif)
                IslandSwitch(ChatyIconId.schedule, stringResource(R.string.isl_idle), stringResource(R.string.isl_idle_body), IslandSettings.idlePill)
                IslandSwitch(ChatyIconId.touch, stringResource(R.string.isl_haptics), stringResource(R.string.isl_haptics_body), IslandSettings.haptics)
            }

            val scale by IslandSettings.scale.collectAsState()
            val width by IslandSettings.widthScale.collectAsState()
            val height by IslandSettings.heightScale.collectAsState()
            IslandGroup(stringResource(R.string.isl_look_title)) {
                IslandChoice(stringResource(R.string.isl_size), null, listOf(
                    Triple(.85f, 1f, 1f) to stringResource(R.string.customize_preset_small),
                    Triple(1f, 1f, 1f) to stringResource(R.string.customize_preset_normal),
                    Triple(1.15f, 1f, 1f) to stringResource(R.string.customize_preset_large),
                    Triple(1f, 1.3f, 1f) to stringResource(R.string.customize_preset_wide),
                ), Triple(scale, width, height)) { (s, w, h) -> IslandSettings.preset(s, w, h) }
                IslandSlider(stringResource(R.string.isl_offset_y), stringResource(R.string.isl_offset_y_body), IslandSettings.offsetY, 0f, 80f) { "${it.roundToInt()}" }
                IslandSlider(stringResource(R.string.isl_offset_x), null, IslandSettings.offsetX, -120f, 120f) { "${it.roundToInt()}" }
                IslandSwitch(ChatyIconId.corner, stringResource(R.string.isl_outline), stringResource(R.string.isl_outline_body), IslandSettings.glow)
            }

            IslandGroup(stringResource(R.string.isl_more_title)) {
                Trigger.entries.filter { it !in mainTriggers }.forEach { row(it) }
                if (!access.bluetooth && Trigger.Devices.key in triggers) IslandLink(ChatyIconId.bluetooth,
                    stringResource(R.string.isl_perm_bluetooth_title), stringResource(R.string.isl_perm_bluetooth_why), requestBluetooth)
            }

            val language by AppLanguage.language.collectAsState()
            IslandGroup(stringResource(R.string.isl_other_title)) {
                IslandChoice(stringResource(R.string.isl_language), null, listOf(
                    AppLanguage.SYSTEM to stringResource(R.string.lang_system),
                    AppLanguage.ENGLISH to stringResource(R.string.lang_english),
                    AppLanguage.HINDI to stringResource(R.string.lang_hindi),
                ), language) { AppLanguage.set(context, it) }
                if (!access.battery) IslandLink(ChatyIconId.bolt, stringResource(R.string.isl_battery), stringResource(R.string.isl_battery_body)) {
                    if (!Perms.openBatterySettings(context)) Toast.makeText(context, R.string.isl_settings_unavailable, Toast.LENGTH_LONG).show()
                }
                IslandLink(ChatyIconId.reset, stringResource(R.string.customize_reset_all), stringResource(R.string.isl_reset_body)) { confirmReset = true }
                if (DeveloperMode.enabled) IslandLink(ChatyIconId.tune, stringResource(R.string.isl_advanced), stringResource(R.string.isl_advanced_body), onAdvanced)
            }
        }
    }
}

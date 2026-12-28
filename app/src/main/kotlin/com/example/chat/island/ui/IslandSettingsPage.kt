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
import androidx.compose.foundation.layout.padding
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
                // Owner, 2026-12-28: payment apps refused payments while Chaty could read notifications, even with the
                // island off, because notification access lets an app see payment codes. Chaty cannot remove the
                // access itself, so this row says so and opens the Android page where it is switched off.
                if (access.notifications && (!enabled || Trigger.Notifications.key !in triggers)) IslandLink(
                    ChatyIconId.notifications, "Remove notification access",
                    "Payment and banking apps can refuse payments while Chaty can read notifications. The island " +
                        "only needs it to show other apps' messages. Turn Chaty off on the next page.",
                ) { Perms.openListenerSettings(context) }
                // Reset at the top too, so anyone who changed things can go back in one place (owner, 2026-12-25).
                IslandLink(ChatyIconId.reset, "Reset to default", "Puts every island setting back the way it came") { confirmReset = true }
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
            val arrival by IslandSettings.arrivalEffect.collectAsState()
            IslandGroup("New notification", null) {
                IslandChoice("When one arrives", null, listOf(0 to "Nothing", 1 to "Swell", 2 to "Ring", 3 to "Both"), arrival) {
                    IslandSettings.arrivalEffect.value = it; IslandSettings.save()
                }
            }
            IslandGroup("Charging", null) {
                IslandSwitch(ChatyIconId.bolt, "Battery liquid", "While charging, the pill fills to your battery level with a gentle wave.", IslandSettings.batteryLiquid)
            }
            IslandGroup("Privacy", null) {
                IslandSwitch(ChatyIconId.lock, "Hide verification codes", "Shows one-time codes as dots. Copy code still copies the real one.", IslandSettings.hideCodes)
                IslandSwitch(ChatyIconId.eyeOff, "Hide from screenshots and recordings", "The island stays off screenshots and screen recordings.", IslandSettings.hideInRecordings)
                IslandSwitch(ChatyIconId.phone, "Shake to hide", "Shake the phone hard and the island hides for a minute.", IslandSettings.panicShake)
            }
            // Design code (owner's island spec): copy your island's look as text, or paste someone else's.
            IslandGroup("Design code", "Your picture, apps and message settings are never in the code.") {
                val codeContext = androidx.compose.ui.platform.LocalContext.current
                IslandLink(ChatyIconId.copy, "Copy my design code", "Share your island's look and behaviour as one line of text") {
                    codeContext.getSystemService(android.content.ClipboardManager::class.java)
                        ?.setPrimaryClip(android.content.ClipData.newPlainText("Chaty island design", IslandSettings.designCode()))
                    android.widget.Toast.makeText(codeContext, "Design code copied", android.widget.Toast.LENGTH_SHORT).show()
                }
                IslandLink(ChatyIconId.clipboard, "Paste a design code", "Apply a code you copied") {
                    val text = codeContext.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                        ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(codeContext)?.toString().orEmpty()
                    val ok = IslandSettings.applyDesignCode(text)
                    android.widget.Toast.makeText(codeContext, if (ok) "Design applied" else "Copy a Chaty island design code first", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            // Edge light (owner's island spec, 2026-12-25): a light that runs round the island. Off by default.
            val edgeFrame by IslandSettings.edgeFrame.collectAsState()
            IslandGroup("Edge light", "Turns off on its own while battery saver is on.") {
                IslandChoice("Style", null, com.example.chat.island.engine.IslandEdgeFrame.entries.map { it to it.label },
                    com.example.chat.island.engine.IslandEdgeFrame.of(edgeFrame)) { IslandSettings.edgeFrame.value = it.ordinal; IslandSettings.save() }
                if (edgeFrame != 0) {
                    IslandSlider("Line thickness", null, IslandSettings.frameThickness, 0.5f, 6f) { "%.1f dp".format(java.util.Locale.US, it) }
                    IslandSlider("Light intensity", null, IslandSettings.frameIntensity, 0f, 1f, percent)
                    IslandSlider("Speed", null, IslandSettings.frameSpeed, 0.2f, 3f) { "%.1fx".format(java.util.Locale.US, it) }
                }
            }
            IslandGroup(stringResource(R.string.isl_behaviour_title)) {
                IslandChoice(stringResource(R.string.isl_motion), null, listOf(
                    IslandMotionStyle.Natural to stringResource(R.string.isl_motion_natural),
                    IslandMotionStyle.Bouncy to stringResource(R.string.isl_motion_bouncy),
                    IslandMotionStyle.Calm to stringResource(R.string.isl_motion_calm),
                    IslandMotionStyle.Liquid to "Liquid",
                    IslandMotionStyle.ReverseLiquid to "Reverse liquid",
                    IslandMotionStyle.Elastic to "Elastic",
                    IslandMotionStyle.Fling to "Fling",
                    IslandMotionStyle.SlowMotion to "Slow motion",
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
                IslandSwitch(ChatyIconId.bolt, stringResource(R.string.isl_save_battery), stringResource(R.string.isl_save_battery_body), IslandSettings.batterySaver)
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
                IslandSwitch(ChatyIconId.cube, "3D pill", "A soft shadow and light along the top, so the island floats above the screen.", IslandSettings.depth)
                // Your own picture behind the island, cropped here.
                val pictureOn by IslandSettings.customImage.collectAsState()
                var pickedPicture by remember { mutableStateOf<android.net.Uri?>(null) }
                val picturePicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { pickedPicture = it }
                pickedPicture?.let { IslandPictureCropper(it) { pickedPicture = null } }
                IslandLink(ChatyIconId.gallery, if (pictureOn) "Change your picture on the pill" else "Your picture on the pill", "Pick a photo, crop it Wide, Card or Square; the pill shows it and opens to that shape") { picturePicker.launch("image/*") }
                if (pictureOn) IslandLink(ChatyIconId.close, "Remove island picture", "Back to the plain island") {
                    IslandSettings.customImage.value = false; IslandSettings.save()
                }
                val watchFace by IslandSettings.watchFace.collectAsState()
                // Each choice shows the face itself, live (owner, 2026-12-25).
                androidx.compose.material3.Text("Clock face", modifier = Modifier.islandFacePad(),
                    color = com.example.chat.ui.theme.LocalAppColors.current.foreground, fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp))
                com.example.chat.island.engine.IslandWatchFacePreviews(watchFace) { IslandSettings.watchFace.value = it; IslandSettings.save() }
                val tone by IslandSettings.fillTone.collectAsState()
                IslandChoice(stringResource(R.string.isl_colour), stringResource(R.string.isl_colour_body), listOf(
                    0 to stringResource(R.string.isl_colour_black), 1 to stringResource(R.string.isl_colour_graphite),
                    2 to stringResource(R.string.isl_colour_midnight), 3 to stringResource(R.string.isl_colour_plum),
                ), tone) { IslandSettings.fillTone.value = it; IslandSettings.save() }
                IslandSlider(stringResource(R.string.isl_opacity), stringResource(R.string.isl_opacity_body), IslandSettings.fillOpacity, 0.7f, 1f, percent)
            }

            IslandGroup(stringResource(R.string.isl_more_title)) {
                Trigger.entries.filter { it !in mainTriggers }.forEach { row(it) }
                if (!access.bluetooth && Trigger.Devices.key in triggers) IslandLink(ChatyIconId.bluetooth,
                    stringResource(R.string.isl_perm_bluetooth_title), stringResource(R.string.isl_perm_bluetooth_why), requestBluetooth)
            }

            // The island follows the phone's and Chaty's language, so it has no language picker of its own.
            IslandGroup(stringResource(R.string.isl_other_title)) {
                if (!access.battery) IslandLink(ChatyIconId.bolt, stringResource(R.string.isl_battery), stringResource(R.string.isl_battery_body)) {
                    if (!Perms.openBatterySettings(context)) Toast.makeText(context, R.string.isl_settings_unavailable, Toast.LENGTH_LONG).show()
                }
                IslandLink(ChatyIconId.reset, stringResource(R.string.customize_reset_all), stringResource(R.string.isl_reset_body)) { confirmReset = true }
                if (DeveloperMode.enabled) IslandLink(ChatyIconId.tune, stringResource(R.string.isl_advanced), stringResource(R.string.isl_advanced_body), onAdvanced)
            }
        }
    }
}


private fun Modifier.islandFacePad(): Modifier = this.then(androidx.compose.foundation.layout.PaddingValues(start = 16.dp, top = 10.dp).let { androidx.compose.ui.Modifier.padding(it) })

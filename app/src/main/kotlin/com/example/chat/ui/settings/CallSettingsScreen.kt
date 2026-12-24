package com.example.chat.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatySingleChoiceModal
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.kit.ChatyConfirmationDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.domain.models.PrivacyAudienceValue
import com.example.chat.ui.calls.CallPresentationPreferences
import com.example.chat.ui.kit.ChatyHapticsPort
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/** Contact row for the exceptions dialog (dataStore.contacts id + displayName). */
data class CallContactOption(val id: String, val displayName: String)

/** Call presentation state mirrored from CallPresentationPreferencesStore.value;
 *  the caller maps its store into this and wires the setters below.
 *  CS1-59: defaults reference CallPresentationPreferences.defaults (single
 *  definition) instead of a second set of literals that could drift. */
data class CallPresentationState(
    val dynamicIslandEnabled: Boolean = CallPresentationPreferences.defaults.dynamicIslandEnabled,
    val pictureInPictureEnabled: Boolean = CallPresentationPreferences.defaults.pictureInPictureEnabled,
    val lowDataUsageEnabled: Boolean = CallPresentationPreferences.defaults.lowDataUsageEnabled,
    val incomingCallTemplate: String,
    val ongoingCallTemplate: String,
    val callExperienceBundleId: String = CallPresentationPreferences.defaults.callExperienceBundleId,
)

// CS3-16: internal (was private) so the audience-mapping unit test can pin the picker contract.
// Previous: internal val audienceOptions = listOf("Everyone", "My Contacts", "My Contacts Except…", "Nobody")
internal val audienceOptions = PrivacyAudienceValue.entries.map { callAudienceLabel(it) }

/** Stable enum drives selection; this adapter alone owns display/legacy spelling. */
internal fun callAudienceLabel(value: PrivacyAudienceValue): String = when (value) {
    PrivacyAudienceValue.EVERYONE -> "Everyone"
    PrivacyAudienceValue.CONTACTS -> "My Contacts"
    PrivacyAudienceValue.CONTACTS_EXCEPT -> "My Contacts Except…"
    PrivacyAudienceValue.NOBODY -> "Nobody"
}
private const val exceptAudience = "My Contacts Except…"
private const val everyoneAudience = "Everyone"
private const val myContactsAudience = "My Contacts"

/** CS1-19 / CS3-01: dialogs as an enum instead of the retired magic ints 0/1/4. */
private enum class CallSettingsDialog { None, WhoCanCall, ExcludedContacts, ConfirmEveryone, ResetCallSettings, Help, VideoQuality }

/** CS1-01: count-aware label for the Excluded contacts tile.
 *  CS5-37 (resource plurals) stays open: this codebase keeps strings inline,
 *  so the English plural rule lives here. */
internal fun excludedContactsLabel(count: Int): String = when (count) {
    0 -> "No contacts excluded"
    1 -> "1 contact excluded"
    else -> "$count contacts excluded"
}

/** CS1-50 / CS3-25: one shared chevron instead of an inline lambda per tile. */
@Composable
private fun CallSettingsChevron() {
    com.example.chat.ui.icons.ChatyIcon(
        com.example.chat.ui.icons.ChatyIconId.chevronRight,
        semanticLabel = null,
        color = LocalAppColors.current.foregroundSecondary,
    )
}

/** Call settings expose one global bundle choice.
 *  CS1-02: the legacy per-screen template parameters (templates, onIncomingTemplate,
 *  onOngoingTemplate) were never used by the body and are removed; the persisted
 *  template values stay in CallPresentationPreferences / CallPresentationState,
 *  owned by the Calls worker.
 *
 *  CS1-11: dynamicIslandEnabled / pictureInPictureEnabled default ON in the
 *  store; a release-notes note about that behaviour change remains a release
 *  process task (not code). */
@Composable
fun CallSettingsScreen(
    preferences: ChatyPreferencesController,
    call: CallPresentationState,
    contacts: List<CallContactOption>,
    onBack: () -> Unit,
    // Previous: onDynamicIsland: (Boolean) -> Unit,
    onDynamicIsland: suspend (Boolean) -> Result<Unit>,
    // Previous: onPictureInPicture: (Boolean) -> Unit,
    onPictureInPicture: suspend (Boolean) -> Result<Unit>,
    // Previous: onLowData: (Boolean) -> Unit,
    onLowData: suspend (Boolean) -> Result<Unit>,
    onOpenAudioSettings: () -> Unit,
    // CS1-17: required, no default no-op (was: onOpenCallBundles: () -> Unit = {}).
    onOpenCallBundles: () -> Unit,
    // CS1-10: server-side audience label when the host loaded it; null hides the line (no sync claim).
    serverCallAudience: String? = null,
    // CS1-42 / CS2-04: nullable so unhosted callers still compile; the row is hidden when absent
    // (same nullable-loader pattern as PrivacyCenterScreen's loadCallPolicy/loadBlocked).
    onOpenBlockedContacts: (() -> Unit)? = null,
    // CS4-49: nullable so unhosted callers still compile; the reset row is hidden when absent.
    onResetCallSettings: (suspend () -> Unit)? = null,
    // Host-observed preference, not a claim about the active hardware route.
    audioPreferenceSummary: String = "Open audio routing settings",
    hideCallHistoryOnLockScreen: Boolean = false,
    onHideCallHistoryOnLockScreen: (suspend (Boolean) -> Result<Unit>)? = null,
    quietHours: com.example.chat.ui.calls.CallQuietHours = com.example.chat.ui.calls.CallQuietHours(),
    onSaveQuietHours: (suspend (com.example.chat.ui.calls.CallQuietHours) -> Result<Unit>)? = null,
    capturePreferences: com.example.chat.ui.calls.CallCapturePreferences = com.example.chat.ui.calls.CallCapturePreferences(),
    onSaveVideoQuality: (suspend (com.example.chat.ui.calls.CallVideoQuality) -> Result<Unit>)? = null,
    onSaveCaptureOption: (suspend (com.example.chat.ui.calls.CallCaptureOption, Boolean) -> Result<Unit>)? = null,
) {
// Previous implementation retained:     rememberPreferencesVersion(preferences)
    // CS1-21: observe only the privacy group read by this screen, not every preference.
    var observedPrivacy by remember(preferences) { mutableStateOf(preferences.privacy) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    DisposableEffect(preferences) {
        var active = true
        val listener: () -> Unit = {
            mainHandler.post { if (active) observedPrivacy = preferences.privacy }
        }
        preferences.addListener(listener)
        observedPrivacy = preferences.privacy
        onDispose { active = false; preferences.removeListener(listener) }
    }
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var capabilityRevision by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) capabilityRevision++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    @Suppress("UNUSED_EXPRESSION") capabilityRevision

// Previous implementation retained:     val privacy = preferences.privacy
    val privacy = observedPrivacy
    val accountGeneration = remember(preferences) { preferences.scopeGeneration }
    fun ownsCallSettings(): Boolean = preferences.scopeGeneration == accountGeneration
    // CS1-19 + CS1-20: enum dialog state that survives rotation (was: var dialog by remember { mutableStateOf(0) }).
    var dialog by rememberSaveable { mutableStateOf(CallSettingsDialog.None) }
    // CS1-04: audience before "My Contacts Except…" was chosen, so cancelling an
    // empty exception list can restore it instead of silently keeping "Except…".
    var audienceBeforeExceptions by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var resetBusy by remember { mutableStateOf(false) }
    var optionSaveBusy by remember { mutableStateOf(false) }
    fun saveOption(value: Boolean, save: suspend (Boolean) -> Result<Unit>) {
        if (optionSaveBusy || resetBusy || !ownsCallSettings()) return
        optionSaveBusy = true
        scope.launch {
            try {
                val result = save(value)
                if (ownsCallSettings()) snackbarHostState.showSnackbar(
                    // Failure may follow persistence (for example a listener failure); do not promise rollback.
                    // if (result.isSuccess) "Call setting saved" else "Could not save call setting. Your previous choice is unchanged.",
                    if (result.isSuccess) "Call setting saved" else "Could not save call setting. Check the displayed value and try again.",
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (ownsCallSettings()) snackbarHostState.showSnackbar("Could not save call setting. Check the displayed value and try again.")
            } finally { optionSaveBusy = false }
        }
    }


    // CS1-12 / CS1-13 / CS1-58: runtime capability checks (recomputed each composition).
    val pipSupported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    val overlayAllowed = Settings.canDrawOverlays(context)
    fun openOverlaySettings() {
        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
    }
    fun openAppSettings() {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
            })
        }
    }

    fun applyAudience(chosen: String) {
        if (!ownsCallSettings()) return
        preferences.updateCallPrivacy(whoCanCallMe = chosen, logTitle = "Who Can Call Me") // CS3-49
        if (chosen == exceptAudience) {
            audienceBeforeExceptions = privacy.whoCanCallMe
            dialog = CallSettingsDialog.ExcludedContacts
        } else {
            dialog = CallSettingsDialog.None
        }
    }

    Box(Modifier.fillMaxSize()) {
    val developer = com.example.chat.ui.settings.developer.DeveloperMode.enabled
    @Composable
    fun Toggle(title: String, icon: ChatyIconId, value: Boolean, subtitle: String? = null, onChanged: (Boolean) -> Unit) = GbSettingRow(
        title = title, iconContent = { ChatyIcon(icon, size = 22.dp, color = colors.primary) }, subtitle = subtitle,
        switchValue = value, onSwitchChanged = onChanged,
    )
    ChatySettingsPage("Calls", onBack = onBack) {
        CallSettingsGroup("Who can call") {
            CallSettingsListTile(
                title = "Who can call me", icon = ChatyIconId.callPrivacy,
                subtitle = privacy.whoCanCallMe + if (serverCallAudience != null && serverCallAudience != privacy.whoCanCallMe) "\nSaved on the server: $serverCallAudience" else "",
                onTap = { dialog = CallSettingsDialog.WhoCanCall },
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (PrivacyAudienceValue.parse(privacy.whoCanCallMe) == PrivacyAudienceValue.CONTACTS_EXCEPT) CallSettingsListTile(
                title = "Excluded contacts", icon = ChatyIconId.personOff,
                subtitle = excludedContactsLabel(privacy.whoCanCallMeExceptions.size),
                onTap = { audienceBeforeExceptions = null; dialog = CallSettingsDialog.ExcludedContacts },
            )
            if (onOpenBlockedContacts != null) CallSettingsListTile(title = "Blocked contacts", icon = ChatyIconId.block, onTap = onOpenBlockedContacts)
        }

        CallSettingsGroup("Call screen") {
            CallSettingsListTile(
                title = "Call screen style", icon = ChatyIconId.style,
                subtitle = com.example.chat.ui.calls.bundles.CallBundleId.fromId(call.callExperienceBundleId).displayName, onTap = onOpenCallBundles,
            )
            Toggle("Floating call bubble", ChatyIconId.bubbleChart, call.dynamicIslandEnabled && overlayAllowed,
                if (overlayAllowed) "Shows the call when you leave its screen" else "Needs permission to display over other apps") { wanted ->
                if (overlayAllowed) saveOption(wanted, onDynamicIsland) else openOverlaySettings()
            }
            if (pipSupported) Toggle("Picture-in-picture video", ChatyIconId.pictureInPicture, call.pictureInPictureEnabled,
                "Keeps video in a small window over other apps") { saveOption(it, onPictureInPicture) }
            else CallSettingsListTile(title = "Picture-in-picture video", icon = ChatyIconId.pictureInPicture,
                subtitle = "Not supported on this phone", trailing = null, onTap = null)
        }

        CallSettingsGroup("Ringing", "Calls ring for ${com.example.chat.data.services.CallRingPolicy.TIMEOUT_SECONDS} seconds. Missed calls stay in Calls.") {
            if (onSaveQuietHours != null) {
                fun saveSchedule(schedule: com.example.chat.ui.calls.CallQuietHours) {
                    if (schedule.startMinute == schedule.endMinute) {
                        scope.launch { snackbarHostState.showSnackbar("Choose different start and end times.") }
                    } else saveOption(true) { onSaveQuietHours(schedule) }
                }
                fun chooseTime(start: Boolean) {
                    val minute = if (start) quietHours.startMinute else quietHours.endMinute
                    android.app.TimePickerDialog(context, { _, hour, pickedMinute ->
                        if (ownsCallSettings()) saveSchedule(if (start) quietHours.copy(startMinute = hour * 60 + pickedMinute)
                            else quietHours.copy(endMinute = hour * 60 + pickedMinute))
                    }, minute / 60, minute % 60, android.text.format.DateFormat.is24HourFormat(context)).show()
                }
                Toggle("Quiet hours", ChatyIconId.shieldMoon, quietHours.enabled, "New calls arrive without sound or vibration") {
                    saveSchedule(quietHours.copy(enabled = it))
                }
                if (quietHours.enabled) {
                    CallSettingsListTile(title = "Starts", icon = ChatyIconId.moon, subtitle = callQuietTimeLabel(quietHours.startMinute),
                        onTap = { if (!optionSaveBusy) chooseTime(true) })
                    CallSettingsListTile(title = "Ends", icon = ChatyIconId.sun, subtitle = callQuietTimeLabel(quietHours.endMinute),
                        onTap = { if (!optionSaveBusy) chooseTime(false) })
                }
            }
            if (onHideCallHistoryOnLockScreen != null) Toggle("Hide missed calls on the lock screen", ChatyIconId.deviceLock,
                hideCallHistoryOnLockScreen, "Shows them once the phone is unlocked") { saveOption(it, onHideCallHistoryOnLockScreen) }
        }

        CallSettingsGroup("Sound and video", if (onSaveCaptureOption != null) "Camera, noise and quality changes start with your next call." else null) {
            CallSettingsListTile(title = "Audio & Speakers", icon = ChatyIconId.speaker, subtitle = audioPreferenceSummary, onTap = onOpenAudioSettings)
            Toggle("Low data usage for calls", ChatyIconId.callDataSaver, call.lowDataUsageEnabled, "Video may look softer") { saveOption(it, onLowData) }
            if (onSaveVideoQuality != null) CallSettingsListTile(title = "Video quality", icon = ChatyIconId.hd,
                subtitle = capturePreferences.videoQuality.label, onTap = { if (!optionSaveBusy && !resetBusy) dialog = CallSettingsDialog.VideoQuality })
            if (onSaveCaptureOption != null) for (option in com.example.chat.ui.calls.CallCaptureOption.entries) {
                // Turning echo cancellation off is a troubleshooting step, not an everyday choice.
                if (option == com.example.chat.ui.calls.CallCaptureOption.ECHO_CANCELLATION && !developer) continue
                val row = when (option) {
                    com.example.chat.ui.calls.CallCaptureOption.FRONT_CAMERA -> Triple("Start with the front camera", ChatyIconId.cameraFlip, null)
                    com.example.chat.ui.calls.CallCaptureOption.MIRROR_PREVIEW -> Triple("Mirror my own picture", ChatyIconId.camera, "Only you see it mirrored")
                    com.example.chat.ui.calls.CallCaptureOption.NOISE_SUPPRESSION -> Triple("Reduce background noise", ChatyIconId.waveform, null)
                    com.example.chat.ui.calls.CallCaptureOption.ECHO_CANCELLATION -> Triple("Echo cancellation", ChatyIconId.tune, "Keep this on unless you are testing")
                }
                Toggle(row.first, row.second, option.selected(capturePreferences), row.third) { wanted -> saveOption(wanted) { onSaveCaptureOption(option, it) } }
            }
        }

        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val contactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val notificationManager = context.getSystemService(android.app.NotificationManager::class.java)
        val notificationsAllowed = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
        val incomingChannelAllowed = android.os.Build.VERSION.SDK_INT < 26 ||
            notificationManager?.getNotificationChannel(com.example.chat.notifications.ChatyNotificationPolicy.CH_INCOMING_CALL)
                ?.importance?.let { it != android.app.NotificationManager.IMPORTANCE_NONE } == true
        val fullScreenAllowed = android.os.Build.VERSION.SDK_INT < 34 || notificationManager?.canUseFullScreenIntent() == true
        CallSettingsGroup("Permissions") {
            CallSettingsListTile(title = "Microphone", icon = ChatyIconId.microphone,
                subtitle = if (micGranted) "Allowed" else "Not allowed. Calls will have no sound.", onTap = { openAppSettings() })
            CallSettingsListTile(title = "Camera", icon = ChatyIconId.callVideo,
                subtitle = if (camGranted) "Allowed" else "Not allowed. Needed for video calls.", onTap = { openAppSettings() })
            CallSettingsListTile(title = "Contacts", icon = ChatyIconId.contacts,
                subtitle = if (contactsGranted) "Allowed" else "Not allowed. Needed to exclude people.", onTap = { openAppSettings() })
            CallSettingsListTile(title = "Call notifications", icon = ChatyIconId.ringVolume,
                subtitle = if (notificationsAllowed && incomingChannelAllowed) "Allowed" else "Blocked or not set up. You may miss calls.",
                onTap = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }) }.onFailure { openAppSettings() }
                })
            if (android.os.Build.VERSION.SDK_INT >= 34 && !fullScreenAllowed) CallSettingsListTile(
                title = "Full-screen calls", icon = ChatyIconId.fullscreen, subtitle = "Blocked. Calls arrive as notifications.",
                onTap = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = android.net.Uri.fromParts("package", context.packageName, null)
                    }) }.onFailure { openAppSettings() }
                },
            )
        }

        val feedbackController = remember { com.example.chat.ServiceLocator.callQualityFeedback }
        val feedbackState by feedbackController.state.collectAsState()
        val feedbackOwner = remember { com.example.chat.ServiceLocator.apiBackend.authSnapshot() }
        CallSettingsGroup("More", "Chaty cannot make emergency calls.") {
            if (feedbackState.ready && !feedbackState.error) Toggle("Ask about call quality", ChatyIconId.star, feedbackState.enabled,
                "After every 20 calls. Answers stay on this phone.") { enabled -> saveOption(enabled) { feedbackController.setEnabled(it, feedbackOwner) } }
            CallSettingsListTile(title = "What these options do", icon = ChatyIconId.help, onTap = { dialog = CallSettingsDialog.Help })
            if (onResetCallSettings != null) CallSettingsListTile(title = "Reset call settings", icon = ChatyIconId.reset, trailing = null,
                onTap = { if (!resetBusy && !optionSaveBusy) dialog = CallSettingsDialog.ResetCallSettings })
        }
    }
    // CS1-09 / CS4-18: save feedback lives here.
    SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    when (dialog) {
        CallSettingsDialog.WhoCanCall -> ChatySingleChoiceModal(
            title = "Who can call me",
            // CS1-48: say when the change takes effect. updatePrivacy persists locally only
            // (ChatyPreferencesController.updatePrivacy); the server copy is shown in Privacy Center.
            description = "Choose who can reach you via audio and video calls. Your choice is saved on this device right away; Privacy Center shows the copy stored on the server.",
            // Previous string-valued selection: value = privacy.whoCanCallMe, options = audienceOptions, labelBuilder = { it }
            // Null preserves unknown stored choices without silently selecting a default.
            value = PrivacyAudienceValue.parse(privacy.whoCanCallMe),
            options = PrivacyAudienceValue.entries.map { it as PrivacyAudienceValue? },
            labelBuilder = { it?.let(::callAudienceLabel) ?: "Unknown saved audience" },
            // CS1-46: consequence note on the strictest option.
            descriptionBuilder = { option ->
                if (option == PrivacyAudienceValue.NOBODY) "Nobody can call you in Chaty - including expected calls from deliveries or doctors." else ""
            },
            onApply = { chosenValue ->
                val chosen = chosenValue?.let(::callAudienceLabel) ?: return@ChatySingleChoiceModal
                // CS1-47 / CS2-50: widening to Everyone asks once; narrowing does not.
                if (chosen == everyoneAudience && privacy.whoCanCallMe != everyoneAudience) {
                    dialog = CallSettingsDialog.ConfirmEveryone
                } else {
                    applyAudience(chosen)
                }
            },
            onDismiss = { if (dialog == CallSettingsDialog.WhoCanCall) dialog = CallSettingsDialog.None },
        )
        CallSettingsDialog.ConfirmEveryone -> ChatyConfirmationDialog(
            shape = com.example.chat.ui.kit.ChatyModalShape,
            onDismissRequest = { dialog = CallSettingsDialog.None },
            title = { Text("Allow calls from everyone?", color = colors.foreground) },
            text = { Text("Anyone on Chaty will be able to call you, including people you don't know.", color = colors.foregroundSecondary) },
            dismissButton = {
                TextButton(onClick = { dialog = CallSettingsDialog.None }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = colors.primary)
                }
            },
            confirmButton = {
                TextButton(onClick = { applyAudience(everyoneAudience) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Allow everyone", color = colors.primary)
                }
            },
        )
        CallSettingsDialog.ExcludedContacts -> {
            // CS1-05 (keyed on the pref), CS1-29 / CS3-03 (Set lookup), CS3-02 (saveable).
            var selectedIds by rememberSaveable(
                privacy.whoCanCallMeExceptions,
                stateSaver = androidx.compose.runtime.saveable.Saver<Set<String>, java.util.ArrayList<String>>(save = { java.util.ArrayList(it) }, restore = { it.toSet() }),
            ) { mutableStateOf(privacy.whoCanCallMeExceptions.toSet()) }
            var query by rememberSaveable { mutableStateOf("") }
// Previous implementation retained:             // CS1-07: search + alphabetical order for long contact lists.
// Previous implementation retained:             val shownContacts = remember(contacts, query) {
// Previous implementation retained:                 contacts
// Previous implementation retained:                     .filter { query.isBlank() || it.displayName.contains(query.trim(), ignoreCase = true) }
// Previous implementation retained:                     .sortedBy { it.displayName.lowercase() }
            var appliedQuery by rememberSaveable { mutableStateOf(query) }
            LaunchedEffect(query) {
                if (query.isNotEmpty()) kotlinx.coroutines.delay(250)
                appliedQuery = query
            }
            // Prior: val shownContacts = remember(contacts, appliedQuery) { filterCallContacts(contacts, appliedQuery) }
            // CS3-09: derive presentation from the debounced query, never from staged selections.
            val shownContacts by remember(contacts) {
                derivedStateOf { filterCallContacts(contacts, appliedQuery) }
            }
            val selectionChanged = selectedIds != privacy.whoCanCallMeExceptions.toSet()
            val contactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
            val contactsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { /* host reloads contacts on resume */ }

            fun closeExceptions(save: Boolean) {
                // CS1-04: cancelling straight after choosing "My Contacts Except…"
                // with an empty list restores the previous audience.
                val previous = audienceBeforeExceptions
                if (ownsCallSettings() && !save && previous != null && PrivacyAudienceValue.parse(preferences.privacy.whoCanCallMe) == PrivacyAudienceValue.CONTACTS_EXCEPT && preferences.privacy.whoCanCallMeExceptions.isEmpty()) {
                    preferences.updateCallPrivacy(whoCanCallMe = previous, logTitle = "Who Can Call Me") // CS3-49
                }
                audienceBeforeExceptions = null
                dialog = CallSettingsDialog.None
            }

// Previous implementation retained:             ChatyConfirmationDialog(
// Previous implementation retained:                 shape = com.example.chat.ui.kit.ChatyModalShape,
            CallExceptionDialog(
                fullScreen = callExceptionsUseFullScreen(contacts.size),
                onDismissRequest = { closeExceptions(save = false) },
                containerColor = colors.surfaceElevated,
                // CS1-53: one name for the list (was: "Contacts who may not call you").
// Previous implementation retained:                 title = { Text("Excluded contacts", color = colors.foreground) },
                title = { Text("People who can't call you", color = colors.foreground) },
                text = {
// Previous implementation retained:                     Column {
                    Column(if (callExceptionsUseFullScreen(contacts.size)) Modifier.fillMaxSize() else Modifier) {
                        if (contacts.isNotEmpty()) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                placeholder = { Text("Search contacts") },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            // CS1-54: visible selection count.
                            Text("${selectedIds.size} selected", color = colors.foregroundSecondary, fontSize = 12.sp)
                            Spacer(Modifier.height(4.dp))
                            val selectedContacts = selectedCallContacts(contacts, selectedIds)
                            LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                                items(selectedContacts, key = { it.id }) { selected ->
                                    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                        color = colors.primary.copy(alpha = 0.12f)) {
                                        Text(selected.displayName, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            color = colors.foreground, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (contacts.isEmpty()) {
                            // CS1-08 / CS4-13: explain WHY the list is empty; CS1-25: request in context.
                            if (contactsGranted) {
                                Text("No contacts found on this device.", color = colors.foreground, modifier = Modifier.padding(vertical = 18.dp))
                            } else {
                                Text(
                                    "Chaty can't see your contacts. Allow contact access to choose who may not call you.",
                                    color = colors.foreground,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                                TextButton(onClick = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) }) {
                                    Text("Allow contacts", color = colors.primary)
                                }
                            }
                        } else {
                            // CS1-51: LazyColumn supplies collection semantics; CS1-28: stable keys.
// Previous implementation retained:                             LazyColumn(Modifier.heightIn(max = 320.dp)) {
// Previous implementation retained:                             LazyColumn(if (callExceptionsUseFullScreen(contacts.size)) Modifier.weight(1f)
                            val contactListState = androidx.compose.foundation.lazy.rememberLazyListState()
                            val sectionStarts = remember(shownContacts) { callContactSectionStarts(shownContacts) }
                            if (callExceptionsUseFullScreen(contacts.size)) {
                                LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                                    items(sectionStarts, key = { it.first }) { (letter, index) ->
                                        TextButton(onClick = { scope.launch { contactListState.scrollToItem(index) } },
                                            modifier = Modifier.heightIn(min = 48.dp)) { Text(letter) }
                                    }
                                }
                            }
                            LazyColumn(state = contactListState,
                                modifier = if (callExceptionsUseFullScreen(contacts.size)) Modifier.weight(1f)
                                else Modifier.heightIn(max = 320.dp)) {
                                items(shownContacts, key = { it.id }) { c ->
                                    val checked = selectedIds.contains(c.id)
// Previous implementation retained:                                     Row(
// Previous implementation retained:                                         // CS1-32: 48dp target; CS1-06 / CS1-52: one toggleable row, null Checkbox handler.
// Previous implementation retained:                                         Modifier.fillMaxWidth().heightIn(min = 48.dp)
// Previous implementation retained:                                             .toggleable(value = checked, role = Role.Checkbox, onValueChange = { on ->
// Previous implementation retained:                                                 ChatyHapticsPort.selection(view) // CS4-19
// Previous implementation retained:                                                 selectedIds = if (on) selectedIds + c.id else selectedIds - c.id
// Previous implementation retained:                                             }),
// Previous implementation retained:                                         verticalAlignment = Alignment.CenterVertically,
// Previous implementation retained:                                     ) {
// Previous implementation retained:                                         Checkbox(checked = checked, onCheckedChange = null)
// Previous implementation retained:                                         Spacer(Modifier.width(4.dp))
// Previous implementation retained:                                         // CS4-12: recognition avatar; CS4-41: decorative (name is adjacent text).
// Previous implementation retained:                                         Box(
// Previous implementation retained:                                             Modifier.size(32.dp).background(colors.primary.copy(alpha = 0.12f), CircleShape),
// Previous implementation retained:                                             contentAlignment = Alignment.Center,
// Previous implementation retained:                                         ) {
// Previous implementation retained:                                             Text(
// Previous implementation retained:                                                 c.displayName.trim().take(1).uppercase(),
// Previous implementation retained:                                                 color = colors.primary,
// Previous implementation retained:                                                 fontSize = 13.sp,
// Previous implementation retained:                                                 fontWeight = FontWeight.SemiBold,
// Previous implementation retained:                                             )
// Previous implementation retained:                                         }
// Previous implementation retained:                                         Spacer(Modifier.width(8.dp))
// Previous implementation retained:                                         // CS4-16: up to two lines instead of truncation.
// Previous implementation retained:                                         Text(c.displayName, color = colors.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    CallExceptionContactRow(c, checked) { on ->
                                        ChatyHapticsPort.selection(view)
                                        selectedIds = if (on) selectedIds + c.id else selectedIds - c.id
                                    }
                                }
                            }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { closeExceptions(save = false) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Cancel", color = colors.primary) // CS1-33: explicit theme colour
                    }
                },
                confirmButton = {
                    // CS1-55 / CS4-14: Save disabled until the selection changes.
                    TextButton(
                        enabled = selectionChanged,
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            if (!ownsCallSettings()) return@TextButton
                            val previousIds = preferences.privacy.whoCanCallMeExceptions
                            // CS1-45: log counts, not ids.
                            preferences.updateCallPrivacy( // CS3-49
                                whoCanCallMeExceptions = selectedIds.toList(),
                                logTitle = "Who Can Call Me Exceptions (${selectedIds.size} contacts)",
                            )
                            audienceBeforeExceptions = null
                            dialog = CallSettingsDialog.None
                            // CS1-09 / CS4-18: confirmation snackbar with Undo.
                            scope.launch {
                                val result = snackbarHostState.showSnackbar("Call exceptions updated", actionLabel = "Undo")
                                if (result == SnackbarResult.ActionPerformed && ownsCallSettings()) {
                                    preferences.updateCallPrivacy( // CS3-49
                                        whoCanCallMeExceptions = previousIds,
                                        logTitle = "Who Can Call Me Exceptions (undo)",
                                    )
                                }
                            }
                        },
                    ) { Text("Save", color = colors.primary) }
                },
            )
        }
        // CS4-49: confirm before any reset; the host performs the actual writes.
        CallSettingsDialog.ResetCallSettings -> ChatyConfirmationDialog(
            shape = com.example.chat.ui.kit.ChatyModalShape,
            onDismissRequest = { dialog = CallSettingsDialog.None },
            title = { Text("Reset call settings?", color = colors.foreground) },
            text = { Text("This resets call appearance and data options on this device to their defaults. Your call privacy choices are not changed.", color = colors.foregroundSecondary) },
            dismissButton = {
                TextButton(onClick = { dialog = CallSettingsDialog.None }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = colors.primary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = CallSettingsDialog.None
                    if (!resetBusy && !optionSaveBusy && ownsCallSettings()) {
                        resetBusy = true
                        scope.launch {
                            try {
                                onResetCallSettings?.invoke()
                                // snackbarHostState.showSnackbar("Call settings reset")
                                if (ownsCallSettings()) snackbarHostState.showSnackbar("Call settings reset")
                            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                            // catch (_: Exception) { snackbarHostState.showSnackbar("Could not reset call settings. Some options may have changed. Try again.") }
                            catch (_: Exception) { if (ownsCallSettings()) snackbarHostState.showSnackbar("Could not reset call settings. Some options may have changed. Try again.") }
                            finally { resetBusy = false }
                        }
                    }
                }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Reset", color = colors.primary)
                }
            },
        )
        CallSettingsDialog.VideoQuality -> ChatySingleChoiceModal(
            title = "Video quality",
            value = capturePreferences.videoQuality,
            options = com.example.chat.ui.calls.CallVideoQuality.entries,
            labelBuilder = { it.label },
            description = "Maximum camera quality for your next call. Network adaptation and low data mode can lower it. This does not change screen sharing.",
            onApply = { quality ->
                if (!optionSaveBusy && !resetBusy && ownsCallSettings()) {
                    dialog = CallSettingsDialog.None
                    saveOption(true) { onSaveVideoQuality?.invoke(quality) ?: Result.failure(IllegalStateException("No settings host")) }
                }
            },
            onDismiss = { dialog = CallSettingsDialog.None },
        )
        CallSettingsDialog.Help -> ChatyConfirmationDialog(
            shape = com.example.chat.ui.kit.ChatyModalShape,
            onDismissRequest = { dialog = CallSettingsDialog.None },
            title = { Text("Call settings help", color = colors.foreground) },
            text = {
                Text(
                    callSettingsHelpText,
                    color = colors.foregroundSecondary,
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { dialog = CallSettingsDialog.None }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Got it", color = colors.primary)
                }
            },
        )
        CallSettingsDialog.None -> Unit
    }
}

/** Presentation only: do not mutate staged IDs, persisted exceptions or contact identity. */
internal fun selectedCallContacts(contacts: List<CallContactOption>, selectedIds: Set<String>): List<CallContactOption> =
    contacts.filter { it.id in selectedIds }.distinctBy { it.id }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })

/** Heading, joined rows and an optional line of help at full reading contrast. */
@Composable
private fun CallSettingsGroup(title: String, help: String? = null, rows: @Composable () -> Unit) {
    com.example.chat.ui.kit.ConnectedGroupHeading(title)
    com.example.chat.ui.kit.ConnectedGroup(content = rows)
    if (help != null) Text(help, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), color = LocalAppColors.current.foregroundSecondary,
        fontSize = 13.sp, lineHeight = 18.sp)
    Spacer(Modifier.height(12.dp))
}

/** Same anatomy as the shared settings row, for a row that opens something. Null [onTap] makes it plain text. */
@Composable
internal fun CallSettingsListTile(
    title: String, modifier: Modifier = Modifier,
    icon: ChatyIconId? = null,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = { CallSettingsChevron() },
    onTap: (() -> Unit)?,
) {
    val colors = LocalAppColors.current
    Row(
        modifier.fillMaxWidth()
            .then(if (onTap != null) Modifier.clickable(role = Role.Button, onClick = onTap) else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier.size(42.dp).background(colors.primary.copy(alpha = 0.15f), com.example.chat.ui.theme.LocalChatyForm.current.wellShape(42.dp)),
                contentAlignment = Alignment.Center,
            ) { ChatyIcon(icon, size = 22.dp, color = colors.primary) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.1).sp)
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

/** Matching/sorting presentation helper; never changes selected IDs or contact identity. */
internal fun filterCallContacts(contacts: List<CallContactOption>, query: String): List<CallContactOption> {
    val needle = query.trim()
    return contacts.filter { needle.isEmpty() || it.displayName.contains(needle, ignoreCase = true) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })
}

internal fun callExceptionsUseFullScreen(contactCount: Int): Boolean = contactCount > 20

/** Only exception-picker presentation. Caller still owns staged IDs, save and cancel semantics. */
@Composable
internal fun CallExceptionDialog(
    fullScreen: Boolean, onDismissRequest: () -> Unit,
    containerColor: androidx.compose.ui.graphics.Color,
    title: @Composable () -> Unit, text: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit, confirmButton: @Composable () -> Unit,
) {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = if (fullScreen) Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
                else Modifier.padding(24.dp).widthIn(max = 560.dp).fillMaxWidth()
                    .heightIn(max = (config.screenHeightDp * 0.85f).dp).imePadding(),
            color = containerColor,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(if (fullScreen) 0.dp else 24.dp),
        ) {
            Column(Modifier.semantics { paneTitle = "People who can't call you" }) {
                Box(Modifier.fillMaxWidth().padding(20.dp)) { title() }
                // Prior: Box(Modifier.weight(1f, fill = fullScreen).fillMaxWidth().padding(horizontal = 20.dp)) { text() }
                // CS4-22: compact dialog content can scroll independently of the action row.
                // Full-screen content keeps its bounded, weighted LazyColumn instead.
                Box(Modifier.weight(1f, fill = fullScreen).fillMaxWidth().padding(horizontal = 20.dp)
                    .then(if (fullScreen) Modifier else Modifier.verticalScroll(rememberScrollState()))) { text() }
                Row(Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically) {
                    dismissButton()
                    Spacer(Modifier.width(8.dp))
                    confirmButton()
                }
            }
        }
    }
}

/** Quick index uses actual filtered-list initials/indices, not an assumed Latin alphabet. */
internal fun callContactSectionStarts(contacts: List<CallContactOption>): List<Pair<String, Int>> {
    val seen = linkedSetOf<String>()
    return contacts.mapIndexedNotNull { index, contact ->
        val letter = com.example.chat.ui.calls.callInitials(contact.displayName)
        if (seen.add(letter)) letter to index else null
    }
}


/** One accessible checkbox row. Identity and staged selection remain owned by the picker. */
@Composable
internal fun CallExceptionContactRow(contact: CallContactOption, checked: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggle),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(4.dp))
        Box(Modifier.size(32.dp).background(colors.primary.copy(alpha = 0.12f), CircleShape)
            , contentAlignment = Alignment.Center) {
            Text(com.example.chat.ui.calls.callInitials(contact.displayName), color = colors.primary,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clearAndSetSemantics { })
        }
        Spacer(Modifier.width(8.dp))
        // Prior: Text(contact.displayName, color = colors.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
        // CS4-35: let long names wrap and increase the row height at large font sizes.
        Text(contact.displayName, color = colors.foreground, modifier = Modifier.weight(1f))
    }
}


/** CS3-20: design-time exception-content fixtures only. No permissions, stores or real contacts.
 * They do not exercise the page host, persistence, permission flow or dialog window behavior. */
@Composable
private fun CallSettingsContactPreviewFixture(count: Int) {
    val contacts = remember(count) {
        List(count) { index -> CallContactOption("preview-$index", "Sample contact ${index + 1}") }
    }
    com.example.chat.ui.theme.ChatyTheme(
        com.example.chat.core.theme.ThemePresets.getSystemDefaultTheme(false),
    ) {
        val colors = LocalAppColors.current
        Surface(color = colors.surface) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text("Exception content preview ($count sample contacts)", color = colors.foreground)
                Spacer(Modifier.height(8.dp))
                if (contacts.isEmpty()) {
                    Text("No contacts found on this device.", color = colors.foreground)
                } else {
                    LazyColumn(Modifier.weight(1f)) {
                        items(contacts, key = { it.id }) { contact ->
                            CallExceptionContactRow(contact, checked = false, onToggle = {})
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Call exceptions: 0 sample contacts", showBackground = true)
@Composable
private fun CallSettingsEmptyContactsPreview() = CallSettingsContactPreviewFixture(0)

@androidx.compose.ui.tooling.preview.Preview(name = "Call exceptions: 5 sample contacts", showBackground = true)
@Composable
private fun CallSettingsFiveContactsPreview() = CallSettingsContactPreviewFixture(5)

@androidx.compose.ui.tooling.preview.Preview(name = "Call exceptions: 500 sample contacts", showBackground = true)
@Composable
private fun CallSettingsManyContactsPreview() = CallSettingsContactPreviewFixture(500)

// Superseded call-settings source retained inactive:
// /** Call-template choice: [name] is the stored value (CallScreenTemplate.name /
//  *  wireName per the Calls worker contract), [label] its displayName. */
// data class CallTemplateOption(val name: String, val label: String)
// private val audienceOptions = listOf("Everyone", "My Contacts", "My Contacts Except…", "Nobody")
// private enum class CallSettingsDialog { None, WhoCanCall, ExcludedContacts, ConfirmEveryone }
// /** Call settings expose one global bundle choice. Legacy template parameters remain
//  *  source-compatible while their persisted consumers are migrated separately.
//     templates: List<CallTemplateOption>,
//     onIncomingTemplate: (String) -> Unit,
//     onOngoingTemplate: (String) -> Unit,
//         preferences.updatePrivacy(privacy.copy(whoCanCallMe = chosen), logTitle = "Who Can Call Me")
//                 subtitle = privacy.whoCanCallMe,
//             description = "Choose who can reach you via audio and video calls.",
//                     preferences.updatePrivacy(privacy.copy(whoCanCallMe = previous), logTitle = "Who Can Call Me")
//                             preferences.updatePrivacy(
//                                 preferences.privacy.copy(whoCanCallMeExceptions = selectedIds.toList()),
//                                     preferences.updatePrivacy(
//                                         preferences.privacy.copy(whoCanCallMeExceptions = previousIds),

/** Device-local help, deliberately no claim that the server has accepted a local choice. */
internal val callSettingsHelpText = """
Who can call me
Choose who may reach you by voice or video. The page also shows the choice stored on the server when the two differ. Privacy Center has the full list.

Call screen
The style changes how ringing, talking and ended calls look. The floating bubble needs Android's permission to display over other apps.

Quiet hours
New calls still arrive and can be answered, without sound or vibration. A call that is already ringing is not changed.

Low data usage
Uses less mobile data. Video may look softer.

Permissions
Calls need the microphone, and video needs the camera. Android can also limit notifications and background work.

Reset
Puts the call screen, data and camera options back to their defaults. It does not change who can call you.

Chaty cannot make emergency calls.
""".trimIndent()

internal fun callAudioPreferenceSummary(mode: com.example.chat.core.audio.AudioPreferenceMode, saveFailed: Boolean): String {
    val label = when (mode) {
        com.example.chat.core.audio.AudioPreferenceMode.automatic -> "Automatic"
        com.example.chat.core.audio.AudioPreferenceMode.preferStereo -> "Standard stereo playback"
        com.example.chat.core.audio.AudioPreferenceMode.experimentalDualOutput -> "Dual-speaker (experimental)"
    }
    return if (saveFailed) "$label - preference could not be saved. Open to retry." else label
}

internal fun callQuietTimeLabel(minute: Int): String =
    String.format(java.util.Locale.getDefault(), "%02d:%02d", minute / 60, minute % 60)

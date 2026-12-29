package com.example.chat.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.example.chat.ServiceLocator
import com.example.chat.ui.settings.privacy.PrivacyCenterScreen
import com.example.chat.ui.settings.conversation.*
import com.example.chat.ui.settings.home.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.chat.ui.settings.universal.*

private enum class ConvSub { ActionBar, Bubbles, Entry, More }
private enum class HomeSub { Header, Rows, Fab }
private enum class UniversalSub { Colors, Styles, Icons, HideMedia, General }

val hostedSettingsDestinations: Set<SettingsDestination> = setOf(
    SettingsDestination.Privacy, SettingsDestination.Effects, SettingsDestination.Notifications,
    SettingsDestination.BackupRestore, SettingsDestination.Universal,
    SettingsDestination.Conversation, SettingsDestination.HomeScreen, SettingsDestination.Calls,
    SettingsDestination.Permissions, SettingsDestination.StorageMedia,
    SettingsDestination.TemplateStudio, SettingsDestination.ThemeEngine,
    SettingsDestination.WasteCleaning,
    SettingsDestination.DynamicIsland, SettingsDestination.ToastNotifications,
    SettingsDestination.About, SettingsDestination.PrivacyPolicy, SettingsDestination.Developer,
)

/**
 * Hosts the settings pages whose Kotlin screens take only the preference and
 * theme controllers. Returns false for destinations that still have no host
 * (the caller keeps its honest "not hosted" state for those).
 */
@Composable
fun SettingsSubHost(
    destination: SettingsDestination,
    onBack: () -> Unit,
    onSwitch: (SettingsDestination) -> Unit = {},
): Boolean {
    val screenAccountScope = androidx.compose.runtime.remember { ServiceLocator.apiBackend.authSnapshot() }
    val prefs = ServiceLocator.preferencesController
    val theme = ServiceLocator.themeController
    val context = LocalContext.current
    com.example.chat.ui.settings.developer.DeveloperMode.load(context)
    val themeConfig = com.example.chat.ui.theme.LocalThemeConfig.current
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    when (destination) {
        SettingsDestination.Privacy -> PrivacyCenterScreen(
            preferences = prefs, onBack = onBack,
            // Server privacy planes (research 5.2/5.3); fail-closed lambdas
            // let the screen keep its legacy local look on pre-plane servers.
            loadPresencePrivacy = { withContext(Dispatchers.IO) { ServiceLocator.apiBackend.presencePrivacy(screenAccountScope) } },
            savePresencePrivacy = { ls, ol, ex -> withContext(Dispatchers.IO) { ServiceLocator.apiBackend.putPresencePrivacy(ls ?: "everyone", ol ?: "same_as_last_seen", ex, screenAccountScope) } },
            loadCallPolicy = { withContext(Dispatchers.IO) { ServiceLocator.apiBackend.contactsPlane(screenAccountScope).callPolicy() } },
            saveCallPolicy = { policy, ex -> withContext(Dispatchers.IO) { ServiceLocator.apiBackend.contactsPlane(screenAccountScope).putCallPolicy(policy, ex) } },
            loadBlocked = { withContext(Dispatchers.IO) { ServiceLocator.apiBackend.contactsPlane(screenAccountScope).blocks() } },
            unblockUser = { id -> withContext(Dispatchers.IO) { ServiceLocator.apiBackend.contactsPlane(screenAccountScope).unblock(id).also { runCatching { ServiceLocator.blockedCallers.noteChange(id, false) } } } },
            onOpenDeveloperOptions = { onSwitch(SettingsDestination.Developer) },
        )
        SettingsDestination.Effects -> NavigationEffectsScreen(preferences = prefs, onBack = onBack)
        SettingsDestination.ToastNotifications, SettingsDestination.Notifications ->
            com.example.chat.ui.settings.notifications.UnifiedNotificationSettingsScreen(
                preferences = prefs, onBack = onBack,
                initialActivityTab = destination == SettingsDestination.ToastNotifications,
            )
        SettingsDestination.BackupRestore -> {
            // Chat backup (owner, 2026-12-29): end-to-end encrypted cloud backup opens from this page.
            var cloud by remember { mutableStateOf(false) }
            com.example.chat.ui.kit.ChatyPredictiveBackHandler(enabled = cloud) { cloud = false }
            if (cloud) com.example.chat.ui.settings.backup.CloudBackupScreen(onBack = { cloud = false }, onMessage = toast)
            else BackupAndRestoreScreen(
                preferences = prefs, onBack = onBack, onMessage = toast,
                onOpenCloudBackup = { cloud = true },
            )
        }
        SettingsDestination.Universal -> {
            com.example.chat.ui.kit.ChatyPredictiveBackSurface(resetKey = screenAccountScope to destination) {
            var sub by remember { mutableStateOf<UniversalSub?>(null) }
            val back = { if (sub == null) onBack() else sub = null }
            // Previous registration retained inactive: BackHandler { back() }
            com.example.chat.ui.kit.ChatyPredictiveBackHandler { back() }
            when (sub) {
                null -> UniversalScreen(
                    preferences = prefs, onBack = onBack,
                    onOpenColors = { sub = UniversalSub.Colors },
                    onOpenStyles = { sub = UniversalSub.Styles },
                    onOpenChatyIcons = { sub = UniversalSub.Icons },
                    onOpenHideMedia = { sub = UniversalSub.HideMedia },
                    onOpenGeneralSettings = { sub = UniversalSub.General },
                )
                UniversalSub.Colors -> UniversalColorsScreen(preferences = prefs, onBack = { sub = null })
                UniversalSub.Styles -> UniversalStylesScreen(
                    preferences = prefs, onBack = { sub = null }, themeController = theme, onMessage = toast,
                    appIconController = ServiceLocator.appIconController,
                )
                UniversalSub.Icons -> UniversalChatyIconsScreen(preferences = prefs, onBack = { sub = null }, onMessage = toast)
                UniversalSub.HideMedia -> HideMediaScreen(preferences = prefs, themeController = theme, onBack = { sub = null })
                UniversalSub.General -> UniversalGeneralSettingsScreen(preferences = prefs, onBack = { sub = null })
            }
                    } // Branch-local predictive presentation.
        }
        SettingsDestination.Conversation -> {
            com.example.chat.ui.kit.ChatyPredictiveBackSurface(resetKey = screenAccountScope to destination) {
            var sub by remember { mutableStateOf<ConvSub?>(null) }
            // Previous registration retained inactive: BackHandler(enabled = sub != null) { sub = null }
            com.example.chat.ui.kit.ChatyPredictiveBackHandler(enabled = sub != null) { sub = null }
            when (sub) {
                null -> ConversationSettingsPage(
                    preferences = prefs, onBack = onBack,
                    onOpenActionBar = { sub = ConvSub.ActionBar },
                    onOpenBubbleAndTicks = { sub = ConvSub.Bubbles },
                    onOpenEntryStyle = { sub = ConvSub.Entry },
                    onOpenMoreOptions = { sub = ConvSub.More },
                )
                ConvSub.ActionBar -> ConversationActionBarScreen(preferences = prefs, onBack = { sub = null })
                ConvSub.Bubbles -> ConversationBubbleAndTicksScreen(preferences = prefs, onBack = { sub = null })
                ConvSub.Entry -> ConversationEntryStyleScreen(preferences = prefs, onBack = { sub = null })
                ConvSub.More -> ConversationMoreOptionsScreen(preferences = prefs, onBack = { sub = null })
            }
                    } // Branch-local predictive presentation.
        }
        SettingsDestination.HomeScreen -> {
            com.example.chat.ui.kit.ChatyPredictiveBackSurface(resetKey = screenAccountScope to destination) {
            var sub by remember { mutableStateOf<HomeSub?>(null) }
            // Previous registration retained inactive: BackHandler(enabled = sub != null) { sub = null }
            com.example.chat.ui.kit.ChatyPredictiveBackHandler(enabled = sub != null) { sub = null }
            when (sub) {
                null -> HomeScreenSettingsPage(
                    preferences = prefs, onBack = onBack,
                    onOpenHeader = { sub = HomeSub.Header },
                    onOpenRows = { sub = HomeSub.Rows },
                    onOpenFab = { sub = HomeSub.Fab },
                )
                HomeSub.Header -> {
                    var overflow by remember { mutableStateOf<(() -> Unit)?>(null) }
                    val me = ServiceLocator.apiBackend.currentUser
                    HeaderSettingsScreen(
                        preferences = prefs,
                        navigationMode = theme.navigationMode,
                        onSetNavigationMode = { theme.setNavigationMode(it) },
                        currentUserDisplayName = me?.displayName,
                        currentUserUsername = me?.username,
                        currentUserAbout = me?.about,
                        headerPreview = { args -> GbLiveHeaderPreview(args, theme.globalTheme) },
                        showOverflowMenu = { onSettings -> overflow = onSettings },
                        onBack = { sub = null },
                    )
                    overflow?.let { onSettings ->
                        GbHeaderOverflowMenuDialog(
                            t = theme.globalTheme,
                            actions = GbHeaderOverflowActions(onSettings = onSettings),
                            onDismiss = { overflow = null },
                        )
                    }
                }
                HomeSub.Rows -> HomeRowsSettingsScreen(preferences = prefs, onBack = { sub = null })
                HomeSub.Fab -> HomeFabSettingsScreen(preferences = prefs, onBack = { sub = null })
            }
                    } // Branch-local predictive presentation.
        }
        SettingsDestination.Calls -> {
            com.example.chat.ui.kit.ChatyPredictiveBackSurface(resetKey = screenAccountScope to destination) {
            val store = ServiceLocator.callPresentationPrefs
            var rev by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            androidx.compose.runtime.DisposableEffect(store) {
                val l: () -> Unit = { rev++ }
                store.addListener(l)
                onDispose { store.removeListener(l) }
            }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var audio by remember { mutableStateOf(false) }
            // Previous registration retained inactive: BackHandler(enabled = audio) { audio = false }
            com.example.chat.ui.kit.ChatyPredictiveBackHandler(enabled = audio) { audio = false }
            @Suppress("UNUSED_EXPRESSION") rev
            var showBundles by remember { mutableStateOf(false) }
            if (audio) {
                com.example.chat.ui.settings.AudioSettingsScreen(
                    settings = ServiceLocator.audioSettingsController,
                    capability = ServiceLocator.audioCapabilityService,
                    coordinator = ServiceLocator.audioPolicyCoordinator,
                    liveCalls = ServiceLocator.callSignaling,
                    scope = scope,
                    onBack = { audio = false },
                )
            } else if (showBundles) {
                com.example.chat.ui.calls.bundles.CallExperienceBundlePickerScreen(
                    currentBundleId = store.value.callExperienceBundleId,
                    onApplyScopedBundle = { bundleId, target -> store.applyExperienceBundle(bundleId, target) },
                    onApplyBundle = { bundleId ->
                        scope.launch {
                            try {
                                // Previous detached call: store.setCallExperienceBundle(bundleId)
                                store.applyExperienceBundle(bundleId, com.example.chat.ui.calls.BundleApplyTarget.CALLS)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                            catch (e: Exception) {
                                toast("Unable to apply call bundle. Check the selected bundle and try again.")
                            }
                        }
                    },
                    onBack = { showBundles = false },
                )
            } else {
                val v = store.value
                // Previous launch-only wrapper retained below; awaiting propagates storage failures.
                suspend fun saveCallOption(block: suspend () -> Unit): Result<Unit> = try {
                    check(ServiceLocator.apiBackend.authSnapshot() === screenAccountScope)
                    block()
                    Result.success(Unit)
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (failure: Exception) { Result.failure(failure) }
                // fun run(block: suspend () -> Unit) {
                //     scope.launch { try { block() } catch (e: Exception) { toast(e.message ?: "Unable to save.") } }
                // }
                // CS1-10: same IO contacts-plane load as Privacy Center (above); failure stays null
                // so the screen shows no server claim. Load once per entry into this destination.
                var serverCallAudience by remember(screenAccountScope) { mutableStateOf<String?>(null) }
                androidx.compose.runtime.LaunchedEffect(screenAccountScope) {
                    try {
                        val policy = withContext(Dispatchers.IO) { ServiceLocator.apiBackend.contactsPlane(screenAccountScope).callPolicy().policy }
                        if (ServiceLocator.apiBackend.authSnapshot() === screenAccountScope)
                            serverCallAudience = com.example.chat.ui.settings.privacy.PrivacyOptionsLogic.audienceLabel(policy)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (_: Exception) { serverCallAudience = null }
                }
                val audioMode by ServiceLocator.audioSettingsController.preferenceModeState.collectAsState()
                val audioSaveFailed by ServiceLocator.audioSettingsController.saveError.collectAsState()
                CallSettingsScreen(
                    preferences = prefs,
                    audioPreferenceSummary = callAudioPreferenceSummary(audioMode, audioSaveFailed),
                    capturePreferences = v.capture,
                    hideCallHistoryOnLockScreen = v.hideCallHistoryOnLockScreen,
                    onHideCallHistoryOnLockScreen = { hidden -> saveCallOption { store.saveHideCallHistoryOnLockScreen(hidden) } },
                    quietHours = v.quietHours,
                    onSaveQuietHours = { schedule -> saveCallOption { store.saveQuietHours(schedule) } },
                    onSaveVideoQuality = { quality -> saveCallOption { store.saveVideoQuality(quality) } },
                    onSaveCaptureOption = { option, enabled -> saveCallOption { store.saveCaptureOption(option, enabled) } },
                    call = CallPresentationState(
                        dynamicIslandEnabled = v.dynamicIslandEnabled,
                        pictureInPictureEnabled = v.pictureInPictureEnabled,
                        lowDataUsageEnabled = v.lowDataUsageEnabled,
                        incomingCallTemplate = v.incomingCallTemplate,
                        ongoingCallTemplate = v.ongoingCallTemplate,
                        callExperienceBundleId = v.callExperienceBundleId,
                    ),
                    contacts = ServiceLocator.apiBackend.users.map { CallContactOption(it.id, it.displayName) },
                    onBack = onBack,
                    // Previous: onDynamicIsland = { b -> run { store.setDynamicIslandEnabled(b) } },
                    onDynamicIsland = { b -> saveCallOption { store.saveDynamicIslandEnabled(b) } },
                    // Previous: onPictureInPicture = { b -> run { store.setPictureInPictureEnabled(b) } },
                    onPictureInPicture = { b -> saveCallOption { store.savePictureInPictureEnabled(b) } },
                    // Previous: onLowData = { b -> run { store.setLowDataUsageEnabled(b) } },
                    onLowData = { b -> saveCallOption { store.saveLowDataUsageEnabled(b) } },
                    onOpenAudioSettings = { audio = true },
                    onOpenCallBundles = { showBundles = true },
                    serverCallAudience = serverCallAudience,
                    // CS1-42 / CS2-04: blocked accounts are managed in Privacy Center.
                    onOpenBlockedContacts = { onSwitch(SettingsDestination.Privacy) },
                    // CS4-49: reset only the presentation options the screen exposes, from the
                    // single defaults source (CallPresentationPreferences.defaults). Templates keep
                    // their persisted values; privacy preferences are untouched.
                    onResetCallSettings = {
                        check(ServiceLocator.apiBackend.authSnapshot() === screenAccountScope)
// Previous sequential reset:                         val d = com.example.chat.ui.calls.CallPresentationPreferences.defaults
// Previous sequential reset:                         // Previous: store.setDynamicIslandEnabled(d.dynamicIslandEnabled)
// Previous sequential reset:                         store.saveDynamicIslandEnabled(d.dynamicIslandEnabled)
// Previous sequential reset:                         // Previous: store.setPictureInPictureEnabled(d.pictureInPictureEnabled)
// Previous sequential reset:                         store.savePictureInPictureEnabled(d.pictureInPictureEnabled)
// Previous sequential reset:                         // Previous: store.setLowDataUsageEnabled(d.lowDataUsageEnabled)
// Previous sequential reset:                         store.saveLowDataUsageEnabled(d.lowDataUsageEnabled)
// Previous sequential reset:                         // Previous: store.setCallExperienceBundle(d.callExperienceBundleId)
// Previous sequential reset:                         store.applyExperienceBundle(d.callExperienceBundleId, com.example.chat.ui.calls.BundleApplyTarget.CALLS)
                        check(ServiceLocator.apiBackend.authSnapshot() === screenAccountScope)
                        store.resetPresentationDefaults()
                    },
                )
            }
                    } // Branch-local predictive presentation.
        }
        SettingsDestination.Permissions -> com.example.chat.ui.settings.permissions.SystemPermissionsScreen(
            onBack = onBack,
            triggerTestNotification = {
                // Dart _sendTestNotification: title/body verbatim, color = context.colors.primary (accent),
                // icon notifications_active_rounded (closest EventNotificationIcon is notifications).
                ServiceLocator.notifications.triggerEventNotification(
                    title = "Chaty test notification", body = "This is a sample notification from Chaty.",
                    icon = com.example.chat.data.realtime.EventNotificationIcon.notifications,
                    colorArgb = themeConfig.accentColor,
                )
            },
            canUseBiometrics = { ServiceLocator.localLockService.canUseBiometrics() },
            authenticateBiometric = { reason -> ServiceLocator.localLockService.authenticateBiometric(reason) },
        )
        // Storage quality controls are backed by the shared media-upload preferences.
        SettingsDestination.StorageMedia -> {
            var cacheLimitMb by remember { mutableStateOf(com.example.chat.data.local.MediaCacheSettings.limitMb(context)) }
            var cacheUsedBytes by remember { mutableStateOf(0L) }
            val storageScope = androidx.compose.runtime.rememberCoroutineScope()
            androidx.compose.runtime.LaunchedEffect(Unit) {
                cacheUsedBytes = withContext(Dispatchers.IO) { runCatching { ServiceLocator.mediaCache.totalBytes() }.getOrDefault(0L) }
            }
            StorageMediaScreen(
                preferences = prefs,
                onBack = onBack,
                onClearCache = {
                    // Await IO so the screen reports the actual result once, not at launch.
                    // Previous callback launched storageScope and returned before deletion.
                    val remaining = withContext(Dispatchers.IO) {
                        check(ServiceLocator.apiBackend.authSnapshot() === screenAccountScope) { "Account changed." }
                        val cache = ServiceLocator.mediaCache
                        val cacheSession = checkNotNull(cache.session()) { "Media cache session is unavailable." }
                        check(ServiceLocator.apiBackend.authSnapshot() === screenAccountScope) { "Account changed." }
                        cache.clearCurrentAccount(expectedSession = cacheSession)
                        check(ServiceLocator.apiBackend.authSnapshot() === screenAccountScope) { "Account changed." }
                        cache.totalBytes()
                    }
                    check(ServiceLocator.apiBackend.authSnapshot() === screenAccountScope) { "Account changed." }
                    cacheUsedBytes = remaining
                    // // ST1-22: delete off the main thread.
                    // storageScope.launch {
                    // withContext(Dispatchers.IO) { ServiceLocator.mediaCache.clearCurrentAccount() }
                    // cacheUsedBytes = withContext(Dispatchers.IO) { runCatching { ServiceLocator.mediaCache.totalBytes() }.getOrDefault(0L) }
                    // toast("Local media cache cleared. Server copies are untouched.")
                    // }
                },
                cacheLimitMb = cacheLimitMb,
                cacheUsedBytes = cacheUsedBytes,
                onCacheLimitChange = { mb ->
                    com.example.chat.data.local.MediaCacheSettings.setLimitMb(context, mb)
                    cacheLimitMb = com.example.chat.data.local.MediaCacheSettings.limitMb(context)
                    storageScope.launch {
                        withContext(Dispatchers.IO) { ServiceLocator.mediaCache.trimToLimit() }
                        cacheUsedBytes = withContext(Dispatchers.IO) { runCatching { ServiceLocator.mediaCache.totalBytes() }.getOrDefault(0L) }
                    }
                },
            )
        }
        SettingsDestination.ThemeEngine -> {
            // Dart file_picker/image_picker seams -> Activity Result launchers.
            var jsonWaiter by remember { mutableStateOf<kotlinx.coroutines.CompletableDeferred<String?>?>(null) }
            var imageWaiter by remember { mutableStateOf<kotlinx.coroutines.CompletableDeferred<java.io.File?>?>(null) }
            val jsonLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
            ) { uri ->
                val text = try {
                    uri?.let { context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() } }
                } catch (_: Exception) { null }
                jsonWaiter?.complete(text); jsonWaiter = null
            }
            val imageLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.GetContent(),
            ) { uri ->
                val file = try {
                    uri?.let {
                        val out = java.io.File(context.cacheDir, "theme_image_${System.currentTimeMillis()}")
                        context.contentResolver.openInputStream(it)?.use { input -> out.outputStream().use { o -> input.copyTo(o) } }
                        out
                    }
                } catch (_: Exception) { null }
                imageWaiter?.complete(file); imageWaiter = null
            }
            com.example.chat.ui.settings.theme.ThemeEditorScreen(
                themeController = theme,
                preferences = prefs,
                templateController = ServiceLocator.templateController,
                appearance = ServiceLocator.appearanceVariantController,
                exportDirectory = context.getExternalFilesDir(null) ?: context.filesDir,
                pickJsonText = {
                    val d = kotlinx.coroutines.CompletableDeferred<String?>()
                    jsonWaiter = d
                    jsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    d.await()
                },
                pickImageFile = {
                    val d = kotlinx.coroutines.CompletableDeferred<java.io.File?>()
                    imageWaiter = d
                    imageLauncher.launch("image/*")
                    d.await()
                },
                onBack = onBack,
            )
        }
        SettingsDestination.TemplateStudio -> {
            com.example.chat.ui.kit.ChatyPredictiveBackSurface(resetKey = screenAccountScope to destination) {
            var component by remember { mutableStateOf<com.example.chat.core.templates.TemplateComponentType?>(null) }
            // Previous registration retained inactive: BackHandler(enabled = component != null) { component = null }
            com.example.chat.ui.kit.ChatyPredictiveBackHandler(enabled = component != null) { component = null }
            val c = component
            if (c == null) {
                com.example.chat.ui.settings.templates.TemplatesSettingsScreen(
                    templateController = ServiceLocator.templateController,
                    preferences = prefs,
                    appearance = ServiceLocator.appearanceVariantController,
                    palette = theme.globalTheme,
                    templateRuntime = ServiceLocator.templateRuntime,
                    onBack = onBack,
                    onOpenComponent = { component = it },
                    onNotify = toast,
                )
            } else {
                com.example.chat.ui.settings.templates.ComponentOverrideScreen(
                    component = c,
                    templateController = ServiceLocator.templateController,
                    onBack = { component = null },
                    runtime = ServiceLocator.templateRuntime,
                    onMessage = toast,
                )
            }
                    } // Branch-local predictive presentation.
        }
        SettingsDestination.WasteCleaning -> com.example.chat.ui.settings.gb.GbStandaloneSheet(onDismiss = onBack) {
            com.example.chat.ui.settings.gb.GbWasteCleaningSheetContent(onDismissSheet = onBack, toast = toast)
        }
        // Dynamic Island: the full island settings UI.
        SettingsDestination.DynamicIsland -> {
            // Switching the island off here also turns off the in-app pill that an older setting could leave on.
            val islandOn by com.example.chat.island.core.IslandSettings.enabled.collectAsState()
            androidx.compose.runtime.LaunchedEffect(islandOn) {
                com.example.chat.island.core.IslandSettings.init(context.applicationContext)
                if (!com.example.chat.island.core.IslandSettings.enabled.value && prefs.gbBool("dynamic_island_notifications"))
                    prefs.updateGbFeature("dynamic_island_notifications", false, "Dynamic Island")
            }
            com.example.chat.island.ui.DynamicIslandHostScreen(onBack = onBack)
        }
        SettingsDestination.About -> com.example.chat.ui.settings.about.AboutScreen(onBack = onBack)
        SettingsDestination.PrivacyPolicy -> com.example.chat.ui.settings.about.PrivacyPolicyScreen(onBack = onBack)
        SettingsDestination.Developer -> {
            // Turning the mode off, or arriving by an old route while it is off, leaves this page.
            if (com.example.chat.ui.settings.developer.DeveloperMode.enabled)
                com.example.chat.ui.settings.developer.DeveloperOptionsScreen(preferences = prefs, onBack = onBack)
            else androidx.compose.runtime.LaunchedEffect(Unit) { onBack() }
        }
        else -> return false
    }
    return true
}

// Superseded call-settings source retained inactive:
//                     templates = com.example.chat.ui.calls.CallScreenTemplate.all.map { CallTemplateOption(it.wireName, it.displayName) },
//                     onIncomingTemplate = { t -> run { store.setIncomingCallTemplate(t) } },
//                     onOngoingTemplate = { t -> run { store.setOutgoingCallTemplate(t) } },

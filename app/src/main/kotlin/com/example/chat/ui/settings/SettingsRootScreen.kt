package com.example.chat.ui.settings

import com.example.chat.ui.navigation.ReferenceLayoutMetrics as ProfileMetrics

import com.example.chat.ReleaseFeatures

import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.example.chat.ui.effects.iosItemEntrance
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import com.example.chat.ui.kit.ChatyConfirmationDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.chat.ui.settings.state.collectSettingsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.core.theme.ThemeController
import com.example.chat.domain.models.UserProfile
import com.example.chat.ui.kit.ChatyBackButton
import com.example.chat.ui.kit.ChatySpacing
import com.example.chat.ui.theme.ChatyAsyncImage
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/** Route keys for the root rows; AppRoot maps each to a destination. */
enum class SettingsDestination {
    LinkedDevices, Privacy, Security, ThemeEngine, TemplateStudio, HomeScreen,
    Conversation, Effects, Universal, HomeShortcuts, Notifications, Automation,
    Calls, StorageMedia, Permissions, BackupRestore, WasteCleaning, About, DynamicIsland,
    PrivacyPolicy, ShareChaty, ToastNotifications,
    EditProfile, SearchSettings, QrCode, NetworkUsage, DataUsage,
    HomeViewOptions, HomeScratchpad, HomeSavedViews, HomeRecentViews,
    HomeKeyboardShortcuts, HomeAppearanceCheck, HomeCatchUpGuide,
    HomeNewGroup, HomeCameraEffects, HomeQrScan, HomeAccountSettings, HomeToggleBrightness,
}

/** Dart ProfileMediaSource. */
enum class ProfileMediaSource { camera, gallery }

/** SET-R3-021: 84dp avatar * 0.46 */
private const val AvatarInitialsTextSizeSp = 38.64f

/** SET-R1-026: semantic tint key instead of a composable lambda, so RootRow stays a stable data class. */
private enum class RootDialog { None, About, Policy }
private enum class RootPick { None, Avatar, Banner }

private enum class RootTint { foregroundSecondary, info, success, accent, warning, primary }

private data class RootRow(val dest: SettingsDestination, val icon: ImageVector, val tint: RootTint, val title: String, val subtitle: String)
private data class RootGroup(val title: String, val rows: List<RootRow>)

/** Rows whose screens need backend support that is not shipped yet (see ReleaseFeatures). */
private val deferredDestinations: Set<SettingsDestination> = buildSet {
    // Linked Devices: device list needs a device-link API. (QR stays reachable from Profile.)
    if (!ReleaseFeatures.LINKED_DEVICES) add(SettingsDestination.LinkedDevices)
    // Message Automation & Scheduler: needs server-side scheduled sends / auto-reply.
    if (!ReleaseFeatures.MESSAGE_AUTOMATION) add(SettingsDestination.Automation)
}

/** Same 6 groups, order, icons, colors and copy as settings_root_screen.dart (L507-720),
 *  minus the deferred rows; empty groups are dropped. */
private val rootGroups: List<RootGroup> by lazy(LazyThreadSafetyMode.PUBLICATION) { allRootGroups
    .map { g -> g.copy(rows = g.rows.filterNot { it.dest in deferredDestinations }) }
    .filter { it.rows.isNotEmpty() } }

/** Moved Home actions. Only the live Home owner can advertise a working receiver.
 * Account/brightness preserve the exact existing Home shortcuts, not replacement routes. */
private val homeToolRows: List<RootRow> = listOf(
    RootRow(SettingsDestination.HomeViewOptions, Icons.Outlined.Home, RootTint.primary, "Home view options", "Filter, grouping and order for this Home session"),
    RootRow(SettingsDestination.HomeScratchpad, Icons.Outlined.Edit, RootTint.primary, "Temporary scratchpad", "Temporary text, not saved, synced or sent"),
    RootRow(SettingsDestination.HomeSavedViews, Icons.Outlined.Home, RootTint.primary, "Saved Home views", "Named views for this account's Home session"),
    RootRow(SettingsDestination.HomeRecentViews, Icons.Outlined.Home, RootTint.primary, "Recent Home views", "Restore a view from this Home session"),
    RootRow(SettingsDestination.HomeKeyboardShortcuts, Icons.Outlined.Info, RootTint.primary, "Keyboard shortcuts", "Show the existing Home shortcut guide"),
    RootRow(SettingsDestination.HomeAppearanceCheck, Icons.Outlined.Palette, RootTint.primary, "Check Home appearance", "Open the existing Home appearance check"),
    RootRow(SettingsDestination.HomeCatchUpGuide, Icons.Outlined.Info, RootTint.primary, "How to catch up", "Show the Home catch-up guide"),
    RootRow(SettingsDestination.HomeNewGroup, Icons.Outlined.ChatBubbleOutline, RootTint.primary, "New Group", "Choose people for a new group"),
    RootRow(SettingsDestination.HomeCameraEffects, Icons.Outlined.Wallpaper, RootTint.primary, "Camera Effects", "Open the existing camera effects"),
    RootRow(SettingsDestination.HomeQrScan, Icons.Outlined.Widgets, RootTint.primary, "QR / Scan", "Open the existing QR action"),
    RootRow(SettingsDestination.HomeAccountSettings, Icons.Outlined.Edit, RootTint.primary, "Account settings", "Open the same Profile screen as the Home shortcut"),
    RootRow(SettingsDestination.HomeToggleBrightness, Icons.Outlined.ColorLens, RootTint.primary, "Toggle light / dark", "Switch the current theme brightness"),
)

private val allRootGroups: List<RootGroup> = listOf(
    RootGroup("Devices", listOf(
        RootRow(SettingsDestination.LinkedDevices, Icons.Rounded.Devices, RootTint.foregroundSecondary, "Linked Devices", "Use Chaty on web and desktop, view active sessions"),
    )),
    RootGroup("Privacy and security", listOf(
        RootRow(SettingsDestination.Privacy, Icons.Rounded.Security, RootTint.info, "Privacy Center", "Last seen, online presence, anti-delete, read receipts & stealth"),
        RootRow(SettingsDestination.Security, Icons.Outlined.Lock, RootTint.success, "Security & App Lock", "Biometric, PIN, Pattern protection & session security"),
    )),
    RootGroup("Look and feel", listOf(
        RootRow(SettingsDestination.ThemeEngine, Icons.Outlined.ColorLens, RootTint.accent, "Theme & Color Engine", "13+ dark & light theme presets, token editor & palette"),
        RootRow(SettingsDestination.TemplateStudio, Icons.Rounded.DashboardCustomize, RootTint.info, "Global Template Studio", "App-wide templates and independent component styles"),
        RootRow(SettingsDestination.HomeScreen, Icons.Outlined.Home, RootTint.accent, "Home Screen", "Header, chat rows, floating button & status"),
        RootRow(SettingsDestination.Conversation, Icons.Outlined.ChatBubbleOutline, RootTint.success, "Conversation Customization", "Bubbles, ticks, contact sidebar & message appearance"),
        RootRow(SettingsDestination.Effects, Icons.Outlined.TouchApp, RootTint.warning, "Navigation & Touch Effects", "Interactive click particles (Stars/Hearts/Bubbles), Sound FX"),
        RootRow(SettingsDestination.Universal, Icons.Outlined.Palette, RootTint.accent, "Universal", "Colors, icons and fonts, language & other"),
        RootRow(SettingsDestination.HomeShortcuts, Icons.Outlined.Widgets, RootTint.accent, "Home shortcuts", "Configure in-app home layout and shortcuts"),
    )),
    RootGroup("Messages and calls", listOf(
        RootRow(SettingsDestination.Notifications, Icons.Outlined.NotificationsNone, RootTint.warning, "Notifications & Alerts", "Heads-up popups, notification sounds, LED & vibration"),
        RootRow(SettingsDestination.Automation, Icons.Outlined.SmartToy, RootTint.info, "Message Automation & Scheduler", "Auto-reply rules, auto-responder bot & message scheduler"),
        RootRow(SettingsDestination.Calls, Icons.Outlined.Call, RootTint.warning, "Call Settings", "Call privacy, incoming call controls & call appearance"),
        RootRow(SettingsDestination.DynamicIsland, Icons.Outlined.Widgets, RootTint.info, "Dynamic Island", "Floating island for notifications, music, calls, timers & more"),
    )),
    RootGroup("Storage and system", listOf(
        RootRow(SettingsDestination.NetworkUsage, Icons.Rounded.Wifi, RootTint.info, "Network", "Connection status, transport and link speed estimates"),
        RootRow(SettingsDestination.DataUsage, Icons.Rounded.Storage, RootTint.info, "Data Usage", "Upload/download totals, per-type usage and transfer history"),
        RootRow(SettingsDestination.StorageMedia, Icons.Rounded.Storage, RootTint.accent, "Storage & Media", "Auto-download quality, media limits & cache retention"),
        RootRow(SettingsDestination.Permissions, Icons.Outlined.AdminPanelSettings, RootTint.primary, "System Permissions & Hardware", "Camera, microphone, storage, battery & OS access"),
        RootRow(SettingsDestination.BackupRestore, Icons.Outlined.Backup, RootTint.info, "Backup and restore", "Export and restore Chaty settings safely"),
        RootRow(SettingsDestination.WasteCleaning, Icons.Outlined.CleaningServices, RootTint.foregroundSecondary, "Waste cleaning", "Remove expired generated image cache files"),
    )),
    RootGroup("About", listOf(
        RootRow(SettingsDestination.About, Icons.Outlined.Info, RootTint.foregroundSecondary, "About Chaty", "App version, build information and licenses"),
        RootRow(SettingsDestination.PrivacyPolicy, Icons.Outlined.Shield, RootTint.foregroundSecondary, "Privacy Policy", "Learn how service requests, messages and local data are handled"),
        RootRow(SettingsDestination.ShareChaty, Icons.Rounded.Share, RootTint.foregroundSecondary, "Share Chaty", "Invite friends and family to join Chaty"),
    )),
)

/**
 * Port of lib/features/settings/settings_root_screen.dart. About and Privacy Policy are in-screen dialogs
 * (About -> [SettingsDestination.About] and PrivacyPolicy keys are handled here, never forwarded). Avatar and
 * banner changes: [onPickAvatar]/[onPickBanner] must do ProfileMediaService.upload* + dataStore.updateUser and
 * throw on failure (a message containing "cancelled" is swallowed, like Dart). Logout: [onLogout]
 * (confirmChatyLogout). Uncompiled; no pixel check.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRootScreen(
    preferences: ChatyPreferencesController,
    themeController: ThemeController,
    user: UserProfile,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onNavigate: (SettingsDestination) -> Unit,
    onPickAvatar: suspend (ProfileMediaSource) -> Unit,
    onPickBanner: suspend (ProfileMediaSource) -> Unit,
    onLogout: () -> Unit,
    // Empty by default: never show moved actions without an installed Home receiver.
    availableHomeTools: Set<SettingsDestination> = emptySet(),
) {
    // Superseded broad preference invalidation: rememberPreferencesVersion(preferences)
    val colors = LocalAppColors.current
    val suppressDuplicateTitle = !canGoBack && com.example.chat.ui.navigation.LocalDestinationTitlePresentation.current ==
        com.example.chat.core.templates.ChatyNavigationDestinationIds.settings
    // SET-R5-027: listener lifetime follows STARTED and only theme changes recompose.
    val themeScope = rememberCoroutineScope()
    val themeFlow = remember(themeController, themeScope) {
        com.example.chat.ui.settings.state.settingsSnapshotFlow(
            themeScope, { themeController.globalTheme },
            themeController::addListener, themeController::removeListener,
        )
    }
    val theme by themeFlow.collectSettingsState()
    // Previous unobserved read: val theme = themeController.globalTheme
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var dialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(RootDialog.None) } // survives rotation (state-holder step)
    var pickTarget by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(RootPick.None) }
    // CS4-50: the Calls row advertises the current call audience as its subtitle.
    // Derived at render; the static allRootGroups/rootGroups lists are unchanged.
    // SET-R3-010 / SET-R5-027: observe only the two preferences this root renders.
    val rootPreferencesFlow = remember(preferences, scope) {
        com.example.chat.ui.settings.state.settingsSnapshotFlow(
            scope, { preferences.privacy.whoCanCallMe to preferences.home.myNameOverride },
            preferences::addListener, preferences::removeListener,
        )
    }
    val rootPreferences by rootPreferencesFlow.collectSettingsState()
    // Previous broad controller read: val callAudience = preferences.privacy.whoCanCallMe
    val callAudience = rootPreferences.first
    // Existing groups and moved Home tools share the same row renderer and theme tokens.
    val renderedRootGroups = remember(callAudience, availableHomeTools) {
        val movedRows = homeToolRows.filter { it.dest in availableHomeTools }
        val groups = if (movedRows.isEmpty()) rootGroups else rootGroups.toMutableList().apply {
            add(indexOfFirst { it.title == "Messages and calls" }.coerceAtLeast(0), RootGroup("Home tools", movedRows))
        }
        // Previous source: rootGroups.map { group -> ... }
        groups.map { group ->
            RootGroup(group.title, group.rows.map { row ->
                if (row.dest == SettingsDestination.Calls) row.copy(subtitle = "Who can call you: $callAudience") else row
            })
        }
    }
    // Previous direct read: val override = preferences.home.myNameOverride.trim()
    val override = rootPreferences.second.trim()
    val effectiveOverride = override
    val rawName = user.displayName.trim()
    val displayName = when {
        effectiveOverride.isNotEmpty() -> effectiveOverride
        rawName.isNotEmpty() -> rawName
        user.username.isNotEmpty() -> user.username
        else -> "User"
    }
    val handle = if (user.username.isNotEmpty()) "@${user.username}" else ""
    val accent = Color(theme.accentColor)

    fun toast(msg: String) { scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(msg) } }
    var uploading by remember { mutableStateOf(false) }   // SET-R1-019: in-flight guard
    fun runPick(avatar: Boolean, source: ProfileMediaSource) {
        if (uploading) return
        uploading = true
        scope.launch {
            try {
                if (avatar) onPickAvatar(source) else onPickBanner(source)
                toast(if (avatar) "Profile photo updated." else "Banner updated.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                // SET-R1-005: typed cancellation check first (rethrow), string match below kept as fallback for picker "cancelled" errors
                throw e
            } catch (e: Exception) {
                if (e.toString().contains("cancelled")) return@launch
                // SET-R1-014: canned copy, no raw exception text in the UI
                android.util.Log.w("SettingsRoot", "profile media update failed", e)
                toast(if (avatar) "Could not update profile photo. Try again." else "Could not update banner. Try again.")
            } finally {
                uploading = false
            }
        }
    }
    fun open(d: SettingsDestination) {
        when (d) {
            SettingsDestination.About -> dialog = RootDialog.About
            SettingsDestination.PrivacyPolicy -> dialog = RootDialog.Policy
            SettingsDestination.ShareChaty -> ChatyShareService.shareApp(context) { toast(it) }
            else -> onNavigate(d)
        }
    }

    Box(Modifier.fillMaxSize().semantics { paneTitle = "Settings" }.background(
        com.example.chat.ui.navigation.LocalReferenceContentSurface.current ?: colors.background,
    )) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().then(if (suppressDuplicateTitle) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))).height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canGoBack) Box(Modifier.padding(ChatySpacing.sm)) { ChatyBackButton(onPressed = onBack) } else Spacer(Modifier.width(ChatySpacing.base))
                if (suppressDuplicateTitle) Spacer(Modifier.weight(1f))
                else Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_root_settings), Modifier.weight(1f).semantics { heading() }, color = colors.foreground, fontWeight = FontWeight.Bold, fontSize = 20.sp) // was: "Settings"
                IconButton(onClick = { onNavigate(SettingsDestination.EditProfile) }) { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.edit, semanticLabel = "Edit profile", modifier = Modifier.size(24.dp), color = colors.foreground) }
                IconButton(onClick = { onNavigate(SettingsDestination.SearchSettings) }) { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.search, semanticLabel = "Search settings", modifier = Modifier.size(24.dp), color = colors.foreground) }
                IconButton(onClick = { onNavigate(SettingsDestination.QrCode) }) {
//Icon(Icons.Rounded.QrCode2, "QR code", Modifier.size(25.dp), tint = colors.foreground)
                com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.qrCode, Icons.Rounded.QrCode2, "QR code", Modifier.size(25.dp), tint = colors.foreground) }
            }
            // R2/R3: grouped lists capped at 720dp centered on larger
            // windows (approved responsive plan 8 Nov 2026).
            // Width cap must constrain fillMaxWidth rather than inherit its exact width.
            // Column(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally).verticalScroll(androidx.compose.runtime.saveable.rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) })) {
            // SET-LAZY-ROOT: LazyColumn root; each rounded group surface stays whole inside single items.
            val rootListState = androidx.compose.foundation.lazy.rememberLazyListState()
            androidx.compose.foundation.lazy.LazyColumn(
                state = rootListState,
                modifier = Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
            ) {
                item {
                    SettingsProfileHeader(
                        user = user,
                        displayName = displayName,
                        handle = handle,
                        accent = accent,
                        onEditProfile = { onNavigate(SettingsDestination.EditProfile) },
                        onPickTarget = { pickTarget = it },
                    )
                }
                item { HorizontalDivider(thickness = 1.dp, color = colors.divider) }
                item { Spacer(Modifier.height(ChatySpacing.sm)) }
                item {
                Column(
                    Modifier.fillMaxWidth()
                        .background(colors.surfaceSecondary, RoundedCornerShape(topStart = com.example.chat.ui.kit.ChatyRadius.containerDp.dp, topEnd = com.example.chat.ui.kit.ChatyRadius.containerDp.dp))
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(topStart = com.example.chat.ui.kit.ChatyRadius.containerDp.dp, topEnd = com.example.chat.ui.kit.ChatyRadius.containerDp.dp))
                        .navigationBarsPadding().padding(top = ChatySpacing.md, bottom = ChatySpacing.base),
                ) {
                    var settingsRowOrdinal = -1
                    renderedRootGroups.forEach { group ->
                        Column(Modifier.fillMaxWidth().padding(start = ChatySpacing.md, top = ChatySpacing.sm, end = ChatySpacing.md, bottom = ChatySpacing.sm)) {
                            Text(group.title, Modifier.padding(start = ChatySpacing.md, top = ChatySpacing.sm, end = ChatySpacing.md, bottom = ChatySpacing.sm).semantics { heading() }, color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Column(
                                Modifier.fillMaxWidth().background(colors.surface, com.example.chat.ui.kit.ChatyRadius.card)
                                    .border(1.dp, colors.borderSubtle, com.example.chat.ui.kit.ChatyRadius.card).clip(com.example.chat.ui.kit.ChatyRadius.card),
                            ) {
                                group.rows.forEachIndexed { i, row ->
                                    settingsRowOrdinal += 1
                                    // Row 9 (iOS-style content motion): staggered entrance per settings row.
// Previous implementation retained:                                     RootItemTile(row.icon, when (row.tint) {
                                    androidx.compose.runtime.key(group.title + ":" + row.dest) {
                                    Box(Modifier.iosItemEntrance(settingsRowOrdinal, group.title + ":" + row.dest)) {
                                    RootItemTile(row.icon, when (row.tint) {
                                        RootTint.foregroundSecondary -> colors.foregroundSecondary
                                        RootTint.info -> colors.info
                                        RootTint.success -> colors.success
                                        RootTint.accent -> colors.accent
                                        RootTint.warning -> colors.warning
                                        RootTint.primary -> colors.primary
                                    }, row.title, row.subtitle, when (row.dest) { // SET-R4-043: per-behavior trailing icon
                                        SettingsDestination.About -> Icons.Outlined.Info
                                        SettingsDestination.PrivacyPolicy -> androidx.compose.material.icons.Icons.Outlined.OpenInNew
                                        SettingsDestination.ShareChaty -> Icons.Rounded.Share
                                        else -> null
                                    }) { open(row.dest) }
                                    }
                                    }
                                    if (i < group.rows.lastIndex) HorizontalDivider(Modifier.padding(start = RootTileDividerInset, end = ChatySpacing.base), thickness = 1.dp, color = colors.divider)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(ChatySpacing.base))
                    OutlinedButton(
                        onClick = onLogout,
                        modifier = Modifier.padding(horizontal = ChatySpacing.lg).fillMaxWidth().height(48.dp).semantics { contentDescription = "Log out of Chaty. Asks for confirmation." },
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.2.dp, colors.error.copy(alpha = 0.8f)),
                    ) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.logout, semanticLabel = null, modifier = Modifier.size(20.dp), color = colors.error)
                        Spacer(Modifier.width(ChatySpacing.sm))
                        Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_log_out_of_chaty), color = colors.error, fontSize = 15.sp, fontWeight = FontWeight.Bold) // was: "Log Out of Chaty"
                    }
                }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (pickTarget != RootPick.None) {
        val avatar = pickTarget == RootPick.Avatar
        ModalBottomSheet(dragHandle = { com.example.chat.ui.kit.ChatySheetGrabber() }, tonalElevation = 0.dp, containerColor = com.example.chat.ui.theme.LocalAppColors.current.surfaceElevated, shape = com.example.chat.ui.kit.ChatyModalShape, onDismissRequest = { pickTarget = RootPick.None }) {
            Column(Modifier.padding(bottom = ChatySpacing.base)) {
                for ((icon, label, src) in listOf(
                    Triple(Icons.Rounded.PhotoCamera, "Take photo", ProfileMediaSource.camera),
                    Triple(Icons.Rounded.PhotoLibrary, "Choose from gallery", ProfileMediaSource.gallery),
                )) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) { pickTarget = RootPick.None; runPick(avatar, src) }.padding(horizontal = ChatySpacing.base, vertical = 14.dp), // SET-R4-032
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, tint = colors.foreground)
                        Spacer(Modifier.width(ChatySpacing.xxl))
                        Text(label, color = colors.foreground, fontSize = 16.sp)
                    }
                }
            }
        }
    }

    if (dialog == RootDialog.Policy) {
        AlertDialog(
            // SET-R2-048: About/Privacy open as full-screen pages (was a centered dialog; previous shape: ChatyModalShape)
            modifier = Modifier.fillMaxSize(),
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            shape = androidx.compose.ui.graphics.RectangleShape,
            onDismissRequest = { dialog = RootDialog.None },
            containerColor = colors.surfaceElevated,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {

//Icon(Icons.Outlined.Shield, null, tint = colors.accent)
                    com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.shield, Icons.Outlined.Shield, null, tint = colors.accent)
                    Spacer(Modifier.width(ChatySpacing.sm))
                    Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_root_privacy_policy), color = colors.foreground, fontSize = 18.sp) // was: "Privacy Policy"
                }
            },
            text = {
                Column(
                    // The confirmation dialog already scrolls its body. Nesting another
                    // verticalScroll under it is measured with infinite height and can crash.
                    // Previous: Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_root_your_privacy_is_our_priority), color = colors.foreground, fontWeight = FontWeight.Bold, fontSize = 14.sp) // was: "Your Privacy is Our Priority"
                    Spacer(Modifier.height(ChatySpacing.sm))
                    Text(
                        "Optional cross-app island:\nIf you turn this feature on and grant Android notification access, Chaty can read notification text and actions and media-session information to show the island and perform actions you choose. The optional accessibility host places a tappable island above other apps; its configuration does not retrieve screen content or inject gestures. Overlay access lets the island float over other apps. Turn the island off in Chaty or revoke special access in Android Settings. Battery settings are optional troubleshooting controls, not a promise of always-on delivery.\n\n" +
                        "\u2022 Message and call transport:\nStandard chat messages use HTTPS to reach the configured service. In this Kotlin release they are not end-to-end encrypted; the service can access their content. Calls and realtime features also exchange required signaling data with the service.\n\n" +
                            "\u2022 File transfer:\nLarge peer-to-peer transfers encrypt file chunks with AES-GCM and protect the invitation through the MLS path. This does not mean ordinary chat messages or standard cloud uploads are end-to-end encrypted.\n\n" +
                            "\u2022 Local App Lock:\nPIN, Pattern, Password, biometric, or device credential can restrict access to this device. App Lock does not encrypt content stored by the service.\n\n" +
                            "\u2022 Data and telemetry:\nChaty sends the service requests needed for authentication, messages, presence, calls, and uploads. This build does not make a verified zero-telemetry or linked-device-revocation guarantee. Clear Local Media Cache removes local cached copies only.",
                        color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 18.2.sp,
                    )
                }
            },
            confirmButton = {
                Button(onClick = { dialog = RootDialog.None }, colors = ButtonDefaults.buttonColors(containerColor = colors.accent)) {
                    Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_root_i_understand), color = com.example.chat.ui.kit.chatyReadableOn(colors.accent, colors.onAccent, colors.foreground), fontWeight = FontWeight.Bold) // was: "I Understand"
                }
            },
        )
    }
    if (dialog == RootDialog.About) {
        AlertDialog(
            // SET-R2-048: About/Privacy open as full-screen pages (was a centered dialog; previous shape: ChatyModalShape)
            modifier = Modifier.fillMaxSize(),
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            shape = androidx.compose.ui.graphics.RectangleShape,
            onDismissRequest = { dialog = RootDialog.None },
            containerColor = colors.surfaceElevated,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.info, semanticLabel = null, color = colors.accent)
                    Spacer(Modifier.width(ChatySpacing.sm))
                    Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_root_about_chaty), color = colors.foreground, fontSize = 18.sp) // was: "About Chaty"
                }
            },
            text = {
                Column(
                    // The confirmation dialog already scrolls its body. Nesting another
                    // verticalScroll under it is measured with infinite height and can crash.
                    // Previous: Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_root_chaty), color = colors.foreground, fontWeight = FontWeight.Bold) // was: "Chaty"
                    Spacer(Modifier.height(ChatySpacing.xs))
                    // SET-R1-016/028: one guarded lookup per dialog open, not per recomposition
                    val versionText = remember {
                        try {
                            val info = if (android.os.Build.VERSION.SDK_INT >= 33) context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
                            else @Suppress("DEPRECATION") context.packageManager.getPackageInfo(context.packageName, 0)
                            val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
                            "Version ${info.versionName ?: "Unknown"} · Build $code"
                        } catch (e: Exception) { "Version Unknown" }
                    }
                    // SET-R5-037: version/build can be copied for support.
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(versionText, color = colors.foregroundSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(ChatySpacing.md))
                    Text(
                        "Chaty is a messaging app with optional cross-app island features. Notification access lets the island show other apps' notifications and media controls. Overlay access, or the optional accessibility host, lets it appear above other apps. These are your choices, not requirements for ordinary messaging. Open the island permission settings to see access status and turn it off. Standard chats are not end-to-end encrypted in this version.\n\nPackage: ${context.packageName}",
                        color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 16.9.sp,
                    )
                }
            },
            confirmButton = {
                Button(onClick = { dialog = RootDialog.None }, colors = ButtonDefaults.buttonColors(containerColor = colors.accent)) {
                    Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_root_ok), color = com.example.chat.ui.kit.chatyReadableOn(colors.accent, colors.onAccent, colors.foreground), fontWeight = FontWeight.Bold) // was: "OK"
                }
            },
        )
    }
}

/** SET-PROFILE-HEADER: profile header extracted from SettingsRootScreen (banner, avatar, name, handle, about). */
@Composable
private fun SettingsProfileHeader(
    user: UserProfile,
    displayName: String,
    handle: String,
    accent: Color,
    onEditProfile: () -> Unit,
    onPickTarget: (RootPick) -> Unit,
) {
    val colors = LocalAppColors.current
    // The header is a separate composable after the CI extraction; density belongs here.
    val density = androidx.compose.ui.platform.LocalDensity.current
                Column(Modifier.padding(start = ChatySpacing.base, top = ChatySpacing.sm, end = ChatySpacing.base, bottom = ChatySpacing.base), horizontalAlignment = Alignment.CenterHorizontally) {
                    // val bannerWidthDp = (minOf(LocalConfiguration.current.screenWidthDp, 720) - 32).coerceAtLeast(0)
                    // SET-R1-007/R2-045: use the capped container width; cap height on wide windows
                    // val bannerHeight = (if (bannerWidthDp > 480) 180f else bannerWidthDp * 9f / 16f).dp
                    // Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    // SET-NARROW: measure the real container width so narrow panes and split-screen size the banner correctly.
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        val bannerWidth = maxWidth.coerceAtLeast(0.dp)
                        // Previous: if (bannerWidth > 480.dp) 180.dp else bannerWidth * 9f / 16f
                        val bannerHeight = com.example.chat.ui.profile.profileBannerHeight(bannerWidth)
                        Box(
                            Modifier.fillMaxWidth().height(bannerHeight)
                                .background(colors.surface, com.example.chat.ui.profile.profileBannerShape()) // SET-R3-041: one card radius (24dp)
                                .border(1.dp, colors.borderSubtle, com.example.chat.ui.profile.profileBannerShape())
                                .clip(com.example.chat.ui.profile.profileBannerShape()),
                        ) {
                            val banner = user.bannerUrl?.trim().orEmpty()
                            if (banner.isEmpty()) {
                                Box(
                                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(accent.copy(alpha = 0.30f), colors.surface, colors.background))),
                                    contentAlignment = Alignment.Center,
                                ) { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.wallpaper, semanticLabel = null, modifier = Modifier.size(34.dp), color = accent.copy(alpha = 0.65f)) }
                            } else {
                                // Previous relative server URL was incorrectly converted to a device file path:
                                // val model = if (banner.startsWith("http://") || banner.startsWith("https://") || banner.startsWith("content://")) banner else "file://" + banner.removePrefix("file://")
                                val model = banner
                                val fallback: @Composable () -> Unit = {
                                    Box(Modifier.fillMaxSize().background(colors.surfaceElevated), contentAlignment = Alignment.Center) {
                                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.wallpaper, semanticLabel = null, modifier = Modifier.size(30.dp), color = colors.foregroundSecondary)
                                    }
                                }
                                // SET-R1-033 / SET-R3-030: avoid decoding original banner pixels
                                // into a capped preview. Previous call omitted requestSize.
                                // val decodeSize = with(density) {
                                // coil.size.Size(bannerWidth.roundToPx().coerceAtLeast(1), bannerHeight.roundToPx().coerceAtLeast(1))
                                // }
                                // Previous banner renderer: ChatyAsyncImage with decodeSize/profileMediaBase.
                                com.example.chat.ui.profile.ProfileBannerMedia(model, "Account banner", Modifier.fillMaxSize(), placeholder = fallback, error = fallback)
                            }
                        }
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(10.dp).size(48.dp).clip(CircleShape)
                                .background(colors.surface.copy(alpha = 0.92f)).border(1.dp, colors.borderSubtle, CircleShape).clickable { onPickTarget(RootPick.Banner) }, // SET-R1-053: border keeps the button visible on busy banners
                            contentAlignment = Alignment.Center,
                        ) { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.wallpaper, semanticLabel = "Change account banner", modifier = Modifier.size(19.dp), color = colors.foreground) }
                        // Dart Positioned(bottom: -40): 4dp padding ring around an 84dp avatar.
                        Box(
                            Modifier.offset(y = ProfileMetrics.profileAvatarOverlapDp.dp).size(ProfileMetrics.profileAvatarOuterDp.dp)
                                .background(colors.background, CircleShape)
                                .border(1.dp, colors.borderSubtle, CircleShape)
                                .padding(ProfileMetrics.profileAvatarRingDp.dp).clip(CircleShape)
                                .semantics { contentDescription = "Change profile photo" }
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { onPickTarget(RootPick.Avatar) },
                            contentAlignment = Alignment.Center,
                        ) {
                            val fallback: @Composable () -> Unit = {
                                Box(Modifier.fillMaxSize().background(colors.surfaceElevated), contentAlignment = Alignment.Center) {
                                    Text(if (user.avatarInitials.isNotEmpty()) user.avatarInitials else "U", color = colors.foreground, fontSize = AvatarInitialsTextSizeSp.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            // SET-R1-033: decode the avatar at its 84dp display diameter.
                            val avatarPixels = with(density) { (ProfileMetrics.profileAvatarOuterDp - 2 * ProfileMetrics.profileAvatarRingDp).dp.roundToPx().coerceAtLeast(1) }
                            if (!user.avatarUrl.isNullOrEmpty()) ChatyAsyncImage(user.avatarUrl, "Change profile photo", Modifier.fillMaxSize(), error = fallback, requestSize = coil.size.Size(avatarPixels, avatarPixels),
                                profileMediaBase = com.example.chat.ServiceLocator.apiBackend.config.restApiBaseUrl.trimEnd('/').replace(Regex("/api/v[0-9]+$"), ""))
                            else fallback()
                        }
                    }
                    Spacer(Modifier.height((ProfileMetrics.profileAvatarOverlapDp + ProfileMetrics.profileHeaderFollowingGapDp).dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Edit profile") { onEditProfile() }.padding(horizontal = ChatySpacing.sm, vertical = ChatySpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(displayName, Modifier.weight(1f, fill = false), color = colors.foreground, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.35).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(ChatySpacing.xs))
                        // SET-R1-049: chevron-right matches the row's real destination (was KeyboardArrowDown)

//Icon(Icons.Rounded.ChevronRight, null, Modifier.size(21.dp), tint = colors.foregroundSecondary)
                        com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.chevronRight, Icons.Rounded.ChevronRight, null, Modifier.size(21.dp), tint = colors.foregroundSecondary)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(handle, color = colors.foregroundSecondary, fontSize = 13.sp)
                    if (user.about.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(user.about, Modifier.padding(horizontal = ChatySpacing.lg), color = colors.foregroundSecondary, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
}

/** Dart _SettingsItemTile: 44dp icon box, title 16/w700, subtitle 13 (height 1.25), chevron 20. */
@Composable
private fun RootItemTile(icon: ImageVector, tint: Color, title: String, subtitle: String, trailingIcon: ImageVector? = null, onTap: () -> Unit) {
    val colors = LocalAppColors.current
    // 14 Dec 2026: the real landing renders the kit's settings row. The 44 dp icon box, the
    // 12 dp horizontal padding, the merged TalkBack node, the 16/14 sp type and the mirrored
    // chevron all come from ChatySettingsRow now; the pack-aware glyph and the per-row trailing
    // icon are passed through unchanged. The old body is kept below, inactive.
    val trailingSlot: (@Composable () -> Unit)? = trailingIcon?.let { t ->
        { Icon(t, null, Modifier.size(20.dp), tint = colors.foregroundSecondary) }
    }
    ChatySettingsRow(
        title = title,
        subtitle = subtitle.takeIf { it.isNotEmpty() },
        leading = { Icon(icon, null, Modifier.size(24.dp), tint = tint) },
        showChevron = trailingIcon == null,
        trailing = trailingSlot,
        onClick = onTap,
    )
}

/** Previous body retained inactive. */
@Composable
private fun RootItemTilePreviousBody(icon: ImageVector, tint: Color, title: String, subtitle: String, trailingIcon: ImageVector? = null, onTap: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onTap).padding(horizontal = ChatySpacing.md, vertical = ChatySpacing.sm), // SET-R2-039
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = tint) }
        Spacer(Modifier.width(ChatySpacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 17.5.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) // SET-R1-058
            }
        }
        Spacer(Modifier.width(ChatySpacing.sm))
        if (trailingIcon != null) Icon(trailingIcon, null, Modifier.size(20.dp), tint = colors.foregroundSecondary)
        else com.example.chat.ui.icons.ChatyIcon(
            com.example.chat.ui.icons.ChatyIconId.chevronRight, semanticLabel = null,
            // SET-R3-038: mirror the chevron in RTL
            modifier = Modifier.size(20.dp).scale(scaleX = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f, scaleY = 1f),
            color = colors.foregroundSecondary,
        )
    }
}

/** SET-R4-046: divider inset derived from the tile metrics (12dp padding + 44dp icon box + 12dp gap). */
private val RootTileDividerInset = 12.dp + 44.dp + 12.dp

// Superseded source retained inactive:
//             Column(Modifier.weight(1f).fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally).verticalScroll(androidx.compose.runtime.saveable.rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) })) {

// Superseded call-settings source retained inactive:
//             Column(Modifier.weight(1f).fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally).verticalScroll(androidx.compose.runtime.saveable.rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) })) {
//                     rootGroups.forEach { group ->

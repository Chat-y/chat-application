package com.example.chat.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.chat.R
import com.example.chat.ReleaseFeatures
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.core.theme.ThemeController
import com.example.chat.domain.models.UserProfile
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.Perms
import com.example.chat.ui.effects.iosItemEntrance
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyBackButton
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbCustomSwitch
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.settings.developer.DeveloperMode
import com.example.chat.ui.settings.state.collectSettingsState
import com.example.chat.ui.settings.state.settingsSnapshotFlow
import com.example.chat.ui.theme.ChatyAsyncImage
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import com.example.chat.ui.theme.LocalThemeConfig
import com.example.chat.ui.theme.chatyAvatarToneOrNull
import kotlinx.coroutines.launch
import com.example.chat.ui.navigation.ReferenceLayoutMetrics as ProfileMetrics

/** Route keys for the settings pages; AppRoot maps each to a destination. */
enum class SettingsDestination {
    LinkedDevices, Account, Privacy, Security, ThemeEngine, TemplateStudio, HomeScreen,
    Conversation, Effects, Universal, Notifications, Automation,
    Calls, StorageMedia, Permissions, BackupRestore, WasteCleaning, About, DynamicIsland,
    PrivacyPolicy, ShareChaty, ToastNotifications,
    EditProfile, SearchSettings, QrCode, NetworkUsage, DataUsage, Developer,
}

enum class ProfileMediaSource { camera, gallery }

private enum class RootPick { None, Avatar, Banner }
private enum class RootTint { neutral, info, success, accent, warning, primary }

private data class RootRow(
    val dest: SettingsDestination, val icon: ChatyIconId, val tint: RootTint,
    val title: String, val subtitle: String,
)
private data class RootGroup(val title: String, val rows: List<RootRow>)

/** Rows whose screens need backend support that is not shipped yet (see ReleaseFeatures). */
private val deferredDestinations: Set<SettingsDestination> = buildSet {
    if (!ReleaseFeatures.LINKED_DEVICES) add(SettingsDestination.LinkedDevices)
    if (!ReleaseFeatures.MESSAGE_AUTOMATION) add(SettingsDestination.Automation)
}

private const val APPEARANCE_GROUP = "Appearance"

private val rootGroups: List<RootGroup> = listOf(
    RootGroup("Account", listOf(
        RootRow(SettingsDestination.Account, ChatyIconId.profile, RootTint.primary, "Account", "Your details, signing out and deleting your account"),
        RootRow(SettingsDestination.LinkedDevices, ChatyIconId.devices, RootTint.primary, "Linked devices", "Computers and tablets using this account"),
    )),
    RootGroup("Privacy and security", listOf(
        RootRow(SettingsDestination.Privacy, ChatyIconId.shield, RootTint.info, "Privacy", "Last seen, read receipts and blocked people"),
        RootRow(SettingsDestination.Security, ChatyIconId.lock, RootTint.success, "Security", "App lock and locked chats"),
        RootRow(SettingsDestination.Permissions, ChatyIconId.permissions, RootTint.info, "App permissions", "Camera, microphone, contacts and battery"),
    )),
    RootGroup("Notifications and calls", listOf(
        RootRow(SettingsDestination.Notifications, ChatyIconId.notifications, RootTint.warning, "Notifications", "Alerts, chat bubbles and what they show"),
        RootRow(SettingsDestination.Calls, ChatyIconId.phone, RootTint.warning, "Calls", "Who can call you, sound and call screen"),
        RootRow(SettingsDestination.DynamicIsland, ChatyIconId.widgets, RootTint.info, "Dynamic Island", "Live activity shown around the camera"),
    )),
    RootGroup("Chats", listOf(
        RootRow(SettingsDestination.Conversation, ChatyIconId.chats, RootTint.success, "Chat screen", "Bubbles, ticks, text size and message box"),
        RootRow(SettingsDestination.HomeScreen, ChatyIconId.home, RootTint.success, "Home screen", "Header, chat rows and floating button"),
        RootRow(SettingsDestination.Automation, ChatyIconId.robot, RootTint.success, "Automatic messages", "Auto replies and scheduled messages"),
    )),
    RootGroup(APPEARANCE_GROUP, listOf(
        RootRow(SettingsDestination.ThemeEngine, ChatyIconId.palette, RootTint.accent, "Theme", "Colours, corners and text scale"),
        RootRow(SettingsDestination.TemplateStudio, ChatyIconId.layout, RootTint.accent, "Layout templates", "Change how whole screens are arranged"),
    )),
    RootGroup("Personalization", listOf(
        RootRow(SettingsDestination.Universal, ChatyIconId.style, RootTint.accent, "Icons, fonts and emoji", "App icon, icon pack, language and media"),
        RootRow(SettingsDestination.Effects, ChatyIconId.touch, RootTint.accent, "Touch effects", "Tap particles and list animations"),
    )),
    RootGroup("Storage and network", listOf(
        RootRow(SettingsDestination.StorageMedia, ChatyIconId.storage, RootTint.info, "Storage and media", "Upload quality and saved media"),
        RootRow(SettingsDestination.DataUsage, ChatyIconId.download, RootTint.info, "Data usage", "How much you have sent and received"),
        RootRow(SettingsDestination.NetworkUsage, ChatyIconId.wifi, RootTint.info, "Network", "Connection status and speed"),
        RootRow(SettingsDestination.BackupRestore, ChatyIconId.backup, RootTint.info, "Backup and restore", "Save your settings or bring them back"),
        RootRow(SettingsDestination.WasteCleaning, ChatyIconId.clean, RootTint.info, "Clean up", "Remove old temporary image files"),
    )),
    RootGroup("About", listOf(
        RootRow(SettingsDestination.About, ChatyIconId.info, RootTint.neutral, "About Chaty", "Version and open-source licences"),
        RootRow(SettingsDestination.PrivacyPolicy, ChatyIconId.document, RootTint.neutral, "Privacy policy", "How your information is handled"),
        RootRow(SettingsDestination.ShareChaty, ChatyIconId.share, RootTint.neutral, "Share Chaty", "Send a friend the download link"),
    )),
).map { g -> g.copy(rows = g.rows.filterNot { it.dest in deferredDestinations }) }.filter { it.rows.isNotEmpty() }

private val developerGroup = RootGroup("Developer", listOf(
    RootRow(SettingsDestination.Developer, ChatyIconId.tune, RootTint.warning, "Developer options", "Advanced controls. You turned these on."),
))

/** The few preferences this page shows as current state. */
private data class RootState(val callAudience: String, val nameOverride: String, val appLock: Boolean)

/**
 * Settings landing page. Avatar and banner changes: [onPickAvatar]/[onPickBanner] upload and save, and
 * throw on failure (a message containing "cancelled" is swallowed). [onLogout] runs only after the
 * person confirms here.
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
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    DeveloperMode.load(context)
    val suppressDuplicateTitle = !canGoBack && com.example.chat.ui.navigation.LocalDestinationTitlePresentation.current ==
        com.example.chat.core.templates.ChatyNavigationDestinationIds.settings
    val scope = rememberCoroutineScope()
    val themeFlow = remember(themeController, scope) {
        settingsSnapshotFlow(
            scope, { themeController.globalTheme },
            themeController::addListener, themeController::removeListener,
        )
    }
    val theme by themeFlow.collectSettingsState()
    val rootStateFlow = remember(preferences, scope) {
        settingsSnapshotFlow(
            scope,
            { RootState(preferences.privacy.whoCanCallMe, preferences.home.myNameOverride, preferences.security.isAppLockEnabled) },
            preferences::addListener, preferences::removeListener,
        )
    }
    val state by rootStateFlow.collectSettingsState()
    val snackbar = remember { SnackbarHostState() }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var pickTarget by rememberSaveable { mutableStateOf(RootPick.None) }

    // System permissions change outside the app, so read them again each time this page comes back.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
    val notificationsBlocked = remember(resumes) { !NotificationManagerCompat.from(context).areNotificationsEnabled() }
    LaunchedEffect(Unit) { IslandSettings.init(context.applicationContext) }
    val islandSetUp by IslandSettings.onboarded.collectAsState()
    val islandSwitch by IslandSettings.enabled.collectAsState()
    val islandAllowed = remember(resumes) { Perms.coreOk(context) }

    val override = state.nameOverride.trim()
    val displayName = when {
        override.isNotEmpty() -> override
        user.displayName.isNotBlank() -> user.displayName.trim()
        user.username.isNotEmpty() -> user.username
        else -> "User"
    }
    val handle = if (user.username.isNotEmpty()) "@${user.username}" else ""
    val pageColor = com.example.chat.ui.navigation.LocalReferenceContentSurface.current ?: colors.background

    fun toast(msg: String) { scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(msg) } }
    var uploading by remember { mutableStateOf(false) }
    fun runPick(avatar: Boolean, source: ProfileMediaSource) {
        if (uploading) return
        uploading = true
        scope.launch {
            try {
                if (avatar) onPickAvatar(source) else onPickBanner(source)
                toast(if (avatar) "Profile photo updated." else "Cover updated.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.toString().contains("cancelled")) return@launch
                android.util.Log.w("SettingsRoot", "profile media update failed", e)
                toast(if (avatar) "Could not update your profile photo. Try again." else "Could not update your cover. Try again.")
            } finally {
                uploading = false
            }
        }
    }
    fun valueFor(dest: SettingsDestination): String? = when (dest) {
        SettingsDestination.Security -> if (state.appLock) "On" else "Off"
        SettingsDestination.Calls -> state.callAudience
        SettingsDestination.Notifications -> if (notificationsBlocked) "Blocked" else null
        SettingsDestination.DynamicIsland -> if (islandSetUp && islandSwitch && islandAllowed) "On" else "Off"
        SettingsDestination.ThemeEngine -> theme.name
        else -> null
    }

    Box(Modifier.fillMaxSize().semantics { paneTitle = "Settings" }.background(pageColor)) {
        Column(Modifier.fillMaxSize()) {
            // The Settings header now uses Home's own liquid search (owner, 2026-12-25): the search drop pulls out of
            // the joined cells into a field, and results show right here instead of on another page.
            var rootSearchOpen by rememberSaveable { mutableStateOf(false) }
            var rootSearchQuery by rememberSaveable { mutableStateOf("") }
            val rootSearchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            LaunchedEffect(rootSearchOpen) { if (rootSearchOpen) { androidx.compose.runtime.withFrameNanos { }; runCatching { rootSearchFocus.requestFocus() } } }
            androidx.activity.compose.BackHandler(rootSearchOpen) { rootSearchOpen = false; rootSearchQuery = "" }
            if (canGoBack) {
            Row(
                    Modifier.fillMaxWidth().then(if (suppressDuplicateTitle) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))).height(64.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canGoBack) Box(Modifier.padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) { ChatyBackButton(onPressed = onBack) } else Spacer(Modifier.width(20.dp))
                    if (suppressDuplicateTitle) Spacer(Modifier.weight(1f))
                    else Text(stringResource(R.string.settings_root_settings), Modifier.weight(1f).semantics { heading() }, color = colors.foreground, fontWeight = FontWeight.W800, fontSize = 26.sp, letterSpacing = (-0.5).sp)
                    // Same joined cells as Home's header (owner, 2026-12-25).
                    Row(Modifier.padding(end = 12.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                        .background(com.example.chat.ui.kit.chatyTileColor()).padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onNavigate(SettingsDestination.SearchSettings) }) { ChatyIcon(ChatyIconId.search, semanticLabel = "Search settings", color = colors.foreground) }
                        IconButton(onClick = { onNavigate(SettingsDestination.EditProfile) }) { ChatyIcon(ChatyIconId.edit, semanticLabel = "Edit profile", color = colors.foreground) }
                        IconButton(onClick = { onNavigate(SettingsDestination.QrCode) }) { ChatyIcon(ChatyIconId.qrCode, semanticLabel = "QR code", color = colors.foreground) }
                    }
                }
            } else {
                com.example.chat.ui.kit.LiquidSearchHeader(
                    open = rootSearchOpen,
                    onToggle = { if (rootSearchOpen) { rootSearchOpen = false; rootSearchQuery = "" } else rootSearchOpen = true },
                    query = rootSearchQuery, onQueryChange = { rootSearchQuery = it }, hint = "Search settings",
                    focusRequester = rootSearchFocus, cellCount = 2, height = 64.dp,
                    modifier = Modifier.then(if (suppressDuplicateTitle) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))).height(64.dp),
                    cells = {
                        IconButton(onClick = { onNavigate(SettingsDestination.EditProfile) }) { ChatyIcon(ChatyIconId.edit, semanticLabel = "Edit profile", color = colors.foreground) }
                        IconButton(onClick = { onNavigate(SettingsDestination.QrCode) }) { ChatyIcon(ChatyIconId.qrCode, semanticLabel = "QR code", color = colors.foreground) }
                    },
                    title = {
                        Text(stringResource(R.string.settings_root_settings), Modifier.padding(start = 8.dp).semantics { heading() }, color = colors.foreground,
                            fontWeight = FontWeight.W800, fontSize = 26.sp, letterSpacing = (-0.5).sp)
                    },
                )
            }
            if (rootSearchOpen && rootSearchQuery.isNotBlank()) {
                val q = rootSearchQuery.trim()
                val hits = remember(q, DeveloperMode.enabled) {
                    com.example.chat.ui.settings.registry.SettingsRegistry.searchable(DeveloperMode.enabled).filter { def ->
                        def.title.contains(q, true) || def.description.contains(q, true) || def.category.title.contains(q, true) ||
                            def.searchKeywords.any { it.contains(q, true) }
                    }.take(40)
                }
                LazyColumn(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = com.example.chat.ui.theme.LocalDockClearance.current + 16.dp)) {
                    if (hits.isEmpty()) item {
                        Text("No settings match \"$q\"", color = colors.foregroundSecondary, modifier = Modifier.padding(20.dp))
                    }
                    items(hits.size) { i ->
                        val def = hits[i]
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                                .background(com.example.chat.ui.kit.chatyTileColor())
                                .clickable {
                                    rootSearchOpen = false; rootSearchQuery = ""
                                    val dest = com.example.chat.ui.settings.registry.settingsDestinationForRoute(def.canonicalRoute)
                                    onNavigate(dest ?: SettingsDestination.SearchSettings)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(def.title, color = colors.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(def.category.title + (if (def.description.isNotBlank()) " · " + def.description else ""),
                                    color = colors.foregroundSecondary, fontSize = 12.5.sp, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            ChatyIcon(ChatyIconId.chevronRight, semanticLabel = null, color = colors.foregroundSecondary)
                        }
                    }
                }
                return@Column
            }
            val groups = if (DeveloperMode.enabled) rootGroups + developerGroup else rootGroups
            LazyColumn(
                state = rememberLazyListState(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = com.example.chat.ui.theme.LocalDockClearance.current),
                modifier = Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
            ) {
                item {
                    SettingsProfileHeader(
                        user = user,
                        displayName = displayName,
                        handle = handle,
                        accent = Color(theme.accentColor),
                        pageColor = pageColor,
                        onEditProfile = { onNavigate(SettingsDestination.EditProfile) },
                        onPickTarget = { pickTarget = it },
                    )
                }
                item {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
                        var ordinal = -1
                        groups.forEach { group ->
                            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 4.dp)) {
                                ConnectedGroupHeading(group.title)
                                ConnectedGroup {
                                    group.rows.forEach { row ->
                                        ordinal += 1
                                        key(row.dest) {
                                            Box(Modifier.iosItemEntrance(ordinal, group.title + ":" + row.dest)) {
                                                RootItemTile(row.icon, row.tint.color(), row.title, row.subtitle, valueFor(row.dest)) {
                                                    if (row.dest == SettingsDestination.ShareChaty) ChatyShareService.shareApp(context) { toast(it) }
                                                    else onNavigate(row.dest)
                                                }
                                            }
                                        }
                                    }
                                    if (group.title == APPEARANCE_GROUP) RootSwitchTile(
                                        if (theme.isDark) ChatyIconId.moon else ChatyIconId.sun, RootTint.accent.color(),
                                        "Dark theme", "Switch between light and dark", theme.isDark,
                                    ) { themeController.toggleBrightness() }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = { confirmLogout = true },
                            modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(min = 52.dp),
                            shape = LocalChatyForm.current.actionShape,
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.error.copy(alpha = 0.6f)),
                        ) {
                            ChatyIcon(ChatyIconId.logout, size = 20.dp, color = colors.error)
                            Spacer(Modifier.width(8.dp))
                            Text("Log out", color = colors.error, fontSize = 15.sp, fontWeight = FontWeight.W700)
                        }
                    }
                }
            }
        }
        com.example.chat.ui.kit.ChatyNoticeHost(snackbar)
    }

    if (pickTarget != RootPick.None) {
        val avatar = pickTarget == RootPick.Avatar
        // See the photo or cover first, then change it from there (owner, 2026-12-25).
        com.example.chat.ui.profile.ProfileImageViewer(
            url = if (avatar) user.avatarUrl else user.bannerUrl, cover = !avatar,
            onTakePhoto = { runPick(avatar, ProfileMediaSource.camera) },
            onGallery = { runPick(avatar, ProfileMediaSource.gallery) },
            onDismiss = { pickTarget = RootPick.None },
        )
    }
    if (false && pickTarget != RootPick.None) {
        val avatar = pickTarget == RootPick.Avatar
        ModalBottomSheet(dragHandle = { com.example.chat.ui.kit.ChatySheetGrabber() }, tonalElevation = 0.dp, containerColor = colors.surfaceElevated, shape = com.example.chat.ui.kit.ChatyModalShape, onDismissRequest = { pickTarget = RootPick.None }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                for ((icon, label, src) in listOf(
                    Triple(ChatyIconId.camera, "Take photo", ProfileMediaSource.camera),
                    Triple(ChatyIconId.gallery, "Choose from gallery", ProfileMediaSource.gallery),
                )) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .clickable(role = Role.Button) { pickTarget = RootPick.None; runPick(avatar, src) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChatyIcon(icon, color = colors.foreground)
                        Spacer(Modifier.width(20.dp))
                        Text(label, color = colors.foreground, fontSize = 16.sp)
                    }
                }
            }
        }
    }

    if (confirmLogout) ChatyConfirmationDialog(
        onDismissRequest = { confirmLogout = false },
        title = { Text(stringResource(R.string.accounts_logout_title)) },
        text = { Text(stringResource(R.string.accounts_logout_body)) },
        dismissButton = { ChatyTextButton(onClick = { confirmLogout = false }, label = stringResource(R.string.accounts_cancel)) },
        confirmButton = {
            ChatyTextButton(onClick = { confirmLogout = false; onLogout() }, label = stringResource(R.string.accounts_logout_confirm), color = colors.error)
        },
    )
}

@Composable
private fun RootTint.color(): Color {
    val colors = LocalAppColors.current
    return when (this) {
        RootTint.neutral -> colors.foregroundSecondary
        RootTint.info -> colors.info
        RootTint.success -> colors.success
        RootTint.accent -> colors.accent
        RootTint.warning -> colors.warning
        RootTint.primary -> colors.primary
    }
}

/** Cover with the portrait centred on its lower edge, then the name, handle and about line. */
@Composable
private fun SettingsProfileHeader(
    user: UserProfile,
    displayName: String,
    handle: String,
    accent: Color,
    pageColor: Color,
    onEditProfile: () -> Unit,
    onPickTarget: (RootPick) -> Unit,
) {
    val colors = LocalAppColors.current
    val form = LocalChatyForm.current
    val density = LocalDensity.current
    val tile = chatyTileColor()
    val initials = user.avatarInitials.ifEmpty { "U" }
    val avatarColor = com.example.chat.ui.chats.home.parseAvatarColorHex(user.avatarColorHex, accent)
    val portraitColor = chatyAvatarToneOrNull(avatarColor, initials, LocalThemeConfig.current.isDark)?.container ?: avatarColor
    // Without a photo the cover is a calm wash of the portrait's own colour, so the two read as one piece.
    val coverFill = portraitColor.copy(alpha = 0.38f).compositeOver(tile)
    val cover = user.bannerUrl?.trim().orEmpty()
    val outer = ProfileMetrics.profileAvatarOuterDp.dp
    val ring = ProfileMetrics.profileAvatarRingDp.dp
    val portrait = outer - ring * 2
    val overlap = ProfileMetrics.profileAvatarOverlapDp.dp

    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val coverHeight = com.example.chat.ui.profile.profileBannerHeight(maxWidth)
            // The box includes the overhang, so the lower part of the portrait is inside its touch area.
            Box(Modifier.fillMaxWidth().height(coverHeight + overlap)) {
                Box(Modifier.fillMaxWidth().height(coverHeight).clip(com.example.chat.ui.profile.profileBannerShape()).background(coverFill)) {
                    if (cover.isNotEmpty()) {
                        val blank: @Composable () -> Unit = { Box(Modifier.fillMaxSize().background(coverFill)) }
                        com.example.chat.ui.profile.ProfileBannerMedia(cover, "Your cover", Modifier.fillMaxSize(), placeholder = blank, error = blank)
                    }
                }
                Row(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).heightIn(min = 48.dp).widthIn(min = 48.dp)
                        .clip(form.wellShape(48.dp)).background(tile.copy(alpha = 0.92f))
                        .clickable(role = Role.Button, onClickLabel = "Change cover") { onPickTarget(RootPick.Banner) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatyIcon(ChatyIconId.wallpaper, size = 20.dp, color = colors.foreground, semanticLabel = if (cover.isEmpty()) null else "Change cover")
                    if (cover.isEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text("Add cover", color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.W600)
                    }
                }
                Box(
                    // The owner's portrait on the banner is always round, whatever the theme's form.
                    Modifier.align(Alignment.BottomCenter).size(outer).background(pageColor, androidx.compose.foundation.shape.CircleShape).padding(ring)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .semantics { contentDescription = "Change profile photo" }
                        .clickable(role = Role.Button) { onPickTarget(RootPick.Avatar) },
                    contentAlignment = Alignment.Center,
                ) {
                    val letters: @Composable () -> Unit = {
                        com.example.chat.ui.chats.home.HomeAvatar(initials = initials, color = avatarColor, size = portrait.value, shape = "circle")
                    }
                    val pixels = with(density) { portrait.roundToPx() }
                    if (!user.avatarUrl.isNullOrEmpty()) ChatyAsyncImage(
                        user.avatarUrl, null, Modifier.fillMaxSize(), error = letters, requestSize = coil.size.Size(pixels, pixels),
                        profileMediaBase = com.example.chat.ServiceLocator.apiBackend.config.restApiBaseUrl.trimEnd('/').replace(Regex("/api/v[0-9]+$"), ""),
                    ) else letters()
                }
            }
        }
        Spacer(Modifier.height(ProfileMetrics.profileHeaderFollowingGapDp.dp))
        Column(
            Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = "Edit profile") { onEditProfile() }
                .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(displayName, Modifier.weight(1f, fill = false), color = colors.foreground, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.W800, letterSpacing = (-0.4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(4.dp))
                RowChevron(colors.foregroundSecondary)
            }
            if (handle.isNotEmpty()) Text(handle, Modifier.padding(top = 2.dp), color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.W600, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (user.about.isNotEmpty()) Text(user.about, Modifier.padding(top = 4.dp), color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun RowChevron(color: Color) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    ChatyIcon(ChatyIconId.chevronRight, Modifier.scale(scaleX = if (rtl) -1f else 1f, scaleY = 1f), size = 18.dp, color = color)
}

@Composable
private fun RootTileBody(icon: ChatyIconId, tint: Color, title: String, subtitle: String, modifier: Modifier, trailing: @Composable () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(tint.copy(alpha = 0.15f), LocalChatyForm.current.wellShape(44.dp)), contentAlignment = Alignment.Center) {
            ChatyIcon(icon, size = 22.dp, color = tint)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.foreground, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.W600)
            Text(subtitle, Modifier.padding(top = 2.dp), color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun RootItemTile(icon: ChatyIconId, tint: Color, title: String, subtitle: String, value: String?, onTap: () -> Unit) {
    val colors = LocalAppColors.current
    RootTileBody(icon, tint, title, subtitle, Modifier.clickable(role = Role.Button, onClick = onTap)) {
        if (value != null) {
            Text(value, Modifier.widthIn(max = 104.dp), color = colors.foregroundSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(4.dp))
        }
        RowChevron(colors.foregroundSecondary)
    }
}

@Composable
private fun RootSwitchTile(icon: ChatyIconId, tint: Color, title: String, subtitle: String, value: Boolean, onChange: () -> Unit) {
    RootTileBody(icon, tint, title, subtitle, Modifier.toggleable(value = value, role = Role.Switch, onValueChange = { onChange() })) {
        Box(Modifier.clearAndSetSemantics { }) { GbCustomSwitch(value, { }, interactive = false) }
    }
}

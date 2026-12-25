package com.example.chat.ui.settings.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonAddAlt1
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.MenuOpen
import androidx.compose.material.icons.rounded.MoveDown
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.core.theme.AppNavigationMode
import com.example.chat.domain.models.HomePreferences
import com.example.chat.ui.kit.ChatyBackButton
import com.example.chat.ui.kit.rememberGbPickers
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalThemeConfig

/** Args for the GbLiveHeaderPreview slot (gb_design_system.dart GbLiveHeaderPreview). */
data class HeaderPreviewArgs(
    val displayName: String, val statusText: String, val setMyName: Boolean,
    val disableStatusUnderName: Boolean, val disableSearchBar: Boolean, val showSearchBar: Boolean,
    val showCameraIcon: Boolean, val showDesktopIcon: Boolean, val showIconAddAccount: Boolean,
    val searchPlacement: String, val separateChatsAndGroups: Boolean, val homeStyle: String,
    val tabBubbleStyle: String, val pagerTransition3d: String, val onThreeDotsClick: () -> Unit,
)

private fun homeUiStyleIcon(style: String): ImageVector = when (style) {
    "ONE UI" -> com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.mosaic)
    "WhatsApp UI Stock" -> Icons.Rounded.Chat
    "IOS STYLE" -> Icons.Rounded.PhoneIphone
    "BUBBLES TAB STYLE" -> Icons.Rounded.BubbleChart
    "BASIC TAB STYLE" -> Icons.Rounded.Dashboard
    "WhatsApp OLD UI" -> com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.layout)
    "Floating Rail" -> Icons.Rounded.ViewSidebar
    "3D Perspective Drawer" -> Icons.Rounded.ViewInAr
    "Modern Side Menu" -> Icons.Rounded.MenuOpen
    "Curved Radial Menu" -> Icons.Rounded.DonutLarge
    "Instagram Style" -> Icons.Rounded.CameraAlt
    "Telegram Style" -> Icons.Rounded.Send
    else -> Icons.Rounded.DashboardCustomize
}

/**
 * Port of HeaderSettingsScreen. UNCOMPILED (Compose).
 * Inputs the Dart screen reads from locators: [navigationMode]/[onSetNavigationMode] =
 * ThemeController.navigationMode/setNavigationMode; [currentUserDisplayName]/[currentUserUsername]/
 * [currentUserAbout] = ChatyDataStore.currentUser; [headerPreview] renders GbLiveHeaderPreview and
 * [showOverflowMenu] GbHeaderOverflowMenu (ported separately; not in this file).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeaderSettingsScreen(
    preferences: ChatyPreferencesController,
    navigationMode: AppNavigationMode,
    onSetNavigationMode: (AppNavigationMode) -> Unit,
    currentUserDisplayName: String?,
    currentUserUsername: String?,
    currentUserAbout: String?,
    headerPreview: @Composable (HeaderPreviewArgs) -> Unit,
    showOverflowMenu: (onSettings: () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val config = LocalThemeConfig.current
    val colors = LocalAppColors.current
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(preferences) {
        val l: () -> Unit = { version += 1 }
        preferences.addListener(l)
        onDispose { preferences.removeListener(l) }
    }
    @Suppress("UNUSED_VARIABLE") val v = version
    val home = preferences.home
    val pickers = rememberGbPickers()
    var showStyleSheet by remember { mutableStateOf(false) }
    var showTabStyleSheet by remember { mutableStateOf(false) }

    fun updateHome(p: HomePreferences, logTitle: String? = null) = preferences.updateHome(p, logTitle = logTitle)

    // Same identity rules as the real Home bar (setMyName is applied by the preview itself).
    val displayName = com.example.chat.ui.chats.home.homeIdentityName(
        true, home.myNameOverride, currentUserDisplayName ?: "", currentUserUsername ?: "",
    )
    val statusText = if (!currentUserAbout.isNullOrEmpty()) currentUserAbout else "Available"
    val effectiveSearchPlacement =
        if (home.disableSearchBar && home.searchPlacement.trim().lowercase() == "header action") "Below header" else home.searchPlacement
    val selectedStyle = HomeUiStyles.selectedHomeUiStyle(home.homeStyle, navigationMode)



    Column(Modifier.fillMaxSize().background(colors.background)) {
        com.example.chat.ui.kit.ChatyAppBar(title = "Header", onBack = onBack)
        // The settings panel is the live layout's content, not a second full Home screenshot.
        // MainNavigationShell owns bottom system insets and reserves its dock footprint.
        com.example.chat.ui.navigation.MainNavigationShell(
            modifier = Modifier.weight(1f), colors = com.example.chat.ui.core.theme.ChatyColors(config), navigationMode = navigationMode,
            template = com.example.chat.ServiceLocator.templateController.navigation,
            previewOnly = true,
            prefs = com.example.chat.ui.navigation.NavigationShellPrefs(
                homeStyle = home.homeStyle, separateChatsAndGroups = home.separateChatsAndGroups,
                pagerTransition3d = home.pagerTransition3d, animationsDisabled = true,
                hasCustomNavigationDestinations = com.example.chat.ServiceLocator.templateController.hasCustomNavigationDestinations,
                hideTasks = preferences.gbBool("nav_hide_tasks"),
                hideUpdates = preferences.gbBool("nav_hide_updates") || !com.example.chat.ReleaseFeatures.STATUS_UPDATES,
                bottomBarStyle = com.example.chat.ServiceLocator.appearanceVariantController.bottomBarStyle,
                oneUiRaisedCenterDock = com.example.chat.ui.navigation.HomePresetNormalizer.oneUiRaisedCenterDockEnabled(home.homeStyle),
                navigationStyleName = com.example.chat.ServiceLocator.appearanceVariantController.navigationStyle,
            ),
            screenContent = {
            Column(Modifier.fillMaxSize()) {
                val listStyle = com.example.chat.core.preferences.HomePresentationPolicy.listStyle(home.homeStyle)
                val headerStyle = com.example.chat.ui.chats.home.effectiveHomeHeaderStyle(
                    home.homeStyle.trim().lowercase(), listStyle,
                    com.example.chat.ui.chats.home.defaultHomeTemplates.headerStyle,
                )
                com.example.chat.ui.chats.home.StandardHomeAppBar(
                    theme = config, homePrefs = home, headerStyle = headerStyle, homeStyle = listStyle,
                    title = com.example.chat.ui.chats.home.compactBarTitle(
                        listStyle, headerStyle, null, home.setMyName, home.myNameOverride,
                        currentUserDisplayName.orEmpty(), currentUserUsername.orEmpty(), true,
                    ),
                    identity = com.example.chat.ui.chats.home.HomeIdentity(
                        displayName = currentUserDisplayName.orEmpty(), username = currentUserUsername.orEmpty(),
                        about = currentUserAbout.orEmpty(),
                    ),
                    isSearchOpen = false, forcedTypeIsSet = false,
                    nav = com.example.chat.ui.chats.home.ChatsHomeNav(),
                    onToggleSearch = {}, onToggleGhost = {}, onIdentityTap = {}, onIdentityLongPress = {},
                    onOpenOverflowMenu = { showOverflowMenu(onBack) }, onSnack = {},
                )
                // Use the shell's published tab data, as the real Home content does.
                com.example.chat.ui.navigation.LocalHomeHeaderTabs.current?.let { tabs ->
                    if (tabs.active) com.example.chat.ui.navigation.HomeHeaderTabsBar(
                        com.example.chat.ui.core.theme.ChatyColors(config), tabs.ids,
                        tabs.selectedIndex, tabs.heightDp, onSelect = {},
                    )
                }
                Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = 16.dp)) {
            ConnectedGroupHeading("Layout")
            ConnectedGroup {
                HeaderRow(ChatyIconId.layout, "Home style", selectedStyle) { showStyleSheet = true }
                HeaderRow(
                    ChatyIconId.style, "Tab style",
                    "${home.tabBubbleStyle.ifEmpty { "Capsule Pill" }}, ${home.pagerTransition3d.ifEmpty { "Default" }} movement",
                ) { showTabStyleSheet = true }
                HeaderSwitch(ChatyIconId.groups, "Separate chats and groups", "Adds a Groups tab", home.separateChatsAndGroups) { updateHome(preferences.home.copy(separateChatsAndGroups = it), "Separate Chats/Groups") }
                HeaderSwitch(ChatyIconId.tasks, "Show the Tasks tab", "In the bar at the bottom", !preferences.gbBool("nav_hide_tasks")) { preferences.updateGbFeatures(mapOf("nav_hide_tasks" to !it), logTitle = "Hide Tasks tab") }
                if (com.example.chat.ReleaseFeatures.STATUS_UPDATES) HeaderSwitch(ChatyIconId.updates, "Show the Updates tab", "In the bar at the bottom", !preferences.gbBool("nav_hide_updates")) { preferences.updateGbFeatures(mapOf("nav_hide_updates" to !it), logTitle = "Hide Updates tab") }
            }
            ConnectedGroupHeading("Title")
            ConnectedGroup {
                HeaderSwitch(ChatyIconId.badge, "Show my name", "Instead of the word Chaty", home.setMyName) { updateHome(preferences.home.copy(setMyName = it), "Set My Name") }
                HeaderSwitch(ChatyIconId.info, "Show my about line", "Under your name", !home.disableStatusUnderName) { updateHome(preferences.home.copy(disableStatusUnderName = !it), "Disable Status") }
                HeaderSwitch(ChatyIconId.lock, "Tap my name for locked chats", "You still have to unlock them", home.nameTapOpensLocked) { on -> updateHome(preferences.home.copy(nameTapOpensLocked = on), if (on) "Name Tap Opens Locked Chats" else "Name Tap Does Nothing") }
            }
            ConnectedGroupHeading("Search and filters")
            ConnectedGroup {
                HeaderSwitch(ChatyIconId.search, "Show search", "Turn off to hide it everywhere on the home screen", home.showSearchBar) { on -> updateHome(preferences.home.copy(showSearchBar = on), if (on) "Show Search Everywhere" else "Hide Search Everywhere") }
                if (home.showSearchBar) HeaderRow(ChatyIconId.manageSearch, "Search position", effectiveSearchPlacement) {
                    pickers.showRadio(
                        "Search position", HomeUiStyles.searchPlacementOptions,
                        if (effectiveSearchPlacement in HomeUiStyles.searchPlacementOptions) effectiveSearchPlacement else "Header action",
                    ) { chosen ->
                        updateHome(preferences.home.copy(searchPlacement = chosen, disableSearchBar = chosen != "Header action"), "Search placement")
                    }
                }
                HeaderSwitch(ChatyIconId.filter, "Show chat filters", "All, Unread and the other filters above your chats", !home.hideChatSortList) { updateHome(preferences.home.copy(hideChatSortList = !it), "Hide Sort List") }
            }
            ConnectedGroupHeading("Buttons")
            ConnectedGroup {
                HeaderSwitch(ChatyIconId.sun, "Light and dark", "A button that switches the theme", home.themesEnabled) { updateHome(preferences.home.copy(themesEnabled = it), "Themes Enabled") }
                HeaderSwitch(ChatyIconId.profile, "Profile", "A button that opens your profile", home.showIconAddAccount) { updateHome(preferences.home.copy(showIconAddAccount = it), "Show Add Account") }
            }
            ConnectedGroupHeading("People strip")
            ConnectedGroup {
                HeaderSwitch(ChatyIconId.stories, "Show people above chats", "A row of photos you can swipe", home.enableStoriesStrip) { updateHome(preferences.home.copy(enableStoriesStrip = it), "Stories Strip") }
                if (home.enableStoriesStrip) {
                    HeaderSwitch(ChatyIconId.carousel, "Large cards", "Instead of small round photos", home.carouselView) { updateHome(preferences.home.copy(carouselView = it), "Carousel View") }
                    HeaderRow(ChatyIconId.style, "Strip style", home.storiesStyle.ifEmpty { "Instagram" }) {
                        pickers.showRadio("Strip style", HomeUiStyles.storiesStyles, home.storiesStyle.ifEmpty { "Instagram" }) { chosen ->
                            updateHome(preferences.home.copy(storiesStyle = chosen), "Stories Style")
                        }
                    }
                }
            }
        }
            }
            },
        )
    }

    if (showStyleSheet) {
        HomeUiStyleSheet(
            selected = selectedStyle, navigationMode = navigationMode,
            onDismiss = { showStyleSheet = false },
            onApply = { chosen ->
                showStyleSheet = false
                onSetNavigationMode(HomeUiStyles.navigationModeForHomeUiStyle(chosen, navigationMode))
                updateHome(preferences.home.copy(homeStyle = chosen), "Home UI Style")
            },
        )
    }
    if (showTabStyleSheet) {
        HeaderTabStyleSheet(
            tabStyle = if (home.tabBubbleStyle.isNotEmpty()) home.tabBubbleStyle else "Capsule Pill",
            pagerStyle = if (home.pagerTransition3d.isNotEmpty()) home.pagerTransition3d else "Default",
            onDismiss = { showTabStyleSheet = false },
            onApply = { tab, pager ->
                showTabStyleSheet = false
                updateHome(preferences.home.copy(tabBubbleStyle = tab, pagerTransition3d = pager), "Header Tab Style")
            },
        )
    }
    pickers.Host()
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeUiStyleSheet(
    selected: String,
    navigationMode: AppNavigationMode,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
) {
    val config = LocalThemeConfig.current
    var draft by remember(selected) { mutableStateOf(if (selected == "ONE UI") "Chaty Default" else selected) }
    com.example.chat.ui.kit.ChatySelectionModal(
        title = "Select Home UI style", onDismiss = onDismiss,
        onApply = { onApply(draft) }, applyEnabled = draft != selected,
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Text("Select a layout to preview it, then apply it.", color = LocalAppColors.current.foregroundSecondary) }
            item { HomeUiPreview(draft, config, navigationMode, large = false) }
            itemsIndexed(HomeUiStyles.pickerStyles) { _, option ->
                com.example.chat.ui.kit.ChatyPreviewRadioRow(
                    label = HomeUiStyles.title(option), selected = option == draft, onSelect = { draft = option },
                    description = HomeUiStyles.description(option),
                )
            }
        }
    }
}


@Composable
private fun HeaderRow(icon: ChatyIconId, title: String, value: String, onOpen: () -> Unit) = GbSettingRow(
    title = title, subtitle = value, hasSubScreen = true, onTap = onOpen,
    iconContent = { ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.primary) },
)

@Composable
private fun HeaderSwitch(icon: ChatyIconId, title: String, subtitle: String, value: Boolean, onChanged: (Boolean) -> Unit) = GbSettingRow(
    title = title, subtitle = subtitle, switchValue = value, onSwitchChanged = onChanged,
    iconContent = { ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.primary) },
)

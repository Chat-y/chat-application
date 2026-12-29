package com.example.chat.ui.settings.universal

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.ModeComment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.ExperimentalMaterial3Api
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.core.theme.ThemeController
import com.example.chat.ui.core.controllers.AppIconControllerContract
import com.example.chat.ui.core.controllers.BrandIconSource
import com.example.chat.ui.chats.detail.ChatyEmojiPack
import com.example.chat.ui.core.controllers.LauncherIconVariant
import com.example.chat.ui.core.controllers.title
import com.example.chat.ui.core.notifications.ChatyNotificationIconPresets
import com.example.chat.ui.settings.appicon.LauncherIconPreview
import com.example.chat.ui.settings.rememberPreferencesVersion
import com.example.chat.ui.settings.SettingsPage
import com.example.chat.ui.settings.SettingsSection
import com.example.chat.ui.theme.LocalAppColors
import java.io.File
import kotlinx.coroutines.launch

/** Result handed back by the host-wired font file picker (SAF OpenDocument). */
data class FontFilePick(val name: String, val source: File)

internal fun notificationGlyphIcon(key: String): ImageVector = when (key) {
    "chat_bubble_outline_rounded" -> Icons.Rounded.ChatBubbleOutline
    "chat_bubble_rounded" -> Icons.Rounded.ChatBubble
    "forum_rounded", "forum_outlined" -> Icons.Rounded.Forum
    "mode_comment_rounded", "mode_comment_outlined" -> Icons.Rounded.ModeComment
    "sms_rounded", "sms_outlined" -> Icons.Rounded.Sms
    "chat_rounded" -> Icons.Rounded.Chat
    "mark_chat_unread_rounded" -> Icons.Rounded.MarkChatUnread
    "message_rounded", "message_outlined" -> Icons.Rounded.Message
    "bubble_chart_rounded" -> Icons.Rounded.BubbleChart
    else -> Icons.Rounded.ChatBubble
}

internal fun FontStyleEntry.composeFamily(): FontFamily? = when (name) {
    // Preview the same bundled OFL faces the applied theme resolves (see ChatyTypography).
    "BEBASNEUE" -> FontFamily(Font(com.example.chat.R.font.bebasneue_regular, FontWeight(900)))
    "Comfortaa" -> FontFamily(
        Font(com.example.chat.R.font.comfortaa_regular, FontWeight.Normal),
        Font(com.example.chat.R.font.comfortaa_bold, FontWeight.Bold),
    )
    else -> com.example.chat.ui.core.theme.ChatyBundledFonts.family(name) ?: composeGenericFamily()
}

private fun FontStyleEntry.composeGenericFamily(): FontFamily? = when (fontFamilyKey) {
    null -> null
    "sans-serif" -> FontFamily.SansSerif
    // No direct condensed generic family in Compose; Dart maps the custom
    // Bariol name to sans-serif-condensed, nearest generic is SansSerif.
    "sans-serif-condensed" -> FontFamily.SansSerif
    "cursive" -> FontFamily.Cursive
    "monospace" -> FontFamily.Monospace
    "sans-serif-rounded" -> FontFamily.SansSerif
    else -> FontFamily.Default
}

/**
 * Port of lib/features/settings/universal/universal_styles_screen.dart.
 *
 * [appIconController] is nullable exactly like the Dart locator.isRegistered
 * pattern: when absent, launcher tiles fall back to the stored preference
 * label and tapping shows the unavailable snackbar. [pickFontFile] is host
 * wiring for the SAF document picker (Dart file_picker); null surfaces the
 * Dart error snackbar text.
 *
 * Emoji variant row restores the 5-pack chooser (UniversalEmojiPackScreen); launcher tiles apply on tap.
 * launcher tiles render the real GROUP H LauncherIconPreview
 * (ui/settings/appicon/AppBrandIcon.kt - compile dependency, lands with the
 * app-icon drop). Compose compile is CI-gated; no runtime pixels verified.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalStylesScreen(
    preferences: ChatyPreferencesController,
    onBack: () -> Unit,
    themeController: ThemeController? = null,
    appIconController: AppIconControllerContract? = null,
    onMessage: (String) -> Unit = {},
    pickFontFile: (suspend () -> FontFilePick?)? = null,
) {
    rememberPreferencesVersion(preferences)
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val theme = themeController?.globalTheme
    val accent = theme?.let { Color(it.accentColor) } ?: colors.primary
    val fontScale = (theme?.fontScale ?: 1.0).toFloat()

    val prefs = preferences.universal
    var showAllLauncherIcons by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(0) } // 1 notification icon, 2 font style

    // Dart initState: initialize the controller and reconcile the stored
    // preference label against the confirmed native variant (bundled only).
    LaunchedEffect(appIconController) {
        val controller = appIconController ?: return@LaunchedEffect
        try {
            controller.initialize()
            val corrected = UniversalStylesCatalog.reconcileLauncherIconPref(
                preferences.universal.launcherIcon,
                controller.launcherIcon,
                controller.brandIconSource,
            )
            if (corrected != null) {
                preferences.updateUniversal(
                    preferences.universal.copy(launcherIcon = corrected)
                )
            }
        } catch (_: Exception) {
        }
    }

    val notifContext = androidx.compose.ui.platform.LocalContext.current
    val notifPrefs = remember { notifContext.getSharedPreferences("chaty_notification_style", android.content.Context.MODE_PRIVATE) }
    var notifMark by remember { mutableStateOf(notifPrefs.getString(com.example.chat.notifications.ChatyNotificationPoster.NOTIFICATION_MARK_KEY, "app") ?: "app") }
    // A preset chosen before its name was kept for the push process: store it once so notifications use it.
    LaunchedEffect(prefs.notificationIcon) {
        if (notifPrefs.getBoolean("preset_chosen", false) &&
            notifPrefs.getString(com.example.chat.notifications.ChatyNotificationPoster.PRESET_NAME_KEY, null) != prefs.notificationIcon) {
            notifPrefs.edit().putString(com.example.chat.notifications.ChatyNotificationPoster.PRESET_NAME_KEY, prefs.notificationIcon).apply()
        }
    }
  androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    SettingsPage(title = "App icon, fonts and emoji", onBack = onBack) {
        // Notification icon picker section removed: the existing Notification icon row below now sets the status bar icon (owner, 2026-12-25).
        // SECTION 1: LAUNCHER ICONS
        SettingsSection(title = "App icon") {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                val widthDp = LocalConfiguration.current.screenWidthDp
                val columns = UniversalStylesCatalog.launcherGridColumns(widthDp)
                // Previous: val displayed = UniversalStylesCatalog.displayedLauncherIcons(showAllLauncherIcons)
                val displayed = UniversalStylesCatalog.pickerLauncherIcons
                displayed.chunked(columns).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth()) {
                        rowItems.forEach { item ->
                            val isSelected = if (appIconController != null) {
                                appIconController.launcherIcon == item.variant &&
                                    appIconController.brandIconSource == BrandIconSource.bundled
                            } else {
                                prefs.launcherIcon == item.variant.title
                            }
                            Column(
                                Modifier.weight(1f).clickable {
                                    val controller = appIconController
                                    when {
                                        controller == null ->
                                            onMessage("Launcher icon switching is unavailable on this platform.")
                                        controller.isBusy -> Unit
                                        isSelected -> Unit
                                        else -> scope.launch {
                                            val applied = controller.applyLauncherIcon(item.variant)
                                            if (!applied) {
                                                onMessage(controller.lastError ?: "The launcher did not confirm the selected icon.")
                                                return@launch
                                            }
                                            controller.refreshNativeLauncherState()
                                            preferences.updateUniversal(preferences.universal.copy(launcherIcon = item.variant.title))
                                            onMessage("Launcher icon updated: ${item.variant.title}. Some launchers may cache the previous icon briefly.")
                                        }
                                    }
                                }.padding(vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box {
                                    RootLauncherPreview(item.variant, 52.dp)
                                    if (isSelected) {
                                        Box(
                                            Modifier.matchParentSize()
                                                .border(2.5.dp, accent, RoundedCornerShape(16.dp))
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    UniversalStylesCatalog.launcherDisplayLabel(item.variant),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    color = if (isSelected) colors.foreground else colors.foregroundSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.W800 else FontWeight.W500,
                                )
                                Spacer(Modifier.height(2.dp))
                                if (isSelected) {
                                    Box(Modifier.size(5.dp).background(accent, CircleShape))
                                }
                            }
                        }
                        repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                // All offered icons fit in one row now, so there is nothing more to show.
                if (false) Box(
                    Modifier.align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showAllLauncherIcons = !showAllLauncherIcons }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(
                        if (showAllLauncherIcons) "Show fewer" else "Show all",
                        color = accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.W600,
                    )
                }
            }
        }

        // SECTION 3: EMOJI VARIANT, NOTIFICATION ICON & FONTS
        SettingsSection(title = null) {
            StylesNavRow(
                icon = Icons.Rounded.EmojiEmotions,
                title = "Emoji style",
                subtitle = ChatyEmojiPack.normalize(prefs.emojiStyle),
                onClick = { sheet = 3 },
            )
            StylesNavRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notification icon",
                subtitle = "${com.example.chat.notifications.ChatyNotificationPoster.NOTIFICATION_MARKS.firstOrNull { it.first == notifMark }?.second ?: "Match app icon"}, shown in your status bar",
                onClick = { sheet = 1 },
            )
            StylesNavRow(
                icon = Icons.Rounded.FontDownload,
                title = "Font",
                subtitle = prefs.fontStyle,
                onClick = { sheet = 2 },
            )
            StylesNavRow(
                icon = Icons.Rounded.FolderOpen,
                title = "Use your own font",
                subtitle = if (prefs.loadFontCustom && prefs.customFontFileName?.let { name ->
                    name.startsWith("custom_font_") && java.io.File(name).name == name && java.io.File(context.filesDir, name).isFile
                } == true) "On. Tap to go back to the normal font." else "Choose a .ttf or .otf file",
                onClick = {
                    if (prefs.loadFontCustom) {
                        preferences.updateUniversal(prefs.copy(loadFontEnabled = false))
                        onMessage("Your font is off. Chaty uses its normal font again.")
                        return@StylesNavRow
                    }
                    val picker = pickFontFile
                    if (picker == null) {
                        onMessage("Failed to load font: file picker unavailable")
                        return@StylesNavRow
                    }
                    scope.launch {
                        val picked = picker() ?: return@launch
                        val result = try {
                            // Parse the face before ever claiming it active.
                            android.graphics.Typeface.createFromFile(picked.source)
                            CustomFontLogic { context.filesDir }.install(picked.source, picked.name)
                        } catch (_: Exception) { CustomFontLogic.Result.Failure("That file could not be loaded as a font.") }
                        when (result) {
                            is CustomFontLogic.Result.Loaded -> {
                                preferences.updateUniversal(preferences.universal.copy(loadFontEnabled = true, customFontFileName = result.fileName))
                                onMessage(result.message)
                            }
                            is CustomFontLogic.Result.Failure -> onMessage(result.message)
                        }
                    }
                },
            )
        }
    }

    if (sheet == 4) {
        val controller = appIconController
        val current = if (controller != null) {
            if (controller.brandIconSource == BrandIconSource.bundled) controller.launcherIcon else null
        } else UniversalStylesCatalog.launcherIcons.firstOrNull { it.variant.title == prefs.launcherIcon }?.variant
        com.example.chat.ui.kit.ChatySingleChoiceModal<LauncherIconVariant?>(
            title = "Select launcher icon", value = current,
            options = UniversalStylesCatalog.launcherIcons.map { it.variant }, labelBuilder = { it?.title ?: "Custom icon" },
            onDismiss = { sheet = 0 },
            onApply = { chosen ->
                if (controller != null && !controller.isBusy && chosen != null) {
                    sheet = 0
                    scope.launch {
                        val applied = controller.applyLauncherIcon(chosen)
                        if (!applied) {
                            onMessage(controller.lastError ?: "The launcher did not confirm the selected icon.")
                            return@launch
                        }
                        controller.refreshNativeLauncherState()
                        preferences.updateUniversal(preferences.universal.copy(launcherIcon = chosen.title))
                        onMessage("Launcher icon updated: ${chosen.title}. Some launchers may cache the previous icon briefly.")
                    }
                }
            },
            previewBuilder = { chosen ->
                if (chosen != null) LauncherIconPreview(variant = chosen, size = 64.dp, borderRadius = 10.dp)
            },
        )
    }
    // All settings selections draft locally; only Apply writes preferences.
    if (sheet == 1) {
        // The status bar icon (owner, 2026-12-25). The older in-app preset value (prefs.notificationIcon) is kept as saved.
        val marks = com.example.chat.notifications.ChatyNotificationPoster.NOTIFICATION_MARKS
        // The coloured notification icons are back (owner, 2026-12-25: "who told you to remove them"), listed after the
        // status bar shapes; picking one saves it exactly as before.
        val presetIds = ChatyNotificationIconPresets.pickerValues(prefs.notificationIcon).map { "preset:" + it.name }
        val currentValue = if (notifMark == "app" && prefs.notificationIcon.isNotBlank() && notifPrefs.getBoolean("preset_chosen", false)) "preset:" + prefs.notificationIcon else notifMark
        com.example.chat.ui.kit.ChatySingleChoiceModal(
            title = "Select notification icon", value = currentValue,
            options = marks.map { it.first } + presetIds,
            labelBuilder = { id -> if (id.startsWith("preset:")) id.removePrefix("preset:") else marks.firstOrNull { it.first == id }?.second ?: id },
            onDismiss = { sheet = 0 },
            onApply = { chosen ->
                if (chosen.startsWith("preset:")) {
                    preferences.updateUniversal(preferences.universal.copy(notificationIcon = chosen.removePrefix("preset:")))
                    notifPrefs.edit().putBoolean("preset_chosen", true).putString(com.example.chat.notifications.ChatyNotificationPoster.NOTIFICATION_MARK_KEY, "app")
                        .putString(com.example.chat.notifications.ChatyNotificationPoster.PRESET_NAME_KEY, chosen.removePrefix("preset:")).apply()
                    // The status bar icon now follows the preset's glyph and colour.
                    com.example.chat.notifications.ChatyNotificationPoster.refreshAppIconMark(notifContext)
                    notifMark = "app"
                    onMessage("Notification icon updated.")
                    sheet = 0
                    return@ChatySingleChoiceModal
                }
                notifPrefs.edit().putBoolean("preset_chosen", false).apply()
                notifMark = chosen
                notifPrefs.edit().putString(com.example.chat.notifications.ChatyNotificationPoster.NOTIFICATION_MARK_KEY, chosen).apply()
                com.example.chat.notifications.ChatyNotificationPoster.refreshAppIconMark(notifContext)
                onMessage("Notification icon updated. New notifications use it.")
                sheet = 0
            },
            previewBuilder = { id ->
                if (id.startsWith("preset:")) {
                    val preset = ChatyNotificationIconPresets.values.first { it.name == id.removePrefix("preset:") }
                    // Preview the status bar mark this preset shows as, in its colour.
                    val presetMark = com.example.chat.notifications.ChatyNotificationPoster.markDrawable(ChatyNotificationIconPresets.statusMarkId(preset.iconKey))
                    if (presetMark != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(presetMark), contentDescription = preset.name,
                        modifier = Modifier.size(24.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(preset.colorArgb)))
                    else Icon(notificationGlyphIcon(preset.iconKey), contentDescription = preset.name, tint = Color(preset.colorArgb), modifier = Modifier.size(24.dp))
                    return@ChatySingleChoiceModal
                }
                // Outline marks on a quiet glass tile (owner, 2026-12-25: no filled colour; the outline carries the colour).
                val res = marks.firstOrNull { it.first == id }?.third
                if (res != null) Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(colors.foreground.copy(alpha = 0.05f))
                    .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.12f))), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), contentDescription = null, modifier = Modifier.size(22.dp),
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent))
                }
            },
        )
    }
    if (sheet == 2) {
        com.example.chat.ui.kit.ChatySingleChoiceModal(
            title = "Select font style", value = prefs.fontStyle,
            options = UniversalStylesCatalog.pickerFontStyles.map { it.name }, labelBuilder = { it },
            onDismiss = { sheet = 0 },
            onApply = { chosen -> preferences.updateUniversal(preferences.universal.copy(fontStyle = chosen)); sheet = 0 },
            previewBuilder = { name ->
                val entry = UniversalStylesCatalog.pickerFontStyles.first { it.name == name }
                Text("Impossible can be achieved", color = colors.foreground, fontFamily = entry.composeFamily(), fontWeight = FontWeight(entry.weight),
                    fontStyle = if (entry.italic) FontStyle.Italic else FontStyle.Normal, letterSpacing = entry.letterSpacing.sp)
            },
        )
    }

    // Emoji variant chooser (restored): all 5 packs, applies live.
    if (sheet == 3) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { sheet = 0 }) {
            androidx.compose.material3.Surface(
                // Owner rule: popup menus/dialogs use the fixed 10dp corner radius (ChatyModalShape).
                // Prior: shape = RoundedCornerShape(24.dp),
                shape = com.example.chat.ui.kit.ChatyModalShape,
                color = colors.background,
                modifier = Modifier.fillMaxWidth().height((LocalConfiguration.current.screenHeightDp * 0.8f).dp),
            ) {
                UniversalEmojiPackScreen(
                    preferences = preferences,
                    onBack = { sheet = 0 },
                    onMessage = onMessage,
                )
            }
        }
    }
  }
}

@Composable
private fun StylesNavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) =
    com.example.chat.ui.kit.GbSettingRow(title = title, icon = icon, subtitle = subtitle, hasSubScreen = true, onTap = onClick)


/** The picker tile shows the real app icon art: the same vector layers the launcher uses. */
@androidx.compose.runtime.Composable
internal fun RootLauncherPreview(variant: com.example.chat.ui.core.controllers.LauncherIconVariant, size: androidx.compose.ui.unit.Dp) {
    val layers: List<Int> = when (variant) {
        com.example.chat.ui.core.controllers.LauncherIconVariant.bird -> listOf(com.example.chat.R.drawable.ic_launcher_bg, com.example.chat.R.drawable.ic_launcher_fg) // ic_launcher is an adaptive icon on Android 8+, which painterResource cannot draw (owner crash 2026-12-25)
        com.example.chat.ui.core.controllers.LauncherIconVariant.santa -> listOf(com.example.chat.R.drawable.ic_launcher_santa_bg, com.example.chat.R.drawable.ic_launcher_santa_fg)
        com.example.chat.ui.core.controllers.LauncherIconVariant.dots -> listOf(com.example.chat.R.drawable.ic_launcher_dots_bg, com.example.chat.R.drawable.ic_launcher_dots_fg)
        com.example.chat.ui.core.controllers.LauncherIconVariant.ring -> listOf(com.example.chat.R.drawable.ic_launcher_ring_bg, com.example.chat.R.drawable.ic_launcher_ring_fg)
        com.example.chat.ui.core.controllers.LauncherIconVariant.diya -> listOf(com.example.chat.R.drawable.ic_launcher_diya_bg, com.example.chat.R.drawable.ic_launcher_diya_fg)
        else -> emptyList()
    }
    if (layers.isEmpty()) { LauncherIconPreview(variant = variant, size = size, borderRadius = 16.dp); return }
    Box(Modifier.size(size).clip(RoundedCornerShape(16.dp))) {
        // The art is drawn on a 108 dp canvas with the icon in the middle 72 dp, as Android masks it.
        layers.forEach { res ->
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(res), contentDescription = null,
                modifier = Modifier.requiredSize(size * 1.5f).align(Alignment.Center))
        }
    }
}

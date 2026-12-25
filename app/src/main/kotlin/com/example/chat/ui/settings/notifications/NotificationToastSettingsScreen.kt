package com.example.chat.ui.settings.notifications

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
// ChevronRight has no AutoMirrored variant in the pinned icon library.
// Previous import: androidx.compose.material.icons.automirrored.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.rounded.AccountBox
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.Warning
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.material3.Surface
import com.example.chat.ui.kit.ChatySingleChoiceModal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Slider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.ui.kit.ChatyBackButton
import com.example.chat.ui.kit.GbCardContainer
import com.example.chat.ui.kit.GbLivePreviewCard
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.kit.GbSliderTile
import com.example.chat.ui.kit.GbSwitchTile
import com.example.chat.ui.kit.rememberGbPickers
import com.example.chat.ui.theme.LocalThemeConfig

private val LocalToastControlsEnabled = compositionLocalOf { true }

private val LocalToastPickerReturnFocus = compositionLocalOf<(FocusRequester) -> Unit> { {} }

private class ToastPositionRequest(val current: String, val apply: (String) -> Unit)
private class ToastPositionPreview(val position: String)

/** Neutral placeholder person used by all toast previews (never the device owner's real name). */
private const val SAMPLE_NAME = "Aarav"
private const val SAMPLE_ONLINE = "Aarav Online"
private const val SAMPLE_STORY = "Aarav Status"
private const val SAMPLE_PROFILE = "Aarav Profile"
private const val SAMPLE_TYPING = "Aarav Typing..."

// Hoisted option lists: created once, not per recomposition (NTF-R1-029).
// Prior inline positions retained: Top of the screen, Center of screen, Bottom of screen
/** Story and profile view events are not sent to the app, so only these two have alerts to set up. */
private val liveToastCards = listOf(ToastCardType.online, ToastCardType.typing)

private val TOAST_POSITIONS = com.example.chat.domain.models.NotificationToastContract.positions
// Prior inline tones retained: Default, Soft Ping, Pop Bubble, Chime Bell, Silent

private const val TOAST_RADIUS_MIN = 0.0
private const val TOAST_RADIUS_MAX = 30.0

/** NTF-R1-008/NTF-R1-046: when no custom text color is set, derive a readable one from the background. */
@Composable
private fun readableTextFor(bg: Color): Color {
    val scheme = MaterialTheme.colorScheme
    fun packed(color: Color): Long = color.toArgb().toLong() and 0xFFFFFFFFL
    // Pick the more legible theme foreground, rather than adding a fixed black/white color.
    return listOf(scheme.onSurface, scheme.inverseOnSurface).maxBy { candidate ->
        com.example.chat.ui.kit.ColorPickerLogic.contrastRatio(packed(bg), packed(candidate))
    }
}

private fun formatColorHex(value: Long): String = "#" + value.toString(16).uppercase().padStart(8, '0')

/**
 * Render the sample with theme-token default colors; explicit custom colors override them.
 * This preview choice changes no stored preference or notification-renderer behavior.
 * UNCOMPILED (Compose).
 */
@Composable
private fun ToastPreview(text: String, hasAvatar: Boolean, hasElevation: Boolean, radius: Double, bgColor: Long?, textColor: Long?, defaultBg: Color) {
    val shadowColor = com.example.chat.ui.theme.LocalAppColors.current.shadow
    val targetBg = bgColor?.let { Color(it) } ?: defaultBg
    val bg by androidx.compose.animation.animateColorAsState(targetBg, animationSpec = androidx.compose.animation.core.tween(200), label = "toast background")
    // Previous implementation retained:     // NTF-R1-008: unset text color follows the background so previews never show unreadable combos.
    // NTF-R1-008: when unset, prefer the theme foreground with the higher contrast against this background.
    // Previous implementation retained: val targetFg = textColor?.let { Color(it) } ?: readableTextFor(targetBg)
    // Previous implementation retained: val fg by androidx.compose.animation.animateColorAsState(targetFg, animationSpec = androidx.compose.animation.core.tween(200), label = "toast text")
    // Resolve against each animated background frame; independent color interpolation can lose contrast.
    val scheme = MaterialTheme.colorScheme
    fun packed(color: Color): Long = color.toArgb().toLong() and 0xFFFFFFFFL
    val fg = Color(com.example.chat.ui.kit.ToastContrastPolicy.readable(packed(bg), textColor,
        listOf(packed(scheme.onSurface), packed(scheme.inverseOnSurface))))
    val animatedRadius by androidx.compose.animation.core.animateFloatAsState(
        radius.coerceIn(TOAST_RADIUS_MIN, TOAST_RADIUS_MAX).toFloat(),
        animationSpec = androidx.compose.animation.core.tween(200), label = "toast radius")
    var changed by remember { mutableStateOf(false) }
    var initialPreview by remember { mutableStateOf(true) }
    LaunchedEffect(text, hasAvatar, hasElevation, radius, bgColor, textColor) {
        if (initialPreview) initialPreview = false else {
            changed = true
            kotlinx.coroutines.delay(200)
            changed = false
        }
    }
    // NTF-R1-005/NTF-R4-005: clamp at read so an out-of-range stored value never disagrees with the slider.
    val shape = RoundedCornerShape(animatedRadius.dp)
    Row(
        Modifier.let { if (hasElevation) it.shadow(8.dp, shape, ambientColor = shadowColor, spotColor = shadowColor) else it }
            .widthIn(max = 320.dp).background(bg, shape)
            .then(if (changed) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasAvatar) {
            Box(Modifier.size(24.dp).background(fg.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.profile, semanticLabel = null, color = fg, modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.W600, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Named palettes use current theme tokens only; low-contrast custom theme pairs stay disabled. */
@Composable
private fun ToastPaletteButtons(onSelected: (Long, Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val darkTheme = LocalThemeConfig.current.isDark
    val base = scheme.surface to scheme.onSurface
    val inverse = scheme.inverseSurface to scheme.inverseOnSurface
    fun argb(color: Color): Long = color.toArgb().toLong() and 0xFFFFFFFFL
    fun ratio(pair: Pair<Color, Color>): Double = com.example.chat.ui.kit.ColorPickerLogic.contrastRatio(argb(pair.first), argb(pair.second))
    // Previous implementation retained: palette pairs were allocated on every composition.
    val palettes = remember(scheme, darkTheme) {
        listOf(
            "High contrast" to if (ratio(base) >= ratio(inverse)) base else inverse,
            "Soft dark" to if (darkTheme) base else inverse,
            "Soft light" to if (darkTheme) inverse else base,
        )
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Text("Color presets", style = MaterialTheme.typography.labelLarge)
        palettes.forEach { (name, pair) ->
            TextButton(
                onClick = { onSelected(argb(pair.first), argb(pair.second)) },
                enabled = LocalToastControlsEnabled.current && ratio(pair) >= 4.5,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(name) }
        }
    }
}

/** Local row anatomy: one full-width target, decorative trailing swatch/chevron, wrapping text. */
@Composable
private fun ToastSettingRow(
    title: String,
    icon: ImageVector,
    subtitle: String? = null,
    colorValue: Long? = null,
    hasSubScreen: Boolean = false,
    onTap: (() -> Unit)? = null,
    onColorTap: (() -> Unit)? = null,
) {
    val colors = com.example.chat.ui.theme.LocalAppColors.current
    val focusRequester = remember { FocusRequester() }
    val rememberReturnFocus = LocalToastPickerReturnFocus.current
    val controlsEnabled = LocalToastControlsEnabled.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).focusRequester(focusRequester)
            .clickable(enabled = controlsEnabled, role = Role.Button) {
                rememberReturnFocus(focusRequester)
                (onColorTap ?: onTap)?.invoke()
            }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.foreground, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, color = colors.foregroundSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(8.dp))
        if (colorValue != null) {
            // The full row is the touch target. Swatch adds no duplicate small click target.
            Box(Modifier.size(28.dp).background(Color(colorValue), CircleShape).border(1.dp, colors.borderSubtle, CircleShape))
        } else if (hasSubScreen) {
            // Previous unavailable icon: Icons.AutoMirrored.Rounded.ChevronRight

//Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.foregroundSecondary.copy(alpha = 0.54f), modifier = Modifier.size(24.dp))
            com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.chevronRight, Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.foregroundSecondary.copy(alpha = 0.54f), modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun ToastSwitchTile(icon: ImageVector, title: String, subtitle: String? = null, value: Boolean, onChanged: (Boolean) -> Unit) {
    val colors = com.example.chat.ui.theme.LocalAppColors.current
    val controlsEnabled = LocalToastControlsEnabled.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(value = value, enabled = controlsEnabled, role = Role.Switch, onValueChange = onChanged)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.foreground, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, color = colors.foregroundSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.clearAndSetSemantics { }) { com.example.chat.ui.kit.GbCustomSwitch(value, {}, interactive = false) }
    }
}

/** NTF-R1-033: tonal preview frame avoids an extra shadow layer per visible card. */
@Composable
internal fun ToastPreviewFrame(content: @Composable () -> Unit) {
    val config = LocalThemeConfig.current
    var previewDark by rememberSaveable { mutableStateOf(config.isDark) }
    var previewLargeText by rememberSaveable { mutableStateOf(false) }
    val originalDensity = androidx.compose.ui.platform.LocalDensity.current
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Text("Sample preview", style = MaterialTheme.typography.labelMedium)
        // Preview-only switches never write preferences or change the app/device theme or font size.
        ToastSwitchTile(Icons.Rounded.FormatPaint, "Dark preview", value = previewDark,
            onChanged = { previewDark = it })
        ToastSwitchTile(Icons.Rounded.FormatColorText, "Large text preview (200%)", value = previewLargeText,
            onChanged = { previewLargeText = it })
        // Previous implementation retained: com.example.chat.ui.theme.ChatyTheme(com.example.chat.core.theme.ThemePresets.getSystemDefaultTheme(previewDark))
        com.example.chat.ui.theme.ChatyTheme(com.example.chat.core.theme.ThemePresets.getSystemDefaultTheme(!previewDark)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 2.dp,
                shape = RoundedCornerShape(16.dp),
            ) {
                CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(originalDensity.density,
                        toastPreviewFontScale(originalDensity.fontScale, previewLargeText))) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(12.dp),
                        contentAlignment = Alignment.Center) { content() }
                }
            }
        }
    }
}

/** NTF-R5-047: keep secondary appearance controls out of the first decision path. */
@Composable
private fun ToastAdvancedSettings(content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp)) {
        TextButton(onClick = { expanded = !expanded }, enabled = LocalToastControlsEnabled.current, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
            stateDescription = if (expanded) "Expanded" else "Collapsed"
        }) {
            Text("More appearance options", modifier = Modifier.weight(1f))
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        if (expanded) content()
    }
}

/** NTF-R1-051/NTF-R2-044/NTF-R3-021: distinct type icon and collapsible secondary cards. */
@Composable
private fun ToastTypeCard(key: String, title: String, icon: ImageVector, initiallyExpanded: Boolean, content: @Composable () -> Unit) {
    var expanded by rememberSaveable(key) { mutableStateOf(initiallyExpanded) }
    val config = LocalThemeConfig.current
    GbCardContainer(padding = PaddingValues(vertical = 4.dp), margin = PaddingValues(vertical = 8.dp)) {
        TextButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                heading()
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            },
        ) {
            Icon(icon, null, tint = Color(config.accentColor), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Color(config.primaryTextColor))
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Color(config.secondaryTextColor))
        }
        if (expanded) content()
    }
}

/** Explicit keyboard path and visible transient value while adjusting radius. */
@Composable
private fun ToastRadiusSlider(title: String, subtitle: String?, value: Float, min: Float, max: Float, divisions: Int, unit: String, onChanged: (Float) -> Unit) {
    val controlsEnabled = LocalToastControlsEnabled.current
    var adjusting by remember { mutableStateOf(false) }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    LaunchedEffect(value, adjusting) {
        if (adjusting) { kotlinx.coroutines.delay(450); adjusting = false }
    }
    fun setValue(next: Float) {
        if (controlsEnabled) {
            android.os.Trace.beginSection("toast-settings-radius-input")
            try { adjusting = true; onChanged(next.coerceIn(min, max)) }
            finally { android.os.Trace.endSection() }
        }
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).onPreviewKeyEvent { event ->
        if (!controlsEnabled || event.type != KeyEventType.KeyDown) false else {
            val step = (max - min) / divisions.coerceAtLeast(1)
            when (event.key) {
                Key.DirectionRight -> { setValue(value + if (rtl) -step else step); true }
                Key.DirectionLeft -> { setValue(value + if (rtl) step else -step); true }
                Key.DirectionUp -> { setValue(value + step); true }
                Key.DirectionDown -> { setValue(value - step); true }
                Key.MoveHome -> { setValue(min); true }
                Key.MoveEnd -> { setValue(max); true }
                else -> false
            }
        }
    }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            com.example.chat.ui.kit.ChatyFluidSlider(value = value.coerceIn(min, max), onValueChange = { setValue(it) },
                enabled = controlsEnabled, valueRange = min..max, steps = (divisions - 1).coerceAtLeast(0),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { stateDescription = "${value.toInt()}$unit" })
            if (adjusting) {
                Surface(modifier = Modifier.align(Alignment.End).width(128.dp).height(88.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(topStart = (value * 2).dp)) {
                    Box(contentAlignment = Alignment.BottomEnd, modifier = Modifier.padding(12.dp)) {
                        Text("Corner detail (2x)", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (adjusting) {
            Surface(modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp),
                color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(8.dp)) {
                Text("${value.toInt()}$unit", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

/** NTF-R1-047/NTF-R4-034: keyboard and switch-access alternative to dragging the slider. */
@Composable
private fun ToastRadiusInput(label: String, value: Double, onChanged: (Float) -> Unit) {
    var draft by rememberSaveable(value) { mutableStateOf(value.toInt().toString()) }
    val parsed = draft.toIntOrNull()
    val invalid = draft.isNotEmpty() && (parsed == null || parsed !in 0..30)
    OutlinedTextField(
        value = draft,
        enabled = LocalToastControlsEnabled.current,
        onValueChange = { raw ->
            if (raw.length <= 2 && raw.all { it in '0'..'9' }) {
                draft = raw
                raw.toIntOrNull()?.takeIf { it in 0..30 }?.let { onChanged(it.toFloat()) }
            }
        },
        label = { Text("$label radius (0-30dp)") },
        isError = invalid,
        supportingText = { if (invalid) Text("Enter a number from 0 to 30") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
}


/** Shared body renders one immutable toast slice; persistence stays in the parent callback. */
@Composable
internal fun ToastCardBody(
    type: ToastCardType, ui: ToastCardUiState, radius: Double, onRadiusChange: (Float) -> Unit,
    onChanged: ((ToastCardUiState) -> ToastCardUiState) -> Unit,
    // Previous implementation retained: pickColor: (String, Long?, (Long) -> Unit) -> Unit,
    pickColor: (String, Long?, Long?, (Long) -> Unit) -> Unit,
    showPositionModal: (String, (String) -> Unit) -> Unit,
) {
    val previewBackground = ui.background ?: (MaterialTheme.colorScheme.inverseSurface.toArgb().toLong() and 0xFFFFFFFFL)
    val colorFallback = com.example.chat.ui.kit.ToastContrastPolicy.needsFallback(previewBackground, ui.foreground)
    val title = when (type) {
        ToastCardType.online -> "Someone comes online"
        ToastCardType.story -> "Viewed Story Toast"
        ToastCardType.profile -> "Profile Toast"
        ToastCardType.typing -> "Someone is typing to you"
    }
    val icon = when (type) {
        ToastCardType.online -> Icons.Rounded.NotificationsNone
        ToastCardType.story -> Icons.Rounded.HistoryEdu
        ToastCardType.profile -> Icons.Rounded.AccountBox
        ToastCardType.typing -> Icons.Rounded.Keyboard
    }
    val sample = when (type) {
        ToastCardType.online -> SAMPLE_ONLINE
        ToastCardType.story -> SAMPLE_STORY
        ToastCardType.profile -> SAMPLE_PROFILE
        ToastCardType.typing -> SAMPLE_TYPING
    }
    val enabledSubtitle = when (type) {
        ToastCardType.online -> "A short alert when a contact comes online"
        ToastCardType.story -> "Show a toast when someone views your status. Contacts aren't told their views trigger this toast."
        ToastCardType.profile -> "Show a toast when someone views your profile. Contacts aren't told their views trigger this toast."
        ToastCardType.typing -> "A short alert when they start. They are not told."
    }
            ToastTypeCard(type.name, title, icon, initiallyExpanded = type == ToastCardType.online) {
                Column {
                    Text(
                        if (toastCardUsesDefaults(type, ui)) "Default look"
                        else "Changed by you",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    ToastPreviewFrame {
                        Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "Preview: $title" }, contentAlignment = Alignment.Center) {
                            ToastPreview(sample, ui.avatar, ui.elevated, radius, ui.background, ui.foreground, MaterialTheme.colorScheme.inverseSurface)
                        }
                    }
                    if (colorFallback) Text(
                        "These colours are hard to read together, so the alert uses readable text. Your saved colour is kept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                    )
                    // NTF-R1-001: positive phrasing - the switch reads the stored enabled flag directly.
                    ToastSwitchTile(
                        icon = icon, title = "Show this alert", subtitle = enabledSubtitle, value = ui.enabled,
                        onChanged = { next -> onChanged { it.copy(enabled = next) } },
                    )
                    if (!ui.enabled) Text("Turn this alert on to change how it looks",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    CompositionLocalProvider(LocalToastControlsEnabled provides ui.enabled) {
                    Column(Modifier.padding(start = 16.dp).alpha(if (ui.enabled) 1f else 0.38f)) {
                    ToastSwitchTile(
                        icon = Icons.Outlined.AccountCircle, title = "Show photo", subtitle = "The person's photo next to the alert", value = ui.avatar,
                        onChanged = { next -> onChanged { it.copy(avatar = next) } },
                    )
                    ToastSwitchTile(
                        icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.layers), title = "Elevation", subtitle = "A soft shadow under the alert", value = ui.elevated,
                        onChanged = { next -> onChanged { it.copy(elevated = next) } },
                    )
                    ToastAdvancedSettings {
                    ToastPaletteButtons { bg, fg ->
                        onChanged { it.copy(background = bg, foreground = fg) }
                    }
                    // NTF-R4-045: separate behavior switches from appearance controls.
                    Spacer(Modifier.height(8.dp))
                    ToastRadiusSlider(
                        title = "Corner roundness", subtitle = "${radius.toInt()} of 30", value = radius.toFloat(), min = 0f, max = 30f, divisions = 15, unit = "dp",
                        onChanged = onRadiusChange,
                    )
                    ToastRadiusInput(type.name, radius) { onRadiusChange(it) }
                    ToastSettingRow(
                        icon = Icons.Rounded.VerticalAlignTop, title = "Position", subtitle = ui.position, hasSubScreen = true,
                        onTap = { showPositionModal(ui.position) { v -> onChanged { it.copy(position = v) } } },
                    )
                    ToastSettingRow(
                        icon = Icons.Rounded.FormatPaint, title = "Background colour", subtitle = ui.backgroundLabel, colorValue = ui.background,
                        onTap = { pickColor("$title background color", ui.background, ui.foreground) { c -> onChanged { it.copy(background = c) } } },
                        onColorTap = { pickColor("$title background color", ui.background, ui.foreground) { c -> onChanged { it.copy(background = c) } } },
                    )
                    ToastSettingRow(
                        icon = Icons.Rounded.FormatColorText, title = "Text colour", subtitle = ui.foregroundLabel, colorValue = ui.foreground,
                        onTap = { pickColor("$title text color", ui.foreground, previewBackground) { c -> onChanged { it.copy(foreground = c) } } },
                        onColorTap = { pickColor("$title text color", ui.foreground, previewBackground) { c -> onChanged { it.copy(foreground = c) } } },
                    )
                    }
                    }
                    }
                }
            }

}

/** NTF-R1-013: system notification permission check (framework-only, no androidx.core dependency). */
private fun systemNotificationsAllowed(context: android.content.Context): Boolean {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.N) return true
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return true
    return nm.areNotificationsEnabled()
}

/**
 * Port of NotificationToastSettingsScreen. Dart field aliases map to the Kotlin real names
 * (e.g. onlineWithProfilePic -> onlineToastWithProfilePicture). Capability matrix (NTF-R1-009):
 * ringtone applies to the Online card only; the notification-bar toggle applies to Online and Story;
 * radius, position, background/text color and elevation are per-type on every card.
 * Previews use a neutral sample name, never the device owner's (NTF-R1-007).
 * Performance risks still to profile: delayed writes on navigation, lazy card invalidation, and picker first-open cost.
 * UNCOMPILED (Compose).
 */
@Composable
fun NotificationToastSettingsScreen(preferences: ChatyPreferencesController, onBack: () -> Unit) {
    val config = LocalThemeConfig.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // Review fix: the account scope this composition belongs to. Closures captured here keep THIS value, so a
    // delayed drag commit, Undo, picker apply or Reset from an older scope sees a mismatch and does nothing.
    val scopeGen = preferences.scopeGeneration
    fun scopeIsCurrent() = preferences.scopeGeneration == scopeGen
    var toastPrefs by remember(preferences, scopeGen) { mutableStateOf(preferences.toasts) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    // NTF-R2-028/NTF-R4-007/021: observe only while started, refresh latest on return,
    // and deliver immutable toast snapshots on Main rather than incrementing a version counter.
    DisposableEffect(preferences, lifecycleOwner, scopeGen) { // review fix: re-subscribe when the account scope changes; old listener is removed in onDispose
        var observing = false
        var disposed = false
        val listener: () -> Unit = {
            mainHandler.post { if (!disposed && observing) toastPrefs = preferences.toasts }
        }
        fun startObserving() {
            if (!observing) { observing = true; preferences.addListener(listener) }
            toastPrefs = preferences.toasts
        }
        fun stopObserving() {
            if (observing) { observing = false; preferences.removeListener(listener) }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> startObserving()
                Lifecycle.Event.ON_STOP -> stopObserving()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) startObserving()
        onDispose { disposed = true; stopObserving(); lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val p = toastPrefs
    val saveState by preferences.saveState.collectAsState()
    val onlineCard = remember(toastPrefs) { toastCardSlice(ToastCardType.online, toastPrefs) }
    val storyCard = remember(toastPrefs) { toastCardSlice(ToastCardType.story, toastPrefs) }
    val profileCard = remember(toastPrefs) { toastCardSlice(ToastCardType.profile, toastPrefs) }
    val typingCard = remember(toastPrefs) { toastCardSlice(ToastCardType.typing, toastPrefs) }
    val pickers = rememberGbPickers()
    val snackbarHost = remember { SnackbarHostState() }
    val feedbackScope = rememberCoroutineScope()
    var undoAppearanceJob by remember(preferences, scopeGen) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // A scope change drops a pending Undo and its snackbar.
    LaunchedEffect(scopeGen) { snackbarHost.currentSnackbarData?.dismiss() }
    fun updateCard(type: ToastCardType, transform: (ToastCardUiState) -> ToastCardUiState) {
        if (!scopeIsCurrent()) return // review fix: stale generation
        val latest = preferences.toasts
        val before = toastCardSlice(type, latest)
        val after = transform(before)
        preferences.updateToasts(withToastCardSlice(type, latest, after))
        if (toastAppearanceChanged(before, after)) {
            undoAppearanceJob?.cancel()
            snackbarHost.currentSnackbarData?.dismiss()
            undoAppearanceJob = feedbackScope.launch {
                val result = kotlinx.coroutines.withTimeoutOrNull(5000) {
                    snackbarHost.showSnackbar("${type.name.replaceFirstChar { it.uppercaseChar() }} alert look changed",
                        actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Indefinite)
                }
                if (result == androidx.compose.material3.SnackbarResult.ActionPerformed && scopeIsCurrent()) { // review fix: no Undo across accounts
                    val current = preferences.toasts
                    val undone = undoToastAppearance(before, after, toastCardSlice(type, current))
                    preferences.updateToasts(withToastCardSlice(type, current, undone))
                }
            }
        }
    }
    var positionRequest by remember(preferences, scopeGen) { mutableStateOf<ToastPositionRequest?>(null) }
    var pickerReturnFocus by remember { mutableStateOf<FocusRequester?>(null) }
    val anyPickerOpen = pickers.radio != null || pickers.color != null || positionRequest != null
    var pickerWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(anyPickerOpen) {
        if (pickerWasOpen && !anyPickerOpen) {
            // Wait one composition frame for the modal focus target to leave.
            androidx.compose.runtime.withFrameNanos { }
            // A row may have been removed after a reset/navigation; do not crash on stale focus.
            runCatching { pickerReturnFocus?.requestFocus() }
        }
        pickerWasOpen = anyPickerOpen
    }
    var positionPreview by remember { mutableStateOf<ToastPositionPreview?>(null) }
    LaunchedEffect(positionPreview) {
        if (positionPreview != null) { kotlinx.coroutines.delay(2000); positionPreview = null }
    }
    // NTF-R1-017: force alpha FF on picked colors so a translucent pick cannot break readability.
    // Previous implementation retained: pickers.showColor(title, current ?: config.accentColor) { if (scopeIsCurrent()) apply(it or 0xFF000000L) }
    fun pickColor(title: String, current: Long?, contrastWith: Long?, apply: (Long) -> Unit) =
        pickers.showColor(title, current ?: config.accentColor, backgroundContextColor = contrastWith) {
            if (scopeIsCurrent()) apply(it or 0xFF000000L)
        }
    fun showPositionModal(current: String, onSelected: (String) -> Unit) {
        positionRequest = ToastPositionRequest(current) { v -> if (scopeIsCurrent()) onSelected(v) } // review fix
    }
    // NTF-R1-013: recheck the system permission whenever the screen recomposes.
    var permissionRefresh by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionRefresh += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsAllowed = remember(context, permissionRefresh) { systemNotificationsAllowed(context) }

    // NTF-R1-003/NTF-R1-025: radius sliders keep a local drag value and commit ~450ms after the last
    // movement instead of writing to disk on every drag event; previews read the drag value so they
    // stay live while dragging (NTF-R4-026).
    var onlineRadiusDrag by rememberSaveable(scopeGen) { mutableStateOf<Float?>(null) }
    var storyRadiusDrag by rememberSaveable(scopeGen) { mutableStateOf<Float?>(null) }
    var profileRadiusDrag by rememberSaveable(scopeGen) { mutableStateOf<Float?>(null) }
    var typingRadiusDrag by rememberSaveable(scopeGen) { mutableStateOf<Float?>(null) }
    val onlineRadius = (onlineRadiusDrag?.toDouble() ?: p.onlineRadius).coerceIn(TOAST_RADIUS_MIN, TOAST_RADIUS_MAX)
    val storyRadius = (storyRadiusDrag?.toDouble() ?: p.storyRadius).coerceIn(TOAST_RADIUS_MIN, TOAST_RADIUS_MAX)
    val profileRadius = (profileRadiusDrag?.toDouble() ?: p.profileRadius).coerceIn(TOAST_RADIUS_MIN, TOAST_RADIUS_MAX)
    val typingRadius = (typingRadiusDrag?.toDouble() ?: p.typingRadius).coerceIn(TOAST_RADIUS_MIN, TOAST_RADIUS_MAX)
    LaunchedEffect(onlineRadiusDrag, scopeGen) { val d = onlineRadiusDrag ?: return@LaunchedEffect; kotlinx.coroutines.delay(450); if (!scopeIsCurrent()) { onlineRadiusDrag = null; return@LaunchedEffect }; updateCard(ToastCardType.online) { it.copy(radius = d.toDouble()) }; onlineRadiusDrag = null }
    LaunchedEffect(storyRadiusDrag, scopeGen) { val d = storyRadiusDrag ?: return@LaunchedEffect; kotlinx.coroutines.delay(450); if (!scopeIsCurrent()) { storyRadiusDrag = null; return@LaunchedEffect }; updateCard(ToastCardType.story) { it.copy(radius = d.toDouble()) }; storyRadiusDrag = null }
    LaunchedEffect(profileRadiusDrag, scopeGen) { val d = profileRadiusDrag ?: return@LaunchedEffect; kotlinx.coroutines.delay(450); if (!scopeIsCurrent()) { profileRadiusDrag = null; return@LaunchedEffect }; updateCard(ToastCardType.profile) { it.copy(radius = d.toDouble()) }; profileRadiusDrag = null }
    LaunchedEffect(typingRadiusDrag, scopeGen) { val d = typingRadiusDrag ?: return@LaunchedEffect; kotlinx.coroutines.delay(450); if (!scopeIsCurrent()) { typingRadiusDrag = null; return@LaunchedEffect }; updateCard(ToastCardType.typing) { it.copy(radius = d.toDouble()) }; typingRadiusDrag = null }

    // NTF-R1-011: keep scroll position across rotation/process death.
    val scrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    var confirmReset by remember(preferences, scopeGen) { mutableStateOf(false) }

    val allTypesEnabled = p.onlineToastEnabled && p.typingToast

    CompositionLocalProvider(LocalToastPickerReturnFocus provides { pickerReturnFocus = it }) {
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color(config.backgroundColor)).semantics { paneTitle = "Online and typing alerts" }) {
        com.example.chat.ui.kit.ChatyAppBar(title = "Online and typing alerts", subtitle = "Choose the alerts and how they look", onBack = onBack, titleModifier = Modifier.semantics { heading() })
        ToastSaveFailureRow(saveState) { if (scopeIsCurrent()) preferences.retrySave() }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 360.dp),
            state = rememberLazyGridState(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            item(key = "toast_summary", contentType = "toast_summary", span = { GridItemSpan(maxLineSpan) }) {
            if (!notificationsAllowed) {
                // NTF-R1-013: nothing on this screen fires when the system permission is off - say so and deep-link.
                GbCardContainer(padding = PaddingValues(vertical = 4.dp), margin = PaddingValues(vertical = 8.dp)) {
                    ToastSettingRow(
                        icon = Icons.Rounded.Warning, title = "Android notifications are off", subtitle = "Toast notifications can't appear while notifications are off for Chaty. Tap to open system settings.", hasSubScreen = true,
                        onTap = {
                            val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            context.startActivity(intent)
                        },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            GbCardContainer(padding = PaddingValues(vertical = 4.dp), margin = PaddingValues(vertical = 8.dp), headerText = "Alerts") {
                // NTF-R1-018: one master switch writing all four type toggles in a single update.
                ToastSwitchTile(
                    icon = Icons.Rounded.ToggleOn, title = "Online and typing alerts", subtitle = "Turn both on or off together",
                    value = allTypesEnabled,
                    onChanged = { on ->
                        val t = preferences.toasts
                        if (scopeIsCurrent()) preferences.updateToasts(t.copy(onlineToastEnabled = on, typingToastEnabled = on)) // review fix
                    },
                )
            }
            if (!p.onlineToastEnabled && !p.typingToast) {
                // NTF-R4-006: say it in one glance when the whole feature is off.
                Spacer(Modifier.height(8.dp))
                Text("Both alerts are off", color = Color(config.secondaryTextColor), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 8.dp))
            }
            }
            // The type registry drives card creation; adding a type makes slice/radius mappings exhaustive.
            items(liveToastCards, key = { it.name }, contentType = { "toast_card" }) { type ->
                val ui = when (type) {
                    ToastCardType.online -> onlineCard
                    ToastCardType.story -> storyCard
                    ToastCardType.profile -> profileCard
                    ToastCardType.typing -> typingCard
                }
                val radius = when (type) {
                    ToastCardType.online -> onlineRadius
                    ToastCardType.story -> storyRadius
                    ToastCardType.profile -> profileRadius
                    ToastCardType.typing -> typingRadius
                }
                Spacer(Modifier.height(16.dp))
                ToastCardBody(type, ui, radius,
                    onRadiusChange = { next -> when (type) {
                        ToastCardType.online -> onlineRadiusDrag = next
                        ToastCardType.story -> storyRadiusDrag = next
                        ToastCardType.profile -> profileRadiusDrag = next
                        ToastCardType.typing -> typingRadiusDrag = next
                    } },
                    onChanged = { transform -> updateCard(type, transform) },
                    pickColor = ::pickColor,
                    showPositionModal = ::showPositionModal)
            }
            item(key = "toast_reset", contentType = "toast_reset", span = { GridItemSpan(maxLineSpan) }) {
            // One column (owner, 2026-12-25): these rows drew on top of each other. Previous: no Column around them.
            androidx.compose.foundation.layout.Column {
            Spacer(Modifier.height(16.dp))
            // NTF-R1-060: restore the whole toasts group to its defaults (constructible defaults model).
            GbCardContainer(padding = PaddingValues(vertical = 4.dp), margin = PaddingValues(vertical = 8.dp)) {
                ToastSettingRow(
                    icon = Icons.Rounded.Refresh, title = "Reset these alerts", subtitle = "Back to the original settings and look", hasSubScreen = false,
                    onTap = { confirmReset = true },
                )
            }
            ToastSettingRow(
                icon = Icons.Rounded.NotificationsNone,
                title = "More notification options in system settings",
                subtitle = "Android controls app notification channels, sounds and lock-screen options",
                hasSubScreen = true,
                onTap = {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    context.startActivity(intent)
                },
            )
            // NTF-R3-044: keep the last card clear of the system gesture bar.
            Spacer(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).height(24.dp))
            }
            }
        }
    }
    com.example.chat.ui.kit.ChatyNoticeHost(snackbarHost)
    positionPreview?.let { sample ->
        // NTF-R2-041: sample stays in-app; never posts a real notification or reveals contact data.
        val alignment = when (sample.position) {
            TOAST_POSITIONS[1] -> Alignment.Center
            TOAST_POSITIONS[2] -> Alignment.BottomCenter
            else -> Alignment.TopCenter
        }
        Surface(
            modifier = Modifier.align(alignment).windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 72.dp)
                .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Sample toast: ${sample.position}" },
            color = Color(config.surfaceColor),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 3.dp,
        ) { Text("Sample alert", modifier = Modifier.padding(16.dp), color = Color(config.primaryTextColor)) }
    }
    }
    }
    positionRequest?.let { request ->
        ChatySingleChoiceModal(
            title = "Position",
            value = request.current,
            options = TOAST_POSITIONS,
            labelBuilder = { it },
            descriptionBuilder = { position -> when (position) {
                TOAST_POSITIONS[0] -> "Appears near the top of the screen"
                TOAST_POSITIONS[1] -> "Appears in the middle of the screen"
                else -> "Appears near the bottom of the screen"
            } },
            onApply = { selected ->
                positionRequest = null
                request.apply(selected)
                positionPreview = ToastPositionPreview(selected)
            },
            onDismiss = { positionRequest = null },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset these alerts?") },
            text = { Text("Online and typing alerts go back to their original settings and look.") },
            confirmButton = {
                TextButton(onClick = {
                    // Review fix: Reset drops pending radius drags and any pending Undo (job + snackbar) so a delayed
                    // commit or Undo cannot overwrite the defaults, and is ignored if the account scope changed.
                    onlineRadiusDrag = null; storyRadiusDrag = null; profileRadiusDrag = null; typingRadiusDrag = null
                    undoAppearanceJob?.cancel(); undoAppearanceJob = null
                    snackbarHost.currentSnackbarData?.dismiss()
                    if (scopeIsCurrent()) preferences.updateToasts(com.example.chat.domain.models.NotificationToastPreferences())
                    confirmReset = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
    pickers.Host()
}

/** Failed local writes remain visibly pending until Retry/new save succeeds. No silent success or destructive rollback. */
@Composable
internal fun ToastSaveFailureRow(state: com.example.chat.core.preferences.SaveState, onRetry: () -> Unit) {
    if (state !is com.example.chat.core.preferences.SaveState.Failed) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Changes aren't saved on this device yet. Try again before leaving.",
            color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f))
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text("Try again") }
    }
}

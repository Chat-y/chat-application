package com.example.chat.ui.settings.universal

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.icons.ChatyIconThemeId
import com.example.chat.ui.kit.ChatyChoiceTile
import com.example.chat.ui.kit.ChatyHapticsPort
import com.example.chat.ui.kit.ChatyModalShape
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.ChatyTaskField
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.spec
import com.example.chat.ui.kit.specOrSnap
import com.example.chat.ui.kit.springInteractiveScale
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.developer.DeveloperMode
import com.example.chat.ui.settings.rememberPreferencesVersion
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import kotlinx.coroutines.launch

/** The nine icons on every pack card. */
private val SampleIcons = listOf(
    ChatyIconId.chats, ChatyIconId.callAudio, ChatyIconId.camera,
    ChatyIconId.microphone, ChatyIconId.send, ChatyIconId.gallery,
    ChatyIconId.notifications, ChatyIconId.lock, ChatyIconId.settings,
)
private val CardWidth = 156.dp
private val CardGap = 10.dp

/** Choose the icon pack. Tapping a card changes every icon in the app at once and saves the choice. */
@Composable
fun UniversalChatyIconsScreen(
    preferences: ChatyPreferencesController,
    onBack: () -> Unit,
    onMessage: (String) -> Unit = {},
) {
    rememberPreferencesVersion(preferences)
    val colors = LocalAppColors.current
    val view = LocalView.current
    val still = rememberChatyReduceMotion()
    val active = ChatyIconThemeId.fromString(preferences.universal.iconTheme)
    val variants = preferences.universal.iconVariants
    val step = with(LocalDensity.current) { (CardWidth + CardGap).roundToPx() }
    val row = rememberScrollState(initial = (active.ordinal * step - step / 2).coerceAtLeast(0))
    val scope = rememberCoroutineScope()

    fun usePack(pack: ChatyIconThemeId) {
        // Leaves the card before the chosen one in view, so there is always something to go back to.
        scope.launch { row.animateScrollTo((pack.ordinal * step - step / 2).coerceAtLeast(0), ChatySprings.expand.specOrSnap(still)) }
        if (pack == active && variants.isEmpty()) return
        ChatyHapticsPort.selection(view)
        // One pack for every icon: choosing a pack clears earlier choices for single icons.
        preferences.updateUniversal(preferences.universal.copy(iconTheme = pack.storedId, iconVariants = emptyMap()))
    }

    ChatySettingsPage(title = "Icons", subtitle = "One style for every icon in Chaty", onBack = onBack) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(row).height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            ChatyIconThemeId.entries.forEach { pack ->
                PackCard(pack, applied = pack == active, onClick = { usePack(pack) }, modifier = Modifier.width(CardWidth).fillMaxHeight())
            }
        }
        Spacer(Modifier.height(16.dp))
        PackPreview(active)
        if (variants.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            ConnectedGroup {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (variants.size == 1) "1 icon uses a different pack" else "${variants.size} icons use a different pack",
                        Modifier.weight(1f), color = colors.foreground, fontSize = 14.sp,
                    )
                    ChatyTextButton(
                        onClick = { preferences.updateUniversal(preferences.universal.copy(iconVariants = emptyMap())) },
                        label = "Use one pack",
                    )
                }
            }
        }
        Text(
            "Chaty is not connected to the apps and companies named here. They only inspired the style.",
            Modifier.padding(horizontal = 4.dp, vertical = 14.dp),
            color = colors.foregroundSecondary, fontSize = 12.sp, lineHeight = 17.sp,
        )
        if (DeveloperMode.enabled) SingleIconSection(preferences, active, onMessage)
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
}

@Composable
private fun PackCard(pack: ChatyIconThemeId, applied: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val still = rememberChatyReduceMotion()
    val tile = chatyTileColor()
    val fill by animateColorAsState(
        if (applied) colors.primary.copy(alpha = 0.2f).compositeOver(tile) else tile,
        ChatySprings.release.specOrSnap(still), label = "iconPackCard",
    )
    val mark by animateFloatAsState(if (applied) 1f else 0f, ChatySprings.toggle.specOrSnap(still), label = "iconPackMark")
    Column(
        modifier.springInteractiveScale(0.97f, enableHaptic = false)
            .clip(LocalChatyForm.current.tileShape(first = true, last = true)).background(fill)
            .selectable(applied, role = Role.RadioButton, onClick = onClick)
            .padding(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SampleIcons.chunked(3).forEachIndexed { line, icons ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    icons.forEachIndexed { column, icon ->
                        val first = line == 0 && column == 0
                        ChatyIcon(icon, size = 26.dp, color = if (first) colors.primary else colors.foreground, themeOverride = pack, selected = first)
                    }
                }
            }
        }
        Spacer(Modifier.heightIn(min = 16.dp).weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(pack.title, Modifier.weight(1f), color = colors.foreground, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.W700)
            Box(
                Modifier.size(22.dp).graphicsLayer { scaleX = mark; scaleY = mark; alpha = mark.coerceIn(0f, 1f) }
                    .clip(CircleShape).background(colors.primary),
                contentAlignment = Alignment.Center,
            ) { ChatyIcon(ChatyIconId.check, size = 14.dp, color = colors.onPrimary, themeOverride = pack) }
        }
    }
}

/** A small Chaty screen drawn with [pack]. It settles with a spring each time the pack changes. */
@Composable
private fun PackPreview(pack: ChatyIconThemeId) {
    val colors = LocalAppColors.current
    val form = LocalChatyForm.current
    val still = rememberChatyReduceMotion()
    val pop = remember { Animatable(1f) }
    var shown by remember { mutableStateOf(pack) }
    LaunchedEffect(pack) {
        if (shown == pack) return@LaunchedEffect
        shown = pack
        if (!still) { pop.snapTo(0.8f); pop.animateTo(1f, ChatySprings.arrive.spec()) }
    }
    val icon: @Composable (ChatyIconId, Boolean) -> Unit = { id, on ->
        ChatyIcon(id, size = 24.dp, color = if (on) colors.primary else colors.foreground, themeOverride = pack, selected = on,
            modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
    }
    Column(Modifier.fillMaxWidth().clip(form.tileShape(first = true, last = true)).background(chatyTileColor()).padding(16.dp)) {
        Text(pack.title, color = colors.foreground, fontSize = 18.sp, fontWeight = FontWeight.W800)
        Spacer(Modifier.height(2.dp))
        Text(pack.description, color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        Column(Modifier.fillMaxWidth().padding(top = 20.dp).clearAndSetSemantics {}) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("Chats", Modifier.weight(1f), color = colors.foreground, fontSize = 17.sp, fontWeight = FontWeight.W700, maxLines = 1)
                icon(ChatyIconId.camera, false); icon(ChatyIconId.search, false); icon(ChatyIconId.moreOptions, false)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(form.wellShape(42.dp)).background(colors.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    icon(ChatyIconId.notifications, false)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Notifications", color = colors.foreground, fontSize = 15.sp, fontWeight = FontWeight.W600, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Sounds and alerts", color = colors.foregroundSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                icon(ChatyIconId.chevronRight, false)
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                listOf(ChatyIconId.chats, ChatyIconId.groups, ChatyIconId.calls, ChatyIconId.tasks, ChatyIconId.settings)
                    .forEachIndexed { index, id -> icon(id, index == 0) }
            }
        }
    }
}

/** Developer mode only: give one icon a different pack. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SingleIconSection(preferences: ChatyPreferencesController, active: ChatyIconThemeId, onMessage: (String) -> Unit) {
    val colors = LocalAppColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Navigation") }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val searching = query.isNotBlank()
    val found = UniversalIconsLogic.filteredIcons(if (searching) "All" else category, query).take(SHOWN_ICONS)

    ConnectedGroupHeading("Change one icon")
    ChatyTaskField(query, { query = it }, placeholder = "Search icon names", leadingIcon = { ChatyIcon(ChatyIconId.search, size = 20.dp) })
    if (!searching) Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        UniversalIconsLogic.categories.filter { it != "All" }.forEach { name ->
            ChatyChoiceTile(name, onClick = { category = name }, selected = category == name)
        }
    } else Spacer(Modifier.height(10.dp))
    if (found.isEmpty()) Text("No icon with that name", Modifier.padding(4.dp), color = colors.foregroundSecondary, fontSize = 13.sp)
    found.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { icon ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { editing = icon.name }
                        .heightIn(min = 72.dp).padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    ChatyIcon(icon, size = 26.dp, color = colors.foreground)
                    Spacer(Modifier.height(6.dp))
                    Text(UniversalIconsLogic.iconDisplayName(icon), color = colors.foregroundSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    val icon = ChatyIconId.entries.firstOrNull { it.name == editing } ?: return
    val chosen = preferences.universal.iconVariants[icon.name]?.let(ChatyIconThemeId::fromString) ?: active
    ModalBottomSheet(
        onDismissRequest = { editing = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background, tonalElevation = 0.dp, shape = ChatyModalShape, dragHandle = null,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp)) {
            Text(UniversalIconsLogic.iconDisplayName(icon), Modifier.padding(4.dp), color = colors.foreground, fontSize = 20.sp, fontWeight = FontWeight.W800)
            Spacer(Modifier.height(10.dp))
            ConnectedGroup {
                ChatyIconThemeId.entries.forEach { pack ->
                    Row(
                        Modifier.fillMaxWidth().selectable(pack == chosen, role = Role.RadioButton) {
                            val current = preferences.universal
                            preferences.updateUniversal(current.copy(
                                iconVariants = if (pack == active) current.iconVariants - icon.name else current.iconVariants + (icon.name to pack.name)))
                            onMessage("${UniversalIconsLogic.iconDisplayName(icon)} uses ${pack.title}")
                        }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChatyIcon(icon, size = 24.dp, color = colors.foreground, themeOverride = pack)
                        Text(pack.title, Modifier.weight(1f).padding(horizontal = 16.dp), color = colors.foreground, fontSize = 15.sp)
                        if (pack == chosen) ChatyIcon(ChatyIconId.check, size = 20.dp, color = colors.primary)
                    }
                }
            }
        }
    }
}

private const val SHOWN_ICONS = 48

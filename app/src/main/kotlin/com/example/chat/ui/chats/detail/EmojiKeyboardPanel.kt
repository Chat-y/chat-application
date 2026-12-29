package com.example.chat.ui.chats.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.EmojiFlags
import androidx.compose.material.icons.rounded.EmojiFoodBeverage
import androidx.compose.material.icons.rounded.EmojiNature
import androidx.compose.material.icons.rounded.EmojiObjects
import androidx.compose.material.icons.rounded.EmojiPeople
import androidx.compose.material.icons.rounded.EmojiSymbols
import androidx.compose.material.icons.rounded.EmojiTransportation
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which page the panel's bottom bar has switched to. */
enum class EmojiPanelTab { emoji, gif, sticker }

/** Category-row icon for each section (Gboard's set). */
internal fun emojiSectionIcon(id: EmojiSectionId): ImageVector = when (id) {
    EmojiSectionId.frequent -> Icons.Rounded.AccessTime
    EmojiSectionId.smileys -> Icons.Rounded.EmojiEmotions
    EmojiSectionId.people -> Icons.Rounded.EmojiPeople
    EmojiSectionId.animals -> Icons.Rounded.EmojiNature
    EmojiSectionId.food -> Icons.Rounded.EmojiFoodBeverage
    EmojiSectionId.travel -> Icons.Rounded.EmojiTransportation
    EmojiSectionId.activities -> Icons.Rounded.EmojiEvents
    EmojiSectionId.objects -> Icons.Rounded.EmojiObjects
    EmojiSectionId.symbols -> Icons.Rounded.EmojiSymbols
    EmojiSectionId.flags -> Icons.Rounded.EmojiFlags
}

/** Category sections with emoji the phone cannot draw left out, worked out once per app run off the main thread. */
private object EmojiPanelCatalog {
    @Volatile var drawable: List<EmojiSection>? = null

    val unfiltered: List<EmojiSection> by lazy {
        EmojiPanelModel.categorySections(preferFirst = { ChatyEmojiPack.chatyAnimatedHas(it.emoji) })
    }

    fun canShow(entry: EmojiEntry): Boolean =
        ChatyEmojiPack.chatyAnimatedHas(entry.emoji) || EmojiGlyphSupport.canDraw(entry.emoji)

    fun build(): List<EmojiSection> = drawable ?: EmojiPanelModel.categorySections(
        keep = ::canShow,
        preferFirst = { ChatyEmojiPack.chatyAnimatedHas(it.emoji) },
    ).also { drawable = it }
}

/**
 * The in-chat emoji panel, laid out like Gboard's emoji keyboard: a category row (search pill and section icons) on
 * top, one continuous grid ("Frequently used" first, then every category under a small header), and a bottom bar
 * with ABC, Emoji / GIF / Sticker and backspace. It stands where the system keyboard stands, at [heightDp].
 *
 * Owner, 2026-12-29: replaces the sheet that opened on an empty "recent" tab, with its "Message with emoji" header
 * and keyboard key. Reactions keep [ChatyEmojiPickerSheet].
 */
@Composable
fun ChatyEmojiKeyboardPanel(
    theme: ThemeConfig,
    recentCache: EmojiRecentCache,
    heightDp: Float,
    onEmoji: (String) -> Unit,
    onBackspace: () -> Unit,
    onKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
    searchActive: Boolean = false,
    onSearchActiveChange: (Boolean) -> Unit = {},
    headerColor: Color? = null,
    headerIconsColor: Color? = null,
    backgroundColor: Color? = null,
    onStickerSend: ((com.example.chat.core.stickers.StickerAsset) -> Unit)? = null,
    stickerSessionKey: Any? = null,
    gifApiKey: String = "",
    onGifSend: ((com.example.chat.core.gif.GifResult) -> Unit)? = null,
) {
    val surface = backgroundColor ?: Color(theme.surfaceColor)
    val foreground = Color(theme.primaryTextColor)
    val secondary = Color(theme.secondaryTextColor)
    val accent = Color(theme.accentColor)
    val iconTint = headerIconsColor ?: foreground
    val pillFill = foreground.copy(alpha = if (theme.isDark) 0.09f else 0.06f)
    val onAccent = if (accent.luminance() > 0.5f) Color.Black.copy(alpha = 0.87f) else Color.White

    var tab by remember { mutableStateOf(EmojiPanelTab.emoji) }
    var query by remember { mutableStateOf("") }
    var toneFor by remember { mutableStateOf<EmojiEntry?>(null) }
    val scope = rememberCoroutineScope()

    // Gboard keeps "Frequently used" still while the panel is open, so emoji don't move under the finger; it is
    // read again the next time the panel opens.
    val frequent = remember(recentCache) { recentCache.frequent() }
    val categories by produceState(EmojiPanelCatalog.drawable ?: EmojiPanelCatalog.unfiltered) {
        if (EmojiPanelCatalog.drawable == null) value = withContext(Dispatchers.Default) { EmojiPanelCatalog.build() }
    }
    val layout = remember(frequent, categories) {
        EmojiGridLayout(EmojiPanelModel.sections(frequent, categories, keep = EmojiPanelCatalog::canShow))
    }

    fun pick(entry: EmojiEntry, emoji: String = entry.emoji) {
        recentCache.recordUsage(emoji, entry.name)
        onEmoji(emoji)
    }

    if (searchActive) {
        EmojiSearchBar(
            query = query,
            onQuery = { query = it },
            results = remember(query, categories) { EmojiPanelModel.search(query, categories) },
            surface = surface,
            foreground = foreground,
            secondary = secondary,
            accent = accent,
            pillFill = pillFill,
            onPick = { pick(it) },
            onClose = { query = ""; onSearchActiveChange(false) },
            modifier = modifier,
        )
        return
    }

    Column(modifier.fillMaxWidth().height(heightDp.dp).background(surface)) {
        when (tab) {
            EmojiPanelTab.gif -> GifPicker(
                theme = theme,
                apiKey = gifApiKey,
                onConfirmSend = onGifSend,
                modifier = Modifier.weight(1f),
                unavailableReason = if (onGifSend == null) "GIF sending is not connected yet. Preview only." else null,
            )
            EmojiPanelTab.sticker -> androidx.compose.runtime.key(stickerSessionKey) {
                ClusteredStickerPicker(
                    com.example.chat.core.stickers.BundledStickerPacks.packs, theme,
                    onConfirmSend = onStickerSend,
                    modifier = Modifier.weight(1f),
                    unavailableReason = if (onStickerSend == null) "Sticker sending is not connected yet. Preview only." else null,
                )
            }
            EmojiPanelTab.emoji -> {
                val gridState = rememberLazyGridState()
                val inView by remember(layout) { derivedStateOf { layout.sectionAt(gridState.firstVisibleItemIndex) } }
                EmojiCategoryRow(
                    sections = layout.sectionIds,
                    selected = inView,
                    background = headerColor,
                    iconTint = iconTint.copy(alpha = 0.72f),
                    accent = accent,
                    onAccent = onAccent,
                    pillFill = pillFill,
                    foreground = foreground,
                    onSearch = { onSearchActiveChange(true) },
                    onSection = { id ->
                        val index = layout.headerIndex(id)
                        if (index >= 0) scope.launch { gridState.scrollToItem(index) }
                    },
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 40.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 6.dp),
                    ) {
                        layout.items.forEach { item ->
                            when (item) {
                                is EmojiGridItem.Header -> item(
                                    key = "h:${item.section.name}",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "header",
                                ) {
                                    Text(
                                        item.section.title,
                                        color = secondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 6.dp),
                                    )
                                }
                                is EmojiGridItem.Emoji -> item(
                                    key = "${item.section.name}:${item.entry.emoji}",
                                    contentType = "emoji",
                                ) {
                                    EmojiCell(
                                        entry = item.entry,
                                        hasTones = EmojiCatalog.toneVariants.containsKey(item.entry.emoji),
                                        markColor = secondary.copy(alpha = 0.7f),
                                        toneOpen = toneFor?.emoji == item.entry.emoji,
                                        onTap = { pick(item.entry) },
                                        onLongPress = { toneFor = item.entry },
                                        tonePopup = {
                                            SkinTonePopup(
                                                base = item.entry,
                                                theme = theme,
                                                onPick = { variant -> toneFor = null; pick(item.entry, variant) },
                                                onDismiss = { toneFor = null },
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        EmojiBottomBar(
            tab = tab,
            onTab = { tab = it },
            showGif = com.example.chat.data.api.RemoteFeatures.gifs,
            showSticker = com.example.chat.data.api.RemoteFeatures.stickers,
            iconTint = iconTint,
            secondary = secondary,
            accent = accent,
            pillFill = pillFill,
            onKeyboard = onKeyboard,
            onBackspace = onBackspace,
        )
    }
}

@Composable
private fun EmojiCategoryRow(
    sections: List<EmojiSectionId>,
    selected: EmojiSectionId?,
    background: Color?,
    iconTint: Color,
    accent: Color,
    onAccent: Color,
    pillFill: Color,
    foreground: Color,
    onSearch: () -> Unit,
    onSection: (EmojiSectionId) -> Unit,
) {
    val rowState = rememberLazyListState()
    LaunchedEffect(selected, sections) {
        val at = sections.indexOf(selected)
        if (at < 0) return@LaunchedEffect
        val visible = rowState.layoutInfo.visibleItemsInfo
        val fully = visible.any { it.index == at && it.offset >= 0 && it.offset + it.size <= rowState.layoutInfo.viewportEndOffset }
        if (!fully) rowState.animateScrollToItem((at - 2).coerceAtLeast(0))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .let { if (background != null) it.background(background) else it }
            .height(54.dp)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Search pill, as at the start of Gboard's row.
        Row(
            Modifier
                .height(40.dp)
                .width(108.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(pillFill)
                .clickable(role = Role.Button, onClickLabel = "Search emoji", onClick = onSearch)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Search", color = foreground.copy(alpha = 0.85f), fontSize = 15.sp, maxLines = 1)
        }
        LazyRow(
            state = rowState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(sections, key = { it.name }) { id ->
                val on = id == selected
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (on) accent else Color.Transparent)
                        .clickable(role = Role.Tab, onClickLabel = id.title) { onSection(id) }
                        .semantics { contentDescription = id.title },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(emojiSectionIcon(id), contentDescription = null, tint = if (on) onAccent else iconTint, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun EmojiCell(
    entry: EmojiEntry,
    hasTones: Boolean,
    markColor: Color,
    toneOpen: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    tonePopup: @Composable () -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val press by rememberUpdatedState(onLongPress)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(entry.emoji, hasTones) {
                detectTapGestures(onTap = { tap() }, onLongPress = { if (hasTones) press() })
            }
            .semantics { contentDescription = entry.name },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedEmojiView(unicode = entry.emoji, size = 30f, mode = EmojiDisplayMode.picker)
        if (hasTones) {
            // Gboard's small corner mark: hold for skin tones.
            Canvas(Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp).size(5.dp)) {
                val path = Path().apply {
                    moveTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close()
                }
                drawPath(path, markColor)
            }
        }
        if (toneOpen) tonePopup()
    }
}

/** Places the skin-tone row just above the held emoji, kept inside the window. */
private class AboveAnchorPosition(private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val above = anchorBounds.top - popupContentSize.height - gapPx
        val y = if (above >= 0) above else anchorBounds.bottom + gapPx
        return IntOffset(x, y)
    }
}

@Composable
private fun SkinTonePopup(base: EmojiEntry, theme: ThemeConfig, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.roundToPx() }
    Popup(popupPositionProvider = remember(gap) { AboveAnchorPosition(gap) }, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Row(
            Modifier
                .background(Color(theme.cardColor), RoundedCornerShape(24.dp))
                .border(1.dp, Color(theme.secondaryTextColor).copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            (listOf(base.emoji) + (EmojiCatalog.toneVariants[base.emoji] ?: emptyList())).forEach { variant ->
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = variant) { onPick(variant) },
                    contentAlignment = Alignment.Center,
                ) { Text(variant, fontSize = 26.sp) }
            }
        }
    }
}

@Composable
private fun EmojiBottomBar(
    tab: EmojiPanelTab,
    onTab: (EmojiPanelTab) -> Unit,
    showGif: Boolean,
    showSticker: Boolean,
    iconTint: Color,
    secondary: Color,
    accent: Color,
    pillFill: Color,
    onKeyboard: () -> Unit,
    onBackspace: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .height(44.dp)
                .width(60.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Button, onClickLabel = "Back to keyboard", onClick = onKeyboard)
                .semantics { contentDescription = "Back to keyboard" },
            contentAlignment = Alignment.Center,
        ) { Text("ABC", color = iconTint, fontSize = 17.sp, fontWeight = FontWeight.Medium) }
        Row(
            Modifier.weight(1f).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            @Composable
            fun pill(which: EmojiPanelTab, label: String, icon: ImageVector) {
                val on = tab == which
                Box(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (on) accent.copy(alpha = 0.32f) else pillFill)
                        .clickable(role = Role.Tab, onClickLabel = label) { onTab(which) }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, contentDescription = null, tint = if (on) iconTint else secondary, modifier = Modifier.size(22.dp)) }
            }
            pill(EmojiPanelTab.emoji, "Emoji", Icons.Rounded.EmojiEmotions)
            if (showGif) pill(EmojiPanelTab.gif, "GIF", Icons.Rounded.GifBox)
            if (showSticker) pill(EmojiPanelTab.sticker, "Stickers", Icons.Rounded.StickyNote2)
        }
        BackspaceKey(tint = iconTint, onBackspace = onBackspace)
    }
}

/** Tap deletes one emoji or letter; holding keeps deleting, as a keyboard does. */
@Composable
private fun BackspaceKey(tint: Color, onBackspace: () -> Unit) {
    val latest by rememberUpdatedState(onBackspace)
    var holding by remember { mutableStateOf(false) }
    LaunchedEffect(holding) {
        if (!holding) return@LaunchedEffect
        kotlinx.coroutines.delay(450)
        while (holding) { latest(); kotlinx.coroutines.delay(70) }
    }
    Box(
        Modifier
            .height(44.dp)
            .width(60.dp)
            .clip(RoundedCornerShape(22.dp))
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    latest(); holding = true
                    tryAwaitRelease(); holding = false
                })
            }
            .semantics { contentDescription = "Delete" },
        contentAlignment = Alignment.Center,
    ) {
        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.backspace, semanticLabel = null, color = tint)
    }
}

/** Search mode: a search field and one row of results, shown just above the system keyboard (as Gboard does). */
@Composable
private fun EmojiSearchBar(
    query: String,
    onQuery: (String) -> Unit,
    results: List<EmojiEntry>,
    surface: Color,
    foreground: Color,
    secondary: Color,
    accent: Color,
    pillFill: Color,
    onPick: (EmojiEntry) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val close = {
        focusManager.clearFocus()
        keyboard?.hide()
        onClose()
    }
    androidx.activity.compose.BackHandler(onBack = close)
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    Column(modifier.fillMaxWidth().background(surface).padding(bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(pillFill).clickable(onClickLabel = "Close search", onClick = close)
                    .semantics { contentDescription = "Close search" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = foreground, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(pillFill).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = secondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search emoji", color = secondary, fontSize = 15.sp, maxLines = 1)
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = TextStyle(color = foreground, fontSize = 15.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.CenterStart) {
            when {
                query.isBlank() -> Text("Type a word, like smile or heart", color = secondary, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp))
                results.isEmpty() -> Text("No emoji found", color = secondary, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp))
                else -> LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                    items(results, key = { it.emoji }) { entry ->
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = entry.name) { onPick(entry) },
                            contentAlignment = Alignment.Center,
                        ) { AnimatedEmojiView(unicode = entry.emoji, size = 30f, mode = EmojiDisplayMode.picker) }
                    }
                }
            }
        }
    }
}

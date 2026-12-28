package com.example.chat.ui.settings.conversation

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.kit.ChatyChoiceTile
import com.example.chat.ui.kit.ChatyPreviewRadioRow
import com.example.chat.ui.kit.ChatySelectionModal
import com.example.chat.ui.theme.LocalAppColors

/** Conversation-only searchable gallery. A draft choice never changes saved preferences before Apply. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun <T> ConversationStyleGallery(
    title: String,
    values: List<T>,
    selected: T,
    labelOf: (T) -> String,
    keyOf: (T) -> String,
    onSelected: (T) -> Unit,
    familyOf: (T) -> String = { "Styles" },
    subtitle: String? = null,
    quickPickCount: Int = 0,
    enhanced: Boolean = true,
    quickPickKeys: List<String> = emptyList(),
    quickPickTitle: String? = null,
    /** A large live preview of the choice being looked at, pinned at the top of the picker (owner, 2026-12-25). */
    livePreviewOf: (@Composable (T) -> Unit)? = null,
    previewOf: @Composable (T) -> Unit,
) {
    val strings = androidx.compose.ui.platform.LocalContext.current.resources
    val colors = LocalAppColors.current
    var choicesOpen by rememberSaveable(title) { mutableStateOf(false) }
    var family by rememberSaveable(title) { mutableStateOf("") }
    var recentKeys by rememberSaveable(title) { mutableStateOf(arrayListOf<String>()) }
    var query by rememberSaveable(title) { mutableStateOf("") }
    var draftKey by rememberSaveable(title) { mutableStateOf(keyOf(selected)) }
    Column(Modifier.padding(16.dp)) {
        ChatyChoiceTile("$title: ${labelOf(selected)}", {
            draftKey = keyOf(selected)
            query = ""
            family = ""
            choicesOpen = true
        }, Modifier.fillMaxWidth())
        subtitle?.let { Text(it, color = colors.foregroundSecondary, fontSize = 12.sp) }
        if (enhanced && quickPickCount > 0) {
            Text(quickPickTitle ?: strings.getString(com.example.chat.R.string.conv_proposal_quick_picks), color = colors.foregroundSecondary)
            val quick = conversationQuickPicks(values, keyOf, quickPickKeys + recentKeys, quickPickCount)
            LazyRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quick, key = keyOf) { option ->
                    com.example.chat.ui.kit.ChatyOptionCard(label = labelOf(option), selected = keyOf(option) == keyOf(selected),
                        onTap = {
                            // Quick cards enter the existing review/Apply flow; never save a surprise selection.
                            draftKey = keyOf(option); query = ""; family = ""; choicesOpen = true
                        }) { previewOf(option) }
                }
            }
            // Previous stock text action:
            // TextButton(onClick = { draftKey = keyOf(selected); query = ""; family = ""; choicesOpen = true }) {
            //                 Text(strings.getString(com.example.chat.R.string.conv_proposal_see_all))
            //             }
            com.example.chat.ui.kit.ChatyTextButton(
                label = strings.getString(com.example.chat.R.string.conv_proposal_see_all),
                onClick = { draftKey = keyOf(selected); query = ""; family = ""; choicesOpen = true },
            )
        }
    }
    if (choicesOpen && !enhanced) ChatySelectionModal(
        title = title,onDismiss = { choicesOpen = false },
        applyEnabled = draftKey != keyOf(selected) && values.any { keyOf(it) == draftKey },
        onApply = { values.firstOrNull { keyOf(it) == draftKey }?.let(onSelected);choicesOpen = false },
    ) {
        values.firstOrNull { keyOf(it) == draftKey }?.let { draft -> livePreviewOf?.let { live ->
            Box(Modifier.fillMaxWidth().heightIn(max = 300.dp).padding(horizontal = 12.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                .verticalScroll(androidx.compose.foundation.rememberScrollState())) { live(draft) }
        } }
        androidx.compose.foundation.lazy.LazyColumn {
            items(values,key = keyOf) { option -> ChatyPreviewRadioRow(label = labelOf(option),selected = keyOf(option) == draftKey,onSelect = { draftKey = keyOf(option) }) }
        }
    }
    else if (choicesOpen) ChatySelectionModal(
        title = title,
        onDismiss = { choicesOpen = false },
        applyEnabled = draftKey != keyOf(selected) && values.any { keyOf(it) == draftKey },
        onApply = {
            values.firstOrNull { keyOf(it) == draftKey }?.let { option ->
                onSelected(option)
                recentKeys = ArrayList((listOf(draftKey) + recentKeys).distinct().take(6))
            }
            choicesOpen = false
        },
    ) {
        Column {
            // Live preview of the choice being looked at, as a small chat (owner, 2026-12-25).
            values.firstOrNull { keyOf(it) == draftKey }?.let { draft -> livePreviewOf?.let { live ->
                Box(Modifier.fillMaxWidth().heightIn(max = 300.dp).padding(start = 12.dp, end = 12.dp, top = 4.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())) { live(draft) }
            } }
            // Previous stock field:
            // OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
            //                 label = { Text(strings.getString(com.example.chat.R.string.conv_helper_search_styles)) }, modifier = Modifier.fillMaxWidth().padding(16.dp))
            com.example.chat.ui.kit.ChatyTaskField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = strings.getString(com.example.chat.R.string.conv_helper_search_styles),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                minLines = 1,
                maxLines = 1,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
            )
            val families = listOf("") + values.map(familyOf).filter { it.isNotEmpty() }.distinct()
            LazyRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(families, key = { it }) { name ->
                    // Previous: TextButton(onClick = { family = name }, modifier = Modifier.semantics { this.selected = family == name }) {
                    // Previous: val familyLabel = if (name.isEmpty()) strings.getString(com.example.chat.R.string.conv_helper_all) else name
                    // Previous: Text(if (family == name) "✓ $familyLabel" else familyLabel)
                    // Previous: }
                    val familyLabel = if (name.isEmpty()) strings.getString(com.example.chat.R.string.conv_helper_all) else name
                    com.example.chat.ui.kit.ChatyChoiceTile(
                        label = if (family == name) "✓ $familyLabel" else familyLabel,
                        onClick = { family = name }, selected = family == name,
                        modifier = Modifier.semantics { this.selected = family == name },
                        compact = true,
                    )
                }
            }
            val matching = values.filter {
                labelOf(it).contains(query.trim(), ignoreCase = true) && (family.isEmpty() || familyOf(it) == family)
            }
            if (matching.isEmpty()) Text(strings.getString(com.example.chat.R.string.conv_helper_no_styles), color = colors.foregroundSecondary, modifier = Modifier.padding(16.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val recent = recentKeys.mapNotNull { key -> matching.firstOrNull { keyOf(it) == key } }
                if (recent.isNotEmpty() && query.isBlank() && family.isEmpty()) {
                    item(key = "recent-heading") { Text(strings.getString(com.example.chat.R.string.conv_helper_session_recent), color = colors.foregroundSecondary) }
                    items(recent, key = { "recent-${keyOf(it)}" }) { option ->
                        ChatyPreviewRadioRow(label = labelOf(option), selected = keyOf(option) == draftKey,
                            onSelect = { draftKey = keyOf(option) })
                    }
                }
                matching.groupBy(familyOf).forEach { (group, options) ->
                    stickyHeader(key = "family-$group") {
                        Text(group, color = colors.foregroundSecondary,
                            modifier = Modifier.fillMaxWidth().background(colors.surfaceElevated)
                                .padding(vertical = 8.dp).semantics { heading() })
                    }
                    items(options, key = { "style-${keyOf(it)}" }) { option ->
                        // A list row (owner, 2026-12-25): the style itself on the left, its name in the middle, and a
                        // radio on the right. Each row shows its own small preview; only visible rows are drawn.
                        val picked = keyOf(option) == draftKey
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth().heightIn(min = 64.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                .background(if (picked) colors.accent.copy(alpha = 0.10f) else colors.foreground.copy(alpha = 0.03f))
                                .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { draftKey = keyOf(option) }
                                .semantics { this.selected = picked }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.foundation.layout.Box(Modifier.width(84.dp).heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) { previewOf(option) }
                            Text(labelOf(option), color = colors.foreground, fontSize = 15.sp, fontWeight = if (picked) androidx.compose.ui.text.font.FontWeight.W700 else androidx.compose.ui.text.font.FontWeight.W500,
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                            androidx.compose.material3.RadioButton(selected = picked, onClick = { draftKey = keyOf(option) },
                                colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = colors.accent, unselectedColor = colors.foregroundSecondary))
                        }
                    }
                    /* Previous row: ChatyPreviewRadioRow with the preview drawn under the picked row only. */
                }
            }
        }
    }
}

/** Session recents first, then existing registry order. No popularity or personal-favourite claim. */
internal fun <T> conversationQuickPicks(values: List<T>, keyOf: (T) -> String, recents: List<String>, count: Int): List<T> {
    val byKey = values.associateBy(keyOf)
    return (recents.mapNotNull(byKey::get) + values).distinctBy(keyOf).take(count.coerceAtLeast(0))
}

// Superseded source retained inactive:
//         if (quickPickCount > 0) {
//     if (choicesOpen) ChatySelectionModal(

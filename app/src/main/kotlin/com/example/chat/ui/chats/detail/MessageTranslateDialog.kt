package com.example.chat.ui.chats.detail

import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import com.example.chat.ui.kit.chatyDepth
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyTaskField
import com.example.chat.ui.kit.ChatyTextButton

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.example.chat.core.translate.ChatTranslationPolicy
import com.example.chat.data.translate.GTranslateClient
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.theme.LocalAppColors

/** Chaty #35 / GTranslate: online per-message translation. One place to choose both languages:
 *  From (or Detect) and To sit at the top, the original below them, and the result with the pair it
 *  was translated between. Failures are stated plainly with a retry. */
@Composable
fun MessageTranslateDialog(
    sourceText: String,
    targetLanguage: ChatTranslationPolicy.Language,
    client: GTranslateClient,
    onDismiss: () -> Unit,
    isSourceEligible: () -> Boolean = { true },
    /** Called when the person picks another To language, so it is remembered for next time. */
    onTargetChanged: (ChatTranslationPolicy.Language) -> Unit = {},
) {
    val colors = LocalAppColors.current
    val currentEligibility by androidx.compose.runtime.rememberUpdatedState(isSourceEligible)
    var source by rememberSaveable(sourceText) { mutableStateOf(ChatTranslationPolicy.DETECT) }
    var target by rememberSaveable(sourceText) { mutableStateOf(targetLanguage.code) }
    var picking by remember { mutableStateOf<String?>(null) }
    // Choosing Translate is the go-ahead, so it translates straight away (owner, 2026-12-25).
    var approved by remember(sourceText) { mutableStateOf(true) }
    var retry by remember(sourceText) { mutableStateOf(0) }
    val result by produceState<Result<GTranslateClient.Translation>?>(initialValue = null, sourceText, source, target, approved, retry) {
        value = null
        if (approved) {
            value = try {
                check(currentEligibility()) { "This message is no longer available for translation." }
                val translated = client.translateFrom(sourceText, target, source)
                check(currentEligibility()) { "This message is no longer available for translation." }
                Result.success(translated)
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                Result.failure(error)
            }
        }
    }
    val detected = result?.getOrNull()?.source
    val fromLabel = if (source == ChatTranslationPolicy.DETECT)
        ChatTranslationPolicy.labelFor(detected)?.let { "$it (detected)" } ?: "Detect language"
        else ChatTranslationPolicy.labelFor(source) ?: source
    val toLabel = ChatTranslationPolicy.labelFor(target) ?: target
    ChatyConfirmationDialog(
        onDismissRequest = onDismiss,
        title = { Text("Translate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // From and To in one bar, with a swap between them.
                // One line (owner, 2026-12-25): [From ▾]  (swap)  [To ▾], all centred on the same line.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanguageChip("From", fromLabel, Modifier.weight(1f)) { picking = "from" }
                    val swapFrom = if (source == ChatTranslationPolicy.DETECT) detected?.takeIf { ChatTranslationPolicy.supported(it) } else source
                    var spun by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                    val spin by androidx.compose.animation.core.animateFloatAsState(spun, androidx.compose.animation.core.spring(0.6f, 300f), label = "swapSpin")
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(colors.accent.copy(alpha = if (swapFrom != null) 0.16f else 0.06f))
                            .selectable(selected = false, enabled = swapFrom != null, role = Role.Button, onClick = {
                                if (swapFrom != null) { spun += 180f; val old = target; target = swapFrom; source = old; onTargetChanged(ChatTranslationPolicy.languages.first { it.code == swapFrom }) }
                            }),
                        contentAlignment = Alignment.Center,
                    ) {
                        ChatyIcon(ChatyIconId.sync, semanticLabel = "Swap languages", color = if (swapFrom != null) colors.accent else colors.foregroundSecondary,
                            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = spin })
                    }
                    LanguageChip("To", toLabel, Modifier.weight(1f)) { picking = "to" }
                }
                // Only the languages and the translation are shown (owner, 2026-12-25).
                when {
                    result == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(end = 10.dp).height(20.dp), strokeWidth = 2.dp)
                        Text("Translating…", color = colors.foregroundSecondary)
                    }
                    result!!.isSuccess -> Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.accent.copy(alpha = 0.10f)).padding(14.dp),
                    ) {
                        Text(result!!.getOrThrow().text, color = colors.foreground, fontSize = 16.sp)
                    }
                    else -> Text(
                        result!!.exceptionOrNull()?.message ?: "Translation failed.",
                        color = colors.foreground,
                    )
                }
            }
        },
        confirmButton = {
            // A big, easy Translate button (owner, 2026-12-25).
            if (!approved) androidx.compose.material3.Button(onClick = { approved = true }, shape = RoundedCornerShape(24.dp),
                modifier = Modifier.height(48.dp).widthIn(min = 140.dp)) { Text("Translate", fontWeight = FontWeight.SemiBold) }
            else if (result?.isFailure == true) com.example.chat.ui.kit.ChatyTextButton(label = "Retry", onClick = { retry += 1 })
            else com.example.chat.ui.kit.ChatyTextButton(label = "Close", onClick = onDismiss)
        },
        dismissButton = { com.example.chat.ui.kit.ChatyTextButton(label = "Cancel", onClick = onDismiss) },
    )
    picking?.let { which ->
        TranslatorLanguageDialog(
            current = if (which == "from") source else target,
            title = if (which == "from") "Translate from" else "Translate to",
            allowDetect = which == "from",
            onPick = { picked ->
                if (which == "from") source = picked.code
                else { target = picked.code; onTargetChanged(picked) }
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun LanguageChip(caption: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    // A single-line pill: the language and a small arrow, so From, swap and To sit on one line.
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(colors.foreground.copy(alpha = 0.07f))
            .selectable(selected = false, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$caption: $label" }
            .padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = colors.foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        ChatyIcon(ChatyIconId.chevronDown, semanticLabel = null, color = colors.foregroundSecondary, modifier = Modifier.size(18.dp))
    }
}

/** Bundled target list and on-device search; translations themselves remain online. */
@Composable
fun TranslatorLanguageDialog(
    current: String,
    onPick: (ChatTranslationPolicy.Language) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Translator language",
    /** Adds Detect language at the top, for the From side. */
    allowDetect: Boolean = false,
) {
    val colors = LocalAppColors.current
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { ChatTranslationPolicy.searchLanguages(query) }
    val selected = ChatTranslationPolicy.languages.firstOrNull { it.code == current }
    val shape = RoundedCornerShape(10.dp)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(max = maxHeight * 0.80f)
                    // .shadow(20.dp, shape).clip(shape).background(colors.surfaceElevated),
                    .chatyDepth(20.dp, shape).clip(shape).background(colors.surfaceElevated),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(title, color = colors.foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${ChatTranslationPolicy.languages.size} languages · Translations use the internet",
                        color = colors.foregroundSecondary, fontSize = 13.sp)
                    // The shared Chaty search field, the same one Home and Tasks use, with its own clear button.
                    androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = (-16).dp.coerceAtLeast(0.dp))) {
                        com.example.chat.ui.chats.home.HomeSearchField(
                            theme = com.example.chat.ui.theme.LocalThemeConfig.current,
                            value = query, onValueChange = { query = it }, hint = "Search languages",
                            focusRequester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() },
                            inlineHeader = true,
                        )
                    }
                }
                LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                    if (allowDetect && query.isBlank()) item(key = "detect") {
                        val detect = ChatTranslationPolicy.Language(ChatTranslationPolicy.DETECT, "Detect language", "Works it out from the message")
                        TranslatorLanguageRow(detect, current == ChatTranslationPolicy.DETECT) { onPick(detect); onDismiss() }
                    }
                    if (query.isBlank() && selected != null) {
                        item(key = "selected-heading") { LanguageSection("Selected") }
                        item(key = "selected-row") { TranslatorLanguageRow(selected, true) { onPick(selected); onDismiss() } }
                    }
                    item(key = "results-heading") {
                        LanguageSection(if (query.isBlank()) "All languages" else "${results.size} results")
                    }
                    if (results.isEmpty()) item(key = "no-results") {
                        Text("No languages found. Try another name or language code.",
                            Modifier.padding(horizontal = 20.dp, vertical = 24.dp), color = colors.foregroundSecondary)
                    }
                    items(results, key = { it.code }) { language ->
                        TranslatorLanguageRow(language, language.code == current) { onPick(language); onDismiss() }
                    }
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(colors.borderSubtle))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                    ChatyTextButton(onClick = onDismiss, label = "Close", icon = Icons.Rounded.Close)
                }
            }
        }
    }
}

@Composable
private fun LanguageSection(label: String) {
    Text(label, Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        color = LocalAppColors.current.foregroundSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun TranslatorLanguageRow(language: ChatTranslationPolicy.Language, selected: Boolean, onSelect: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(language.label, color = colors.foreground, fontSize = 15.sp)
            Text("${language.nativeLabel} · ${language.code}", color = colors.foregroundSecondary, fontSize = 12.sp)
        }
        if (selected) ChatyIcon(ChatyIconId.check, semanticLabel = null, color = colors.accent)
    }
}

// Complete original-line retention for review (inactive).
            //             if (!approved) TextButton(onClick = { approved = true }) { Text("Translate") }
            //             else if (result?.isFailure == true) TextButton(onClick = { retry += 1 }) { Text("Retry") }
            //             else TextButton(onClick = onDismiss) { Text("Close") }
        //         dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },

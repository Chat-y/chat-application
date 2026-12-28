package com.example.chat.ui.kit

import androidx.compose.ui.draw.shadow
import com.example.chat.ui.kit.liquidglass.liquidGlassSurface
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.theme.LocalAppColors

/** Layout policy shared with compact headers; these are minimums, not fixed text heights. */
enum class ChatyFieldDensity { Standard, CompactHeader }

/** Shared field metrics. Existing task-field defaults remain unchanged. */
object ChatyFieldMetrics {
    val borderWidth = 1.dp
    val inset = 14.dp
    val gap = 6.dp
    val iconGap = 12.dp
    val lineHeight = 54.dp
    val areaHeight = 104.dp
    val textSize = 15.sp
    val textLeading = 22.sp
    val supportingSize = 12.sp
    val compactHeight = 48.dp
    fun verticalInset(density: ChatyFieldDensity) = if (density == ChatyFieldDensity.CompactHeader) 0.dp else inset
    fun minimumHeight(singleLine: Boolean, density: ChatyFieldDensity = ChatyFieldDensity.Standard) =
        if (!singleLine) areaHeight else if (density == ChatyFieldDensity.CompactHeader) compactHeight else lineHeight
}

/**
 * Shared editable field, search input and text-area chrome. Callers retain all validation,
 * IME, privacy, truncation, debounce, persistence and focus policy. No validation is inferred.
 * [errorMessage] is a caller-approved visible error; [statusMessage] can describe real async work.
 * AuthTextField remains the specialized auth editor and is not replaced by this control.
 */
@Composable
fun ChatyTaskField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    label: String? = null,
    accessibilityLabel: String? = null,
    supportingText: String? = null,
    errorMessage: String? = null,
    statusMessage: String? = null,
    readOnly: Boolean = false,
    minLines: Int = if (singleLine) 1 else 3,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Next else ImeAction.Default),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    density: ChatyFieldDensity = ChatyFieldDensity.Standard,
    emphasizeFocus: Boolean = false,
    styleDisabled: Boolean = false,
    textArea: Boolean = !singleLine,
    // Compatibility with the held Tasks search API. Non-null imeAction overrides keyboardOptions.imeAction.
    imeAction: ImeAction? = null,
) {
    val c = LocalAppColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val fieldShape = androidx.compose.foundation.shape.RoundedCornerShape(
        if (com.example.chat.ui.theme.LocalChatyForm.current.id == com.example.chat.ui.theme.ChatyFormId.Crisp) 8.dp else 18.dp)
    // Semantics and the caller modifier stay on the actual editor, not an outer layout.
    BasicTextField(
        value = value, onValueChange = onValueChange, enabled = enabled, readOnly = readOnly,
        singleLine = singleLine, minLines = minLines, maxLines = maxLines,
        textStyle = TextStyle(color = if (enabled || !styleDisabled) c.foreground else c.disabledForeground,
            fontSize = ChatyFieldMetrics.textSize, lineHeight = ChatyFieldMetrics.textLeading),
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = imeAction?.let { keyboardOptions.copy(imeAction = it) } ?: keyboardOptions, keyboardActions = keyboardActions,
        visualTransformation = visualTransformation, interactionSource = interactionSource,
        modifier = modifier.fillMaxWidth().semantics {
            contentDescription = accessibilityLabel ?: label ?: placeholder
            errorMessage?.let { error(it) }
            statusMessage?.let { stateDescription = it }
        },
        decorationBox = { input ->
            // Chaty field (owner, 2026-12-25: fields looked like plain form tags). A soft filled tile with no hard line at
            // rest; on focus an accent ring and a faint accent glow ease in, and the label takes the accent.
            val ring by androidx.compose.animation.animateColorAsState(
                if (errorMessage != null) c.error else if (focused && enabled) c.accent else c.foreground.copy(alpha = 0.05f),
                androidx.compose.animation.core.tween(180), label = "fieldRing")
            val glow by androidx.compose.animation.core.animateFloatAsState(if (focused && enabled) 1f else 0f, androidx.compose.animation.core.tween(220), label = "fieldGlow")
            Column {
                Row(
                    Modifier
                        .then(if (glow > 0.01f) Modifier.shadow((6f * glow).dp, fieldShape, ambientColor = c.accent, spotColor = c.accent) else Modifier)
                        .clip(fieldShape).background(if (enabled || !styleDisabled) chatyTileColor() else c.disabled)
                        .border(if (focused) 1.5.dp else ChatyFieldMetrics.borderWidth, ring, fieldShape)
                        .heightIn(min = ChatyFieldMetrics.minimumHeight(!textArea, density)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Trailing touch controls stay outside the padded editor lane (Tasks v2).
                    Row(Modifier.weight(1f).padding(horizontal = ChatyFieldMetrics.inset,
                        vertical = ChatyFieldMetrics.verticalInset(density)), verticalAlignment = Alignment.CenterVertically) {
                    leadingIcon?.let {
                        CompositionLocalProvider(LocalContentColor provides c.foregroundSecondary) { it() }
                        Spacer(Modifier.width(ChatyFieldMetrics.iconGap))
                    }
                    Column(Modifier.weight(1f)) {
                        label?.let { Text(it, color = if (focused && enabled) c.accent else c.foregroundSecondary, fontSize = ChatyFieldMetrics.supportingSize, fontWeight = androidx.compose.ui.text.font.FontWeight.W600) }
                        androidx.compose.foundation.layout.Box {
                            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder,
                                color = c.foregroundSecondary, fontSize = ChatyFieldMetrics.textSize)
                            input()
                        }
                    }
                    }
                    trailingIcon?.let {
                        CompositionLocalProvider(LocalContentColor provides c.foregroundSecondary) { it() }
                    }
                }
                // Error/support/status remain visible when disabled/read-only and never clear input.
                val message = errorMessage ?: statusMessage ?: supportingText
                if (message != null) {
                    Spacer(Modifier.height(ChatyFieldMetrics.gap))
                    Text(message, color = if (errorMessage != null) c.error else c.foregroundSecondary,
                        fontSize = ChatyFieldMetrics.supportingSize)
                }
            }
        },
    )
}

// Previous field implementation retained inactive for review.
// /** Chaty field chrome, with the editable text semantics and IME supplied by BasicTextField. */
// @Composable
// fun ChatyTaskField(
//     value: String,
//     onValueChange: (String) -> Unit,
//     placeholder: String,
//     enabled: Boolean,
//     modifier: Modifier = Modifier,
//     singleLine: Boolean = true,
//     leadingIcon: (@Composable () -> Unit)? = null,
// ) {
//     val c = LocalAppColors.current
//     BasicTextField(
//         value = value, onValueChange = onValueChange, enabled = enabled,
//         singleLine = singleLine, minLines = if (singleLine) 1 else 3,
//         textStyle = TextStyle(color = c.foreground, fontSize = 15.sp, lineHeight = 22.sp),
//         cursorBrush = SolidColor(c.accent),
//         keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Next else ImeAction.Default),
//         modifier = modifier.fillMaxWidth().semantics { contentDescription = placeholder },
//         decorationBox = { input ->
//             Row(
//                 Modifier.clip(ChatyModalShape).background(c.inputFill)
//                     .border(1.dp, c.inputBorder, ChatyModalShape)
//                     .heightIn(min = if (singleLine) 54.dp else 104.dp).padding(14.dp),
//                 verticalAlignment = Alignment.CenterVertically,
//             ) {
//                 leadingIcon?.let {
//                     CompositionLocalProvider(LocalContentColor provides c.foregroundSecondary) { it() }
//                     Spacer(Modifier.width(12.dp))
//                 }
//                 androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
//                     if (value.isEmpty()) Text(placeholder, color = c.foregroundSecondary, fontSize = 15.sp)
//                     input()
//                 }
//             }
//         },
//     )
// }
//

/** App-token choice/action tile. Selection is exposed to accessibility, not drawn as a stock chip. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatyChoiceTile(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    prominent: Boolean = false,
    role: Role = Role.Button,
    compact: Boolean = false,
    leadingIcon: ChatyIconId? = null,
    supportingText: String? = null,
    errorMessage: String? = null,
    statusMessage: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val c = LocalAppColors.current
    val filled = prominent || selected
    val stillTile = rememberChatyReduceMotion()
    // Picking a tile rounds it into a full pill and fills it; the others keep their softer corners.
    val round by androidx.compose.animation.core.animateFloatAsState(if (filled) 24f else 13f,
        ChatySprings.toggle.specOrSnap(stillTile), label = "choiceCorner")
    val tileShape = androidx.compose.foundation.shape.RoundedCornerShape(round.coerceAtLeast(0f).dp)
    val container by androidx.compose.animation.animateColorAsState(
        if (prominent && !enabled) c.disabled else if (filled) c.accent else chatyTileColor(),
        ChatySprings.release.specOrSnap(stillTile), label = "choiceFill")
    Row(
        modifier
            .then(if (errorMessage != null || statusMessage != null) Modifier.semantics {
                errorMessage?.let { error(it) }
                statusMessage?.let { stateDescription = it }
            } else Modifier)
            .then(if (chatyGlassOn()) Modifier.liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.Pill, tileShape, interactive = true, tintOverride = if (filled) container.copy(alpha = 1f) else null)
                else Modifier.clip(tileShape).background(container))
//             .then(if (role == Role.Checkbox) Modifier.toggleable(value = selected, enabled = enabled, role = role, onValueChange = { onClick() })
//                 else Modifier.selectable(selected = selected, enabled = enabled, role = role, onClick = onClick))
            .then(if (onLongClick != null) Modifier.semantics { this.selected = selected }
                .combinedClickable(enabled = enabled, role = role, onClick = onClick,
                    onLongClickLabel = onLongClickLabel, onLongClick = onLongClick)
                else if (role == Role.Checkbox) Modifier.toggleable(value = selected, enabled = enabled, role = role, onValueChange = { onClick() })
                else Modifier.selectable(selected = selected, enabled = enabled, role = role, onClick = onClick))
            .sizeIn(minWidth = 48.dp, minHeight = 40.dp).padding(horizontal = if (compact) 4.dp else 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val promFill = if (enabled) c.accent else c.disabled
        val foreground = if (!enabled) (if (prominent) chatyReadableOn(promFill, c.foregroundSecondary, c.foreground) else c.disabledForeground) else if (prominent) chatyReadableOn(promFill, c.onAccent, c.foreground) else if (selected) chatyReadableOn(c.accent, c.onAccent, c.foreground) else c.foreground
        // Semantic IDs resolve through the active app icon pack, including future defaults.
        val actionIcon = leadingIcon ?: when (label) {
            "Apply" -> ChatyIconId.check
            "Cancel" -> ChatyIconId.close
            else -> null
        }
        if (actionIcon != null) {
            ChatyIcon(actionIcon, size = 18.dp, color = foreground)
            Spacer(Modifier.width(if (compact) 4.dp else 8.dp))
        }
        val message = errorMessage ?: statusMessage ?: supportingText
        if (message == null) {
            Text(label, color = foreground,
                fontSize = 13.sp, fontWeight = if (filled) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, softWrap = false)
        } else Column {
            Text(label, color = foreground, fontSize = 13.sp,
                fontWeight = if (filled) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, softWrap = false)
            Text(message, color = if (filled) foreground else if (errorMessage != null) c.error else c.foregroundSecondary, fontSize = 12.sp,
                maxLines = 1, softWrap = false)
        }
    }
}

private fun chatyContrast(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** Label colour for text on [bg]: the preferred theme token when it reaches 4.5:1, otherwise the first fallback
 *  token that does, otherwise black or white (whichever contrasts more). Prominent buttons use it so "Apply" stays
 *  readable on any accent (white on the dark theme's turquoise was 2.2:1). */
internal fun chatyReadableOn(bg: Color, preferred: Color, fallback: Color): Color {
    for (c in listOf(preferred, fallback)) if (chatyContrast(c, bg) >= 4.5f) return c
    return if (chatyContrast(Color.Black, bg) >= chatyContrast(Color.White, bg)) Color.Black else Color.White
}

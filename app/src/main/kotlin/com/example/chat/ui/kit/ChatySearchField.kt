package com.example.chat.ui.kit

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors

/**
 * Search field for the Chaty UI system.
 *
 * Same control Home already renders: the shared [ChatyTaskField] with a search icon, a clear
 * action that only appears when there is something to clear, an optional close action, a search
 * IME action, and the compact header density when it sits inside a header lane.
 *
 * The caller keeps the query, the focus requester and what closing means. This does not own a
 * search: Home keeps its query in the header controller so it survives page disposal, and that
 * stays true.
 */
@Composable
fun ChatySearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    inlineHeader: Boolean = false,
    onClose: (() -> Unit)? = null,
    enabled: Boolean = true,
    accessibilityLabel: String = hint,
    horizontalPadding: Int = 16,
) {
    val colors = LocalAppColors.current
    ChatyTaskField(
        value = value,
        onValueChange = onValueChange,
        placeholder = hint,
        enabled = enabled,
        density = if (inlineHeader) ChatyFieldDensity.CompactHeader else ChatyFieldDensity.Standard,
        accessibilityLabel = accessibilityLabel,
        label = if (inlineHeader) null else accessibilityLabel,
        modifier = modifier
            .padding(
                start = horizontalPadding.dp,
                end = horizontalPadding.dp,
                top = if (inlineHeader) 0.dp else 2.dp,
                bottom = if (inlineHeader) 0.dp else 8.dp,
            )
            .focusRequester(focusRequester),
        leadingIcon = {
            ChatyIcon(ChatyIconId.search, semanticLabel = null, color = colors.foregroundSecondary)
        },
        trailingIcon = {
            Row {
                if (value.isNotEmpty()) {
                    ChatyIconButton(
                        icon = ChatyIconId.close,
                        onClick = { onValueChange("") },
                        contentDescription = "Clear search",
                        tint = colors.foregroundSecondary,
                        iconSize = 20.dp,
                    )
                }
                if (onClose != null) {
                    ChatyIconButton(
                        icon = ChatyIconId.back,
                        onClick = onClose,
                        contentDescription = "Close search",
                        tint = colors.foregroundSecondary,
                        iconSize = 20.dp,
                    )
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        singleLine = true,
    )
}

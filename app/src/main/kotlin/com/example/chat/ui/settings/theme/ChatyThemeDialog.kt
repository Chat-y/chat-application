package com.example.chat.ui.settings.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.ui.kit.ChatyActionButton
import com.example.chat.ui.kit.ChatyAdaptiveLogic
import com.example.chat.ui.kit.ChatyModalShape
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.chatyDepth
import com.example.chat.ui.kit.rememberAdaptiveWindowSize
import com.example.chat.ui.theme.LocalAppColors

/**
 * The theme dialog for the Chaty UI system: a centred modal with a header, a preview slot, the
 * controls, and one apply and one cancel action.
 *
 * The shape and the width follow the rules the app already set: the modal radius token, a width
 * capped by the adaptive modal rule rather than a hard-coded dp, and a height capped at 80% of the
 * window so a long palette list cannot push the actions off screen.
 *
 * Apply is a separate decision from changing a colour: the content stages values, the footer
 * commits them. That is how the theme editor already behaves, and it is what makes a preview
 * honest.
 */
@Composable
fun ChatyThemeDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Theme",
    applyLabel: String = "Apply",
    dismissLabel: String = "Cancel",
    applyEnabled: Boolean = true,
    preview: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    val colors = LocalAppColors.current
    val window = rememberAdaptiveWindowSize()
    val width = ChatyAdaptiveLogic.adaptiveModalWidth(window.widthDp).dp
    val maxHeight = (window.heightDp * 0.8f).dp
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = modifier
                    .widthIn(max = width)
                    .fillMaxWidth()
                    .clip(ChatyModalShape)
                    .chatyDepth(20.dp, ChatyModalShape)
                    .background(colors.surfaceElevated)
                    .heightIn(max = maxHeight),
            ) {
                Box(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 8.dp)) {
                    ChatyText(
                        text = title,
                        tone = com.example.chat.ui.kit.ChatyTextTone.Primary,
                        size = 17.sp,
                        weight = FontWeight.W700,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (preview != null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) { preview() }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    content = content,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatyTextButton(onClick = onDismissRequest, label = dismissLabel)
                    ChatyActionButton(onClick = onApply, enabled = applyEnabled, label = applyLabel)
                }
            }
        }
    }
}

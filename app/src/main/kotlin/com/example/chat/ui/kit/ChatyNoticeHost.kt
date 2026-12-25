package com.example.chat.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalThemeConfig

/**
 * Where Chaty shows a short note about something that just happened, such as a setting that changed.
 * Wherever it is placed, the note appears at the top of the screen, under the page title, above every
 * bar and button, so a floating bottom bar can never hide it. An action such as Undo sits on the right.
 */
@Composable
fun ChatyNoticeHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    if (hostState.currentSnackbarData == null) return
    val density = LocalDensity.current
    val top = with(density) { WindowInsets.statusBars.getTop(this) + 68.dp.roundToPx() }
    val placement = object : PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
            IntOffset((windowSize.width - popupContentSize.width) / 2, top)
    }
    Popup(popupPositionProvider = placement, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
        SnackbarHost(hostState, modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 14.dp)) { ChatyNotice(it) }
    }
}

@Composable
private fun ChatyNotice(data: SnackbarData) {
    val colors = LocalAppColors.current
    val dark = LocalThemeConfig.current.isDark
    val shape = RoundedCornerShape(20.dp)
    val fill = lerp(colors.surface, colors.primary, if (dark) 0.10f else 0.05f)
    Row(
        Modifier.fillMaxWidth().chatyDepth(10.dp, shape).clip(shape).background(fill)
            .border(1.dp, colors.foreground.copy(alpha = if (dark) 0.10f else 0.06f), shape)
            .heightIn(min = 56.dp).padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatyIcon(ChatyIconId.check, size = 20.dp, color = colors.primary)
        Spacer(Modifier.width(12.dp))
        Text(data.visuals.message, Modifier.weight(1f), color = colors.foreground, fontSize = 14.sp, lineHeight = 19.sp,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
        val action = data.visuals.actionLabel
        if (action != null) ChatyTextButton(onClick = { data.performAction() }, label = action)
        else Spacer(Modifier.width(10.dp))
    }
}

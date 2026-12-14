package com.example.chat.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.core.theme.argbWithAlpha
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalThemeConfig

/**
 * The one filter chip for the Chaty UI system.
 *
 * Extracted from the chip that Home's filter strip already renders, with its selected and
 * unselected colour rules kept exactly: an accent tint at 18% with a 35% border when selected,
 * the card colour when not. The four shapes come from the tab-bubble styles the app already
 * ships, so a style that drew a capsule still draws a capsule.
 *
 * Replaces the Material FilterChip, which brings its own height, ripple, border and type scale.
 * The 48dp minimum height is a touch-target floor, not a look: it matches the existing strip.
 */
enum class ChatyChipShape { Capsule, Rounded, Square, Segmented }

@Composable
fun ChatyFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: ChatyChipShape = ChatyChipShape.Capsule,
    leadingIcon: ChatyIconId? = null,
    trailingIcon: ChatyIconId? = null,
    enabled: Boolean = true,
    labelSize: TextUnit = 13.sp,
) {
    val colors = LocalAppColors.current
    val theme = LocalThemeConfig.current
    val accent = Color(theme.accentColor)
    val radius = when (shape) {
        ChatyChipShape.Capsule -> RoundedCornerShape(20.dp)
        ChatyChipShape.Rounded -> RoundedCornerShape(14.dp)
        ChatyChipShape.Square -> RoundedCornerShape(6.dp)
        ChatyChipShape.Segmented -> RoundedCornerShape(6.dp)
    }
    val fill = when {
        !enabled -> colors.surfaceSecondary
        selected -> Color(argbWithAlpha(theme.accentColor, 0.18))
        else -> colors.surfaceSecondary
    }
    val borderColor = when {
        !enabled -> colors.borderSubtle
        selected -> Color(argbWithAlpha(theme.accentColor, 0.35))
        else -> colors.surface
    }
    val contentColor = when {
        !enabled -> colors.disabledForeground
        selected -> accent
        else -> colors.foregroundSecondary
    }
    val fade = tween<Color>(durationMillis = motionDurationMs(ChatyMotionSpec.FAST_MS))
    val animatedFill by animateColorAsState(fill, fade, label = "chatyChipFill")
    val animatedBorder by animateColorAsState(borderColor, fade, label = "chatyChipBorder")
    Row(
        modifier = modifier
            .background(animatedFill, radius)
            .border(1.dp, animatedBorder, radius)
            .heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (leadingIcon != null) {
            ChatyIcon(leadingIcon, semanticLabel = null, color = contentColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        ChatyText(
            text = label,
            tone = ChatyTextTone.Primary,
            color = contentColor,
            size = labelSize,
            weight = if (selected) FontWeight.W700 else FontWeight.W500,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        if (trailingIcon != null) {
            Spacer(Modifier.width(6.dp))
            ChatyIcon(trailingIcon, semanticLabel = null, color = contentColor, modifier = Modifier.size(16.dp))
        }
    }
}

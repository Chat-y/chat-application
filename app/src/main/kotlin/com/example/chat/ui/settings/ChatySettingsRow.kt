package com.example.chat.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.kit.ChatyTextTone
import com.example.chat.ui.theme.LocalAppColors

/**
 * One settings row: a leading icon in a fixed box, a title, an optional quieter subtitle, and a
 * trailing control or a chevron.
 *
 * Geometry is the one Settings already uses (44dp icon box, 16sp bold title, 14sp subtitle) so a
 * migrated row looks the same as the rows beside it. The whole row is one accessibility node with
 * a Button role, which is why the trailing slot must not contain a second interactive control:
 * use [ChatyAnimatedSwitch] through [ChatySwitchRow] for a toggle row, which owns the single
 * toggle target instead.
 *
 * The chevron mirrors in a right-to-left layout; a chevron that always points right is a small
 * thing that reads as broken in Arabic.
 */
@Composable
fun ChatySettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ChatyIconId? = null,
    /**
     * A caller-drawn leading slot for the screens that already render their own glyph (the real
     * settings landing passes a pack-aware icon chosen by the user's icon pack, which is not a
     * fixed ChatyIconId). Used only when [leadingIcon] is null, inside the same 44 dp box.
     */
    leading: (@Composable () -> Unit)? = null,
    leadingTint: Color = LocalAppColors.current.primary,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalAppColors.current
    val base = if (onClick != null && enabled) {
        modifier.semantics(mergeDescendants = true) {}.clickable(role = Role.Button, onClick = onClick)
    } else {
        modifier
    }
    Row(
        base.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                ChatyIcon(
                    leadingIcon,
                    semanticLabel = null,
                    color = if (enabled) leadingTint else colors.disabledForeground,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
        } else if (leading != null) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            ChatyText(
                text = title,
                tone = if (enabled) ChatyTextTone.Primary else ChatyTextTone.Disabled,
                size = 16.sp,
                weight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                ChatyText(
                    text = subtitle,
                    tone = ChatyTextTone.Secondary,
                    size = 14.sp,
                    lineHeight = 17.5.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) {
            trailing()
        } else if (showChevron && onClick != null) {
            val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
            ChatyIcon(
                ChatyIconId.chevronRight,
                semanticLabel = null,
                color = colors.foregroundSecondary,
                modifier = Modifier.size(20.dp).scale(scaleX = if (mirrored) -1f else 1f, scaleY = 1f),
            )
        }
    }
}

/**
 * A settings row whose trailing control is a switch. The row itself is the toggle target and the
 * switch is visual only, so TalkBack announces one control with a state, not a row and a switch
 * that do the same thing.
 */
@Composable
fun ChatySwitchRow(
    title: String,
    value: Boolean,
    onValueChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ChatyIconId? = null,
    leadingTint: Color = LocalAppColors.current.primary,
    enabled: Boolean = true,
) {
    ChatySettingsRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        leadingIcon = leadingIcon,
        leadingTint = leadingTint,
        showChevron = false,
        enabled = enabled,
        onClick = if (enabled) ({ onValueChange(!value) }) else null,
        trailing = {
            ChatyAnimatedSwitch(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                // The row owns the gesture and the announcement; the switch must not repeat them.
                interactive = false,
            )
        },
    )
}

package com.example.chat.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors

/**
 * The one icon-button for the Chaty UI system: a 48dp touch target around a token-sized glyph.
 *
 * Replaces the Material IconButton in the chat path. Three things the Material one does not do
 * here: the press transform is the shared motion token and honours reduce-motion, the tint
 * defaults to the theme foreground instead of LocalContentColor, and the accessible name is the
 * caller's description rather than a nullable content description that silently drops.
 * The visual stays inside the target, so the target is never smaller than 48dp even at a
 * smaller glyph size.
 */
@Composable
fun ChatyIconButton(
    icon: ChatyIconId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    enabled: Boolean = true,
    tint: Color = LocalAppColors.current.foreground,
    iconSize: Dp = 24.dp,
    touchTarget: Dp = 48.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) ChatyMotionSpec.ACTIVE_ICON_SCALE else 1f,
        animationSpec = tween(durationMillis = motionDurationMs(ChatyMotionSpec.INSTANT_MS), easing = ChatyMotionSpec.microPress),
        label = "chatyIconButtonPress",
    )
    Box(
        modifier = modifier
            .size(touchTarget)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
            ChatyIcon(
                icon,
                semanticLabel = contentDescription,
                color = if (enabled) tint else LocalAppColors.current.disabledForeground,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

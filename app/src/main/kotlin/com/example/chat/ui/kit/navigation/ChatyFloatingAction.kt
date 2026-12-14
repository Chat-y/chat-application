package com.example.chat.ui.kit.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyMotionSpec
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.kit.chatyDepth
import com.example.chat.ui.kit.motionDurationMs
import com.example.chat.ui.theme.LocalAppColors

/** One action behind a floating action button. */
data class ChatyFabAction(
    val id: String,
    val label: String,
    val icon: ChatyIconId,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

/**
 * The floating action for the Chaty UI system.
 *
 * Two shapes, because the app uses two: a single action, and a single action that reveals a short
 * list of labelled actions above itself. Both share the press transform, the theme depth and the
 * accessible name, and both honour reduce-motion, which the current per-destination button does
 * one call site at a time.
 *
 * The label is drawn beside a revealed action rather than under the icon, so a list of five does
 * not need five rows of text height. Nothing here decides which action belongs to a destination:
 * the shell passes the list, so a new destination cannot accidentally inherit the wrong one.
 */
@Composable
fun ChatyFloatingAction(
    icon: ChatyIconId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    containerColor: Color = LocalAppColors.current.primary,
    contentColor: Color = LocalAppColors.current.onPrimary,
    size: Dp = 56.dp,
    enabled: Boolean = true,
    expanded: Boolean = false,
    actions: List<ChatyFabAction> = emptyList(),
) {
    val colors = LocalAppColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) ChatyMotionSpec.ACTIVE_SCALE else 1f,
        animationSpec = tween(durationMillis = motionDurationMs(ChatyMotionSpec.INSTANT_MS), easing = ChatyMotionSpec.microPress),
        label = "chatyFabPress",
    )
    val motion = motionDurationMs(ChatyMotionSpec.BASE_MS)
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Bottom) {
        AnimatedVisibility(
            visible = expanded && actions.isNotEmpty(),
            enter = fadeIn(tween(motion)) + scaleIn(tween(motion), initialScale = 0.8f),
            exit = fadeOut(tween(motion)) + scaleOut(tween(motion), targetScale = 0.8f),
        ) {
            Column(horizontalAlignment = Alignment.End) {
                actions.forEach { action ->
                    ChatyFabActionRow(action)
                    Spacer(Modifier.size(8.dp))
                }
            }
        }
        Box(
            modifier = Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .chatyDepth(4.5.dp, CircleShape)
                .clip(CircleShape)
                .background(if (enabled) containerColor else colors.disabled)
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = contentDescription,
                    onClick = onClick,
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            ChatyIcon(icon, semanticLabel = contentDescription, color = contentColor, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun ChatyFabActionRow(action: ChatyFabAction) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceElevated)
            .clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
            .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            ChatyIcon(
                action.icon,
                semanticLabel = null,
                color = if (action.enabled) colors.foreground else colors.disabledForeground,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            ChatyText(
                text = action.label,
                tone = if (action.enabled) com.example.chat.ui.kit.ChatyTextTone.Primary else com.example.chat.ui.kit.ChatyTextTone.Disabled,
                size = 13.sp,
                weight = FontWeight.W600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

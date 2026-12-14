package com.example.chat.ui.kit.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyDimens
import com.example.chat.ui.kit.ChatyMotionSpec
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.kit.motionDurationMs
import com.example.chat.ui.theme.LocalAppColors

/**
 * One destination in a Chaty bottom dock. The id is the app's destination id, not a position, so
 * a dock can show a subset of the pages and a tap still resolves to the right page.
 */
data class ChatyNavItem(
    val id: String,
    val label: String,
    val icon: ChatyIconId,
    val badgeCount: Int = 0,
    val enabled: Boolean = true,
)

/** How the selected item is marked. The recording decides which one ships; the app already has all four. */
enum class ChatyNavIndicator { Underline, Dot, Pill, None }

/**
 * The bottom dock for the Chaty UI system.
 *
 * This is the presentation only: items in, selection out by id. It does not know the destination
 * catalogue, the pager, or which page a tap belongs to, which is the separation the shell needs
 * once the dock shows four destinations that are not the whole page list.
 *
 * Items are weighted equally, so a dock of four and a dock of six both stay centred. The badge
 * reuses the unread pill's shape at a smaller size. The selected mark is drawn from the shared
 * indicator tokens, and the colour change is a token-timed fade that collapses to zero when the
 * platform asks for reduced motion.
 */
@Composable
fun ChatyBottomNavigation(
    items: List<ChatyNavItem>,
    selectedId: String?,
    onSelect: (ChatyNavItem) -> Unit,
    modifier: Modifier = Modifier,
    indicator: ChatyNavIndicator = ChatyNavIndicator.Underline,
    dockHeight: Dp = 64.dp,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = LocalAppColors.current.surface,
    showBorder: Boolean = true,
    centreAction: (@Composable () -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight)
            .clip(shape)
            .background(containerColor)
            .then(if (showBorder) Modifier.border(0.8.dp, colors.borderSubtle, shape) else Modifier),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(dockHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val centreIndex = if (centreAction != null && items.size >= 3) items.size / 2 else -1
            items.forEachIndexed { index, item ->
                if (index == centreIndex) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { centreAction?.invoke() }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    ChatyNavButton(
                        item = item,
                        selected = item.id == selectedId,
                        indicator = indicator,
                        onSelect = { onSelect(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatyNavButton(
    item: ChatyNavItem,
    selected: Boolean,
    indicator: ChatyNavIndicator,
    onSelect: () -> Unit,
) {
    val colors = LocalAppColors.current
    val tint by animateColorAsState(
        targetValue = when {
            !item.enabled -> colors.disabledForeground
            selected -> colors.primary
            else -> colors.foregroundSecondary
        },
        animationSpec = tween(durationMillis = motionDurationMs(ChatyMotionSpec.FAST_MS)),
        label = "chatyNavTint",
    )
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, enabled = item.enabled, role = Role.Tab, onClick = onSelect)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (indicator == ChatyNavIndicator.Underline) {
            Box(
                Modifier
                    .width(if (selected) ChatyDimens.navigationUnderlineWidthDp.dp else 0.dp)
                    .height(ChatyDimens.navigationUnderlineHeightDp.dp)
                    .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(if (selected) colors.primary else Color.Transparent),
            )
            Spacer(Modifier.height(2.dp))
        }
        Box(contentAlignment = Alignment.Center) {
            if (indicator == ChatyNavIndicator.Pill && selected) {
                Box(
                    Modifier
                        .size(width = 44.dp, height = 26.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.14f)),
                )
            }
            ChatyIcon(item.icon, semanticLabel = null, color = tint, modifier = Modifier.size(22.dp))
            if (item.badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .widthIn(min = 14.dp)
                        .height(14.dp)
                        .background(colors.error, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ChatyText(
                        text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString(),
                        color = colors.onError,
                        size = 8.sp,
                        weight = FontWeight.W700,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        ChatyText(
            text = item.label,
            color = tint,
            size = 10.sp,
            weight = if (selected) FontWeight.W700 else FontWeight.W500,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (indicator == ChatyNavIndicator.Dot) {
            Spacer(Modifier.height(2.dp))
            Box(
                Modifier
                    .size(if (selected) 4.5.dp else 0.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.primary else Color.Transparent),
            )
        }
    }
}

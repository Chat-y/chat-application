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
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.example.chat.ui.kit.ChatyElevation
import com.example.chat.ui.kit.ChatyMotionSpec
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.kit.motionDurationMs
import com.example.chat.ui.kit.chatyElevation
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
 * Items are weighted equally, so a dock of four and a dock of six both stay centred. Every
 * measurement comes from [ChatyDockSpec]: a 64 dp label row, a 22 dp glyph, a 12 sp label and a
 * solid 3 dp active mark. Three reference defects are corrected rather than copied there (a
 * label-only dock, a dotted active mark, and an 11 dp badge that cannot hold two digits). The
 * colour change is a token-timed fade that collapses to zero when the platform asks for reduced
 * motion.
 */
@Composable
fun ChatyBottomNavigation(
    items: List<ChatyNavItem>,
    selectedId: String?,
    onSelect: (ChatyNavItem) -> Unit,
    modifier: Modifier = Modifier,
    indicator: ChatyNavIndicator = ChatyNavIndicator.Underline,
    dockHeight: Dp = ChatyDockSpec.LABEL_ROW_DP.dp,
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
            // The dock is the one surface that is always above the content, so it sits at the raised
            // level instead of relying on a hairline border to separate it. chatyElevation tints from
            // the theme's shadow token with its 0.18 alpha floor, so this reads in light themes too.
            .chatyElevation(ChatyElevation.raised, shape)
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
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, enabled = item.enabled, role = Role.Tab, onClick = onSelect)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (indicator == ChatyNavIndicator.Underline) {
            // The active mark is solid, never dotted (defect D11), and it sits above the glyph
            // so it never moves the icon when the selection changes. Its height is reserved on
            // every item, selected or not, for the same reason.
            Box(
                Modifier
                    .width(ChatyDockSpec.INDICATOR_WIDTH_DP.dp)
                    .height(ChatyDockSpec.INDICATOR_HEIGHT_DP.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (selected) colors.primary else Color.Transparent),
            )
            Spacer(Modifier.height(4.dp))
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
            ChatyIcon(
                item.icon,
                semanticLabel = null,
                color = tint,
                modifier = Modifier.size(ChatyDockSpec.ICON_DP.dp),
            )
            if (item.badgeCount > 0) {
                // 16 dp floor: the reference badge is 11 dp and clips two digits (D10).
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .widthIn(min = ChatyDockSpec.BADGE_MIN_DP.dp)
                        .height(ChatyDockSpec.BADGE_MIN_DP.dp)
                        .background(colors.error, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ChatyText(
                        text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString(),
                        color = colors.onError,
                        size = ChatyDockSpec.BADGE_TEXT_SP.sp,
                        weight = FontWeight.W700,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(ChatyDockSpec.ICON_LABEL_GAP_DP.dp))
        ChatyText(
            text = item.label,
            color = tint,
            size = ChatyDockSpec.LABEL_SP.sp,
            weight = if (selected) FontWeight.W600 else FontWeight.W500,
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

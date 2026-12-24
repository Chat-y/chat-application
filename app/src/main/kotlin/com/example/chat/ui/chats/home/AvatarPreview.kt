package com.example.chat.ui.chats.home

import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.specOrSnap
import com.example.chat.ui.kit.springInteractiveScale
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.kit.chatyTileColor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** One thing the preview can do. Only actions the caller can really perform are passed in. */
data class AvatarPreviewAction(val icon: ChatyIconId, val label: String, val onClick: () -> Unit)

/**
 * The portrait grows out of the avatar that was tapped and returns to it. Back, a tap outside, or pulling the
 * card up or down closes it; the pull follows the finger and a short one springs back.
 *
 * [origin] is the avatar's bounds in the window.
 */
@Composable
fun AvatarPreview(
    origin: Rect,
    title: String,
    subtitle: String,
    initials: String,
    color: Color,
    url: String?,
    actions: List<AvatarPreviewAction>,
    onClosed: () -> Unit,
) {
    val reduceMotion = rememberChatyReduceMotion()
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val open = remember { Animatable(0f) }
    val pull = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    fun close(then: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            launch { pull.animateTo(0f, ChatySprings.expand.specOrSnap(reduceMotion)) }
            open.animateTo(0f, ChatySprings.expand.specOrSnap(reduceMotion))
            onClosed(); then()
        }
    }
    LaunchedEffect(Unit) { open.animateTo(1f, ChatySprings.expand.specOrSnap(reduceMotion)) }

    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        // This surface draws its own backdrop and its own entrance.
        SideEffect {
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
            window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = 0.58f * open.value.coerceIn(0f, 1f) * (1f - (abs(pull.value) / size.height).coerceIn(0f, 0.6f))) }
                .pointerInput(Unit) { detectTapGestures { close() } }
                .semantics { paneTitle = "$title, profile preview" },
        ) {
            val card = minOf(maxWidth - 56.dp, 300.dp)
            val cardPx = with(androidx.compose.ui.platform.LocalDensity.current) { card.toPx() }
            val left = (constraints.maxWidth - cardPx) / 2f
            val top = (constraints.maxHeight * 0.42f - cardPx / 2f).coerceAtLeast(0f)
            val startScale = (origin.width / cardPx).coerceIn(0.05f, 1f)
            Column(
                Modifier.offset { IntOffset(left.roundToInt(), top.roundToInt()) }.width(card)
                    .pointerInput(Unit) {
                        val tracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onDragEnd = {
                                val speed = tracker.calculateVelocity().y
                                if (abs(pull.value) > 96.dp.toPx() || abs(speed) > 900.dp.toPx()) close()
                                else scope.launch { pull.animateTo(0f, ChatySprings.swipeReturn.specOrSnap(reduceMotion), speed) }
                            },
                            onDragCancel = { scope.launch { pull.animateTo(0f, ChatySprings.swipeReturn.specOrSnap(reduceMotion)) } },
                        ) { change, amount ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!closing) scope.launch { pull.snapTo(pull.value + amount) }
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { } },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(card).graphicsLayer {
                        val p = open.value
                        val shrink = 1f - (abs(pull.value) / size.height).coerceIn(0f, 0.25f)
                        val s = (startScale + (1f - startScale) * p) * (if (p > 0.95f) shrink else 1f)
                        scaleX = s; scaleY = s
                        translationX = (origin.center.x - (left + cardPx / 2f)) * (1f - p)
                        translationY = (origin.center.y - (top + cardPx / 2f)) * (1f - p) + pull.value * p
                        // The avatar's own corner at the start, a calmer one when large.
                        val round = 0.36f + (0.22f - 0.36f) * p.coerceIn(0f, 1f)
                        shape = RoundedCornerShape((round * 100f).roundToInt())
                        clip = true
                    },
                ) {
                    HomeAvatar(initials = initials, color = color, size = card.value, shape = "roundedSquare", url = url)
                }
                Column(
                    Modifier.fillMaxWidth().padding(top = 10.dp).graphicsLayer {
                        val a = ((open.value - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        alpha = a * (1f - (abs(pull.value) / (size.height * 2f).coerceAtLeast(1f)).coerceIn(0f, 1f))
                        translationY = (1f - a) * -24.dp.toPx() + pull.value
                    }.clip(RoundedCornerShape(26.dp)).background(chatyTileColor()).padding(6.dp),
                ) {
                    Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp)) {
                        Text(title, color = colors.foreground, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.W800,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle.isNotBlank()) Text(subtitle, color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 19.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        actions.forEach { action ->
                            Column(
                                Modifier.weight(1f).springInteractiveScale(0.94f, enableHaptic = false)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(colors.primary.copy(alpha = 0.12f))
                                    .clickable(role = Role.Button) { close(action.onClick) }
                                    .heightIn(min = 60.dp).padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                ChatyIcon(action.icon, semanticLabel = null, color = colors.primary, modifier = Modifier.size(22.dp))
                                Text(action.label, color = colors.foreground, fontSize = 12.sp, fontWeight = FontWeight.W600, maxLines = 1,
                                    modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

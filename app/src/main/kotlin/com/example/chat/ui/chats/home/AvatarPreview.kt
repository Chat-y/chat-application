package com.example.chat.ui.chats.home

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.onGloballyPositioned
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
    /** Tapping the name or the portrait opens the person's contact info. */
    onOpenInfo: (() -> Unit)? = null,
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
    // Owner, 2026-12-28 (recording): the portrait jumped instead of flying from the row. The row's place is measured
    // in the app's window, but the preview draws in its own window, which on many phones starts below the status bar,
    // so the first frame began in the wrong spot. Both windows are now put on the same screen grid, and the flight
    // only starts once that is known. Previous: LaunchedEffect(Unit) started at once with the raw window position.
    val hostView = LocalView.current
    val hostOnScreen = remember { IntArray(2).also { runCatching { hostView.rootView.getLocationOnScreen(it) } } }
    var dialogOnScreen by remember { mutableStateOf<IntArray?>(null) }
    LaunchedEffect(dialogOnScreen != null) {
        if (dialogOnScreen != null) open.animateTo(1f, ChatySprings.expand.specOrSnap(reduceMotion))
    }

    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        // This surface draws its own backdrop and its own entrance.
        SideEffect {
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
            window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        val dialogView = LocalView.current
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .onGloballyPositioned {
                    if (dialogOnScreen == null) dialogOnScreen = IntArray(2).also { a -> runCatching { dialogView.rootView.getLocationOnScreen(a) } }
                }
                .graphicsLayer { alpha = if (dialogOnScreen == null) 0f else 1f }
                .drawBehind { drawRect(androidx.compose.ui.graphics.lerp(Color.Black, color, 0.18f), alpha = 0.62f * open.value.coerceIn(0f, 1f) * (1f - (abs(pull.value) / size.height).coerceIn(0f, 0.6f))) }
                .pointerInput(Unit) { detectTapGestures { close() } }
                .semantics { paneTitle = "$title, profile preview" },
        ) {
            // Profile overview: the round portrait flies up from the row and settles breaking the top edge of a card
            // with the name, the status line and the actions.
            val card = minOf(maxWidth - 48.dp, 320.dp)
            val portrait = card * 0.56f
            val cardPx = with(androidx.compose.ui.platform.LocalDensity.current) { card.toPx() }
            val portraitPx = with(androidx.compose.ui.platform.LocalDensity.current) { portrait.toPx() }
            val left = (constraints.maxWidth - cardPx) / 2f
            val top = (constraints.maxHeight * 0.36f - portraitPx / 2f).coerceAtLeast(0f)
            val shift = dialogOnScreen?.let { d -> androidx.compose.ui.geometry.Offset((hostOnScreen[0] - d[0]).toFloat(), (hostOnScreen[1] - d[1]).toFloat()) }
                ?: androidx.compose.ui.geometry.Offset.Zero
            @Suppress("NAME_SHADOWING") val origin = origin.translate(shift)
            val startScale = (origin.width / portraitPx).coerceIn(0.05f, 1f)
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
                Box(contentAlignment = Alignment.TopCenter) {
                    // The card, which the portrait overlaps by half.
                    Column(
                        Modifier.padding(top = portrait / 2).fillMaxWidth().graphicsLayer {
                            val a = ((open.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                            alpha = a * (1f - (abs(pull.value) / (size.height * 2f).coerceAtLeast(1f)).coerceIn(0f, 1f))
                            translationY = (1f - a) * 28.dp.toPx() + pull.value
                            scaleX = 0.94f + 0.06f * a; scaleY = 0.94f + 0.06f * a
                        }.clip(RoundedCornerShape(30.dp)).background(chatyTileColor())
                            .drawBehind {
                                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(color.copy(alpha = 0.32f), Color.Transparent), endY = size.height * 0.6f))
                            }
                            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp, top = portrait / 2 + 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(Modifier.clip(RoundedCornerShape(14.dp))
                            .then(if (onOpenInfo != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open contact info") { close(onOpenInfo) } else Modifier)
                            .padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(title, color = colors.foreground, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.W800,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (onOpenInfo != null) ChatyIcon(com.example.chat.ui.icons.ChatyIconId.chevronRight, semanticLabel = null,
                                color = colors.foregroundSecondary, modifier = Modifier.padding(start = 4.dp).size(18.dp))
                        }
                        if (subtitle.isNotBlank()) Text(subtitle, color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 19.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp))
                        Spacer(Modifier.height(14.dp))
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
                    // The round portrait, flying in from where it sat in the list.
                    Box(
                        Modifier.size(portrait).graphicsLayer {
                            val p = open.value
                            val shrink = 1f - (abs(pull.value) / size.height).coerceIn(0f, 0.25f)
                            val s = (startScale + (1f - startScale) * p) * (if (p > 0.95f) shrink else 1f)
                            scaleX = s; scaleY = s
                            translationX = (origin.center.x - (left + cardPx / 2f)) * (1f - p)
                            translationY = (origin.center.y - (top + portraitPx / 2f)) * (1f - p) + pull.value * p
                            shape = CircleShape
                            clip = true
                        }.border(4.dp, chatyTileColor(), CircleShape)
                            .then(if (onOpenInfo != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open contact info") { close(onOpenInfo) } else Modifier),
                    ) {
                        HomeAvatar(initials = initials, color = color, size = portrait.value, shape = "circle", url = url)
                    }
                }
            }
        }
    }
}

package com.example.chat.ui.chats.detail

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.unit.dp
import com.example.chat.domain.models.ChatMessage

@Composable
internal fun CompactMediaAlbum(
    messages: List<ChatMessage>, binding: AttachmentConsumerBinding?, remoteImage: RemoteImageSlot?,
    resolveUrl: (suspend (String) -> String)?,
    onOpen: (ChatMessage, Rect?) -> Unit, onMenu: (ChatMessage, Rect?) -> Unit,
    onReply: (ChatMessage) -> Unit = {}, onReact: ((ChatMessage) -> Unit)? = null,
) {
    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnMenu by rememberUpdatedState(onMenu)
    val currentOnReply by rememberUpdatedState(onReply)
    val currentOnReact by rememberUpdatedState(onReact)
    // Each photo reports its shape once decoded, so the grid can follow it: two tall photos sit side by side, two wide
    // ones stack, three make one large and two small, and past four the last tile shows how many more there are.
    val ratios = remember { mutableStateMapOf<String, Float>() }
    fun ratioOf(m: ChatMessage) = ratios[m.id] ?: 1f
    val gap = 3.dp

    @Composable
    fun Tile(message: ChatMessage, modifier: Modifier, more: Int = 0) {
        var bounds by remember { mutableStateOf<Rect?>(null) }
        val currentMessage by rememberUpdatedState(message)
        Box(modifier
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .semantics(mergeDescendants = true) {
                contentDescription = if (more > 0) "Album photo ${messages.indexOf(message) + 1} of ${messages.size}, and $more more"
                    else "Album photo ${messages.indexOf(message) + 1} of ${messages.size}"
                onClick("Open photo") { currentOnOpen(currentMessage, bounds); true }
                onLongClick("Photo options") { currentOnMenu(currentMessage, bounds); true }
            }
            .pointerInput(message.id, onReact != null) { detectTapGestures(
                onTap = { currentOnOpen(currentMessage, bounds) }, onLongPress = { currentOnMenu(currentMessage, bounds) },
                onDoubleTap = if (onReact != null) ({ currentOnReact?.invoke(currentMessage); Unit }) else null) }
            .pointerInput(message.id) {
                var distance = 0f
                detectHorizontalDragGestures(onDragStart = { distance = 0f },
                    onDragEnd = { if (kotlin.math.abs(distance) >= 56.dp.toPx()) currentOnReply(currentMessage) },
                    onHorizontalDrag = { change, amount -> change.consume(); distance += amount })
            }) {
            message.attachment?.let { attachment ->
                MediaAttachmentPreview(attachment, remoteImage, resolveUrl, null, false, message, binding,
                    onImageAspectRatio = { r -> if (ratios[message.id] != r) ratios[message.id] = r },
                    fillAllocatedBounds = true)
            }
            if (more > 0) Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.48f)),
                contentAlignment = androidx.compose.ui.Alignment.Center) {
                androidx.compose.material3.Text("+$more", color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.W700)
            }
        }
    }

    Box(Modifier.widthIn(max = 300.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))) {
        when (messages.size) {
            2 -> {
                val a = messages[0]; val b = messages[1]
                if (ratioOf(a) > 1.15f && ratioOf(b) > 1.15f) Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    Tile(a, Modifier.fillMaxWidth().aspectRatio(1.6f)); Tile(b, Modifier.fillMaxWidth().aspectRatio(1.6f))
                } else {
                    val tall = ratioOf(a) < 0.9f && ratioOf(b) < 0.9f
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        Tile(a, Modifier.weight(1f).aspectRatio(if (tall) 0.72f else 1f)); Tile(b, Modifier.weight(1f).aspectRatio(if (tall) 0.72f else 1f))
                    }
                }
            }
            3 -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Tile(messages[0], Modifier.weight(1.3f).aspectRatio(0.78f))
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    Tile(messages[1], Modifier.weight(1f).fillMaxWidth()); Tile(messages[2], Modifier.weight(1f).fillMaxWidth())
                }
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Tile(messages[0], Modifier.weight(1f).aspectRatio(1f)); Tile(messages[1], Modifier.weight(1f).aspectRatio(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Tile(messages[2], Modifier.weight(1f).aspectRatio(1f))
                    Tile(messages[3], Modifier.weight(1f).aspectRatio(1f), more = messages.size - 4)
                }
            }
        }
    }
}

// Previous source retained for source-only media polish:
//                         .semantics { contentDescription = "Album photo ${messages.indexOf(message) + 1} of ${messages.size}" }
//                         .pointerInput(message.id) { detectTapGestures(
//                             onTap = { onOpen(message, bounds) }, onLongPress = { onMenu(message, bounds) },
//                             onDoubleTap = onReact?.let { callback -> { callback(message) } }) }
//                                 onDragEnd = { if (kotlin.math.abs(distance) >= 56.dp.toPx()) onReply(message) },

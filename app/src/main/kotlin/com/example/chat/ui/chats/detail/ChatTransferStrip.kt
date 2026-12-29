package com.example.chat.ui.chats.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.chat.data.network.TransferDirection
import com.example.chat.data.network.TransferKind
import com.example.chat.data.network.TransferStatus
import com.example.chat.ui.theme.LocalAppColors

/**
 * While photos, videos, voice notes or files are sending or downloading, a small pill under the chat header shows a
 * progress ring, the percentage and the speed, measured from the bytes actually sent. It pops away when done.
 */
@Composable
fun ChatTransferStrip(topOffsetDp: Int = 110) {
    val monitor = remember { runCatching { com.example.chat.ServiceLocator.transferMonitor }.getOrNull() } ?: return
    val items by monitor.items.collectAsState()
    val liveNow = items.filter { (it.status == TransferStatus.active || it.status == TransferStatus.queued) && it.kind != TransferKind.call && it.kind != TransferKind.message }
    // Crash fix (owner's report, 2026-12-25: NoSuchElementException at live.first()). When the last item finished,
    // the pill's fade-out still drew with an empty list. It now keeps drawing the last items it showed.
    val lastShown = remember { androidx.compose.runtime.mutableStateOf(liveNow) }
    if (liveNow.isNotEmpty()) lastShown.value = liveNow
    // A video being shrunk before its upload shows on its own, as "Preparing video", with no speed.
    val live = liveNow.ifEmpty { lastShown.value }.let { shown -> shown.filter { it.preparing }.ifEmpty { shown } }
    val preparing = live.isNotEmpty() && live.all { it.preparing }
    val colors = LocalAppColors.current
    val y = with(LocalDensity.current) { topOffsetDp.dp.roundToPx() }
    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, y), properties = PopupProperties(focusable = false)) {
        AnimatedVisibility(liveNow.isNotEmpty(), enter = scaleIn(spring(0.6f, 500f), initialScale = 0.6f) + fadeIn(),
            exit = scaleOut(targetScale = 0.6f) + fadeOut()) {
            if (live.isEmpty()) return@AnimatedVisibility
            val total = live.sumOf { it.totalBytes ?: 0L }
            val done = live.sumOf { it.transferredBytes }
            val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
            val shown by animateFloatAsState(fraction, spring(0.9f, 200f), label = "transferRing")
            val speed = if (preparing) 0L else live.sumOf { it.bytesPerSecond }
            val uploading = live.any { it.direction == TransferDirection.upload }
            val what = when {
                live.size > 1 -> "${live.size} items"
                live.first().kind == TransferKind.image -> "photo"
                live.first().kind == TransferKind.video -> "video"
                live.first().kind == TransferKind.audio -> "voice note"
                else -> "file"
            }
            // Large files download in several parts at once; show how many parts are done.
            val parts by com.example.chat.data.media.SegmentedDownloadParts.state.collectAsState()
            val partsText = parts.values.maxByOrNull { it.second }?.takeIf { !uploading && it.second > 1 }?.let { (d, n) -> " · part ${d.coerceAtMost(n)} of $n" } ?: ""
            val label = (if (preparing) "Preparing $what" else if (uploading) "Sending $what" else "Downloading $what") + (if (total > 0) " · ${(fraction * 100).toInt()}%" else "") + partsText +
                (if (speed > 0) " · " + android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, speed) + "/s" else "")
            // Redesign (owner, 2026-12-25: the sending look was plain). A glass pill: a progress ring with the kind's glyph
            // inside, what is moving on the first line, and percent and speed on the second.
            val glyph = when {
                live.size > 1 -> com.example.chat.ui.icons.ChatyIconId.attachment
                live.first().kind == TransferKind.image -> com.example.chat.ui.icons.ChatyIconId.gallery
                live.first().kind == TransferKind.video -> com.example.chat.ui.icons.ChatyIconId.videoCam
                live.first().kind == TransferKind.audio -> com.example.chat.ui.icons.ChatyIconId.microphone
                else -> com.example.chat.ui.icons.ChatyIconId.document
            }
            val line1 = (if (preparing) "Preparing $what" else if (uploading) "Sending $what" else "Downloading $what") + partsText
            val line2 = listOfNotNull(
                if (total > 0) "${(fraction * 100).toInt()}%" else "Starting",
                if (total > 0 && !preparing) android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, total) else null,
                if (speed > 0) android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, speed) + "/s" else null,
            ).joinToString(" · ")
            Row(Modifier.shadow(10.dp, CircleShape, ambientColor = colors.primary.copy(alpha = 0.25f), spotColor = colors.primary.copy(alpha = 0.25f))
                .clip(CircleShape).background(colors.surfaceElevated)
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(colors.primary.copy(alpha = 0.10f), androidx.compose.ui.graphics.Color.Transparent)))
                .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "$label" }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    val ring = colors.primary
                    val track = colors.foreground.copy(alpha = 0.10f)
                    Canvas(Modifier.size(34.dp)) {
                        val w = 3.dp.toPx()
                        drawCircle(ring.copy(alpha = 0.12f), radius = size.minDimension / 2 - w)
                        drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
                        drawArc(ring, -90f, 360f * shown.coerceAtLeast(0.03f), false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                    }
                    com.example.chat.ui.icons.ChatyIcon(glyph, semanticLabel = null, color = ring, size = 15.dp)
                }
                Spacer(Modifier.width(10.dp))
                androidx.compose.foundation.layout.Column {
                    Text(line1, color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.W600, maxLines = 1)
                    Text(line2, color = colors.foregroundSecondary, fontSize = 11.5.sp, maxLines = 1)
                }
            }
            /* Previous pill: a 20dp ring and one line of text. */
        }
    }
}

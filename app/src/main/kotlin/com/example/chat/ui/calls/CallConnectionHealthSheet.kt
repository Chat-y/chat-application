package com.example.chat.ui.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.data.services.CallConnectionHealth
import com.example.chat.data.services.CallConnectionHealthMapper
import com.example.chat.data.services.CallConnectionHealthText
import com.example.chat.data.services.CallConnectionStatsSource
import com.example.chat.data.services.CallNetworkProfile
import com.example.chat.data.services.CallRtcStat
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Bars for how the call's connection measured. [profile] null means not measured yet: the bars show empty. */
internal fun callSignalBars(profile: CallNetworkProfile?): Int = when (profile) {
    null -> 0
    CallNetworkProfile.ultraWeak -> 1
    CallNetworkProfile.weak -> 2
    CallNetworkProfile.balanced -> 3
    else -> 4
}

/** The signal bars on the call screen. A tap opens the Connection health sheet. */
@Composable
internal fun CallSignalButton(profile: CallNetworkProfile?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bars = callSignalBars(profile)
    val tint = when (bars) { 1 -> Color(0xFFE5484D); 2 -> Color(0xFFF5A524); else -> Color(0xFF30C26B) }
    val words = when (bars) { 0 -> "Measuring connection"; 1 -> "Poor connection"; 2 -> "Weak connection"; 3 -> "Good connection"; else -> "Strong connection" }
    Box(
        modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Show connection health", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$words. Connection health" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (i in 1..4) {
                Box(Modifier.padding(end = 2.dp).width(4.dp).height((4 + i * 3).dp).clip(RoundedCornerShape(1.dp))
                    .background(if (i <= bars) tint else Color.White.copy(alpha = 0.3f)))
            }
            if (bars in 1..2) {
                Spacer(Modifier.width(6.dp))
                Text(words, color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

/** Reads one report from the call, or null when it does not answer within a second. */
private suspend fun CallConnectionStatsSource.readOnce(): List<CallRtcStat>? = withTimeoutOrNull(1_500) {
    suspendCancellableCoroutine { done ->
        readConnectionStats { stats -> if (done.isActive) done.resume(stats) }
    }
}

/**
 * Live numbers for the call's connection: data in and out, delay, lost packets, jitter, codecs, video size and
 * whether the call goes straight between the phones or through the server. Read once a second while open, and
 * not at all while closed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CallConnectionHealthSheet(source: CallConnectionStatsSource?, isVideo: Boolean, onDismiss: () -> Unit) {
    val colors = LocalAppColors.current
    var health by remember { mutableStateOf<CallConnectionHealth?>(null) }
    var unavailable by remember { mutableStateOf(source == null) }
    LaunchedEffect(source) {
        if (source == null) return@LaunchedEffect
        var previous: List<CallRtcStat>? = null
        while (true) {
            val now = source.readOnce()
            if (now.isNullOrEmpty()) {
                if (health == null) unavailable = true
            } else {
                unavailable = false
                health = CallConnectionHealthMapper.map(now, previous)
                previous = now
            }
            delay(1_000)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { com.example.chat.ui.kit.ChatySheetGrabber() },
        tonalElevation = 0.dp,
        containerColor = colors.surface,
        shape = com.example.chat.ui.kit.ChatyModalShape,
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp).semantics { paneTitle = "Connection health" },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Connection health", Modifier.weight(1f).semantics { heading() }, color = colors.foreground,
                    fontSize = 20.sp, fontWeight = FontWeight.W700)
                health?.let { h ->
                    val verdict = CallConnectionHealthText.verdict(h)
                    val tint = when (verdict) { "Poor" -> Color(0xFFE5484D); "Fair" -> Color(0xFFF5A524); else -> Color(0xFF30C26B) }
                    Text(verdict, Modifier.clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }, color = tint, fontSize = 13.sp, fontWeight = FontWeight.W600)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Updates every second while this is open.", color = colors.foregroundSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            val h = health
            if (h == null) {
                Text(if (unavailable) "Numbers appear once the call is connected." else "Measuring…", color = colors.foregroundSecondary, fontSize = 15.sp)
                return@Column
            }
            HealthGroup("Data") {
                HealthRow("Sending now", CallConnectionHealthText.rate(h.sendKbps))
                HealthRow("Receiving now", CallConnectionHealthText.rate(h.receiveKbps))
                HealthRow("Sent this call", CallConnectionHealthText.total(h.sentBytes))
                HealthRow("Received this call", CallConnectionHealthText.total(h.receivedBytes))
            }
            HealthGroup("Network") {
                HealthRow("Connection", CallConnectionHealthText.path(h.path) + (h.protocol?.let { " · $it" } ?: ""))
                HealthRow("Round-trip time", CallConnectionHealthText.millis(h.roundTripMs))
                HealthRow("Packets lost coming in", CallConnectionHealthText.loss(h.incomingLossPercent))
                HealthRow("Packets lost going out", CallConnectionHealthText.loss(h.outgoingLossPercent))
                HealthRow("Jitter", CallConnectionHealthText.millis(h.jitterMs))
            }
            HealthGroup("Media") {
                HealthRow("Audio codec", h.audioCodec ?: "—")
                if (isVideo) {
                    HealthRow("Video codec", h.videoCodec ?: "—")
                    HealthRow("Your video", CallConnectionHealthText.video(h.sentVideo))
                    HealthRow("Their video", CallConnectionHealthText.video(h.receivedVideo))
                }
            }
        }
    }
}

@Composable
private fun HealthGroup(title: String, rows: @Composable () -> Unit) {
    val colors = LocalAppColors.current
    Text(title.uppercase(), Modifier.padding(start = 4.dp, bottom = 6.dp).semantics { heading() }, color = colors.foregroundSecondary,
        fontSize = 12.sp, fontWeight = FontWeight.W600, letterSpacing = 0.6.sp)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surfaceSecondary).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) { rows() }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun HealthRow(label: String, value: String) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = colors.foregroundSecondary, fontSize = 15.sp)
        Spacer(Modifier.size(12.dp))
        Text(value, color = colors.foreground, fontSize = 15.sp, fontWeight = FontWeight.W600)
    }
}

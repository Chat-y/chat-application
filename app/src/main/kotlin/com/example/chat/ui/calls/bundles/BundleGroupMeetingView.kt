package com.example.chat.ui.calls.bundles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.calls.CallBackdrop
import com.example.chat.ui.calls.CallControlItem
import com.example.chat.ui.calls.CallPalette
import com.example.chat.ui.calls.CallPanes
import com.example.chat.ui.calls.CallPerson
import com.example.chat.ui.calls.CallPortrait
import com.example.chat.ui.calls.CookieShape
import com.example.chat.ui.calls.formatCallDuration
import com.example.chat.ui.calls.rememberCallPalette
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.LiquidGlassScene

data class GroupMeetingParticipant(
    val id: String,
    val displayName: String,
    val initials: String,
    val isSpeaking: Boolean = false,
    val isMuted: Boolean = false,
)

/**
 * How a group call looks in each design. Chaty has no group calling yet, so only the design preview
 * shows this, and it says so there. The person speaking is outlined, never marked by hue alone.
 */
@Composable
internal fun BundleGroupMeetingView(
    bundleId: CallBundleId, title: String, durationSeconds: Int,
    participants: List<GroupMeetingParticipant>, controls: List<CallControlItem>, onLeave: () -> Unit,
) {
    val lead = participants.firstOrNull { it.isSpeaking } ?: participants.firstOrNull() ?: return
    val person = CallPerson(lead.displayName, lead.initials)
    val palette = rememberCallPalette(bundleId, person)
    val body: @Composable () -> Unit = {
        CallPanes(
            side = 16.dp, topInset = 20.dp,
            identity = { roomy ->
                Text(title, Modifier.semantics { heading() }, color = palette.ink, fontSize = 22.sp, fontWeight = FontWeight.W700)
                Text("${participants.size} people · ${formatCallDuration(durationSeconds)}", color = palette.inkSoft, fontSize = 15.sp)
                Spacer(Modifier.height(16.dp))
                ParticipantTiles(bundleId, participants, palette, if (roomy) Modifier.weight(1f) else Modifier.height(320.dp))
                Spacer(Modifier.height(12.dp))
            },
            actions = { BundleControls(bundleId, ActiveCall(palette, controls, onLeave, video = true)) },
        )
    }
    if (bundleId == CallBundleId.LIQUID_GLASS) LiquidGlassScene(Modifier.fillMaxSize(), backdrop = { CallBackdrop(palette, person, callBackdropStyle(bundleId)) }) { body() }
    else Box(Modifier.fillMaxSize()) { CallBackdrop(palette, person, callBackdropStyle(bundleId)); body() }
}

@Composable
private fun ParticipantTiles(bundle: CallBundleId, people: List<GroupMeetingParticipant>, palette: CallPalette, modifier: Modifier) {
    val radius = when (bundle) {
        CallBundleId.MONO_CHEVRON_DARK -> 4.dp
        CallBundleId.NEXTCLOUD_TALK, CallBundleId.GOOGLE_PHONE_CLASSIC -> 14.dp
        else -> 26.dp
    }
    val shape = RoundedCornerShape(radius)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        people.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { p ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(shape).background(palette.panel)
                            .then(if (p.isSpeaking) Modifier.border(3.dp, palette.ink, shape) else Modifier)
                            .semantics(mergeDescendants = true) { stateDescription = if (p.isSpeaking) "Speaking" else if (p.isMuted) "Muted" else "Listening" },
                        contentAlignment = Alignment.Center,
                    ) {
                        CallPortrait(CallPerson(p.displayName, p.initials), 72.dp, palette,
                            shape = if (bundle == CallBundleId.GOOGLE_PHONE_LATEST) CookieShape else CircleShape)
                        Row(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.displayName, Modifier.weight(1f, fill = false), color = palette.ink, fontSize = 13.sp, fontWeight = FontWeight.W600, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.isMuted) { Spacer(Modifier.width(6.dp)); ChatyIcon(ChatyIconId.microphoneOff, Modifier.size(16.dp), size = 16.dp, color = palette.ink) }
                        }
                    }
                }
                if (row.size == 1 && people.size > 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

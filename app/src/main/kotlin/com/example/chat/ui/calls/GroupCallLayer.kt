package com.example.chat.ui.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.chat.ServiceLocator
import com.example.chat.data.services.AudioRouteType
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.ChatyCallSession
import com.example.chat.data.services.GroupCallMesh
import com.example.chat.data.services.GroupCallPhase
import com.example.chat.data.services.GroupCallPolicy
import com.example.chat.data.services.GroupCallUi
import com.example.chat.notifications.GroupCallRingNotifier
import com.example.chat.ui.calls.bundles.BundleGroupMeetingView
import com.example.chat.ui.calls.bundles.BundleIncomingCallView
import com.example.chat.ui.calls.bundles.CallBundleId
import com.example.chat.ui.calls.bundles.GroupMeetingParticipant
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Group calls on screen (owner, 2026-12-29): the ring uses the chosen call design's incoming screen and the call
 * uses that design's group layout, so every call design keeps its look. Back shrinks the call to a bar on top.
 */
@Composable
internal fun GroupCallLayer() {
    val manager = remember { ServiceLocator.groupCalls }
    val ui by manager.state.collectAsState()
    val videoRevision by manager.videoRevision.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    fun toast(text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
    fun act(failure: String, block: suspend () -> Unit) {
        scope.launch {
            try { block() }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { toast(error.message?.takeIf { it.length in 1..140 } ?: failure) }
        }
    }

    // Answer on the ring notification opens Chaty with the call id.
    DisposableEffect(context) {
        var activity: android.content.Context? = context
        while (activity is android.content.ContextWrapper && activity !is androidx.activity.ComponentActivity) activity = activity.baseContext
        val host = activity as? androidx.activity.ComponentActivity
        fun consume(intent: android.content.Intent?) {
            if (intent?.action != GroupCallRingNotifier.ACTION_JOIN) return
            val callId = intent.getStringExtra(GroupCallRingNotifier.EXTRA_CALL_ID)?.takeIf { it.isNotBlank() } ?: return
            intent.action = null
            act("The call could not be joined.") { manager.join(callId) }
        }
        consume(host?.intent)
        val listener = androidx.core.util.Consumer<android.content.Intent> { consume(it) }
        host?.addOnNewIntentListener(listener)
        onDispose { host?.removeOnNewIntentListener(listener) }
    }

    val bundle = CallBundleId.fromId(ServiceLocator.callPresentationPrefs.value.callExperienceBundleId)
    when (ui.phase) {
        GroupCallPhase.idle -> return
        GroupCallPhase.ringing -> {
            val info = ui.info ?: return
            val session = remember(info.callId) {
                ChatyCallSession(
                    callId = info.callId, remoteUserId = info.startedBy, remoteDisplayName = ui.title,
                    remoteAvatarInitials = callInitials(ui.title), isVideo = info.isVideo, isOutgoing = false,
                    state = CallSessionState.incoming, startedAt = java.time.Instant.now(),
                )
            }
            BundleIncomingCallView(
                bundleId = bundle, session = session,
                onAccept = { act("The call could not be joined.") { manager.join(info.callId, info.roomId, ui.title) } },
                onDecline = { act("The call could not be declined.") { manager.decline(info.callId) } },
            )
        }
        else -> GroupCallScreen(ui, bundle, videoRevision, manager.media, onLeave = { act("Could not leave the call.") { manager.leave() } },
            onMute = { manager.toggleMute() },
            onCamera = { act("The camera could not be turned on.") { manager.toggleCamera() } },
            onFlip = { manager.switchCamera() },
            onRoute = { manager.setRoute(nextCallRoute(context, manager.route)) },
            route = manager.route)
    }
}

@Composable
private fun GroupCallScreen(
    ui: GroupCallUi, bundle: CallBundleId, videoRevision: Int, media: GroupCallMesh?,
    onLeave: () -> Unit, onMute: () -> Unit, onCamera: () -> Unit, onFlip: () -> Unit, onRoute: () -> Unit,
    route: AudioRouteType,
) {
    var minimized by remember(ui.info?.callId) { mutableStateOf(false) }
    var seconds by remember(ui.joinedAtMillis) { mutableLongStateOf(0L) }
    LaunchedEffect(ui.joinedAtMillis, ui.phase) {
        while (ui.phase == GroupCallPhase.inCall && ui.joinedAtMillis > 0) {
            seconds = (System.currentTimeMillis() - ui.joinedAtMillis) / 1000
            delay(1000)
        }
    }
    androidx.activity.compose.BackHandler(enabled = !minimized && ui.phase == GroupCallPhase.inCall) { minimized = true }
    if (minimized && ui.phase == GroupCallPhase.inCall) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopCenter) {
            Row(
                Modifier.padding(top = 6.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1E8E5A))
                    .clickable(role = Role.Button) { minimized = false }.padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "Return to the group call" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChatyIcon(if (ui.isVideoCall) ChatyIconId.callVideo else ChatyIconId.callAudio, Modifier.size(16.dp), size = 16.dp, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("${ui.title.ifBlank { "Group call" }} · ${formatCallDuration(seconds.toInt())}", color = Color.White,
                    fontSize = 13.sp, fontWeight = FontWeight.W600, maxLines = 1)
            }
        }
        return
    }
    KeepCallKeyboardClosed(enabled = true)
    @Suppress("UNUSED_EXPRESSION") videoRevision
    val me = ui.myUserId
    val people = buildList {
        val mine = ui.info?.person(me)
        add(GroupMeetingParticipant(
            id = me ?: "me", displayName = "You", initials = callInitials(mine?.name ?: "You"),
            isMuted = ui.muted,
            video = media?.let { m -> m.localVideo?.takeIf { ui.cameraOn }?.let { track -> videoTile(m, track, m.frontCamera) } },
        ))
        ui.others.forEach { person ->
            val name = ServiceLocator.apiBackend.callDisplayNameFor(person.userId)
                ?: com.example.chat.data.services.CallContactName.meaningful(person.name) ?: "Member"
            val tile = media?.let { m -> m.remoteVideo(person.userId)?.takeIf { person.video }?.let { t -> videoTile(m, t, false) } }
            add(GroupMeetingParticipant(
                id = person.userId, displayName = name, initials = callInitials(name), isMuted = person.muted,
                status = GroupCallPolicy.linkText(ui.links[person.userId], person.connected),
                video = tile,
            ))
        }
    }
    val subtitle = when (ui.phase) {
        GroupCallPhase.joining -> "Joining…"
        GroupCallPhase.ended -> ui.message ?: "Call ended"
        else -> if (people.size <= 1) "Waiting for others to join…" else "${people.size} people · ${formatCallDuration(seconds.toInt())}"
    }
    val live = ui.phase == GroupCallPhase.inCall
    val controls = buildList {
        add(CallControlItem("Mute", if (ui.muted) ChatyIconId.microphoneOff else ChatyIconId.microphone, on = ui.muted, toggle = true, enabled = live, onClick = onMute))
        add(CallControlItem(when (route) { AudioRouteType.speaker -> "Speaker"; AudioRouteType.bluetooth -> "Bluetooth"
            AudioRouteType.wiredHeadset -> "Headphones"; AudioRouteType.earpiece -> "Phone" },
            if (route == AudioRouteType.bluetooth) ChatyIconId.bluetooth else ChatyIconId.speaker,
            on = route == AudioRouteType.speaker, toggle = true, enabled = live, onClick = onRoute))
        add(CallControlItem("Camera", if (ui.cameraOn) ChatyIconId.callVideo else ChatyIconId.callVideoOff, on = ui.cameraOn, toggle = true,
            enabled = live && (ui.cameraOn || GroupCallPolicy.canTurnOnCamera(ui.info)),
            reason = if (!GroupCallPolicy.canTurnOnCamera(ui.info)) "Video works with up to ${GroupCallPolicy.MAX_VIDEO_PEOPLE} people" else null,
            onClick = onCamera))
        if (ui.cameraOn) add(CallControlItem("Flip", ChatyIconId.cameraSwitch, enabled = live, onClick = onFlip))
    }
    Box(Modifier.fillMaxSize()) {
        BundleGroupMeetingView(bundle, ui.title.ifBlank { "Group call" }, seconds.toInt(), people, controls,
            onLeave = { if (ui.phase != GroupCallPhase.ended) onLeave() }, subtitle = subtitle)
    }
}

private fun videoTile(media: GroupCallMesh, track: org.webrtc.VideoTrack, mirror: Boolean): @Composable () -> Unit =
    { GroupVideo(media, track, mirror) }

@Composable
private fun GroupVideo(media: GroupCallMesh, track: org.webrtc.VideoTrack, mirror: Boolean) {
    val context = LocalContext.current
    val renderer = remember(track) {
        org.webrtc.SurfaceViewRenderer(context).apply { setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FILL) }
    }
    DisposableEffect(renderer, track) {
        media.attach(renderer, track, mirror)
        onDispose { media.detach(renderer, track) }
    }
    LaunchedEffect(renderer, mirror) { renderer.setMirror(mirror) }
    AndroidView(factory = { renderer }, modifier = Modifier.fillMaxSize())
}

/**
 * The bar at the top of a group chat while its call is going: who is in it, and Join for a late joiner.
 * Hidden while this phone is in that call.
 */
@Composable
fun GroupCallJoinBar(roomId: String, title: String) {
    val manager = remember { ServiceLocator.groupCalls }
    val calls by manager.roomCalls.collectAsState()
    val ui by manager.state.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(roomId) { manager.refreshRoom(roomId) }
    val call = calls[roomId]?.takeIf { it.active } ?: return
    if ((ui.phase == GroupCallPhase.inCall || ui.phase == GroupCallPhase.joining) && ui.info?.roomId == roomId) return
    var busy by remember(call.callId) { mutableStateOf(false) }
    val count = call.participants.size
    Box(Modifier.fillMaxSize().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1E8E5A)).clickable(enabled = !busy, role = Role.Button) {
                    busy = true
                    scope.launch {
                        try { manager.join(call.callId, roomId, title) }
                        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (error: Exception) {
                            android.widget.Toast.makeText(context, error.message?.takeIf { it.length in 1..140 }
                                ?: "The call could not be joined.", android.widget.Toast.LENGTH_SHORT).show()
                        } finally { busy = false }
                    }
                }.padding(horizontal = 16.dp, vertical = 10.dp)
                .semantics(mergeDescendants = true) { contentDescription = "Group call in progress. Join." },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChatyIcon(if (call.isVideo) ChatyIconId.callVideo else ChatyIconId.callAudio, Modifier.size(20.dp), size = 20.dp, color = Color.White)
            Spacer(Modifier.width(10.dp))
            Text(
                (if (call.isVideo) "Group video call" else "Group voice call") + if (count > 0) " · $count in call" else "",
                Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.W600, maxLines = 1,
            )
            Text(if (busy) "Joining…" else "Join", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.W700)
        }
    }
}

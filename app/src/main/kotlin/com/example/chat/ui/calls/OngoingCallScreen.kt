package com.example.chat.ui.calls

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.chat.data.services.AudioRouteType
import com.example.chat.data.services.CallMicrophoneCaptureProvider
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.CallVideoSurfaceProvider
import com.example.chat.data.services.ChatyCallSession
import com.example.chat.ui.calls.bundles.ActiveCall
import com.example.chat.ui.calls.bundles.BundleControls
import com.example.chat.ui.calls.bundles.BundleIdentity
import com.example.chat.ui.calls.bundles.CallBundleId
import com.example.chat.ui.calls.bundles.callBackdropStyle
import com.example.chat.ui.calls.bundles.callPerson
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.LiquidGlassScene
import com.example.chat.ui.kit.LocalChatyBackdrop
import com.example.chat.ui.kit.specOrSnap
import com.example.chat.ui.theme.LocalAppColors
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.SurfaceViewRenderer

/** Opens the viewer-side video filter picker. Null when there is none, and then no control is shown. */
fun interface CallEffectProvider {
    fun showEffectSheet()
}

private const val CONTROLS_HIDE_MILLIS = 5000L
private const val NOTICE_MILLIS = 5000L
private const val GOODBYE_MILLIS = 1500L

/**
 * Every state after the ring: dialling, connecting, live voice or video, and the ending. The chosen
 * design draws the person and the controls; this host owns what is common to all of them: the video
 * surfaces, the self view, hiding controls over video, picture-in-picture and the notices.
 *
 * A control appears only when its action exists. The timer runs only after the peers connect, and a
 * voice screen never pretends to be a video one.
 */
@Composable
fun OngoingCallScreen(
    session: ChatyCallSession?,
    callDurationSeconds: Int,
    hasLocalMedia: Boolean,
    videoSurfaces: CallVideoSurfaceProvider?,
    setupError: String?,
    @Suppress("UNUSED_PARAMETER") template: CallScreenTemplate,
    pictureInPictureEnabled: Boolean,
    onBack: () -> Unit,
    onSessionGone: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onToggleAudioRoute: (AudioRouteType) -> Unit,
    onEnterNativePip: () -> Unit,
    effectProvider: CallEffectProvider? = null,
    autoHideControls: Boolean = true,
    bundleId: CallBundleId? = null,
    observeNativePip: Boolean = true,
    onCallTools: (() -> Unit)? = null,
    onToggleHold: (() -> Unit)? = null,
    callToolsStatus: String? = null,
    reactionText: String? = null,
    onRequestVideo: (() -> Unit)? = null,
    onReturnToAudio: (() -> Unit)? = null,
    videoUpgradeStatus: String? = null,
    microphoneCapture: CallMicrophoneCaptureProvider? = null,
    photoUrl: String? = null,
    /** Draws a still stand-in where live video would be. For previews, which have no camera. */
    standInVideo: Boolean = false,
) {
    if (session == null) { MissingCall(setupError, onBack, onSessionGone); return }
    val design = bundleId ?: CallBundleId.LIQUID_GLASS
    val motion = callMotion()
    val context = LocalContext.current
    val person = remember(session.remoteDisplayName, session.remoteAvatarInitials, session.remoteAvatarColorHex, photoUrl) {
        callPerson(session, photoUrl)
    }
    val stage = callStage(session.state)
    val showsPicture = session.isVideo && stage != CallStage.Over && (standInVideo || videoSurfaces?.hasRemoteVideo == true)
    val own = rememberCallPalette(design, person)
    val overVideo = callVideoPalette(LocalAppColors.current)
    val palette = if (showsPicture) overVideo else own

    var controlsVisible by remember { mutableStateOf(true) }
    var inSystemPip by remember { mutableStateOf(false) }
    var touches by remember { mutableIntStateOf(0) }
    // A preview draws this same screen without listening to the live call's window.
    if (observeNativePip) DisposableEffect(Unit) {
        val listener: (Boolean) -> Unit = { active -> inSystemPip = active; controlsVisible = !active }
        com.example.chat.ServiceLocator.nativeCallPip.addModeListener(listener)
        onDispose { com.example.chat.ServiceLocator.nativeCallPip.removeModeListener(listener) }
    }
    val spoken = remember(context) {
        (context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true
    }
    LaunchedEffect(controlsVisible, inSystemPip, autoHideControls, showsPicture, touches) {
        if (!showsPicture) { if (!inSystemPip) controlsVisible = true }
        else if (autoHideControls && controlsVisible && !inSystemPip && !spoken) {
            delay(CONTROLS_HIDE_MILLIS)
            controlsVisible = false
        }
    }
    val gone by rememberUpdatedState(onSessionGone)
    LaunchedEffect(session.callId, session.state) {
        when (session.state) {
            CallSessionState.busy, CallSessionState.failed -> { delay(NOTICE_MILLIS); gone() }
            // Owner, 2026-12-28: a call the other person did not answer stays on screen, saying so, until you close it.
            CallSessionState.ended, CallSessionState.declined, CallSessionState.missed ->
                if (!unansweredOutgoing(session)) { delay(GOODBYE_MILLIS); gone() }
            else -> Unit
        }
    }

    val ready = hasLocalMedia || session.isDemo
    val outputs = rememberCallOutputs()
    val controls = callControls(
        session, ready, hasLocalMedia, outputs, onToggleMute = { touches++; onToggleMute() }, onToggleCamera = { touches++; onToggleCamera() },
        onSwitchCamera = { touches++; onSwitchCamera() }, onToggleScreenShare = onToggleScreenShare,
        onToggleAudioRoute = { touches++; onToggleAudioRoute(it) }, onToggleHold = onToggleHold, onRequestVideo = onRequestVideo,
        onReturnToAudio = onReturnToAudio, onCallTools = onCallTools, onFilter = effectProvider?.let { p -> { p.showEffectSheet() } },
    )
    val active = ActiveCall(palette, controls, onEndCall, video = showsPicture)
    val line = callLine(session, callDurationSeconds)
    val note = setupError ?: callFailureReason(session) ?: callToolsStatus ?: videoUpgradeStatus

    CompositionLocalProvider(LocalCallMotion provides motion) {
        CallSystemBars(palette)
        val screen: @Composable () -> Unit = {
            if (!showsPicture) CallPanes(
                identity = { roomy -> BundleIdentity(design, person, line, palette, roomy, note = note) },
                actions = {
                    LeavingControls(stage == CallStage.Over, { BundleControls(design, active) }) {
                        if (session.state == CallSessionState.busy || session.state == CallSessionState.failed || unansweredOutgoing(session)) CallWideAction(
                            "Close", null, palette.control, palette.ink, onSessionGone, Modifier.widthIn(min = 180.dp), height = 56.dp,
                        )
                    }
                },
            ) else Box(Modifier.fillMaxSize()) {
                VideoChrome(controlsVisible, top = true, Modifier.align(Alignment.TopCenter)) {
                    Column(
                        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(palette.bottom.copy(alpha = 0.72f), Color.Transparent)))
                            .windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 64.dp, end = 64.dp, top = 10.dp, bottom = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CallIdentity(person, line, palette, nameSp = 20, note = note, stateSp = 15)
                    }
                }
                VideoChrome(controlsVisible, top = false, Modifier.align(Alignment.BottomCenter)) {
                    BoxWithConstraints(
                        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, palette.bottom.copy(alpha = 0.82f)))),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = maxHeight * 0.6f).verticalScroll(rememberScrollState())
                                .windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) { BundleControls(design, active) }
                    }
                }
            }
            if (controlsVisible) Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                if (stage != CallStage.Over) CallTopButton(ChatyIconId.chevronDown, "Keep the call and go back to Chaty", palette, onBack)
                Spacer(Modifier.weight(1f))
                if (session.isVideo && session.isActive && pictureInPictureEnabled)
                    CallTopButton(ChatyIconId.pictureInPicture, "Picture-in-picture", palette, onEnterNativePip)
            }
        }

        // Takes every touch, so nothing behind the call can be pressed by mistake.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { }) {
            if (showsPicture) {
                if (standInVideo) CallBackdrop(rememberCallPalette(CallBundleId.CHATY_DEFAULT, person), person, CallBackdropStyle.Poster)
                else RemoteVideoSurface(session, videoSurfaces)
                Box(Modifier.fillMaxSize().clickable(
                    remember { MutableInteractionSource() }, null, enabled = !inSystemPip,
                    onClickLabel = if (controlsVisible) "Hide the call controls" else "Show the call controls",
                ) { controlsVisible = !controlsVisible }.semantics { contentDescription = "Video from ${session.remoteDisplayName}" })
                // Video sits in its own window layer and cannot be sampled, so glass uses its flat tint here.
                CompositionLocalProvider(LocalChatyBackdrop provides null) { screen() }
            } else if (design == CallBundleId.LIQUID_GLASS) LiquidGlassScene(
                Modifier.fillMaxSize(), backdrop = { CallBackdrop(palette, person, callBackdropStyle(design)) },
            ) { screen() }
            else { CallBackdrop(palette, person, callBackdropStyle(design)); screen() }
            if (session.isVideo && stage != CallStage.Over && !inSystemPip && (hasLocalMedia || standInVideo)) {
                SelfView(session, videoSurfaces, palette, hasLocalMedia && !session.isSharingScreen, { touches++ }, onSwitchCamera)
            }
            CallNotices(session, palette, reactionText, microphoneCapture, Modifier.align(Alignment.Center))
        }
    }
}

/** The real controls of this call, in one order for every design. Missing callbacks leave no gap. */
private fun callControls(
    session: ChatyCallSession, ready: Boolean, hasLocalMedia: Boolean,
    /** Headsets and Bluetooth devices connected now, by route and name. Empty leaves a plain speaker switch. */
    outputs: List<Pair<AudioRouteType, String>>,
    onToggleMute: () -> Unit, onToggleCamera: () -> Unit, onSwitchCamera: () -> Unit, onToggleScreenShare: () -> Unit,
    onToggleAudioRoute: (AudioRouteType) -> Unit, onToggleHold: (() -> Unit)?, onRequestVideo: (() -> Unit)?,
    onReturnToAudio: (() -> Unit)?, onCallTools: (() -> Unit)?, onFilter: (() -> Unit)?,
): List<CallControlItem> = buildList {
    val waiting = "Ready once the call connects"
    add(CallControlItem("Mute", if (session.isMuted) ChatyIconId.microphoneOff else ChatyIconId.microphone, on = session.isMuted, toggle = true,
        enabled = ready, reason = waiting, onState = "Muted", offState = "Microphone on", onClick = onToggleMute))
    // The label is the output in use now. Headsets are chosen in Android's own output picker.
    val speaker = session.audioRoute == AudioRouteType.speaker
    add(CallControlItem(
        label = when (session.audioRoute) {
            AudioRouteType.bluetooth -> "Bluetooth"
            AudioRouteType.wiredHeadset -> "Headset"
            AudioRouteType.speaker, AudioRouteType.earpiece -> "Speaker"
        },
        icon = when (session.audioRoute) {
            AudioRouteType.bluetooth -> ChatyIconId.bluetooth
            AudioRouteType.wiredHeadset -> ChatyIconId.headphones
            AudioRouteType.speaker, AudioRouteType.earpiece -> ChatyIconId.speaker
        },
        on = session.audioRoute != AudioRouteType.earpiece, toggle = outputs.isEmpty(), enabled = ready, reason = waiting,
        // With a headset or Bluetooth device connected, a press lists every place the sound can go.
        menu = if (outputs.isEmpty()) emptyList() else buildList {
            val wired = outputs.firstOrNull { it.first == AudioRouteType.wiredHeadset }
            if (wired == null) add(CallMenuEntry("Phone", ChatyIconId.callAudio) { onToggleAudioRoute(AudioRouteType.earpiece) })
            add(CallMenuEntry("Speaker", ChatyIconId.speaker) { onToggleAudioRoute(AudioRouteType.speaker) })
            outputs.forEach { (route, name) ->
                add(CallMenuEntry(name, if (route == AudioRouteType.bluetooth) ChatyIconId.bluetooth else ChatyIconId.headphones) { onToggleAudioRoute(route) })
            }
        },
        onClick = { onToggleAudioRoute(if (speaker) AudioRouteType.earpiece else AudioRouteType.speaker) },
    ))
    if (session.isVideo) {
        add(CallControlItem("Camera", if (session.isCameraOff) ChatyIconId.callVideoOff else ChatyIconId.callVideo, on = !session.isCameraOff, toggle = true,
            enabled = ready, reason = waiting, onClick = onToggleCamera))
        val canFlip = ready && !session.isCameraOff && !session.isSharingScreen
        add(CallControlItem("Flip", ChatyIconId.cameraSwitch, enabled = canFlip,
            reason = if (!ready) waiting else if (session.isSharingScreen) "Stop sharing your screen first" else "Turn the camera on first", onClick = onSwitchCamera))
        // Sharing the screen is a button of its own. It starts off and turns on only when pressed.
        add(CallControlItem("Share screen", if (session.isSharingScreen) ChatyIconId.screenShareStop else ChatyIconId.screenShare,
            // Available only once both people are connected.
            on = session.isSharingScreen, toggle = true, enabled = hasLocalMedia && session.state == com.example.chat.data.services.CallSessionState.connected, reason = waiting,
            onState = "Sharing your screen", offState = "Not sharing", onClick = onToggleScreenShare))
        val more = buildList {
            if (onReturnToAudio != null) add(CallMenuEntry("Switch to voice", ChatyIconId.callAudio, onClick = onReturnToAudio))
            if (onToggleHold != null) add(CallMenuEntry(if (session.isLocallyHeld) "Resume" else "Hold", if (session.isLocallyHeld) ChatyIconId.playArrow else ChatyIconId.pause, onClick = onToggleHold))
            if (onFilter != null) add(CallMenuEntry("Video filter", ChatyIconId.autoAwesome, onClick = onFilter))
            if (onCallTools != null) add(CallMenuEntry("Send a reaction", ChatyIconId.reactionAdd, onClick = onCallTools))
        }
        // More appears only when it holds two or more options; a single option is shown as its own button.
        when (more.size) {
            0 -> Unit
            1 -> more.first().let { only ->
                val short = when (only.label) { "Send a reaction" -> "React"; "Switch to voice" -> "Voice"; "Video filter" -> "Filter"; else -> only.label }
                add(CallControlItem(short, only.icon, onClick = only.onClick))
            }
            else -> add(CallControlItem("More", ChatyIconId.more, menu = more, onClick = {}))
        }
    } else {
        if (onRequestVideo != null) add(CallControlItem("Video", ChatyIconId.callVideo, onClick = onRequestVideo))
        if (onToggleHold != null) add(CallControlItem("Hold", if (session.isLocallyHeld) ChatyIconId.playArrow else ChatyIconId.pause,
            on = session.isLocallyHeld, toggle = true, onState = "On hold", offState = "Talking", onClick = onToggleHold))
        if (onCallTools != null) add(CallControlItem("React", ChatyIconId.reactionAdd, onClick = onCallTools))
    }
}

/**
 * When the call is over its controls fade but keep their space, so the person above does not jump.
 * They cannot be pressed or spoken from that moment. [after] takes their place.
 */
@Composable
private fun LeavingControls(over: Boolean, controls: @Composable () -> Unit, after: @Composable () -> Unit) {
    val motion = callMotion()
    val shown = remember { Animatable(if (over && !motion.loops) 0f else 1f) }
    LaunchedEffect(over) { shown.animateTo(if (over) 0f else 1f, tween(if (motion.loops) 220 else 0)) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().graphicsLayer { alpha = shown.value }.then(if (over) Modifier.clearAndSetSemantics { } else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { controls() }
        if (over) Box(Modifier.matchParentSize().pointerInput(Unit) { }, contentAlignment = Alignment.BottomCenter) { after() }
    }
}

/** Top or bottom furniture over video. Leaves the accessibility tree when it leaves the picture. */
@Composable
private fun VideoChrome(visible: Boolean, top: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val motion = callMotion()
    val ms = if (motion.loops) 160 else 0
    AnimatedVisibility(
        visible, modifier,
        enter = fadeIn(tween(ms)) + slideInVertically(ChatySprings.expand.specOrSnap(!motion.loops)) { if (top) -it / 3 else it / 3 },
        exit = fadeOut(tween(ms)) + slideOutVertically(ChatySprings.expand.specOrSnap(!motion.loops)) { if (top) -it / 3 else it / 3 },
        label = "video-chrome",
    ) { content() }
}

/** Things that need saying during a call: sharing, a reaction, a low battery or a lost microphone. */
@Composable
private fun CallNotices(session: ChatyCallSession, palette: CallPalette, reaction: String?, microphone: CallMicrophoneCaptureProvider?, modifier: Modifier) {
    Column(
        modifier.widthIn(max = 480.dp).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CallLowBatteryWarning(session.callId, session.isVideo && session.isActive)
        CallMicrophoneIndicator(microphone, session.isMuted || session.isLocallyHeld)
        if (session.isSharingScreen) CallNotice("You are sharing your screen", palette, icon = ChatyIconId.screenShare)
        if (reaction != null) CallNotice(reaction, palette)
        CallRouteNotice(session)
    }
}

/** Names the sound output for a moment when Android moves it. */
@Composable
private fun CallRouteNotice(session: ChatyCallSession) {
    var last by remember(session.callId) { mutableStateOf(session.audioRoute) }
    var shown by remember(session.callId) { mutableStateOf<AudioRouteType?>(null) }
    LaunchedEffect(session.callId, session.audioRoute) {
        if (last != session.audioRoute) {
            last = session.audioRoute
            shown = session.audioRoute
            delay(2000)
            shown = null
        }
    }
    shown?.let { CallAudioRouteIndicator(it) }
}

/** Own camera in a corner. Follows the finger, then settles against the nearer side. */
@Composable
private fun SelfView(
    session: ChatyCallSession, surfaces: CallVideoSurfaceProvider?, palette: CallPalette, canFlip: Boolean,
    onTouch: () -> Unit, onSwitchCamera: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val reduce = callMotion().reduce
        val touched by rememberUpdatedState(onTouch)
        val wide = with(density) { 112.dp.toPx() }
        val tall = with(density) { 152.dp.toPx() }
        val edge = with(density) { 14.dp.toPx() }
        val right = (with(density) { maxWidth.toPx() } - wide - edge).coerceAtLeast(edge)
        val floor = (with(density) { maxHeight.toPx() } - tall - edge).coerceAtLeast(edge)
        val at = remember(right, floor) { Animatable(Offset(right, minOf(edge * 5, floor)), Offset.VectorConverter) }
        // Draggable local preview PiP
        Box(
            Modifier.offset { IntOffset(at.value.x.roundToInt(), at.value.y.roundToInt()) }.size(112.dp, 152.dp)
                .clip(RoundedCornerShape(20.dp)).background(palette.panel)
                .pointerInput(right, floor, reduce) {
                    val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    var finger = Offset.Zero
                    fun settle(velocity: Offset) {
                        val toRight = finger.x + velocity.x * 0.12f > (right + edge) / 2f
                        val goal = Offset(if (toRight) right else edge, (finger.y + velocity.y * 0.12f).coerceIn(edge, floor))
                        scope.launch { at.animateTo(goal, ChatySprings.arrive.specOrSnap(reduce), velocity) }
                    }
                    detectDragGestures(
                        onDragStart = { speed.resetTracking(); finger = at.value },
                        onDragEnd = { touched(); settle(speed.calculateVelocity().let { Offset(it.x, it.y) }) },
                        onDragCancel = { settle(Offset.Zero) },
                    ) { change, drag ->
                        change.consume()
                        finger = Offset((finger.x + drag.x).coerceIn(edge, right), (finger.y + drag.y).coerceIn(edge, floor))
                        val next = finger
                        // Window position, not local position: the view moves with the finger.
                        speed.addPosition(change.uptimeMillis, next)
                        scope.launch { at.snapTo(next) }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (!session.isCameraOff && surfaces != null) LocalVideoSurface(session.callId, surfaces, mirror = surfaces.mirrorLocalPreview)
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ChatyIcon(if (session.isCameraOff) ChatyIconId.callVideoOff else ChatyIconId.profile, size = 32.dp, color = palette.inkSoft)
                Spacer(Modifier.height(6.dp))
                Text(if (session.isCameraOff) "Camera off" else "You", color = palette.inkSoft, fontSize = 12.sp)
            }
            if (canFlip && !session.isCameraOff) IconButton(onClick = onSwitchCamera, modifier = Modifier.align(Alignment.BottomEnd).size(48.dp)) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(palette.panel.copy(alpha = 0.8f)), contentAlignment = Alignment.Center) {
                    ChatyIcon(ChatyIconId.cameraSwitch, size = 18.dp, color = palette.ink, semanticLabel = "Switch camera")
                }
            }
        }
    }
}

/** The session went away before the screen could show it. With an error the person reads it first. */
@Composable
private fun MissingCall(setupError: String?, onBack: () -> Unit, onSessionGone: () -> Unit) {
    if (setupError == null) LaunchedEffect(Unit) { onSessionGone() }
    val colors = LocalAppColors.current
    Column(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        ChatyIcon(ChatyIconId.callEnd, size = 44.dp, color = colors.error)
        Spacer(Modifier.height(16.dp))
        Text("Call unavailable", color = colors.foreground, fontSize = 22.sp, fontWeight = FontWeight.W700)
        Spacer(Modifier.height(6.dp))
        Text(setupError ?: "This call is no longer available.", color = colors.foregroundSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Close", color = colors.primary, fontWeight = FontWeight.W600)
        }
    }
}

/** An outgoing call that ended without the other person answering. */
internal fun unansweredOutgoing(session: ChatyCallSession): Boolean = session.isOutgoing && session.connectedAt == null &&
    (session.state == CallSessionState.missed || (session.state == CallSessionState.ended && session.endReason == "no_answer"))

/** The state line for every call surface. The timer appears only once the peers are connected. */
fun statusLabel(session: ChatyCallSession, callDurationSeconds: Int): String = when (session.state) {
    CallSessionState.idle, CallSessionState.initiating -> CallPeerReach.waitingLabel(session)
    CallSessionState.ringing -> if (session.isOutgoing) CallPeerReach.waitingLabel(session) else "Calling"
    CallSessionState.incoming -> if (session.isVideo) "Incoming video call" else "Incoming voice call"
    CallSessionState.connecting -> "Connecting"
    CallSessionState.connected -> formatCallDuration(callDurationSeconds)
    CallSessionState.reconnecting -> "Reconnecting"
    CallSessionState.busy -> "On another call"
    CallSessionState.missed -> if (session.isOutgoing) "No answer" else "Missed call"
    CallSessionState.failed -> "Call failed"
    CallSessionState.declined -> "Declined"
    CallSessionState.ended -> if (unansweredOutgoing(session)) "No answer" else if (callDurationSeconds > 0) "Call ended · " + formatCallDuration(callDurationSeconds) else "Call ended"
}

/** Dart _formatDuration: mm:ss, switching to h:mm:ss after 59:59 (CALL-R1-03). */
fun formatCallDuration(totalSeconds: Int): String {
    val s = (totalSeconds % 60).toString().padStart(2, '0')
    if (totalSeconds >= 3600) {
        val h = totalSeconds / 3600
        val m = ((totalSeconds % 3600) / 60).toString().padStart(2, '0')
        return "$h:$m:$s"
    }
    val m = (totalSeconds / 60).toString().padStart(2, '0')
    return "$m:$s"
}

@Composable
private fun RemoteVideoSurface(session: ChatyCallSession, videoSurfaces: CallVideoSurfaceProvider?) {
    if (videoSurfaces == null || !videoSurfaces.hasRemoteVideo) return
    // A provider reference is an owner, not a value-equal profile. Replacing a session or
    // owner destroys the previous AndroidView with that exact owner's detach callback.
    key(session.callId, RendererProviderIdentity(videoSurfaces),
        RendererProviderIdentity(videoSurfaces.remoteRendererBindingIdentity)) {
        val owner = videoSurfaces
        AndroidView(
            factory = { context ->
                SurfaceViewRenderer(context).apply {
                    setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    runCatching { owner.attachRemoteRenderer(this) }.onFailure { android.util.Log.w("CallVideoRenderer", "Video surface could not attach", it) }
                }
            },
            update = { renderer ->
                renderer.setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { renderer -> owner.detachRenderer(renderer) },
        )
    }
}

/** Identity key: even providers implementing value equality own different native surfaces. */
internal class RendererProviderIdentity(private val provider: Any?) {
    override fun equals(other: Any?): Boolean = other is RendererProviderIdentity && provider === other.provider
    override fun hashCode(): Int = System.identityHashCode(provider)
}

@Composable
private fun LocalVideoSurface(callId: String, videoSurfaces: CallVideoSurfaceProvider, mirror: Boolean) {
    key(callId, RendererProviderIdentity(videoSurfaces),
        RendererProviderIdentity(videoSurfaces.localRendererBindingIdentity)) {
        val owner = videoSurfaces
        AndroidView(
            factory = { context ->
                SurfaceViewRenderer(context).apply {
                    // Above the remote picture, which is a surface of the same kind.
                    setZOrderMediaOverlay(true)
                    setMirror(mirror)
                    setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    runCatching { owner.attachLocalRenderer(this) }.onFailure { android.util.Log.w("CallVideoRenderer", "Video surface could not attach", it) }
                }
            },
            update = { renderer -> renderer.setMirror(mirror) },
            modifier = Modifier.fillMaxSize(),
            onRelease = { renderer -> owner.detachRenderer(renderer) },
        )
    }
}

/** Reports the session's actual output route, never a requested or guessed route. */
@Composable
internal fun CallAudioRouteIndicator(route: AudioRouteType) {
    val label = androidx.compose.ui.res.stringResource(callAudioRouteLabelResource(route))
    val description = androidx.compose.ui.res.stringResource(com.example.chat.R.string.call_audio_output, label)
    val colors = LocalAppColors.current
    Row(
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        }.background(colors.surface, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatyIcon(when (route) {
            AudioRouteType.earpiece -> ChatyIconId.earpiece
            AudioRouteType.speaker -> ChatyIconId.speaker
            AudioRouteType.bluetooth -> ChatyIconId.bluetooth
            AudioRouteType.wiredHeadset -> ChatyIconId.headphones
        }, size = 18.dp, color = colors.foreground)
        Spacer(Modifier.width(8.dp))
        Text(label, Modifier.clearAndSetSemantics { }, color = colors.foreground, fontSize = 14.sp, fontWeight = FontWeight.W500)
    }
}

internal fun callAudioRouteLabelResource(route: AudioRouteType): Int = when (route) {
    AudioRouteType.earpiece -> com.example.chat.R.string.call_audio_earpiece
    AudioRouteType.speaker -> com.example.chat.R.string.call_audio_speaker
    AudioRouteType.bluetooth -> com.example.chat.R.string.call_audio_bluetooth
    AudioRouteType.wiredHeadset -> com.example.chat.R.string.call_audio_wired
}

/** Headsets and Bluetooth devices that can take the call's sound right now, kept current as they come and go. */
@Composable
private fun rememberCallOutputs(): List<Pair<AudioRouteType, String>> {
    val context = androidx.compose.ui.platform.LocalContext.current
    val audio = androidx.compose.runtime.remember(context) { context.getSystemService(android.media.AudioManager::class.java) }
    fun read(): List<Pair<AudioRouteType, String>> = runCatching {
        audio?.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).orEmpty().mapNotNull { device ->
            val name = device.productName?.toString()?.takeIf { it.isNotBlank() && it != android.os.Build.MODEL }
            when (device.type) {
                android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO, android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                android.media.AudioDeviceInfo.TYPE_BLE_HEADSET -> AudioRouteType.bluetooth to (name ?: "Bluetooth")
                android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                android.media.AudioDeviceInfo.TYPE_USB_HEADSET -> AudioRouteType.wiredHeadset to (name ?: "Headphones")
                else -> null
            }
        }.distinctBy { it.first }
    }.getOrDefault(emptyList())
    var outputs by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(read()) }
    androidx.compose.runtime.DisposableEffect(audio) {
        val callback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>?) { outputs = read() }
            override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>?) { outputs = read() }
        }
        runCatching { audio?.registerAudioDeviceCallback(callback, android.os.Handler(android.os.Looper.getMainLooper())) }
        onDispose { runCatching { audio?.unregisterAudioDeviceCallback(callback) } }
    }
    return outputs
}

package com.example.chat.ui.calls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.height
import com.example.chat.ServiceLocator
import com.example.chat.data.services.AudioRouteType
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.CallVideoSurfaceProvider
import kotlinx.coroutines.launch

/**
 * Global call layer (Dart main.dart MaterialApp.builder: incoming-call screen,
 * full-screen OngoingCallScreen, in-app video PiP and call island rendered
 * above every route while authenticated). It starts the call lifecycle
 * coordinator and presentation controller, and routes every action to the real
 * CallSignalingService. No call is created here: ringing comes only from the
 * signaling service's remote-signal handling.
 *
 * Known gaps (not faked): native system PiP is wired but device-unverified, the effect
 * provider is unset, and call-record persistence is the sink gap noted in
 * ServiceLocator.callSignaling.
 */
@Composable
fun GlobalCallHost(isAuthenticated: Boolean) {
    if (!isAuthenticated) return
    val service = remember { ServiceLocator.callSignaling }
    val feedback = remember { ServiceLocator.callQualityFeedback }
    val qualityPrompt by feedback.prompt.collectAsState()
    var qualitySaveBusy by remember { mutableStateOf(false) }

    val presentation = remember { ServiceLocator.callPresentationController }
    remember { ServiceLocator.callLifecycle }
    val prefsStore = remember { ServiceLocator.callPresentationPrefs }
    val scope = rememberCoroutineScope()
    val hostContext = androidx.compose.ui.platform.LocalContext.current
    fun callAction(callId: String?, failureMessage: String, action: suspend () -> Unit) {
        scope.launch {
            if (callId == null || service.currentSession?.callId != callId) return@launch
            runCallAction(onFailure = {
                android.widget.Toast.makeText(hostContext, failureMessage, android.widget.Toast.LENGTH_SHORT).show()
            }, action = action)
        }
    }
    val shareContext = hostContext
    val screenShareLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val callId = service.currentSession?.callId
        if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
            service.setScreenCapturePermission(data)
            callAction(callId, "Unable to start screen sharing.") { service.toggleScreenShare() }
        }
    }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(service, presentation, prefsStore) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var attached = true
        val l: () -> Unit = { handler.post { if (attached) revision++ }; Unit }
        service.addStateListener(l)
        presentation.addListener(l)
        prefsStore.addListener(l)
        ServiceLocator.apiBackend.addListener(l)
        onDispose {
            attached = false
            service.removeStateListener(l)
            presentation.removeListener(l)
            prefsStore.removeListener(l)
            ServiceLocator.apiBackend.removeListener(l)
        }
    }
    val feedbackRequest = qualityPrompt
    val feedbackLocked by ServiceLocator.appLock.lockRequired.collectAsState()
    val feedbackLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val feedbackLifecycleState by feedbackLifecycle.lifecycle.currentStateFlow.collectAsState()
    if (feedbackRequest != null && !feedbackLocked &&
        feedbackRequest.owner === ServiceLocator.apiBackend.authSnapshot() &&
        feedbackLifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
        service.currentSession?.state?.isTerminal != false) {
        com.example.chat.ui.kit.ChatyConfirmationDialog(
            onDismissRequest = { if (!qualitySaveBusy) feedback.skip(feedbackRequest) },
            title = { androidx.compose.material3.Text("How was call quality?") },
            text = { androidx.compose.material3.Text("Optional feedback stays on this device. No call details or answers are uploaded.") },
            confirmButton = {
                androidx.compose.material3.TextButton(enabled = !qualitySaveBusy, onClick = {
                    qualitySaveBusy = true
                    scope.launch { try {
                        if (!ServiceLocator.appLock.lockRequired.value && feedback.rate(feedbackRequest, true).isFailure)
                            android.widget.Toast.makeText(hostContext, "Feedback could not be saved.", android.widget.Toast.LENGTH_SHORT).show()
                    } finally { qualitySaveBusy = false } }
                }) { androidx.compose.material3.Text("Good") }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    androidx.compose.material3.TextButton(enabled = !qualitySaveBusy, onClick = {
                        qualitySaveBusy = true
                        scope.launch { try {
                            if (!ServiceLocator.appLock.lockRequired.value && feedback.rate(feedbackRequest, false).isFailure)
                                android.widget.Toast.makeText(hostContext, "Feedback could not be saved.", android.widget.Toast.LENGTH_SHORT).show()
                        } finally { qualitySaveBusy = false } }
                    }) { androidx.compose.material3.Text("Poor") }
                    androidx.compose.material3.TextButton(enabled = !qualitySaveBusy,
                        onClick = { feedback.skip(feedbackRequest) }) { androidx.compose.material3.Text("Skip") }
                }
            },
        )
    }
    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(service, hostView) {
        val waiting: () -> Unit = {
            val activeCallId = service.currentSession?.callId
            val waitingOwner = ServiceLocator.apiBackend.authSnapshot()
            val name = service.lastWaitingCallerName ?: "Unknown caller"
            hostView.post {
                if (hostView.isAttachedToWindow && ServiceLocator.apiBackend.authSnapshot() === waitingOwner &&
                    !ServiceLocator.appLock.lockRequired.value &&
                    feedbackLifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                    service.currentSession?.callId == activeCallId &&
                    service.currentSession?.state?.isTerminal == false) {
                    com.example.chat.ui.kit.ChatyHapticsPort.error(hostView)
                    android.widget.Toast.makeText(hostContext,
                        "$name tried to call. Your current call continues.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
        service.addCallWaitingListener(waiting)
        onDispose { service.removeCallWaitingListener(waiting) }
    }
    @Suppress("UNUSED_EXPRESSION") revision
    CallGoodbye(service, presentation, locked = feedbackLocked, revision = revision)
    val notificationPreviewOwner = remember(service.currentSession?.callId) { IncomingPreviewOwner() }
    DisposableEffect(notificationPreviewOwner) { onDispose { notificationPreviewOwner.close() } }
    // "Answer" tapped on the incoming-call notification: accept as soon as the offer is here
    // (when the app was closed it arrives a moment after the socket reconnects).
    val pendingCallAction by com.example.chat.notifications.ChatyNotifications.pendingCallAction
        .collectAsState()
    androidx.compose.runtime.LaunchedEffect(pendingCallAction, revision) {
        val act = pendingCallAction ?: return@LaunchedEffect
        if (act.owner == null || ServiceLocator.apiBackend.authSnapshot() !== act.owner) {
            com.example.chat.notifications.ChatyNotifications.consumeCallAction()
            return@LaunchedEffect
        }
        val cs = service.currentSession
        if (cs == null || cs.callId != act.callId) return@LaunchedEffect
        com.example.chat.notifications.ChatyNotifications.consumeCallAction()
        if (cs.state != CallSessionState.incoming) return@LaunchedEffect
        if (act.answer) {
            notificationPreviewOwner.close()
            presentation.showFullScreen()
            callAction(cs.callId, "Unable to accept the call. Check microphone and camera permissions.") { service.acceptCall() }
        }
    }
    // Dart main.dart:808-830: the DynamicIslandController is always registered, so the call island is a controller
    // payload (id call_<callId>) while the session is active in island presentation, removed otherwise.
    // The standalone ChatyCallIsland is Dart's `showIsland`, which is false whenever the controller exists.
    val islandContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    androidx.compose.runtime.SideEffect {
        val islandCtrl = ServiceLocator.dynamicIslandController
        val cs = service.currentSession
        // isActive excludes incoming by model design, but incoming is still a live
        // call and must expose the approved Answer/Decline island controls.
        if (cs != null && !cs.state.isTerminal && presentation.isInAppIsland) {
            islandCtrl.postPayload(
                com.example.chat.ui.island.DynamicIslandPayload(
                    id = "call_${cs.callId}",
                    type = if (cs.state == CallSessionState.incoming) com.example.chat.ui.island.IslandPayloadType.incomingCall
                    else com.example.chat.ui.island.IslandPayloadType.ongoingCall,
                    title = ServiceLocator.apiBackend.callDisplayNameFor(cs.remoteUserId)
                        ?: com.example.chat.data.services.CallContactName.meaningful(cs.remoteDisplayName) ?: "Unknown caller",
                    message = if (cs.isVideo) "Video Call" else "Voice Call",
                    timestamp = java.time.Instant.now(),
                    durationSeconds = service.callDurationSeconds,
                    isVideo = cs.isVideo,
                    isMuted = cs.isMuted,
                    callStatusLabel = compactCallStatus(cs.state, service.callDurationSeconds),
                    callShowsDuration = cs.state == CallSessionState.connected,
                    onToggleCallMute = { callAction(cs.callId, "Unable to change microphone state.") { service.toggleMute() } },
                    // Phone, speaker, then a connected headset or Bluetooth device, in turn.
                    onToggleCallSpeaker = { callAction(cs.callId, "Unable to change audio route.") {
                        service.setAudioRoute(nextCallRoute(islandContext, cs.audioRoute))
                    } },
                    isSpeaker = cs.audioRoute == AudioRouteType.speaker,
                    callOutput = when (cs.audioRoute) {
                        AudioRouteType.speaker -> "Speaker"
                        AudioRouteType.bluetooth -> "Bluetooth"
                        AudioRouteType.wiredHeadset -> "Headphones"
                        AudioRouteType.earpiece -> "Phone"
                    },
                    onTap = { if (cs.isVideo) presentation.expandFromIsland() else presentation.showFullScreen() },
                    onAcceptCall = { callAction(cs.callId, "Unable to accept the call. Check microphone and camera permissions.") { service.acceptCall() } },
                    onDeclineCall = { callAction(cs.callId, "Unable to decline the call.") {
                        if (service.currentSession?.state == CallSessionState.incoming) service.declineCall() else service.endCall()
                    } },
                ),
                autoExpand = cs.state == CallSessionState.incoming,
            )
        } else {
            islandCtrl.removePayloadsWhere { it.id.startsWith("call_") }
        }
    }
    OutgoingCallTones(service.currentSession?.takeIf { it.isOutgoing && !it.isDemo }?.state)
    // Spoken call outcomes (unreachable, not answering, busy, on hold). Runs in its own object so it keeps speaking
    // after the call screen closes.
    val announceContext = androidx.compose.ui.platform.LocalContext.current
    val announceSession = service.currentSession?.takeIf { it.isOutgoing && !it.isDemo }
    androidx.compose.runtime.LaunchedEffect(announceSession?.callId, announceSession?.state, announceSession?.isRemotelyHeld) {
        CallAnnouncer.observe(announceContext, announceSession)
    }
    val liveSession = service.currentSession ?: return
    val session = liveSession.copy(remoteDisplayName =
        ServiceLocator.apiBackend.callDisplayNameFor(liveSession.remoteUserId)
            ?: com.example.chat.data.services.CallContactName.meaningful(liveSession.remoteDisplayName)
            ?: if (liveSession.isOutgoing) "Contact" else "Unknown caller")
    var reminderDismissed by remember(session.callId) { mutableStateOf(false) }
    var reminderBusy by remember(session.callId) { mutableStateOf(false) }
    val reminderOwner = remember(session.callId) { ServiceLocator.apiBackend.authSnapshot() }
    // Prior reminder condition omitted lock, foreground and owner admission.
    if (!session.isDemo && !session.isOutgoing && session.state == CallSessionState.declined && !reminderDismissed &&
        !feedbackLocked && feedbackRequest == null &&
        reminderOwner === ServiceLocator.apiBackend.authSnapshot() &&
        feedbackLifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
        com.example.chat.ui.kit.ChatyConfirmationDialog(
            onDismissRequest = { if (!reminderBusy) reminderDismissed = true },
            title = { androidx.compose.material3.Text("Call back later?") },
            text = { androidx.compose.material3.Text("Set a private reminder in about 15 minutes to review declined calls. Android may delay it. Replaces your pending call-back reminder. No call is made automatically; notifications must be allowed. Chaty must stay running: restarting the app process, signing out or changing the sign-in session cancels this reminder.") },
            confirmButton = { androidx.compose.material3.TextButton(enabled = !reminderBusy, onClick = {
                if (ServiceLocator.appLock.lockRequired.value ||
                    !feedbackLifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) ||
                    ServiceLocator.apiBackend.authSnapshot() !== reminderOwner ||
                    service.currentSession?.callId != session.callId ||
                    service.currentSession?.state != CallSessionState.declined) return@TextButton
                reminderBusy = true
                scope.launch { try {
                    val result = CallCallbackReminder.schedule(hostContext, reminderOwner)
                    android.widget.Toast.makeText(hostContext,
                        if (result.isSuccess) "Call-back reminder scheduled." else "Reminder could not be scheduled.",
                        android.widget.Toast.LENGTH_LONG).show()
                    if (result.isSuccess) reminderDismissed = true
                } finally { reminderBusy = false } }
            }) { androidx.compose.material3.Text("Remind me") } },
            dismissButton = { androidx.compose.material3.TextButton(enabled = !reminderBusy,
                onClick = { reminderDismissed = true }) { androidx.compose.material3.Text("Not now") } },
        )
    }
    fun minimizeCall() {
        // The app's own window becomes the floating window, so opening Chaty again shows the app, not a separate
        // call-only screen. Without system support it shrinks to the in-app floating call.
        // Previous: if (!com.example.chat.CallPipActivity.launch(hostContext)) presentation.minimizeToPipOrIsland()
        var c: android.content.Context? = hostContext
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        // Owner, 2026-12-28: during a voice call the floating window held the whole app, so Chaty could not be used.
        // A voice call now steps back into the app, with a bar on top to return to it; video still floats.
        // Owner, 2026-12-28 (recording): a video call minimized into the phone's floating window too, which again
        // took the whole app with it. Both kinds now stay inside Chaty: video floats as a small window over the
        // chats, voice shows the bar on top. The phone's floating window is used only when you leave Chaty.
        val entered = false && runCatching { (c as? com.example.chat.MainActivity)?.enterCallPip() == true }.getOrDefault(false)
        if (!entered) presentation.minimizeToPipOrIsland()
    }
    // A separate call-only task floats; this app's navigation composition remains mounted.
    androidx.activity.compose.BackHandler(enabled = session.isActive && presentation.isFullScreen) { minimizeCall() }
    val prefs = prefsStore.value
    val bundlePresentation = remember(prefs.callExperienceBundleId, session.state) {
        com.example.chat.ui.calls.bundles.resolveCallBundlePresentation(prefs.callExperienceBundleId, session.state)
    }
    val activeBundle = bundlePresentation.bundleId
    val photoUrl = callPhotoUrl(session.remoteUserId)

    val incomingGate = remember(session.callId) { IncomingCallActionGate() }
    var incomingActionPending by remember(session.callId) { mutableStateOf(false) }
    var incomingBanner by remember(session.callId) { mutableStateOf(false) }
    fun incomingAction(action: suspend () -> Unit) {
        if (service.currentSession?.state != CallSessionState.incoming || !incomingGate.tryEnter()) return
        incomingActionPending = true
        scope.launch {
            try {
                if (service.currentSession?.callId != session.callId) return@launch
                runCallAction(onFailure = {
                    android.widget.Toast.makeText(hostContext, "Unable to update the call. Check microphone and camera permissions.", android.widget.Toast.LENGTH_SHORT).show()
                }, action = action)
            } finally { incomingGate.complete(); incomingActionPending = false }
        }
    }
    val incomingPreviewOwner = notificationPreviewOwner
    KeepCallKeyboardClosed(enabled = (bundlePresentation.incoming && !incomingBanner) ||
        (session.isActive && presentation.isFullScreen))
    if (bundlePresentation.incoming) {
        com.example.chat.ui.calls.bundles.BundleIncomingCallView(
            bundleId = activeBundle,
            session = session,
            actionPending = incomingActionPending,
            banner = incomingBanner,
            localPreviewOwner = incomingPreviewOwner,
            photoUrl = photoUrl,
            onExpand = { incomingBanner = false },
            onMinimize = { incomingPreviewOwner.close(); incomingBanner = true },
            onAccept = { incomingAction {
                incomingPreviewOwner.close()
                presentation.showFullScreen()
                service.acceptCall()
            } },
            onDecline = { incomingPreviewOwner.close(); incomingAction { service.declineCall() } },
        )
        return
    }
    val terminalNotice = session.state == CallSessionState.busy || session.state == CallSessionState.failed
    var dismissedNotice by remember(session.callId, session.state) { mutableStateOf(false) }
    if (!session.isActive && (!terminalNotice || dismissedNotice)) return

    val surfaces = service.activeMedia as? CallVideoSurfaceProvider
    val upgradePhase = service.videoUpgradePhase
    if (upgradePhase == com.example.chat.data.services.VideoUpgradeState.Phase.INCOMING) {
        androidx.compose.material3.AlertDialog(onDismissRequest = { service.declineVideoUpgrade() },
            title = { androidx.compose.material3.Text("Switch to video?") },
            text = { androidx.compose.material3.Text("${session.remoteDisplayName} wants to use video. Your camera will stay off until both sides agree and setup finishes. Audio continues if you decline.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { service.acceptVideoUpgrade() }) { androidx.compose.material3.Text("Accept video") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { service.declineVideoUpgrade() }) { androidx.compose.material3.Text("Keep audio") } })
    } else if (upgradePhase == com.example.chat.data.services.VideoUpgradeState.Phase.OUTGOING || upgradePhase == com.example.chat.data.services.VideoUpgradeState.Phase.NEGOTIATING) {
        androidx.compose.material3.AlertDialog(onDismissRequest = { service.cancelVideoUpgrade() },
            title = { androidx.compose.material3.Text(if (upgradePhase == com.example.chat.data.services.VideoUpgradeState.Phase.OUTGOING) "Waiting for video consent" else "Setting up video") },
            text = { androidx.compose.material3.Text("Audio remains connected. Video starts only when both sides agree and setup succeeds.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { service.cancelVideoUpgrade() }) { androidx.compose.material3.Text("Cancel video") } })
    }
    var toolsOpen by remember(session.callId) { mutableStateOf(false) }
    if (toolsOpen && !terminalNotice) {
        CallToolsDialog(
            onReaction = { emoji ->
                if (service.sendLocalCallReaction(emoji)) toolsOpen = false
                else android.widget.Toast.makeText(hostContext, "Wait a moment, then try again.", android.widget.Toast.LENGTH_SHORT).show()
            }, onDismiss = { toolsOpen = false })
    }
    // In the floating window the call shows only who it is with and how long it has run; Mute is a window action.
    var inSystemPip by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val pip = ServiceLocator.nativeCallPip
        val l: (Boolean) -> Unit = { inSystemPip = it }
        pip.addModeListener(l)
        onDispose { pip.removeModeListener(l) }
    }
    if (inSystemPip && !terminalNotice) {
        CompactPipCallView(session)
    } else if (presentation.isFullScreen || terminalNotice) {
        OngoingCallScreen(
            session = session,
            callDurationSeconds = service.callDurationSeconds,
            hasLocalMedia = service.hasLocalMedia,
            microphoneCapture = service.activeMedia as? com.example.chat.data.services.CallMicrophoneCaptureProvider,
            videoSurfaces = surfaces,
            setupError = when (session.healthIssue) {
                com.example.chat.data.services.CallHealthIssue.setupTimedOut -> "The call took too long to connect. Try again."
                com.example.chat.data.services.CallHealthIssue.microphoneUnavailable -> "The microphone stopped working. End the call and check microphone access."
                null -> null
            },
            template = bundlePresentation.template,
            bundleId = activeBundle,
            pictureInPictureEnabled = prefs.pictureInPictureEnabled,
            onBack = { minimizeCall() },
            onSessionGone = {
                if (terminalNotice) dismissedNotice = true
                else presentation.minimizeToPipOrIsland()
            },
            onCallTools = if (session.state == CallSessionState.connected) ({ toolsOpen = true }) else null,
            onToggleHold = if (service.canHoldLocally) ({
                if (!service.toggleLocalHold()) android.widget.Toast.makeText(hostContext,
                    "Hold could not be changed. The call is as it was.", android.widget.Toast.LENGTH_SHORT).show()
            }) else null,
            // Sending the notice does not prove that it arrived, so the words stop at what is known.
            callToolsStatus = when {
                !session.isLocallyHeld -> null
                service.localHoldNoticeAttempted -> "Your microphone, camera and sound are paused."
                else -> "Your microphone, camera and sound are paused. They may not know you put the call on hold."
            },
            photoUrl = photoUrl,
            reactionText = service.callReaction?.let { r -> "${r.emoji} " + if (r.fromPeer) session.remoteDisplayName else if (r.deliveredToPeer) "Sent" else "Only you can see this" },
            onRequestVideo = if (service.canRequestVideoUpgrade) ({ service.requestVideoUpgrade(); Unit }) else null,
            videoUpgradeStatus = service.videoUpgradeNotice,
            onReturnToAudio = if (session.isVideo && service.videoUpgradePhase == com.example.chat.data.services.VideoUpgradeState.Phase.VIDEO) ({ service.returnToAudio() }) else null,
            onEndCall = { service.endCall() },
            onToggleMute = { service.toggleMute() },
            onToggleCamera = { service.toggleCamera() },
            onSwitchCamera = { callAction(session.callId, "Unable to switch camera.") { service.switchCamera() } },
            // Sharing starts off for both people. Tapping it first shows Android's own "Start recording or casting?"
            // prompt; sharing begins only after you allow it there.
            onToggleScreenShare = {
                if (session.isSharingScreen) callAction(session.callId, "Unable to change screen sharing.") { service.toggleScreenShare() }
                else runCatching {
                    val mpm = shareContext.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
                    screenShareLauncher.launch(mpm.createScreenCaptureIntent())
                }
            },
            onToggleAudioRoute = { route: AudioRouteType -> callAction(session.callId, "Choose Bluetooth or a headset through the system audio controls.") { service.setAudioRoute(route) } },
            onEnterNativePip = {
                // Dart _enterNativePip: settings gate, then system PiP, else a message.
                if (!prefs.pictureInPictureEnabled) {
                    android.widget.Toast.makeText(hostContext, "Picture-in-picture is disabled in Call settings.", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    minimizeCall()
                }
            },
        )
        // Owner, 2026-12-28: connection health on the call screen, as signal bars, once the call is connected.
        if (session.state == CallSessionState.connected || session.state == CallSessionState.reconnecting)
            CallSignalBars(if (session.state == CallSessionState.reconnecting) com.example.chat.data.services.CallNetworkProfile.ultraWeak else service.callNetworkProfile)
        return
    }
    if (presentation.isInAppVideoPip) {
        // GlobalCallHost is no longer inside AppRoot's consumed-inset Box, so the
        // draggable PiP (which clamps to its parent's measured bounds) gets its own
        // safe-drawing bounds here. Full-screen/incoming screens are Scaffolds that
        // paint full-bleed and apply system-bar padding to their own content.
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        InAppCallPip(
            bundleId = activeBundle,
            session = session,
            videoSurfaces = surfaces,
            durationSeconds = service.callDurationSeconds,
            onTap = { presentation.expandToFullScreen() },
            onCollapseToIsland = { presentation.collapseToIsland() },
            onEndCall = { service.endCall() },
        )
        }
    } else if (session.isActive && !presentation.isFullScreen && !presentation.isInAppIsland && !inSystemPip) {
        // Owner, 2026-12-28: with the call stepped back into the app, a bar on top shows it is still going and
        // brings it back with one tap, the way other chat apps do.
        val colors = com.example.chat.ui.theme.LocalAppColors.current
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopCenter) {
            androidx.compose.foundation.layout.Row(
                Modifier.padding(top = 6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    .background(androidx.compose.ui.graphics.Color(0xFF1FA855))
                    .clickable(onClickLabel = "Return to call") { presentation.showFullScreen() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.callAudio, size = 16.dp, color = androidx.compose.ui.graphics.Color.White)
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Text("Tap to return to call · " + statusLabel(session, service.callDurationSeconds),
                    color = androidx.compose.ui.graphics.Color.White, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.W600)
            }
        }
    }
}

/** The caller's photo from the directory already on this phone. Honours the setting that hides photos in chats. */
private fun callPhotoUrl(userId: String): String? {
    if (ServiceLocator.preferencesController.conversation.hideProfilePicture) return null
    return ServiceLocator.apiBackend.users.firstOrNull { it.id == userId }?.avatarUrl?.takeIf { it.isNotBlank() }
}

private class FinishedCall(val session: com.example.chat.data.services.ChatyCallSession, val seconds: Int, val owner: Any)

/**
 * Keeps a finished call on screen for a moment, so it closes with its result and length instead of
 * vanishing. Presentation only: the service has already ended the call and forgotten it, nothing
 * here can act on it, and a new call or the app lock replaces it at once.
 */
@Composable
private fun CallGoodbye(
    service: com.example.chat.data.services.CallSignalingService, presentation: CallPresentationController, locked: Boolean,
    // Read so that every published call change is seen here, including the moment the session is cleared.
    @Suppress("UNUSED_PARAMETER") revision: Int,
) {
    val memory = remember { arrayOfNulls<FinishedCall>(1) }
    var ending by remember { mutableStateOf<FinishedCall?>(null) }
    val live = service.currentSession
    val owner = ServiceLocator.apiBackend.authSnapshot()
    androidx.compose.runtime.SideEffect {
        val last = memory[0]
        when {
            live != null && live.isActive -> {
                memory[0] = if (presentation.isFullScreen) FinishedCall(live, service.callDurationSeconds, owner) else null
                ending = null
            }
            live != null && !live.state.isTerminal -> { memory[0] = null; ending = null }
            // Busy and failed calls keep their own, longer notice.
            live != null && (live.state == CallSessionState.busy || live.state == CallSessionState.failed) -> memory[0] = null
            last != null -> {
                memory[0] = null
                val ended = live?.takeIf { it.callId == last.session.callId }
                val state = ended?.state ?: CallSessionState.ended
                // The reason travels with it, so an unanswered call can say "No answer" and wait to be closed.
                if (last.owner === owner) ending = FinishedCall(last.session.copy(state = state, endReason = ended?.endReason), last.seconds, owner)
            }
        }
    }
    val shown = ending ?: return
    if (locked || shown.owner !== owner) return
    val name = ServiceLocator.apiBackend.callDisplayNameFor(shown.session.remoteUserId)
        ?: com.example.chat.data.services.CallContactName.meaningful(shown.session.remoteDisplayName) ?: "Contact"
    val done = { ending = null }
    OngoingCallScreen(
        session = shown.session.copy(remoteDisplayName = name, isSharingScreen = false),
        callDurationSeconds = shown.seconds, hasLocalMedia = false, videoSurfaces = null, setupError = null,
        template = CallScreenTemplate.chatyClassic,
        bundleId = com.example.chat.ui.calls.bundles.CallBundleId.fromId(ServiceLocator.callPresentationPrefs.value.callExperienceBundleId),
        pictureInPictureEnabled = false, observeNativePip = false, photoUrl = callPhotoUrl(shown.session.remoteUserId),
        onBack = done, onSessionGone = done, onEndCall = done, onToggleMute = {}, onToggleCamera = {}, onSwitchCamera = {},
        onToggleScreenShare = {}, onToggleAudioRoute = {}, onEnterNativePip = {},
        // Same number of controls as a moment ago, so the fading grid keeps its shape. None can be pressed.
        onToggleHold = if (shown.session.connectedAt != null) ({}) else null, onCallTools = if (shown.session.connectedAt != null) ({}) else null,
    )
}

/** The next place for a call's sound: the phone (or wired headphones when plugged in), the speaker, then Bluetooth when connected. */
internal fun nextCallRoute(context: android.content.Context, current: AudioRouteType): AudioRouteType {
    val outputs = runCatching {
        context.getSystemService(android.media.AudioManager::class.java)?.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).orEmpty().map { it.type }
    }.getOrDefault(emptyList())
    val wired = outputs.any { it == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET || it == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it == android.media.AudioDeviceInfo.TYPE_USB_HEADSET }
    val bluetooth = outputs.any { it == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET }
    val order = buildList {
        add(if (wired) AudioRouteType.wiredHeadset else AudioRouteType.earpiece)
        add(AudioRouteType.speaker)
        if (bluetooth) add(AudioRouteType.bluetooth)
    }
    return order[(order.indexOf(current) + 1).mod(order.size)]
}

/**
 * What a caller hears while waiting, from the state the call reports: a soft double beep every two seconds
 * while the other phone has not been reached, the ring-back once it rings, and a busy tone for a few seconds
 * when they are on another call. Silence in every other state.
 */
@Composable
internal fun OutgoingCallTones(state: CallSessionState?) {
    androidx.compose.runtime.LaunchedEffect(state) {
        if (state != CallSessionState.initiating && state != CallSessionState.ringing && state != CallSessionState.busy) return@LaunchedEffect
        val tone = runCatching { android.media.ToneGenerator(android.media.AudioManager.STREAM_VOICE_CALL, 70) }.getOrNull() ?: return@LaunchedEffect
        try {
            when (state) {
                // Still trying to reach their phone: a soft tick each second, no ringing until it is reached.
                CallSessionState.initiating -> while (true) {
                    tone.startTone(android.media.ToneGenerator.TONE_CDMA_PIP, 60)
                    kotlinx.coroutines.delay(1000)
                }
                CallSessionState.ringing -> {
                    tone.startTone(android.media.ToneGenerator.TONE_SUP_RINGTONE)
                    kotlinx.coroutines.awaitCancellation()
                }
                // Busy: the spoken announcement comes first, then a short busy tone.
                else -> {
                    kotlinx.coroutines.delay(5200)
                    tone.startTone(android.media.ToneGenerator.TONE_SUP_BUSY)
                    kotlinx.coroutines.delay(2500)
                }
            }
        } finally {
            runCatching { tone.stopTone() }
            tone.release()
        }
    }
}

/** Four bars for how well the call's connection measured, with a word when it is weak. */
@Composable
private fun CallSignalBars(profile: com.example.chat.data.services.CallNetworkProfile?) {
    val bars = when (profile) {
        null -> return
        com.example.chat.data.services.CallNetworkProfile.ultraWeak -> 1
        com.example.chat.data.services.CallNetworkProfile.weak -> 2
        com.example.chat.data.services.CallNetworkProfile.balanced -> 3
        else -> 4
    }
    val tint = when (bars) { 1 -> androidx.compose.ui.graphics.Color(0xFFE5484D); 2 -> androidx.compose.ui.graphics.Color(0xFFF5A524)
        else -> androidx.compose.ui.graphics.Color(0xFF30C26B) }
    val words = when (bars) { 1 -> "Poor connection"; 2 -> "Weak connection"; 3 -> "Good connection"; else -> "Strong connection" }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopEnd) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(top = 14.dp, end = 16.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f)).padding(horizontal = 10.dp, vertical = 6.dp)
                .semantics(mergeDescendants = true) { contentDescription = words },
            verticalAlignment = Alignment.Bottom,
        ) {
            for (i in 1..4) {
                Box(Modifier.padding(end = 2.dp).width(4.dp).height((4 + i * 3).dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(1.dp))
                    .background(if (i <= bars) tint else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.3f)))
            }
            if (bars <= 2) {
                androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                androidx.compose.material3.Text(words, color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp)
            }
        }
    }
}

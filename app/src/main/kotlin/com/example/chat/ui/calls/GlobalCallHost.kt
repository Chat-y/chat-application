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
                    onToggleCallSpeaker = { callAction(cs.callId, "Unable to change audio route.") {
                        service.setAudioRoute(if (cs.audioRoute == AudioRouteType.speaker) AudioRouteType.earpiece else AudioRouteType.speaker)
                    } },
                    isSpeaker = cs.audioRoute == AudioRouteType.speaker,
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
        if (!com.example.chat.CallPipActivity.launch(hostContext)) presentation.minimizeToPipOrIsland()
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
    if (presentation.isFullScreen || terminalNotice) {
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
            onToggleScreenShare = { callAction(session.callId, "Unable to change screen sharing.") { service.toggleScreenShare() } },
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
                val state = live?.takeIf { it.callId == last.session.callId }?.state ?: CallSessionState.ended
                if (last.owner === owner) ending = FinishedCall(last.session.copy(state = state), last.seconds, owner)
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
        onBack = done, onSessionGone = done, onEndCall = {}, onToggleMute = {}, onToggleCamera = {}, onSwitchCamera = {},
        onToggleScreenShare = {}, onToggleAudioRoute = {}, onEnterNativePip = {},
        // Same number of controls as a moment ago, so the fading grid keeps its shape. None can be pressed.
        onToggleHold = if (shown.session.connectedAt != null) ({}) else null, onCallTools = if (shown.session.connectedAt != null) ({}) else null,
    )
}

package com.example.chat.ui.calls.bundles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.theme.ThemePresets
import com.example.chat.data.services.AudioRouteType
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.ChatyCallSession
import com.example.chat.ui.calls.BundleApplyTarget
import com.example.chat.ui.calls.CallControlItem
import com.example.chat.ui.calls.CallMotion
import com.example.chat.ui.calls.LocalCallMotion
import com.example.chat.ui.calls.OngoingCallScreen
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyActionButton
import com.example.chat.ui.kit.ChatyAppBar
import com.example.chat.ui.kit.ChatyDropdownMenu
import com.example.chat.ui.kit.ChatyDropdownMenuItem
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.theme.ChatyTheme
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import com.example.chat.ui.theme.LocalThemeConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The person in every preview is the signed-in user, so the screen reads as their own. No contact, camera, sound or
 * call is involved. Falls back to a neutral label when no name is known. */
private val PreviewSession: ChatyCallSession get() {
    val me = runCatching { com.example.chat.ServiceLocator.apiBackend.currentUser }.getOrNull()
    val name = me?.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "You"
    val initials = me?.avatarInitials?.takeIf { it.isNotBlank() }
        ?: name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
    return ChatyCallSession(
        callId = "preview", remoteUserId = "preview", remoteDisplayName = name, remoteAvatarInitials = initials,
        remoteAvatarColorHex = me?.avatarColorHex,
        isVideo = false, isOutgoing = false, state = CallSessionState.incoming, startedAt = java.time.Instant.EPOCH, isDemo = true,
    )
}
private const val PREVIEW_SECONDS = 142

/** Designs with a message layout under the same name can be used for chats as well. */
private val CallBundleId.hasMessageDesign: Boolean get() = this != CallBundleId.LIQUID_GLASS

/** Settings, Calls, Call screen style: every design as real miniatures, a full preview, and Apply. */
@Composable
fun CallExperienceBundlePickerScreen(
    currentBundleId: String,
    onApplyBundle: (String) -> Unit,
    onBack: () -> Unit,
    onApplyScopedBundle: (suspend (String, BundleApplyTarget) -> Unit)? = null,
) {
    val colors = LocalAppColors.current
    var selected by remember(currentBundleId) { mutableStateOf(CallBundleId.fromId(currentBundleId)) }
    var preview by remember { mutableStateOf<CallBundleId?>(null) }
    var applying by remember { mutableStateOf(false) }
    val messages = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()

    fun apply(bundle: CallBundleId, target: BundleApplyTarget) {
        if (applying) return
        applying = true
        scope.launch {
            val saved = try {
                if (onApplyScopedBundle != null) onApplyScopedBundle(bundle.id, target)
                else if (target == BundleApplyTarget.CALLS) onApplyBundle(bundle.id)
                else error("No message design here")
                true
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { false }
            finally { applying = false }
            if (!saved) { messages.showSnackbar("The design could not be saved. Try again."); return@launch }
            if (target != BundleApplyTarget.MESSAGES) selected = bundle
            preview = null
            val offer = target == BundleApplyTarget.CALLS && bundle.hasMessageDesign && onApplyScopedBundle != null
            val answer = messages.showSnackbar(
                when (target) {
                    BundleApplyTarget.CALLS -> "Calls now use ${bundle.displayName}"
                    BundleApplyTarget.MESSAGES -> "Messages now use ${bundle.displayName}"
                    BundleApplyTarget.BOTH -> "Calls and messages now use ${bundle.displayName}"
                },
                actionLabel = if (offer) "Messages too" else null,
            )
            if (answer == SnackbarResult.ActionPerformed) apply(bundle, BundleApplyTarget.BOTH)
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        val open = preview
        if (open != null) {
            androidx.activity.compose.BackHandler { preview = null }
            CallBundleLivePreviewScreen(open, onClose = { preview = null }, onApply = { apply(open, BundleApplyTarget.CALLS) },
                inUse = open == selected, applying = applying,
                onApplyTo = if (onApplyScopedBundle != null && open.hasMessageDesign) ({ apply(open, it) }) else null)
        } else Column(Modifier.fillMaxSize()) {
            ChatyAppBar("Call screen style", onBack = onBack)
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), state = list,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(CallBundleId.all, key = { it.id }) { bundle ->
                    DesignCard(bundle, bundle == selected, applying, onOpen = { preview = bundle }, onApply = { apply(bundle, BundleApplyTarget.CALLS) })
                }
            }
        }
        com.example.chat.ui.kit.ChatyNoticeHost(messages)
    }
}

@Composable
private fun DesignCard(bundle: CallBundleId, inUse: Boolean, applying: Boolean, onOpen: () -> Unit, onApply: () -> Unit) {
    val colors = LocalAppColors.current
    val shape = LocalChatyForm.current.tileShape(first = true, last = true)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(chatyTileColor())
            .then(if (inUse) Modifier.border(2.5.dp, colors.primary, shape) else Modifier)
            .clickable(onClickLabel = "Open the full preview", role = Role.Button, onClick = onOpen)
            .semantics { if (inUse) stateDescription = "In use" }
            .padding(14.dp),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(Modifier.widthIn(max = 380.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CallMiniature(Modifier.weight(1f)) {
                    BundleIncomingCallView(bundle, PreviewSession, onAccept = {}, onDecline = {}, locked = bundle == CallBundleId.LIQUID_GLASS)
                }
                CallMiniature(Modifier.weight(1f)) { PreviewCall(bundle, PreviewSession.copy(state = CallSessionState.connected)) }
            }
            // The miniatures are pictures: their buttons never receive the touch.
            Box(Modifier.matchParentSize().pointerInput(onOpen) { detectTapGestures { onOpen() } })
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(bundle.displayName, color = colors.foreground, fontSize = 18.sp, fontWeight = FontWeight.W700)
                Spacer(Modifier.height(2.dp))
                Text(bundle.subtitle, color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 19.sp)
            }
            Spacer(Modifier.width(12.dp))
            if (inUse) Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                ChatyIcon(ChatyIconId.check, size = 20.dp, color = colors.primary)
                Spacer(Modifier.width(6.dp))
                Text("In use", color = colors.primary, fontSize = 15.sp, fontWeight = FontWeight.W600)
            } else ChatyActionButton(onClick = onApply, label = "Apply", enabled = !applying)
        }
    }
}

/** The real screen laid out for a 360 by 720 phone and drawn small. Still, silent and untouchable. */
@Composable
private fun CallMiniature(modifier: Modifier, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val still = remember { CallMotion(reduce = true, still = true, ownsWindow = false) }
    BoxWithConstraints(modifier.aspectRatio(0.5f).clip(RoundedCornerShape(16.dp)).clearAndSetSemantics { }) {
        val scale = maxWidth / 360.dp
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, 1f), LocalCallMotion provides still) {
            Box(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets.safeDrawing)) { content() }
        }
    }
}

/** A call screen fed by a made-up session. Controls work on local state only when callbacks are given. */
@Composable
private fun PreviewCall(
    bundle: CallBundleId, session: ChatyCallSession, live: Boolean = false, onEnd: () -> Unit = {}, onBack: () -> Unit = {},
    onChange: (ChatyCallSession) -> Unit = {},
) = OngoingCallScreen(
    session = session, callDurationSeconds = if (session.state == CallSessionState.connected || session.state == CallSessionState.ended) PREVIEW_SECONDS else 0,
    hasLocalMedia = false, videoSurfaces = null, setupError = null, template = resolveCallBundlePresentation(bundle.id, session.state).template,
    pictureInPictureEnabled = false, onBack = onBack, onSessionGone = {}, onEndCall = onEnd,
    onToggleMute = { onChange(session.copy(isMuted = !session.isMuted)) },
    onToggleCamera = { onChange(session.copy(isCameraOff = !session.isCameraOff)) },
    onSwitchCamera = { onChange(session.copy(isFrontCamera = !session.isFrontCamera)) },
    onToggleScreenShare = {}, onToggleAudioRoute = { onChange(session.copy(audioRoute = it)) }, onEnterNativePip = {},
    autoHideControls = live, bundleId = bundle, observeNativePip = false,
    onToggleHold = if (session.state == CallSessionState.connected || session.state == CallSessionState.ended) ({ onChange(session.copy(isLocallyHeld = !session.isLocallyHeld)) }) else null,
    onCallTools = null, standInVideo = session.isVideo,
)

private enum class PreviewStage(val label: String) {
    Incoming("Incoming"), Calling("Calling"), Voice("Voice"), Video("Video"), Ended("Ended"), Group("Group")
}

private val Progress = listOf(
    CallSessionState.ringing to "Ringing", CallSessionState.connecting to "Connecting", CallSessionState.reconnecting to "Reconnecting",
)
private val Outcomes = listOf(
    CallSessionState.ended to "Ended", CallSessionState.declined to "Declined", CallSessionState.missed to "No answer",
    CallSessionState.busy to "Busy", CallSessionState.failed to "Failed",
)

/** One design at full size, in every state. Buttons work here and change nothing outside. */
@Composable
fun CallBundleLivePreviewScreen(
    bundleId: CallBundleId,
    onClose: () -> Unit,
    onApply: () -> Unit,
    inUse: Boolean = false,
    applying: Boolean = false,
    onApplyTo: ((BundleApplyTarget) -> Unit)? = null,
) {
    val colors = LocalAppColors.current
    val config = LocalThemeConfig.current
    var stage by remember(bundleId) { mutableStateOf(PreviewStage.Incoming) }
    var locked by remember(bundleId) { mutableStateOf(false) }
    var video by remember(bundleId) { mutableStateOf(false) }
    var progress by remember(bundleId) { mutableStateOf(CallSessionState.ringing) }
    var outcome by remember(bundleId) { mutableStateOf(CallSessionState.ended) }
    var dark by remember(bundleId) { mutableStateOf(config.isDark) }
    var session by remember(bundleId) { mutableStateOf(PreviewSession.copy(audioRoute = AudioRouteType.earpiece)) }
    var menu by remember { mutableStateOf(false) }
    val slides = bundleId == CallBundleId.LIQUID_GLASS

    Column(Modifier.fillMaxSize().background(colors.background)) {
        ChatyAppBar(bundleId.displayName, onBack = onClose, actions = {
            if (bundleId.followsTheme) IconAction(if (dark) ChatyIconId.sun else ChatyIconId.moon, if (dark) "Preview in light" else "Preview in dark") { dark = !dark }
            if (inUse) Text("In use", Modifier.padding(horizontal = 12.dp), color = colors.primary, fontSize = 15.sp, fontWeight = FontWeight.W600)
            else ChatyActionButton(onClick = onApply, label = "Apply", enabled = !applying)
            if (onApplyTo != null) Box {
                IconAction(ChatyIconId.more, "More ways to apply") { menu = true }
                ChatyDropdownMenu(menu, { menu = false }) {
                    ChatyDropdownMenuItem({ Text("Calls and messages") }, { menu = false; onApplyTo(BundleApplyTarget.BOTH) }, enabled = !applying)
                    ChatyDropdownMenuItem({ Text("Messages only") }, { menu = false; onApplyTo(BundleApplyTarget.MESSAGES) }, enabled = !applying)
                }
            }
        })
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PreviewStage.entries.forEach { item ->
                Choice(item.label, item == stage) { stage = item }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            when (stage) {
                PreviewStage.Incoming -> {
                    Choice("Video call", video) { video = !video }
                    if (slides) Choice("Phone locked", locked) { locked = !locked }
                }
                PreviewStage.Calling -> Progress.forEach { (state, label) -> Choice(label, progress == state) { progress = state } }
                PreviewStage.Ended -> Outcomes.forEach { (state, label) -> Choice(label, outcome == state) { outcome = state } }
                PreviewStage.Voice, PreviewStage.Video, PreviewStage.Group -> Unit
            }
        }
        if (stage == PreviewStage.Group) Text(
            "Group calls are not in Chaty yet. This is how they would look.", Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            color = colors.foregroundSecondary, fontSize = 14.sp,
        )
        Spacer(Modifier.height(6.dp))
        val reduce = rememberChatyReduceMotion()
        val motion = remember(reduce) { CallMotion(reduce, ownsWindow = false) }
        val previewConfig = if (dark == config.isDark) config else ThemePresets.getSystemDefaultTheme(platformIsLight = !dark)
        Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
            ChatyTheme(previewConfig) {
                CompositionLocalProvider(LocalCallMotion provides motion) {
                    when (stage) {
                        PreviewStage.Incoming -> BundleIncomingCallView(
                            bundleId, PreviewSession.copy(isVideo = video), onAccept = { stage = if (video) PreviewStage.Video else PreviewStage.Voice },
                            onDecline = { outcome = CallSessionState.declined; stage = PreviewStage.Ended }, locked = locked,
                        )
                        PreviewStage.Group -> PreviewGroup(bundleId) { outcome = CallSessionState.ended; stage = PreviewStage.Ended }
                        else -> {
                            val shown = session.copy(
                                state = when (stage) {
                                    PreviewStage.Calling -> progress
                                    PreviewStage.Ended -> outcome
                                    else -> CallSessionState.connected
                                },
                                isOutgoing = stage == PreviewStage.Calling || stage == PreviewStage.Ended, isVideo = stage == PreviewStage.Video,
                            )
                            PreviewCall(bundleId, shown, live = true, onEnd = { outcome = CallSessionState.ended; stage = PreviewStage.Ended }, onBack = onClose, onChange = { session = it })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewGroup(bundle: CallBundleId, onLeave: () -> Unit) {
    var muted by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf(true) }
    var speaker by remember { mutableStateOf(true) }
    val people = remember {
        listOf(
            GroupMeetingParticipant("1", PreviewSession.remoteDisplayName, PreviewSession.remoteAvatarInitials ?: "Y", isSpeaking = true), GroupMeetingParticipant("2", "Alex Wright", "AW"),
            GroupMeetingParticipant("3", "Emily Chen", "EC", isMuted = true), GroupMeetingParticipant("4", "David Kim", "DK"),
        )
    }
    BundleGroupMeetingView(
        bundle, "Weekend trip", 240, people,
        listOf(
            CallControlItem("Mute", if (muted) ChatyIconId.microphoneOff else ChatyIconId.microphone, on = muted, toggle = true) { muted = !muted },
            CallControlItem("Speaker", ChatyIconId.speaker, on = speaker, toggle = true) { speaker = !speaker },
            CallControlItem("Camera", if (camera) ChatyIconId.callVideo else ChatyIconId.callVideoOff, on = camera, toggle = true) { camera = !camera },
        ),
        onLeave,
    )
}

@Composable
private fun Choice(label: String, chosen: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Box(Modifier.heightIn(min = 48.dp).selectable(chosen, role = Role.Tab, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(
            label, Modifier.clip(CircleShape).background(if (chosen) colors.primary else colors.background).padding(horizontal = 14.dp, vertical = 8.dp),
            color = if (chosen) colors.onPrimary else colors.foregroundSecondary, fontSize = 14.sp, fontWeight = FontWeight.W600,
        )
    }
}

@Composable
private fun IconAction(icon: ChatyIconId, label: String, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
) { ChatyIcon(icon, size = 22.dp, color = LocalAppColors.current.foreground, semanticLabel = label) }

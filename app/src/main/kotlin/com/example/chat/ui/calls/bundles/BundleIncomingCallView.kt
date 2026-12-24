package com.example.chat.ui.calls.bundles

import android.app.KeyguardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.chat.data.services.ChatyCallSession
import com.example.chat.ui.calls.AnswerLane
import com.example.chat.ui.calls.AnswerLift
import com.example.chat.ui.calls.AnswerPill
import com.example.chat.ui.calls.AnswerRing
import com.example.chat.ui.calls.AnswerSlider
import com.example.chat.ui.calls.CallBackdrop
import com.example.chat.ui.calls.CallPalette
import com.example.chat.ui.calls.CallPanes
import com.example.chat.ui.calls.CallPerson
import com.example.chat.ui.calls.CallPortrait
import com.example.chat.ui.calls.CallRoundAction
import com.example.chat.ui.calls.CallSystemBars
import com.example.chat.ui.calls.CallTopButton
import com.example.chat.ui.calls.CallWideAction
import com.example.chat.ui.calls.IncomingLocalCameraPreview
import com.example.chat.ui.calls.IncomingPreviewOwner
import com.example.chat.ui.calls.LocalCallMotion
import com.example.chat.ui.calls.SwipeOutAction
import com.example.chat.ui.calls.callBundleVisualProfile
import com.example.chat.ui.calls.callInitials
import com.example.chat.ui.calls.callLine
import com.example.chat.ui.calls.callMotion
import com.example.chat.ui.calls.callVideoPalette
import com.example.chat.ui.calls.rememberCallPalette
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.LiquidGlassScene
import com.example.chat.ui.kit.LocalChatyBackdrop
import com.example.chat.ui.kit.liquidGlass
import com.example.chat.ui.theme.LocalAppColors

/** What an answer control needs: the person, the colours, and two guarded actions. */
internal class IncomingChoice(
    val person: CallPerson, val palette: CallPalette, val locked: Boolean, val enabled: Boolean,
    val onAccept: () -> Unit, val onDecline: () -> Unit,
)

internal fun callPerson(session: ChatyCallSession, photoUrl: String?): CallPerson = CallPerson(
    name = session.remoteDisplayName,
    initials = session.remoteAvatarInitials?.takeIf { it.isNotBlank() } ?: callInitials(session.remoteDisplayName),
    colorHex = session.remoteAvatarColorHex,
    photoUrl = photoUrl,
)

/**
 * Full-screen incoming call. The person, the state line and the answer gesture come from the chosen
 * design; every gesture has a spoken button and a named action as well. Each request is dropped
 * while [actionPending], and the host's own gate still decides what really happens.
 *
 * [locked] picks between a slide and plain buttons in the designs that have both. Null reads the
 * phone's own lock state. [localPreviewOwner] adds the own-camera button; without it there is none.
 */
@Composable
fun BundleIncomingCallView(
    bundleId: CallBundleId,
    session: ChatyCallSession,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    actionPending: Boolean = false,
    banner: Boolean = false,
    onExpand: () -> Unit = {},
    onMinimize: (() -> Unit)? = null,
    localPreviewOwner: IncomingPreviewOwner? = null,
    photoUrl: String? = null,
    locked: Boolean? = null,
) {
    val latestAccept by rememberUpdatedState(onAccept)
    val latestDecline by rememberUpdatedState(onDecline)
    val latestPending by rememberUpdatedState(actionPending)
    val requestAccept: () -> Unit = { if (!latestPending) latestAccept() }
    val requestDecline: () -> Unit = { if (!latestPending) latestDecline() }
    val person = remember(session.remoteDisplayName, session.remoteAvatarInitials, session.remoteAvatarColorHex, photoUrl) {
        callPerson(session, photoUrl)
    }
    CompositionLocalProvider(LocalCallMotion provides callMotion()) {
        if (banner) {
            SharedIncomingCallBanner(session, actionPending, requestAccept, requestDecline, onExpand, bundleId, photoUrl)
            return@CompositionLocalProvider
        }
        var cameraOn by remember(session.callId) { mutableStateOf(false) }
        var cameraReady by remember(session.callId) { mutableStateOf(false) }
        val showsCamera = session.isVideo && localPreviewOwner != null && cameraOn && cameraReady
        val own = rememberCallPalette(bundleId, person)
        val overCamera = callVideoPalette(LocalAppColors.current)
        val palette = if (showsCamera) overCamera else own
        val choice = IncomingChoice(person, palette, locked ?: rememberPhoneLocked(), !actionPending, requestAccept, requestDecline)
        CallSystemBars(palette)
        val backdrop: @Composable () -> Unit = {
            if (showsCamera) Box(Modifier.fillMaxSize().background(overCamera.bottom.copy(alpha = 0.58f)))
            else CallBackdrop(palette, person, callBackdropStyle(bundleId))
        }
        val screen: @Composable () -> Unit = {
            val line = callLine(session, 0)
            CallPanes(
                Modifier.testTag("incoming_screen_${bundleId.id}"), arriving = true,
                identity = { roomy -> BundleIdentity(bundleId, person, line, palette, roomy, portrait = bundleId != CallBundleId.AZURE_RING_VERTICAL) },
                actions = { AnswerActions(bundleId, choice) },
            )
            Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 8.dp, vertical = 4.dp)) {
                if (onMinimize != null) CallTopButton(ChatyIconId.chevronDown, "Show as a banner", palette, { localPreviewOwner?.close(); onMinimize() })
                Spacer(Modifier.weight(1f))
                if (session.isVideo && localPreviewOwner != null) CallTopButton(
                    if (cameraOn) ChatyIconId.callVideo else ChatyIconId.callVideoOff,
                    if (cameraOn) "Hide my camera" else "See my camera. Only you can see it", palette,
                    { if (!actionPending) { cameraOn = !cameraOn; if (!cameraOn) localPreviewOwner.close() } },
                )
            }
        }
        // Takes every touch, so nothing behind the call can be pressed by mistake.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { }) {
            // Stays in one place in the tree, so showing the picture never restarts the camera.
            if (session.isVideo && localPreviewOwner != null) {
                IncomingLocalCameraPreview(localPreviewOwner, cameraOn && !actionPending, Modifier.fillMaxSize()) { cameraReady = it }
            }
            if (bundleId == CallBundleId.LIQUID_GLASS) LiquidGlassScene(Modifier.fillMaxSize(), backdrop = { backdrop() }) {
                // A camera view cannot be sampled, so glass uses its flat tint over it.
                CompositionLocalProvider(LocalChatyBackdrop provides if (showsCamera) null else LocalChatyBackdrop.current) { screen() }
            } else { backdrop(); screen() }
        }
    }
}

/** Answer controls per design. Every one ends in the same two guarded actions. */
@Composable
private fun AnswerActions(bundleId: CallBundleId, choice: IncomingChoice) {
    when (bundleId) {
        CallBundleId.APPLE_IOS -> DefaultAnswer(choice)
        CallBundleId.CHATY_DEFAULT -> ImmersiveAnswer(choice)
        CallBundleId.SAMSUNG_ONE_UI -> SwipeOutAnswer(choice)
        CallBundleId.GOOGLE_PHONE_LATEST -> AnswerPill(choice.palette, choice.enabled, choice.onAccept, choice.onDecline, Modifier.padding(bottom = 32.dp))
        CallBundleId.GOOGLE_PHONE_CLASSIC -> AnswerLift(choice.palette, choice.enabled, choice.onAccept, choice.onDecline)
        CallBundleId.VIVO_IQOO -> JoinedAnswer(choice)
        CallBundleId.AZURE_RING_VERTICAL -> AnswerRing(choice.person, choice.palette, choice.enabled, choice.onAccept, choice.onDecline)
        CallBundleId.MONO_CHEVRON_DARK -> LaneAnswer(choice)
        CallBundleId.NEXTCLOUD_TALK -> CompactAnswer(choice)
        CallBundleId.LIQUID_GLASS -> GlassAnswer(choice)
    }
}

@Composable
private fun PlainDecline(choice: IncomingChoice) = Box(
    Modifier.height(48.dp).widthIn(min = 120.dp).clip(CircleShape)
        .clickable(enabled = choice.enabled, onClickLabel = "Decline call", role = Role.Button, onClick = choice.onDecline),
    contentAlignment = Alignment.Center,
) { Text("Decline", color = choice.palette.ink, fontSize = 17.sp, fontWeight = FontWeight.W600) }

/** Locked: a slide, so a pocket cannot answer. Unlocked: two buttons a thumb wide. */
@Composable
private fun DefaultAnswer(choice: IncomingChoice) {
    val p = choice.palette
    if (choice.locked) {
        PlainDecline(choice)
        Spacer(Modifier.height(12.dp))
        AnswerSlider(p, choice.enabled, choice.onAccept, choice.onDecline)
        Spacer(Modifier.height(12.dp))
    } else Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CallWideAction("Decline", ChatyIconId.callEnd, p.decline, p.onDecline, choice.onDecline, Modifier.weight(1f), choice.enabled, 68.dp)
        CallWideAction("Accept", ChatyIconId.callAudio, p.accept, p.onAccept, choice.onAccept, Modifier.weight(1f), choice.enabled, 68.dp)
    }
}

/** Locked: the slide. Unlocked: round buttons at the outer thirds. */
@Composable
private fun ImmersiveAnswer(choice: IncomingChoice) {
    if (choice.locked) {
        PlainDecline(choice)
        Spacer(Modifier.height(12.dp))
        AnswerSlider(choice.palette, choice.enabled, choice.onAccept, choice.onDecline)
        Spacer(Modifier.height(12.dp))
    } else RoundPair(choice)
}

@Composable
private fun RoundPair(choice: IncomingChoice) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val p = choice.palette
        CallRoundAction("Decline", ChatyIconId.callEnd, p.decline, p.onDecline, choice.onDecline, enabled = choice.enabled,
            diameter = 78.dp, labelColor = p.ink, actionLabel = "Decline call")
        CallRoundAction("Accept", ChatyIconId.callAudio, p.accept, p.onAccept, choice.onAccept, enabled = choice.enabled,
            diameter = 78.dp, labelColor = p.ink, actionLabel = "Answer call")
    }

@Composable
private fun SwipeOutAnswer(choice: IncomingChoice) {
    val p = choice.palette
    Text("Swipe out of a circle", color = p.inkSoft, fontSize = 14.sp)
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth().padding(bottom = 28.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        SwipeOutAction("Answer", ChatyIconId.callAudio, p.accept, p.onAccept, p, choice.enabled, choice.onAccept, Modifier.weight(1f, fill = false))
        SwipeOutAction("Decline", ChatyIconId.callEnd, p.decline, p.onDecline, p, choice.enabled, choice.onDecline, Modifier.weight(1f, fill = false))
    }
}

/** Two halves of one card, joined in the middle. */
@Composable
private fun JoinedAnswer(choice: IncomingChoice) = Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val p = choice.palette
    CallWideAction("Decline", ChatyIconId.callEnd, p.decline, p.onDecline, choice.onDecline, Modifier.weight(1f), choice.enabled, 112.dp,
        RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp, topEnd = 8.dp, bottomEnd = 8.dp), stacked = true)
    CallWideAction("Answer", ChatyIconId.callAudio, p.accept, p.onAccept, choice.onAccept, Modifier.weight(1f), choice.enabled, 112.dp,
        RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 32.dp, bottomEnd = 32.dp), stacked = true)
}

@Composable
private fun LaneAnswer(choice: IncomingChoice) = Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
    val p = choice.palette
    val hairline = Modifier.fillMaxWidth().height(1.dp).background(p.ink.copy(alpha = 0.16f))
    Box(hairline)
    AnswerLane("Answer", towardsEnd = true, p.accept, p, choice.enabled, choice.onAccept)
    Box(hairline)
    AnswerLane("Decline", towardsEnd = false, p.decline, p, choice.enabled, choice.onDecline)
    Box(hairline)
}

/** Both choices in the same strip that later holds the controls. */
@Composable
private fun CompactAnswer(choice: IncomingChoice) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(choice.palette.panel).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    val p = choice.palette
    CallWideAction("Decline", ChatyIconId.callEnd, p.decline, p.onDecline, choice.onDecline, Modifier.weight(1f), choice.enabled, 56.dp, RoundedCornerShape(12.dp))
    CallWideAction("Answer", ChatyIconId.callAudio, p.accept, p.onAccept, choice.onAccept, Modifier.weight(1f), choice.enabled, 56.dp, RoundedCornerShape(12.dp))
}

/** One pane holding both choices as coloured lenses, or a glass track while the phone is locked. */
@Composable
private fun GlassAnswer(choice: IncomingChoice) {
    val p = choice.palette
    if (choice.locked) {
        PlainDecline(choice)
        Spacer(Modifier.height(12.dp))
        AnswerSlider(p, choice.enabled, choice.onAccept, choice.onDecline, track = Modifier.liquidGlass(CircleShape, p.bottom.copy(alpha = 0.38f)))
        Spacer(Modifier.height(12.dp))
    } else Row(
        Modifier.fillMaxWidth().padding(bottom = 16.dp).liquidGlass(RoundedCornerShape(48.dp), p.bottom.copy(alpha = 0.34f)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CallWideAction("Decline", ChatyIconId.callEnd, p.decline.copy(alpha = 0.74f), p.onDecline, choice.onDecline, Modifier.weight(1f), choice.enabled, 72.dp, glass = true)
        CallWideAction("Answer", ChatyIconId.callAudio, p.accept.copy(alpha = 0.8f), p.onAccept, choice.onAccept, Modifier.weight(1f), choice.enabled, 72.dp, glass = true)
    }
}

/** The phone's own lock state, read again when the screen comes back. */
@Composable
private fun rememberPhoneLocked(): Boolean {
    val context = LocalContext.current
    val keyguard = remember(context) { context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }
    var locked by remember(keyguard) { mutableStateOf(keyguard?.isKeyguardLocked == true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, keyguard) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) locked = keyguard?.isKeyguardLocked == true
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return locked
}

/** Compact incoming call over the app. Tapping the person opens the full screen. */
@Composable
fun SharedIncomingCallBanner(
    session: ChatyCallSession, pending: Boolean,
    onAccept: () -> Unit, onDecline: () -> Unit, onExpand: () -> Unit,
    bundleId: CallBundleId = CallBundleId.APPLE_IOS, photoUrl: String? = null,
) {
    val person = remember(session.remoteDisplayName, session.remoteAvatarInitials, session.remoteAvatarColorHex, photoUrl) { callPerson(session, photoUrl) }
    val palette = rememberCallPalette(bundleId, person)
    val shape = RoundedCornerShape(callBundleVisualProfile(bundleId).bannerRadiusDp.dp)
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.padding(12.dp).widthIn(max = 480.dp).fillMaxWidth().clip(shape).background(palette.bottom).background(palette.panel).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Open incoming call", role = Role.Button, onClick = onExpand),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CallPortrait(person, 52.dp, palette)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(session.remoteDisplayName, color = palette.ink, fontSize = 18.sp, fontWeight = FontWeight.W700, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(callLine(session, 0).text, color = palette.inkSoft, fontSize = 14.sp)
                }
                ChatyIcon(ChatyIconId.chevronDown, size = 20.dp, color = palette.inkSoft)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CallWideAction("Decline", ChatyIconId.callEnd, palette.decline, palette.onDecline, onDecline, Modifier.weight(1f), !pending, 52.dp)
                CallWideAction("Answer", ChatyIconId.callAudio, palette.accept, palette.onAccept, onAccept, Modifier.weight(1f), !pending, 52.dp)
            }
        }
    }
}

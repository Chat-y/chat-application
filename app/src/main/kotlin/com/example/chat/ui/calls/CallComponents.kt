package com.example.chat.ui.calls

import com.example.chat.ui.kit.liquidglass.liquidGlassSurface
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.data.services.CallFailureStage
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.ChatyCallSession
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyDropdownMenu
import com.example.chat.ui.kit.ChatyDropdownMenuItem
import com.example.chat.ui.kit.ChatyHapticsPort
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.liquidGlass
import com.example.chat.ui.kit.spec
import com.example.chat.ui.kit.specOrSnap
import com.example.chat.ui.theme.ChatyAsyncImage
import com.example.chat.ui.theme.chatyAvatarToneOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ── State ───────────────────────────────────────────────────────────────────

internal enum class CallStage { Incoming, Dialling, Live, Over }

internal fun callStage(state: CallSessionState): CallStage = when (state) {
    CallSessionState.incoming -> CallStage.Incoming
    CallSessionState.idle, CallSessionState.initiating, CallSessionState.ringing,
    CallSessionState.connecting -> CallStage.Dialling
    CallSessionState.connected, CallSessionState.reconnecting -> CallStage.Live
    CallSessionState.declined, CallSessionState.busy, CallSessionState.missed,
    CallSessionState.ended, CallSessionState.failed -> CallStage.Over
}

/** The one line under the name. [key] changes only with the state, so a running timer never animates. */
@Immutable
internal data class CallLine(val text: String, val key: String, val stage: CallStage, val video: Boolean, val timer: Boolean = false)

internal fun callLine(session: ChatyCallSession, seconds: Int): CallLine {
    val held = session.state == CallSessionState.connected && (session.isLocallyHeld || session.isRemotelyHeld)
    return CallLine(
        text = when {
            !held -> statusLabel(session, seconds)
            session.isLocallyHeld -> "On hold"
            else -> "They put you on hold"
        },
        key = session.state.name + session.isLocallyHeld + session.isRemotelyHeld,
        stage = callStage(session.state),
        video = session.isVideo,
        timer = session.state == CallSessionState.connected && !held,
    )
}

/** Why a call did not go through, in words a person can act on. Null when there is nothing to add. */
internal fun callFailureReason(session: ChatyCallSession): String? = when (session.state) {
    CallSessionState.failed -> when (session.failureStage) {
        CallFailureStage.ICE_NEGOTIATION, CallFailureStage.PEER_CONNECTION, CallFailureStage.CONNECTION_TIMEOUT ->
            "The phones could not reach each other. Try another network."
        CallFailureStage.MICROPHONE_UNAVAILABLE, CallFailureStage.LOCAL_CAPTURE ->
            "The microphone could not start. Check microphone access."
        CallFailureStage.PERMISSION -> "Chaty needs microphone access to call."
        // Previous text for every cause: "Android stopped the call in the background."
        CallFailureStage.FOREGROUND -> com.example.chat.data.services.CallForegroundService.lastStartProblemText()
            ?: "The call could not keep running. Keep Chaty open and try again."
        CallFailureStage.REST_SIGNAL_UNAVAILABLE, CallFailureStage.WS_SIGNAL_NOT_QUEUED ->
            "Chaty could not reach the server. Check your connection."
        CallFailureStage.REST_SIGNAL_UNAUTHORIZED -> "You are signed out. Sign in and call again."
        CallFailureStage.AUDIO_SESSION, CallFailureStage.INITIAL_ROUTE, CallFailureStage.AUDIO_FOCUS ->
            "The call sound could not start. Disconnect Bluetooth and try again. (code ${session.failureStage?.name})"
        CallFailureStage.ICE_CONFIG -> "Chaty could not get call servers from the server. (code ICE_CONFIG)"
        // A short code so a failed call can be traced (owner, 2026-12-25). Previous: no code.
        else -> "The call could not be set up. Try again. (code ${session.failureStage?.name ?: "UNKNOWN"})"
    }
    else -> null
}

// ── Controls model ──────────────────────────────────────────────────────────

@Immutable
internal data class CallMenuEntry(val label: String, val icon: ChatyIconId, val enabled: Boolean = true, val onClick: () -> Unit)

/** One real control. A control exists only when its callback does. [reason] says why it is not ready. */
@Immutable
internal data class CallControlItem(
    val label: String,
    val icon: ChatyIconId,
    val on: Boolean = false,
    val toggle: Boolean = false,
    val enabled: Boolean = true,
    val reason: String? = null,
    val onState: String = "On",
    val offState: String = "Off",
    val menu: List<CallMenuEntry> = emptyList(),
    val onClick: () -> Unit,
)

// ── Backdrop, portrait, identity ────────────────────────────────────────────

internal enum class CallBackdropStyle { Soft, Plain, Poster, Depth }

/** The person's photo, softened and scrimmed, or their own colour. Contrast holds over any photo. */
@Composable
internal fun CallBackdrop(palette: CallPalette, person: CallPerson, style: CallBackdropStyle, modifier: Modifier = Modifier) {
    val photo = person.photoUrl?.takeIf { it.isNotBlank() && style != CallBackdropStyle.Plain }
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(palette.top, palette.bottom)))) {
        val large = style == CallBackdropStyle.Poster || style == CallBackdropStyle.Depth
        if (photo != null) {
            ChatyAsyncImage(
                url = photo, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                // A tiny decode scaled up is a soft wash on every Android version, with no live blur.
                requestSize = if (large) null else coil.size.Size(28, 28),
            )
            val veil = palette.bottom
            Box(Modifier.fillMaxSize().background(
                if (large) Brush.verticalGradient(
                    0f to veil.copy(alpha = 0.72f), 0.3f to veil.copy(alpha = 0.6f), 0.52f to veil.copy(alpha = 0.22f),
                    0.72f to veil.copy(alpha = 0.62f), 1f to veil.copy(alpha = 0.92f),
                ) else Brush.verticalGradient(listOf(veil.copy(alpha = 0.8f), veil.copy(alpha = 0.88f))),
            ))
        } else if (large) {
            // Calm light instead of shapes (owner, 2026-12-25: the circles and the giant faded letter looked like
            // stuck-on widgets): two soft glows in the call's own colours drift very slowly behind the person.
            val motion = callMotion()
            val drift: State<Float>? = if (motion.loops) rememberInfiniteTransition(label = "call-glow").animateFloat(
                0f, 1f, infiniteRepeatable(tween(14000, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Reverse), label = "call-glow-t") else null
            Box(Modifier.fillMaxSize().drawBehind {
                val t = drift?.value ?: 0.5f
                val a = Offset(size.width * (0.18f + 0.18f * t), size.height * (0.28f + 0.06f * t))
                val b = Offset(size.width * (0.86f - 0.14f * t), size.height * (0.78f - 0.05f * t))
                drawRect(Brush.radialGradient(listOf(palette.ink.copy(alpha = 0.13f), Color.Transparent), a, size.maxDimension * 0.55f))
                drawRect(Brush.radialGradient(listOf(palette.ink.copy(alpha = 0.08f), Color.Transparent), b, size.maxDimension * 0.6f))
                // A gentle vignette keeps the edges quiet.
                drawRect(Brush.radialGradient(listOf(Color.Transparent, palette.bottom.copy(alpha = 0.55f)),
                    Offset(size.width / 2f, size.height * 0.45f), size.maxDimension * 0.78f))
            })
            if (false) BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val letter = minOf(maxWidth * 0.92f, maxHeight * 0.6f)
                if (style == CallBackdropStyle.Depth) Box(Modifier.fillMaxSize().drawBehind {
                    drawCircle(palette.ink.copy(alpha = 0.10f), size.minDimension * 0.62f, Offset(size.width * 0.12f, size.height * 0.68f))
                    drawCircle(palette.ink.copy(alpha = 0.07f), size.minDimension * 0.46f, Offset(size.width * 0.92f, size.height * 0.88f))
                })
                Text(
                    person.initials.ifEmpty { "U" }, Modifier.clearAndSetSemantics { },
                    color = palette.ink.copy(alpha = 0.13f), maxLines = 1, softWrap = false,
                    fontSize = with(LocalDensity.current) { (letter * 0.72f).toSp() }, fontWeight = FontWeight.W700,
                )
            }
        }
    }
}

/** Nine soft lobes. Symmetrical about both axes of travel, so it never looks tilted. */
internal val CookieShape: Shape = GenericShape { size, _ ->
    val steps = 180
    val outer = size.minDimension / 2f
    for (i in 0..steps) {
        val a = 2.0 * PI * i / steps - PI / 2
        val r = outer * (0.955f + 0.045f * cos(9.0 * (a + PI / 2)).toFloat())
        val x = size.width / 2f + r * cos(a).toFloat()
        val y = size.height / 2f + r * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Large portrait. The quiet rings run only while [ringing], and never in a miniature or with reduced motion. */
@Composable
internal fun CallPortrait(
    person: CallPerson, size: Dp, palette: CallPalette, modifier: Modifier = Modifier,
    ringing: Boolean = false, faded: Boolean = false, shape: Shape = CircleShape,
) {
    val motion = callMotion()
    val pulse: State<Float>? = if (ringing && motion.loops) {
        rememberInfiniteTransition(label = "call-ring").animateFloat(
            0f, 1f, infiniteRepeatable(tween(2600, easing = LinearOutSlowInEasing), RepeatMode.Restart), label = "call-ring-size",
        )
    } else null
    val presence = animateFloatAsState(
        if (faded) 0.55f else 1f, if (motion.loops) tween(260) else tween(0), label = "call-portrait",
    )
    val dark = palette.dark
    val saved = remember(person.colorHex) { parseCallAvatarColor(person.colorHex) }
    val tone = remember(saved, person.initials, dark) { chatyAvatarToneOrNull(saved, person.initials, dark) }
    val fill = tone?.container ?: saved
    Box(
        modifier.size(size).drawBehind {
            val t = pulse?.value ?: return@drawBehind
            for (ring in 0..1) {
                val p = (t + ring * 0.5f) % 1f
                drawCircle(palette.ink.copy(alpha = 0.16f * (1f - p)), radius = this.size.minDimension / 2f * (1f + 0.42f * p))
            }
        }.graphicsLayer { alpha = presence.value },
        contentAlignment = Alignment.Center,
    ) {
        val letters: @Composable () -> Unit = {
            Box(Modifier.size(size).clip(shape).background(fill), contentAlignment = Alignment.Center) {
                Text(
                    person.initials.ifEmpty { "U" }, Modifier.clearAndSetSemantics { },
                    color = tone?.content ?: callInkOn(fill), maxLines = 1, fontWeight = FontWeight.W600,
                    fontSize = with(LocalDensity.current) { (size * 0.36f).toSp() },
                )
            }
        }
        if (person.photoUrl.isNullOrBlank()) letters()
        else ChatyAsyncImage(
            url = person.photoUrl, contentDescription = null, modifier = Modifier.size(size).clip(shape),
            contentScale = ContentScale.Crop, placeholder = letters, error = letters,
        )
    }
}

/** Name and state. The same block carries a call from ringing to its end, so only the words change. */
@Composable
internal fun CallIdentity(
    person: CallPerson, line: CallLine, palette: CallPalette, modifier: Modifier = Modifier,
    nameSp: Int = 32, weight: FontWeight = FontWeight.W700, center: Boolean = true, stateFirst: Boolean = false,
    note: String? = null, showName: Boolean = true, stateSp: Int = 17,
) {
    val align = if (center) TextAlign.Center else TextAlign.Start
    val side = if (center) Alignment.CenterHorizontally else Alignment.Start
    Column(modifier.fillMaxWidth(), horizontalAlignment = side) {
        if (stateFirst) { CallStateLine(line, palette, align, stateSp); Spacer(Modifier.height(6.dp)) }
        if (showName) Text(
            person.name, Modifier.semantics { heading() }, color = palette.ink, textAlign = align,
            // A long name gives up size before it gives up letters.
            fontSize = (if (person.name.length > 18) nameSp * 0.78f else nameSp.toFloat()).sp,
            lineHeight = (nameSp * 1.18f).sp, fontWeight = weight, letterSpacing = (-0.3).sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (!stateFirst) { Spacer(Modifier.height(4.dp)); CallStateLine(line, palette, align, stateSp) }
        if (!note.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(note, color = palette.inkSoft, fontSize = 14.sp, lineHeight = 19.sp, textAlign = align,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
internal fun CallStateLine(line: CallLine, palette: CallPalette, align: TextAlign, stateSp: Int = 17, color: Color = palette.inkSoft) {
    val motion = callMotion()
    val ms = if (motion.loops) 180 else 0
    AnimatedContent(
        targetState = line, contentKey = { it.key },
        transitionSpec = { fadeIn(tween(ms, delayMillis = ms / 2)) togetherWith fadeOut(tween(ms / 2)) },
        label = "call-state",
    ) { shown ->
        Text(
            shown.text,
            // State changes are spoken. The running timer is not.
            Modifier.then(if (shown.timer) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite }),
            color = color, textAlign = align, fontSize = stateSp.sp, fontWeight = FontWeight.W500,
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
        )
    }
}

// ── Buttons ─────────────────────────────────────────────────────────────────

/** Shrinks while held and springs back. Read in the layer only. */
@Composable
internal fun rememberCallPress(source: InteractionSource): State<Float> {
    val held by source.collectIsPressedAsState()
    val reduce = callMotion().reduce
    return animateFloatAsState(if (held && !reduce) 1f else 0f, ChatySprings.release.spec(), label = "call-press")
}

internal fun Modifier.callPress(press: State<Float>): Modifier = graphicsLayer {
    val s = 1f - 0.08f * press.value
    scaleX = s
    scaleY = s
}

/** One node carries label, role, state and action. A control that is not ready explains itself when tapped. */
@Composable
internal fun Modifier.callAction(item: CallControlItem, source: MutableInteractionSource): Modifier {
    val context = LocalContext.current
    val view = LocalView.current
    val act: () -> Unit = {
        if (item.enabled) { ChatyHapticsPort.light(view); item.onClick() }
        else if (item.reason != null) Toast.makeText(context, item.reason, Toast.LENGTH_SHORT).show()
    }
    val base = if (item.toggle) toggleable(
        value = item.on, interactionSource = source, indication = null, role = Role.Switch, onValueChange = { act() },
    ) else clickable(interactionSource = source, indication = null, role = Role.Button, onClick = act)
    return base.semantics(mergeDescendants = true) {
        if (!item.enabled) { disabled(); stateDescription = item.reason ?: "Not available" }
        else if (item.toggle) stateDescription = if (item.on) item.onState else item.offState
    }
}

internal enum class CallControlLook { Round, Outline, Bare, Glass }

/** Round 72 dp control with its label below. On is the inverted pair, so state never rests on hue alone. */
@Composable
internal fun CallControl(
    item: CallControlItem, palette: CallPalette, modifier: Modifier = Modifier,
    diameter: Dp = 72.dp, look: CallControlLook = CallControlLook.Round, shape: Shape = CircleShape,
) {
    WithCallMenu(item, modifier) { shown ->
        val source = remember { MutableInteractionSource() }
        val press = rememberCallPress(source)
        val ms = if (callMotion().loops) 140 else 0
        val rest = if (look == CallControlLook.Round || look == CallControlLook.Glass) palette.control else Color.Transparent
        val fill by animateColorAsState(if (shown.on) palette.controlOn else rest, tween(ms), label = "call-control-fill")
        val glyph by animateColorAsState(if (shown.on) palette.controlOnInk else palette.ink, tween(ms), label = "call-control-ink")
        val faint = if (shown.enabled) 1f else 0.42f
        Column(
            Modifier.widthIn(min = 64.dp).callAction(shown, source).padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.callPress(press).graphicsLayer { alpha = faint }.size(diameter)
                    .then(when (look) {
                        CallControlLook.Glass -> Modifier.liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.ButtonIcon, shape, interactive = true, tintOverride = fill.copy(alpha = 1f)) { press.value }
                        CallControlLook.Outline -> Modifier.clip(shape).background(fill).border(1.5.dp, palette.ink.copy(alpha = 0.5f), shape)
                        else -> Modifier.clip(shape).background(fill)
                    }),
                contentAlignment = Alignment.Center,
            ) { ChatyIcon(shown.icon, size = diameter * 0.4f, color = glyph, selected = shown.on) }
            Spacer(Modifier.height(if (look == CallControlLook.Bare) 0.dp else 7.dp))
            Text(
                shown.label, color = palette.ink.copy(alpha = if (shown.enabled) 1f else 0.62f), fontSize = 13.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.W500, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Opens the item's own menu when it has one; otherwise the item is used as it is. */
@Composable
internal fun WithCallMenu(item: CallControlItem, modifier: Modifier = Modifier, content: @Composable (CallControlItem) -> Unit) {
    if (item.menu.isEmpty()) { Box(modifier, contentAlignment = Alignment.TopCenter) { content(item) }; return }
    var open by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        content(item.copy(onClick = { open = true }))
        ChatyDropdownMenu(open, { open = false }, preferBelow = false) {
            item.menu.forEach { entry ->
                ChatyDropdownMenuItem(
                    text = { Text(entry.label) }, enabled = entry.enabled,
                    leadingIcon = { ChatyIcon(entry.icon, size = 22.dp) },
                    onClick = { open = false; entry.onClick() },
                )
            }
        }
    }
}

/** Answer, decline or end: a filled circle with its label below. */
@Composable
internal fun CallRoundAction(
    label: String, icon: ChatyIconId, fill: Color, ink: Color, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, diameter: Dp = 72.dp,
    labelColor: Color? = null, glass: Boolean = false, actionLabel: String = label,
) {
    val source = remember { MutableInteractionSource() }
    val press = rememberCallPress(source)
    val view = LocalView.current
    Column(
        modifier.widthIn(min = 72.dp).clickable(source, null, enabled = enabled, onClickLabel = actionLabel, role = Role.Button) {
            ChatyHapticsPort.threshold(view); onClick()
        }.semantics(mergeDescendants = true) { if (labelColor == null) contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.callPress(press).size(diameter).then(
                if (glass) Modifier.liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.ButtonPrimary, CircleShape, interactive = true, tintOverride = fill.copy(alpha = 1f)) { press.value }
                else Modifier.clip(CircleShape).background(fill),
            ),
            contentAlignment = Alignment.Center,
        ) { ChatyIcon(icon, size = diameter * 0.45f, color = ink) }
        if (labelColor != null) {
            Spacer(Modifier.height(8.dp))
            Text(label, color = labelColor, fontSize = 14.sp, fontWeight = FontWeight.W500, textAlign = TextAlign.Center)
        }
    }
}

/** Wide action with icon and words, for thumbs. */
@Composable
internal fun CallWideAction(
    label: String, icon: ChatyIconId?, fill: Color, ink: Color, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, height: Dp = 64.dp, shape: Shape = CircleShape,
    glass: Boolean = false, stacked: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val press = rememberCallPress(source)
    val view = LocalView.current
    val body = modifier.callPress(press).heightIn(min = height)
        .then(if (glass) Modifier.liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.ButtonPrimary, shape, interactive = true, tintOverride = fill.copy(alpha = 1f)) { press.value } else Modifier.clip(shape).background(fill))
        .clickable(source, null, enabled = enabled, onClickLabel = label, role = Role.Button) {
            ChatyHapticsPort.threshold(view); onClick()
        }.padding(horizontal = 16.dp, vertical = 12.dp)
    val words: @Composable () -> Unit = {
        Text(label, color = ink, fontSize = 17.sp, fontWeight = FontWeight.W600, textAlign = TextAlign.Center, maxLines = 2)
    }
    if (stacked) Column(body, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (icon != null) { ChatyIcon(icon, size = 30.dp, color = ink); Spacer(Modifier.height(6.dp)) }
        words()
    } else Row(body, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { ChatyIcon(icon, size = 26.dp, color = ink); Spacer(Modifier.width(8.dp)) }
        words()
    }
}

// ── Layout ──────────────────────────────────────────────────────────────────

/** Even cells, last row centred. */
@Composable
internal fun CallGrid(count: Int, preferred: Int, modifier: Modifier = Modifier, gap: Dp = 20.dp, cell: Dp = 104.dp, minCell: Int = 76, content: @Composable (Int) -> Unit) {
    if (count == 0) return
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val columns = callGridColumns(count, preferred, maxWidth.value.toInt(), minCell)
        val each = minOf(cell, maxWidth / columns)
        Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
            (0 until count).chunked(columns).forEach { row ->
                Row { row.forEach { i -> Box(Modifier.width(each), contentAlignment = Alignment.TopCenter) { content(i) } } }
            }
        }
    }
}

/** One entrance when the node first appears: up by [rise], from [scale]. Layer only, interruptible, still when motion is reduced. */
@Composable
internal fun Modifier.callArrive(active: Boolean, rise: Dp, scale: Float = 1f): Modifier {
    val motion = callMotion()
    val here = remember { Animatable(if (active && motion.loops) 0f else 1f) }
    LaunchedEffect(Unit) { here.animateTo(1f, ChatySprings.expand.specOrSnap(!motion.loops)) }
    return graphicsLayer {
        val t = here.value
        if (t == 1f) return@graphicsLayer
        alpha = (t * 1.4f).coerceIn(0f, 1f)
        translationY = rise.toPx() * (1f - t)
        scaleX = scale + (1f - scale) * t
        scaleY = scaleX
    }
}

/**
 * Identity above, actions within reach below. Short and wide windows put them side by side. Large
 * text or a short window makes each half scroll, so no action is ever pushed off the screen;
 * [identity] is told whether it has a fixed height to share out. Actions rise into place whenever the
 * panes first appear; the person grows in only when [arriving], so answering leaves them where they were.
 */
@Composable
internal fun CallPanes(
    modifier: Modifier = Modifier, side: Dp = 24.dp, topInset: Dp = 56.dp, arriving: Boolean = false,
    identity: @Composable ColumnScope.(roomy: Boolean) -> Unit, actions: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        val beside = maxWidth > maxHeight && maxHeight < 560.dp
        val tight = maxHeight < 600.dp || LocalDensity.current.fontScale >= 1.3f
        val actionLimit = maxHeight * 0.66f
        if (beside) Row(Modifier.fillMaxSize().padding(horizontal = side), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).callArrive(arriving, 0.dp, 0.92f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) { identity(false) }
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f).callArrive(true, 36.dp).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, content = actions)
        } else Column(Modifier.fillMaxHeight().widthIn(max = 480.dp).fillMaxWidth()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().callArrive(arriving, 0.dp, 0.92f).then(if (tight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(start = side, end = side, top = topInset),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { identity(!tight) }
            Column(
                Modifier.fillMaxWidth().callArrive(true, 36.dp).then(if (tight) Modifier.heightIn(max = actionLimit).verticalScroll(rememberScrollState()) else Modifier)
                    .padding(start = side, end = side, top = 12.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, content = actions,
            )
        }
    }
}

/** Bare 48 dp icon button for the top row of a call. */
@Composable
internal fun CallTopButton(icon: ChatyIconId, label: String, palette: CallPalette, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val press = rememberCallPress(source)
    Box(
        modifier.size(48.dp).clickable(source, null, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.callPress(press).size(40.dp).clip(CircleShape).background(palette.control), contentAlignment = Alignment.Center) {
            ChatyIcon(icon, size = 22.dp, color = palette.ink, semanticLabel = label)
        }
    }
}

/** Short message on its own readable plate, above whatever is behind it. */
@Composable
internal fun CallNotice(text: String, palette: CallPalette, modifier: Modifier = Modifier, icon: ChatyIconId? = null) {
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(palette.panel).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { ChatyIcon(icon, size = 18.dp, color = palette.ink); Spacer(Modifier.width(8.dp)) }
        Text(text, color = palette.ink, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.W500)
    }
}

/** Light or dark status icons to suit the call, handed back when it leaves. Skipped in previews. */
@Composable
internal fun CallSystemBars(palette: CallPalette) {
    val view = LocalView.current
    if (!callMotion().ownsWindow || view.isInEditMode) return
    val dark = callContrast(Color.White, palette.top) >= callContrast(Color.Black, palette.top)
    DisposableEffect(view, dark) {
        var context: android.content.Context? = view.context
        while (context is android.content.ContextWrapper && context !is android.app.Activity) context = context.baseContext
        val bars = (context as? android.app.Activity)?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = !dark
        onDispose { if (bars != null && before != null) bars.isAppearanceLightStatusBars = before }
    }
}

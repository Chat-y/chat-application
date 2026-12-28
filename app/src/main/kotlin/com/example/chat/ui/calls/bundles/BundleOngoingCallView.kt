package com.example.chat.ui.calls.bundles

import com.example.chat.ui.kit.liquidglass.liquidGlassSurface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.calls.CallBackdropStyle
import com.example.chat.ui.calls.CallControl
import com.example.chat.ui.calls.CallControlItem
import com.example.chat.ui.calls.CallControlLook
import com.example.chat.ui.calls.CallGrid
import com.example.chat.ui.calls.CallIdentity
import com.example.chat.ui.calls.CallLine
import com.example.chat.ui.calls.CallPalette
import com.example.chat.ui.calls.CallPerson
import com.example.chat.ui.calls.CallPortrait
import com.example.chat.ui.calls.CallRoundAction
import com.example.chat.ui.calls.CallStage
import com.example.chat.ui.calls.CallStateLine
import com.example.chat.ui.calls.CallWideAction
import com.example.chat.ui.calls.CookieShape
import com.example.chat.ui.calls.WithCallMenu
import com.example.chat.ui.calls.bundleControlLayout
import com.example.chat.ui.calls.callAction
import com.example.chat.ui.calls.callMotion
import com.example.chat.ui.calls.callPress
import com.example.chat.ui.calls.googleLatestCallControlColumns
import com.example.chat.ui.calls.rememberCallPress
import com.example.chat.ui.calls.voiceBundleIdentity
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.liquidGlass
import com.example.chat.ui.kit.specOrSnap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What a design needs to draw a call in progress. */
@Immutable
internal data class ActiveCall(
    val palette: CallPalette,
    val controls: List<CallControlItem>,
    val onEnd: () -> Unit,
    /** Over live or stand-in video: smaller controls, more of the picture. */
    val video: Boolean,
)

internal fun callBackdropStyle(bundle: CallBundleId): CallBackdropStyle = when (bundle) {
    CallBundleId.APPLE_IOS, CallBundleId.SAMSUNG_ONE_UI -> CallBackdropStyle.Soft
    CallBundleId.CHATY_DEFAULT -> CallBackdropStyle.Poster
    CallBundleId.LIQUID_GLASS -> CallBackdropStyle.Depth
    CallBundleId.GOOGLE_PHONE_LATEST, CallBundleId.GOOGLE_PHONE_CLASSIC, CallBundleId.AZURE_RING_VERTICAL,
    CallBundleId.MONO_CHEVRON_DARK, CallBundleId.NEXTCLOUD_TALK, CallBundleId.VIVO_IQOO -> CallBackdropStyle.Plain
}

/**
 * The person and the state of the call. Incoming, outgoing, live and ended all use this one block per
 * design, so a call changes its words and rings in place instead of changing screens.
 */
@Composable
internal fun ColumnScope.BundleIdentity(
    bundle: CallBundleId, person: CallPerson, line: CallLine, palette: CallPalette, roomy: Boolean,
    note: String? = null, portrait: Boolean = true,
) {
    val look = voiceBundleIdentity(bundle)
    val ringing = line.stage == CallStage.Incoming || line.stage == CallStage.Dialling
    val over = line.stage == CallStage.Over
    val face = look.avatarDp.dp
    when (bundle) {
        CallBundleId.APPLE_IOS -> {
            CallIdentity(person, line, palette, nameSp = look.nameSp, note = note)
            CentredPortrait(roomy) { CallPortrait(person, face, palette, ringing = ringing, faded = over) }
        }
        CallBundleId.CHATY_DEFAULT ->
            CallIdentity(person, line, palette, nameSp = look.nameSp, weight = FontWeight.W600, stateFirst = true, note = note)
        CallBundleId.SAMSUNG_ONE_UI -> {
            CallPortrait(person, face, palette, ringing = ringing, faded = over)
            Spacer(Modifier.height(20.dp))
            CallIdentity(person, line, palette, nameSp = look.nameSp, weight = FontWeight.W600, note = note, stateSp = 16)
        }
        CallBundleId.GOOGLE_PHONE_LATEST -> {
            CallIdentity(person, line, palette, nameSp = look.nameSp, weight = FontWeight.W500, stateFirst = true, note = note, stateSp = 16)
            CentredPortrait(roomy) { CallPortrait(person, face, palette, faded = over, shape = CookieShape) }
        }
        CallBundleId.GOOGLE_PHONE_CLASSIC -> {
            CallIdentity(person, line, palette, nameSp = look.nameSp, weight = FontWeight.W400, note = note, stateSp = 15)
            CentredPortrait(roomy) {
                CallPortrait(person, face, palette, Modifier.border(3.dp, palette.ink, CircleShape).padding(6.dp), ringing = ringing, faded = over)
            }
        }
        CallBundleId.VIVO_IQOO -> {
            CallIdentity(person, line, palette, nameSp = look.nameSp, center = false, note = note, stateSp = 16)
            CentredPortrait(roomy) { CallPortrait(person, face, palette, faded = over, shape = RoundedCornerShape(44.dp)) }
        }
        CallBundleId.AZURE_RING_VERTICAL -> {
            CallIdentity(person, line, palette, nameSp = look.nameSp, weight = FontWeight.W300, note = note, stateSp = 16)
            if (portrait) CentredPortrait(roomy) {
                CallPortrait(person, face, palette, Modifier.border(4.dp, palette.accent, CircleShape).padding(10.dp), ringing = ringing, faded = over)
            }
        }
        CallBundleId.MONO_CHEVRON_DARK -> {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CallPortrait(person, face, palette, faded = over)
                if (!line.timer) { Spacer(Modifier.width(14.dp)); CallStateLine(line, palette, TextAlign.Start, 16) }
            }
            Spacer(Modifier.height(20.dp))
            Text(person.name, Modifier.fillMaxWidth().semantics { heading() }, color = palette.ink, fontSize = look.nameSp.sp, lineHeight = 50.sp,
                fontWeight = FontWeight.W300, letterSpacing = (-0.8).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line.timer) Box(Modifier.fillMaxWidth()) { CallStateLine(line, palette, TextAlign.Start, 40) }
            if (note != null) Text(note, Modifier.fillMaxWidth().padding(top = 8.dp), color = palette.inkSoft, fontSize = 14.sp, lineHeight = 19.sp)
        }
        CallBundleId.NEXTCLOUD_TALK -> {
            Box(
                Modifier.fillMaxWidth().then(if (roomy) Modifier.weight(1f) else Modifier.height(220.dp))
                    .clip(RoundedCornerShape(24.dp)).background(palette.panel),
                contentAlignment = Alignment.Center,
            ) { CallPortrait(person, face, palette, ringing = ringing, faded = over) }
            Spacer(Modifier.height(14.dp))
            // One line: who on the left, what is happening on the right.
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(person.name, Modifier.weight(1f).semantics { heading() }, color = palette.ink, fontSize = look.nameSp.sp, lineHeight = 26.sp,
                    fontWeight = FontWeight.W700, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.widthIn(max = 150.dp)) { CallStateLine(line, palette, TextAlign.End, 16) }
            }
            if (note != null) Text(note, Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), color = palette.inkSoft, fontSize = 14.sp, lineHeight = 19.sp)
        }
        CallBundleId.LIQUID_GLASS -> {
            CallIdentity(person, line, palette, nameSp = look.nameSp, weight = FontWeight.W600, note = note)
            CentredPortrait(roomy) {
                CallPortrait(person, face, palette, Modifier.liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.Ring, CircleShape, tintOverride = palette.top.copy(alpha = 1f)).padding(9.dp), ringing = false, faded = over)
            }
        }
    }
}

/** Middle of the free height when there is one, a fixed gap when the column scrolls. */
@Composable
private fun ColumnScope.CentredPortrait(roomy: Boolean, content: @Composable () -> Unit) {
    if (roomy) Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { content() }
    else { Spacer(Modifier.height(28.dp)); content(); Spacer(Modifier.height(28.dp)) }
}

/** The controls of a live call. One list of real controls, arranged the way each design arranges them. */
@Composable
internal fun BundleControls(bundle: CallBundleId, call: ActiveCall) {
    if (call.video) { VideoControls(bundle, call); return }
    val layout = bundleControlLayout(bundle)
    val items = call.controls
    val palette = call.palette
    when (bundle) {
        CallBundleId.APPLE_IOS -> {
            CallGrid(items.size, layout.columns, gap = layout.spacingDp.dp) { CallControl(items[it], palette) }
            Spacer(Modifier.height(30.dp))
            RoundEnd(call)
        }
        CallBundleId.CHATY_DEFAULT -> GridWithEnd(call, 78.dp, layout.spacingDp.dp)
        CallBundleId.SAMSUNG_ONE_UI -> {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(layout.panelRadiusDp.dp)).background(palette.panel).padding(horizontal = 12.dp, vertical = 20.dp),
            ) { CallGrid(items.size, layout.columns, gap = layout.spacingDp.dp) { CallControl(items[it], palette, diameter = 56.dp, look = CallControlLook.Bare) } }
            Spacer(Modifier.height(22.dp))
            RoundEnd(call, 68.dp)
        }
        CallBundleId.GOOGLE_PHONE_LATEST -> Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(layout.panelRadiusDp.dp)).background(palette.panel).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(layout.spacingDp.dp),
        ) {
            PillRows(call)
            WideEnd(call, 76.dp)
        }
        CallBundleId.GOOGLE_PHONE_CLASSIC -> {
            CallGrid(items.size, layout.columns, gap = layout.spacingDp.dp) { CallControl(items[it], palette, diameter = 58.dp, look = CallControlLook.Bare) }
            Spacer(Modifier.height(32.dp))
            RoundEnd(call, 64.dp)
        }
        CallBundleId.VIVO_IQOO -> {
            WidgetTiles(call, layout.columns, layout.spacingDp.dp, layout.controlRadiusDp.dp)
            Spacer(Modifier.height(layout.spacingDp.dp))
            WideEnd(call, 68.dp, layout.controlRadiusDp.dp)
        }
        CallBundleId.AZURE_RING_VERTICAL -> ArcControls(call, layout.spacingDp.dp)
        CallBundleId.MONO_CHEVRON_DARK -> WordRows(call)
        CallBundleId.NEXTCLOUD_TALK -> Toolbar(call, layout.panelRadiusDp.dp)
        CallBundleId.LIQUID_GLASS -> {
            Box(Modifier.fillMaxWidth().liquidGlassSurface(com.example.chat.ui.kit.liquidglass.LiquidGlassPreset.Card, RoundedCornerShape(layout.panelRadiusDp.dp), tintOverride = palette.bottom.copy(alpha = 1f)).padding(horizontal = 12.dp, vertical = 22.dp)) {
                CallGrid(items.size, layout.columns, gap = layout.spacingDp.dp) { CallControl(items[it], palette, diameter = 64.dp) }
            }
            Spacer(Modifier.height(16.dp))
            CallWideAction("End call", ChatyIconId.callEnd, palette.decline.copy(alpha = 0.72f), palette.onDecline, call.onEnd, Modifier.fillMaxWidth(), height = 68.dp, glass = true)
        }
    }
}

@Composable
private fun RoundEnd(call: ActiveCall, diameter: Dp = 72.dp) = CallRoundAction(
    "End", ChatyIconId.callEnd, call.palette.decline, call.palette.onDecline, call.onEnd,
    diameter = diameter, labelColor = call.palette.ink, actionLabel = "End call",
)

@Composable
private fun WideEnd(call: ActiveCall, height: Dp, radius: Dp = height / 2) = CallWideAction(
    "End call", ChatyIconId.callEnd, call.palette.decline, call.palette.onDecline, call.onEnd,
    Modifier.fillMaxWidth(), height = height, shape = RoundedCornerShape(radius),
)

/** Rows of three with End in the middle of the last one. */
@Composable
private fun GridWithEnd(call: ActiveCall, diameter: Dp, gap: Dp) {
    val items = call.controls
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        if (maxWidth < 264.dp) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CallGrid(items.size, 2, gap = gap) { CallControl(items[it], call.palette) }
            Spacer(Modifier.height(gap))
            RoundEnd(call)
        } else {
            val each = minOf(112.dp, maxWidth / 3)
            val size = minOf(diameter, each - 12.dp)
            val beside = items.takeLast(items.size % 3)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                items.dropLast(beside.size).chunked(3).forEach { row ->
                    Row { row.forEach { item -> Box(Modifier.width(each), contentAlignment = Alignment.TopCenter) { CallControl(item, call.palette, diameter = size) } } }
                }
                Row {
                    Box(Modifier.width(each), contentAlignment = Alignment.TopCenter) { beside.getOrNull(0)?.let { CallControl(it, call.palette, diameter = size) } }
                    Box(Modifier.width(each), contentAlignment = Alignment.TopCenter) { RoundEnd(call, size) }
                    Box(Modifier.width(each), contentAlignment = Alignment.TopCenter) { beside.getOrNull(1)?.let { CallControl(it, call.palette, diameter = size) } }
                }
            }
        }
    }
}

/** Wide pills that become rounded rectangles while they are on. */
@Composable
private fun PillRows(call: ActiveCall) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val fit = googleLatestCallControlColumns(maxWidth.value.toInt())
    val columns = if (call.controls.size == 4 && fit == 3) 2 else minOf(fit, call.controls.size.coerceAtLeast(1))
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        call.controls.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { item -> PillControl(item, call.palette, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun PillControl(item: CallControlItem, palette: CallPalette, modifier: Modifier) = WithCallMenu(item, modifier) { shown ->
    val source = remember { MutableInteractionSource() }
    val press = rememberCallPress(source)
    val motion = callMotion()
    val corner by animateDpAsState(if (shown.on) 18.dp else 32.dp, ChatySprings.toggle.specOrSnap(!motion.loops), label = "pill-corner")
    val fill by animateColorAsState(if (shown.on) palette.accent else palette.control, tween(if (motion.loops) 160 else 0), label = "pill-fill")
    Column(Modifier.fillMaxWidth().callAction(shown, source), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.callPress(press).graphicsLayer { alpha = if (shown.enabled) 1f else 0.42f }.fillMaxWidth().height(64.dp)
                .clip(RoundedCornerShape(corner)).background(fill),
            contentAlignment = Alignment.Center,
        ) { ChatyIcon(shown.icon, size = 28.dp, color = if (shown.on) palette.onAccent else palette.ink, selected = shown.on) }
        Spacer(Modifier.height(6.dp))
        ControlWord(shown, palette)
    }
}

@Composable
private fun ControlWord(item: CallControlItem, palette: CallPalette) = Text(
    item.label, color = palette.ink.copy(alpha = if (item.enabled) 1f else 0.62f), fontSize = 13.sp, lineHeight = 16.sp,
    fontWeight = FontWeight.W500, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
)

/** Two-column widgets: glyph top left, word bottom left. */
@Composable
private fun WidgetTiles(call: ActiveCall, columns: Int, gap: Dp, radius: Dp) = Column(verticalArrangement = Arrangement.spacedBy(gap)) {
    call.controls.chunked(columns).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            row.forEach { item ->
                WithCallMenu(item, Modifier.weight(1f)) { shown ->
                    val source = remember { MutableInteractionSource() }
                    val press = rememberCallPress(source)
                    val ms = if (callMotion().loops) 140 else 0
                    val fill by animateColorAsState(if (shown.on) call.palette.controlOn else call.palette.control, tween(ms), label = "widget-fill")
                    val ink = if (shown.on) call.palette.controlOnInk else call.palette.ink
                    Column(
                        Modifier.fillMaxWidth().callAction(shown, source).callPress(press)
                            .graphicsLayer { alpha = if (shown.enabled) 1f else 0.5f }
                            .heightIn(min = 88.dp).clip(RoundedCornerShape(radius)).background(fill).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ChatyIcon(shown.icon, size = 28.dp, color = ink, selected = shown.on)
                        Text(shown.label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.W600, maxLines = 2)
                    }
                }
            }
        }
    }
}

/** Outlined controls on an arc with End at its centre. Falls back to a grid when an arc would not fit. */
@Composable
private fun ArcControls(call: ActiveCall, gap: Dp) = BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
    val items = call.controls
    val reach = minOf(140f, maxWidth.value / 2f - 40f)
    // Three controls need less of the arc than five.
    val spread = if (items.size <= 3) 116.0 else 156.0
    val apart = if (items.size < 2) 0.0 else 2 * reach * sin(spread / (items.size - 1) / 2 * PI / 180)
    if (apart < 80 || LocalDensity.current.fontScale > 1.25f) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CallGrid(items.size, 3, gap = gap) { CallControl(items[it], call.palette, diameter = 58.dp, look = CallControlLook.Outline) }
            Spacer(Modifier.height(28.dp))
            RoundEnd(call)
        }
    } else {
        Box(Modifier.fillMaxWidth().height((reach + 124f).dp), contentAlignment = Alignment.TopCenter) {
            items.forEachIndexed { i, item ->
                val angle = (270.0 - spread / 2 + spread * i / (items.size - 1)) * PI / 180
                CallControl(
                    item, call.palette,
                    Modifier.width(80.dp).offset(x = (reach * cos(angle)).dp, y = (reach * (1 + sin(angle))).dp),
                    diameter = 58.dp, look = CallControlLook.Outline,
                )
            }
            RoundEnd(call, 72.dp, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun RoundEnd(call: ActiveCall, diameter: Dp, modifier: Modifier) = Box(modifier) { RoundEnd(call, diameter) }

/** Every control is a line of words with its state at the far end. */
@Composable
private fun WordRows(call: ActiveCall) = Column(Modifier.fillMaxWidth()) {
    val palette = call.palette
    call.controls.forEach { item ->
        WithCallMenu(item, Modifier.fillMaxWidth()) { shown ->
            val source = remember { MutableInteractionSource() }
            val press = rememberCallPress(source)
            Row(
                Modifier.fillMaxWidth().callAction(shown, source).callPress(press)
                    .graphicsLayer { alpha = if (shown.enabled) 1f else 0.5f }.heightIn(min = 60.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(shown.label, Modifier.weight(1f), color = palette.ink, fontSize = 24.sp, fontWeight = if (shown.on) FontWeight.W600 else FontWeight.W300)
                if (shown.toggle) {
                    Text(if (shown.on) shown.onState else shown.offState, color = if (shown.on) palette.ink else palette.inkSoft, fontSize = 15.sp)
                    Spacer(Modifier.width(14.dp))
                }
                ChatyIcon(shown.icon, size = 24.dp, color = if (shown.on) palette.ink else palette.inkSoft, selected = shown.on)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.ink.copy(alpha = 0.16f)))
    }
    Spacer(Modifier.height(20.dp))
    CallWideAction("End call", ChatyIconId.callEnd, palette.decline, palette.onDecline, call.onEnd, Modifier.fillMaxWidth(), height = 64.dp, shape = RoundedCornerShape(8.dp))
}

/** Five short labels fit a phone's width at normal text size; larger text takes more rows instead. */
@Composable
private fun compactCell(): Int = if (LocalDensity.current.fontScale > 1.15f) 84 else 62

/** Every control and End in one strip. */
@Composable
private fun Toolbar(call: ActiveCall, radius: Dp) = Box(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).background(call.palette.panel).padding(horizontal = 4.dp, vertical = 14.dp),
) {
    CallGrid(call.controls.size + 1, 5, gap = 14.dp, cell = 84.dp, minCell = compactCell()) { i ->
        if (i == 0) RoundEnd(call, 52.dp) else CallControl(call.controls[i - 1], call.palette, diameter = 52.dp)
    }
}

/** The same family over a picture: one compact row in the design's own container, then End. */
@Composable
private fun VideoControls(bundle: CallBundleId, call: ActiveCall) {
    val layout = bundleControlLayout(bundle)
    val palette = call.palette
    val items = call.controls
    val shape = RoundedCornerShape(layout.panelRadiusDp.dp)
    if (bundle == CallBundleId.NEXTCLOUD_TALK) { Toolbar(call, layout.panelRadiusDp.dp); return }
    val look = when (bundle) {
        CallBundleId.SAMSUNG_ONE_UI, CallBundleId.GOOGLE_PHONE_CLASSIC -> CallControlLook.Bare
        CallBundleId.AZURE_RING_VERTICAL, CallBundleId.MONO_CHEVRON_DARK -> CallControlLook.Outline
        CallBundleId.LIQUID_GLASS -> CallControlLook.Glass
        else -> CallControlLook.Round
    }
    val controlShape = when (bundle) {
        CallBundleId.GOOGLE_PHONE_LATEST -> RoundedCornerShape(20.dp)
        CallBundleId.VIVO_IQOO -> RoundedCornerShape(16.dp)
        CallBundleId.MONO_CHEVRON_DARK -> RoundedCornerShape(8.dp)
        else -> CircleShape
    }
    val row: @Composable () -> Unit = {
        CallGrid(items.size, 5, gap = 12.dp, cell = 80.dp, minCell = compactCell()) { CallControl(items[it], palette, diameter = 54.dp, look = look, shape = controlShape) }
    }
    if (layout.panel && bundle != CallBundleId.LIQUID_GLASS) Box(Modifier.fillMaxWidth().clip(shape).background(palette.panel.copy(alpha = 0.86f)).padding(vertical = 14.dp)) { row() }
    else row()
    Spacer(Modifier.height(16.dp))
    if (layout.wideEnd) WideEnd(call, 60.dp, if (bundle == CallBundleId.MONO_CHEVRON_DARK) 8.dp else if (bundle == CallBundleId.VIVO_IQOO) 20.dp else 30.dp)
    else RoundEnd(call, 64.dp)
}

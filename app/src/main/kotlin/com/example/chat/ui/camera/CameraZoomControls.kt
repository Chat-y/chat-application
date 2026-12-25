package com.example.chat.ui.camera

import androidx.compose.ui.graphics.graphicsLayer
import com.example.chat.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** Reference zoom control (user video 2026-10-30, user-confirmed replacement of
 *  the arc design): a compact dark pill of preset values above the shutter -
 *  tapping a preset jumps, tapping the active value (or the pill) opens the
 *  horizontal slider (live value above, "-" / "+" ends, yellow fill + marker,
 *  drag the track). While a video records the slider stays open, because the
 *  reference zooms during recording. */
/** Presets offered by the zoom pill: the supported endpoints plus 1x/2x/4x/6x
 *  that fall inside the camera's real zoom range - never an unreachable value. */
fun zoomPresetsFor(min: Float, max: Float): List<Float> =
    (listOf(min, 1f, 2f, 4f, 6f, max).filter { it in min..max }).distinct().sorted()

/** The range a failed zoom request proved unreachable is clamped away, so the
 *  pill never keeps offering a preset the camera just rejected. */
fun effectiveZoomMax(reportedMax: Float, workingMax: Float): Float = minOf(reportedMax, workingMax)

@Composable
fun CameraZoomControls(current:Float,min:Float,max:Float,enabled:Boolean,forceSlider:Boolean=false,onZoom:(Float)->Unit) {
    var proposed by remember(current,min,max) { mutableStateOf(clampCameraZoom(current,min,max)) }
    // The drag anchor must follow the latest applied zoom. pointerInput's keys
    // intentionally exclude `current` (relaunching mid-gesture would cancel the
    // drag), so read it through rememberUpdatedState, not the launch-time capture.
    val latestCurrent by rememberUpdatedState(current)
    var expanded by remember { mutableStateOf(false) }
    val presets = remember(min,max) { zoomPresetsFor(min,max) }
    val showSlider = (expanded || forceSlider) && max > min
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val tight = cameraControlsTight(configuration.screenWidthDp, configuration.screenHeightDp)
    val presetsLabel = stringResource(R.string.camera_zoom_presets)
    val zoomLabel = stringResource(R.string.camera_zoom)
    val zoomState = stringResource(R.string.camera_zoom_ratio, proposed)
    val zoomValueLabel = stringResource(R.string.camera_zoom_value, proposed)
    // CAM-R1-058 prior fixed gutter: Column(Modifier.fillMaxWidth().padding(horizontal=20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
    Column(Modifier.fillMaxWidth().padding(horizontal=(if (tight) 12 else 20).dp),horizontalAlignment=Alignment.CenterHorizontally) {
        if(!showSlider) {
            // Compact pill (reference idle): preset values in a dark pill, active yellow.
            Row(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    // Previous value: Color(0x99141414)
                    .background(rememberCameraOverlayColors().scrim)
                    // CAM-R4-034 previous: .clickable(enabled=enabled){expanded=true}
                    .cameraActionFocusRing().clickable(enabled=enabled){expanded=true}
                    // CAM-R4-030 previous spacing: .padding(horizontal=8.dp,vertical=2.dp)
                    .padding(horizontal=8.dp,vertical=4.dp)
                    // CAM-R4-004 prior: .semantics{contentDescription="Zoom presets"},
                    .semantics{contentDescription=presetsLabel},
                verticalAlignment=Alignment.CenterVertically,
            ) {
                presets.forEach { ratio ->
                    val active=abs(current-ratio)<.05f
                    val presetLabel = stringResource(if(ratio%1f==0f) R.string.camera_zoom_preset_whole else R.string.camera_zoom_preset_fraction, ratio)
                    Text(
                        String.format(java.util.Locale.ROOT,if(ratio%1f==0f)"%.0fx" else "%.1fx",ratio),
                        // Previous value: Color(0xFFFFD54F) / Color.White
                        color = if(active) rememberCameraOverlayColors().accent else rememberCameraOverlayColors().content,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            // CAM-R4-034 previous: .clickable(enabled=enabled){ if(active) expanded=true else {proposed=ratio;onZoom(ratio)} }
                            .cameraActionFocusRing().clickable(enabled=enabled){ if(active) expanded=true else {proposed=ratio;onZoom(ratio)} }
                            // CAM-R1-058 previous preset padding: .padding(horizontal=10.dp,vertical=6.dp)
                            // CAM-R4-030 previous spacing: .padding(horizontal=(if (tight) 6 else 10).dp,vertical=6.dp)
                            .padding(horizontal=(if (tight) 8 else 12).dp,vertical=8.dp)
                            // CAM-R4-004 prior: .semantics{contentDescription=String.format(java.util.Locale.ROOT,if(ratio%1f==0f)"Zoom %.0fx" else "%.1fx",ratio);selected=active;role=Role.Button},
                            .semantics{contentDescription=presetLabel;selected=active;role=Role.Button},
                    )
                }
            }
        } else if (!forceSlider) {
            // Zoom dial (owner, 2026-12-25): tapping the zoom pill opens a half circle of zoom marks. Drag sideways
            // to turn it; the mark under the top centre is the zoom. Tap the value to close it.
            CameraZoomDial(proposed, min, max, presets, enabled, onClose = { expanded = false },
                onTurn = { next -> proposed = clampCameraZoom(next, min, max); onZoom(proposed) }, latest = { latestCurrent })
        } else {
            // Horizontal slider (reference): live value above the track.
            Text(
                String.format(java.util.Locale.ROOT,if(proposed%1f==0f)"%.0fx" else "%.1fx",proposed),
                // Previous value: Color.White
                color = rememberCameraOverlayColors().content,
                fontSize = 13.sp,
                modifier = Modifier
                    // CAM-R4-034 previous: .clickable(enabled=enabled && !forceSlider){expanded=false}
                    .cameraActionFocusRing().clickable(enabled=enabled && !forceSlider){expanded=false}
                    // CAM-R4-004 prior: .semantics{contentDescription=String.format(java.util.Locale.ROOT,"Zoom value %.1fx",proposed)},
                    .semantics{contentDescription=zoomValueLabel},
            )
            Spacer(Modifier.height(4.dp))
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    // Previous value: Color(0x99141414)
                    .background(rememberCameraOverlayColors().scrim)
                    .cameraActionFocusRing()
                    .focusable(enabled = enabled)
                    .semantics {
                        // CAM-R4-004 prior: contentDescription = "Camera zoom"
                        contentDescription = zoomLabel
                        // CAM-R4-004 prior: stateDescription = String.format(java.util.Locale.ROOT, "Zoom %.1fx", proposed)
                        stateDescription = zoomState
                        progressBarRangeInfo = ProgressBarRangeInfo(proposed, min..max)
                        setProgress { requested ->
                            if (enabled) { proposed = clampCameraZoom(requested, min, max); onZoom(proposed); true } else false
                        }
                    }
                    .pointerInput(min,max,enabled) {
                        if(!enabled) return@pointerInput
                        // Previous stale anchor: var value = current / onDragStart = { value = current }
                        // - `current` here is the launch-time capture, so a second drag
                        // after the camera applied a request snapped back to the old zoom.
                        var value = latestCurrent
                        detectHorizontalDragGestures(
                            onDragStart = { value = latestCurrent },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val widthPx = size.width.coerceAtLeast(1)
                                val f0 = ((value-min)/(max-min)).coerceIn(0f,1f)
                                val f1 = (f0 + dragAmount/widthPx).coerceIn(0f,1f)
                                val next = min + f1*(max-min)
                                if(abs(next-value)>0.005f) { value = next; proposed = clampCameraZoom(next,min,max); onZoom(proposed) }
                            },
                        )
                    },
            ) {
                val trackPad = 30.dp
                val f = ((proposed-min)/(max-min)).coerceIn(0f,1f)
                // Previous value: Color.White
                Text("-",color=rememberCameraOverlayColors().content,fontSize=14.sp,modifier=Modifier.align(Alignment.CenterStart).padding(start=12.dp))
                // Previous value: Color.White
                Text("+",color=rememberCameraOverlayColors().content,fontSize=14.sp,modifier=Modifier.align(Alignment.CenterEnd).padding(end=12.dp))
                // Previous value: Color(0x44FFFFFF)
                Box(Modifier.align(Alignment.Center).padding(horizontal=trackPad).fillMaxWidth().height(2.dp).background(rememberCameraOverlayColors().contentDisabled))
                // Previous value: Color(0xFFFFD54F)
                // Centering fix (measured): the fill had only a start inset, so at f=1 it
                // ran 30dp past the track's right end (track spans [30, W-30]). With the
                // symmetric inset the fill spans [30, 30+f*(W-60)] and ends exactly on the
                // track end and thumb path at every zoom. Looks-only, gesture math untouched.
                // Previous: .padding(start=trackPad).fillMaxWidth(f)
                Box(Modifier.align(Alignment.CenterStart).padding(start=trackPad, end=trackPad).fillMaxWidth(f).height(2.dp).background(rememberCameraOverlayColors().accent))
                // Previous value: Color(0xFFFFD54F)
                Box(Modifier.align(Alignment.CenterStart).padding(start=trackPad+(maxWidth-trackPad*2-14.dp)*f).size(14.dp).clip(CircleShape).background(rememberCameraOverlayColors().accent))
            }
        }
        // CAM-R4-004 prior: if(current>=4f) Text("High zoom loses detail; hold steady.",color=Color.White)
        // Previous value: Color.White
        if(current>=4f) Text(stringResource(R.string.camera_zoom_warning),color=rememberCameraOverlayColors().content)
    }
}


/** The half-circle zoom dial. Marks run from [min] to [max] along the arc; dragging turns the dial. */
@Composable
private fun CameraZoomDial(value: Float, min: Float, max: Float, presets: List<Float>, enabled: Boolean,
                           onClose: () -> Unit, onTurn: (Float) -> Unit, latest: () -> Float) {
    val overlay = rememberCameraOverlayColors()
    val zoomLabel = stringResource(R.string.camera_zoom)
    val zoomState = stringResource(R.string.camera_zoom_ratio, value)
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 320f)) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var lastTick by remember { mutableStateOf(-1) }
    // Log scale, so 1x to 2x gets as much room as 4x to 8x.
    fun toF(z: Float) = if (max <= min) 0f else (kotlin.math.ln(z / min) / kotlin.math.ln(max / min)).coerceIn(0f, 1f)
    fun fromF(f: Float) = min * kotlin.math.exp(f * kotlin.math.ln(max / min))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(String.format(java.util.Locale.ROOT, if (value % 1f == 0f) "%.0fx" else "%.1fx", value),
            color = overlay.accent, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.W800,
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(overlay.scrim).cameraActionFocusRing()
                .clickable(enabled = enabled, onClick = onClose).padding(horizontal = 12.dp, vertical = 6.dp))
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(64.dp).clipToBounds()
                .graphicsLayerAlpha(reveal.value)
                .semantics {
                    contentDescription = zoomLabel; stateDescription = zoomState
                    progressBarRangeInfo = ProgressBarRangeInfo(value, min..max)
                    setProgress { requested -> if (enabled) { onTurn(requested); true } else false }
                }
                .pointerInput(min, max, enabled) {
                    if (!enabled) return@pointerInput
                    var f = toF(latest())
                    detectHorizontalDragGestures(onDragStart = { f = toF(latest()) }) { change, amount ->
                        change.consume()
                        // Dragging left turns the dial towards more zoom, like turning a lens ring.
                        f = (f - amount / (size.width * 0.9f)).coerceIn(0f, 1f)
                        val next = fromF(f)
                        val tick = (next * 2f).toInt()
                        if (tick != lastTick) { lastTick = tick; haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
                        onTurn(next)
                    }
                },
        ) {
            // A gentle lens-ring arc: a wide circle of which only the top band shows, so the dial stays a slim
            // strip above the mode switcher instead of a disc covering it (owner screenshot, 2026-12-25).
            val r = size.width * 0.95f * (0.9f + 0.1f * reveal.value)
            val c = androidx.compose.ui.geometry.Offset(size.width / 2f, r + 16.dp.toPx())
            val band = 40.dp.toPx()
            drawArc(overlay.scrim, 180f, 180f, false,
                androidx.compose.ui.geometry.Offset(c.x - r + band / 2f - 4.dp.toPx(), c.y - r + band / 2f - 4.dp.toPx()),
                androidx.compose.ui.geometry.Size((r - band / 2f + 4.dp.toPx()) * 2f, (r - band / 2f + 4.dp.toPx()) * 2f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = band))
            val cur = toF(value)
            // Marks: the current zoom sits at the top centre; others fan out to the sides.
            val steps = 60
            for (i in 0..steps) {
                val f = i / steps.toFloat()
                val angle = -90f + (f - cur) * 70f
                if (angle < -150f || angle > -30f) continue
                val rad = Math.toRadians(angle.toDouble())
                val z = fromF(f)
                val major = presets.any { kotlin.math.abs(it - z) < (max - min) / steps / 1.5f }
                val len = (if (major) 14 else 7).dp.toPx()
                val outer = androidx.compose.ui.geometry.Offset(c.x + r * kotlin.math.cos(rad).toFloat(), c.y + r * kotlin.math.sin(rad).toFloat())
                val inner = androidx.compose.ui.geometry.Offset(c.x + (r - len) * kotlin.math.cos(rad).toFloat(), c.y + (r - len) * kotlin.math.sin(rad).toFloat())
                drawLine(if (major) overlay.content else overlay.content.copy(alpha = .45f), inner, outer, (if (major) 2.2f else 1.2f).dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            }
            // The pointer at the top centre.
            drawCircle(overlay.accent, 4.dp.toPx(), androidx.compose.ui.geometry.Offset(c.x, c.y - r - 8.dp.toPx()))
        }
    }
}

private fun Modifier.graphicsLayerAlpha(a: Float): Modifier = this.graphicsLayer { alpha = a }

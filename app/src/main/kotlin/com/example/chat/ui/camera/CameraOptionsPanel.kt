package com.example.chat.ui.camera

import com.example.chat.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import com.example.chat.ui.theme.LocalAppColors
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import kotlin.math.atan2
import kotlin.math.abs

@Composable
private fun CameraOptionsPanelPrevious(
    options: CameraCaptureOptions,
    stabilizationSupported: Boolean,
    nightSupported: Boolean,
    onChange: (CameraCaptureOptions) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    showPhotoTimer: Boolean = true,
    frontCamera: Boolean = false,
) {
    val panelLabel = stringResource(R.string.camera_options_panel)
    // Depth-model consistency (looks-only): the lane's other floating surfaces
    // (LensBrowserSheet tiles, EffectPickerSheet container) separate from the
    // live preview with a 1.dp borderSubtle outline instead of shadow/elevation.
    // The panel had neither, so over a bright viewfinder it read as unseparated.
    // Border draws inside the existing bounds: no layout, spacing or content change.
    Column(modifier.background(androidx.compose.material3.MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
        .border(1.dp, LocalAppColors.current.borderSubtle, RoundedCornerShape(10.dp))
        .heightIn(max = 350.dp).verticalScroll(rememberScrollState())
        // CAM-R4-030 previous spacing: .semantics { contentDescription="Camera options panel" }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // CAM-R4-004 prior semantics label: "Camera options panel"
        .semantics { contentDescription=panelLabel }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            // CAM-R4-004 prior: Text("Camera options",color=androidx.compose.material3.MaterialTheme.colorScheme.onSurface,modifier=Modifier.weight(1f))
            Text(stringResource(R.string.camera_options_title),color=androidx.compose.material3.MaterialTheme.colorScheme.onSurface,modifier=Modifier.weight(1f))
            // CAM-R4-004 prior: androidx.compose.material3.TextButton(modifier = Modifier.cameraActionFocusRing(), shape = com.example.chat.ui.kit.ChatyActionShape, onClick=onClose){Text("Close",color=androidx.compose.material3.MaterialTheme.colorScheme.onSurface)}
            androidx.compose.material3.TextButton(modifier = Modifier.cameraActionFocusRing(), shape = com.example.chat.ui.kit.ChatyActionShape, onClick=onClose){Text(stringResource(R.string.camera_close),color=androidx.compose.material3.MaterialTheme.colorScheme.onSurface)}
        }
        // CAM-R4-004 prior: Text("Capture", color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.camera_capture_group), color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
        // CAM-R4-004 prior: Text("Ratio",color=androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.camera_ratio),color=androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        // CAM-R4-030 previous spacing: Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CaptureAspect.entries.forEach { aspect ->
                OptionChip(aspect.label, options.aspect == aspect, { onChange(options.copy(aspect = aspect)) }, Modifier.weight(1f))
            }
        }
        if (showPhotoTimer) {
        // CAM-R4-004 prior: Text("Timer",color=androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.camera_timer),color=androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        // CAM-R4-030 previous spacing: Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 3, 5, 10).forEach { seconds ->
                // CAM-R4-004 prior: OptionChip(if (seconds == 0) "Off" else "${seconds}s", options.timerSeconds == seconds,
                OptionChip(if (seconds == 0) stringResource(R.string.camera_timer_off) else stringResource(R.string.camera_timer_seconds, seconds), options.timerSeconds == seconds,
                    { onChange(options.copy(timerSeconds = seconds)) }, Modifier.weight(1f))
            }
        }
        }
        if (showPhotoTimer) {
            // CAM-R4-004 prior: OptionChip(if (frontCamera) "Mirror saved selfies" else "Mirror selfies · front camera only",
            OptionChip(if (frontCamera) stringResource(R.string.camera_mirror) else stringResource(R.string.camera_mirror_unavailable),
                options.mirrorSelfies, { onChange(options.copy(mirrorSelfies = !options.mirrorSelfies)) },
                Modifier.fillMaxWidth(), frontCamera)
        }
        // CAM-R4-004 prior: Text("Overlays", color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.camera_overlays_group), color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
        // CAM-R4-030 previous spacing: Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // CAM-R4-004 prior: OptionChip("Grid lines", options.grid, { onChange(options.copy(grid = !options.grid)) }, Modifier.weight(1f))
            OptionChip(stringResource(R.string.camera_grid), options.grid, { onChange(options.copy(grid = !options.grid)) }, Modifier.weight(1f))
            // CAM-R4-004 prior: OptionChip("Level", options.level, { onChange(options.copy(level = !options.level)) }, Modifier.weight(1f))
            OptionChip(stringResource(R.string.camera_level), options.level, { onChange(options.copy(level = !options.level)) }, Modifier.weight(1f))
        }
        // CAM-R4-004 prior: Text("Video / preview", color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.camera_video_preview_group), color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
        // CAM-R4-004 prior: OptionChip(if (stabilizationSupported) "Preview stabilization" else "Stabilization unavailable on this camera",
        OptionChip(if (stabilizationSupported) stringResource(R.string.camera_stabilization) else stringResource(R.string.camera_stabilization_unavailable),
            options.stabilization && stabilizationSupported, { if (stabilizationSupported) onChange(options.copy(stabilization = !options.stabilization)) }, Modifier.fillMaxWidth(), stabilizationSupported)
        // CAM-R4-030 previous spacing: Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // CAM-R4-004 prior: OptionChip("Watermark", options.watermark, { onChange(options.copy(watermark = !options.watermark)) }, Modifier.weight(1f))
            OptionChip(stringResource(R.string.camera_watermark), options.watermark, { onChange(options.copy(watermark = !options.watermark)) }, Modifier.weight(1f))
            // CAM-R4-004 prior: OptionChip("Clarity", options.clarity, { onChange(options.copy(clarity = !options.clarity)) }, Modifier.weight(1f))
            OptionChip(stringResource(R.string.camera_clarity), options.clarity, { onChange(options.copy(clarity = !options.clarity)) }, Modifier.weight(1f))
        }
        // CAM-R4-004 prior: OptionChip(if (nightSupported) "Night mode · hold still" else "Night mode unavailable on this camera",
        OptionChip(if (nightSupported) stringResource(R.string.camera_night) else stringResource(R.string.camera_night_unavailable),
            options.night && nightSupported, { if (nightSupported) onChange(options.copy(night = !options.night)) }, Modifier.fillMaxWidth(), nightSupported)
        // CAM-R4-004 prior: Text("Night and Portrait replace HDR while active; these extension modes do not stack.",
        Text(stringResource(R.string.camera_extension_exclusion_note),
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        // CAM-R4-004 prior: Text("Night uses the phone maker's supported multi-frame mode. It cannot see in total darkness. Timer, grid and level still work. Face lenses and preview stabilization are off during Night.",color=androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.camera_night_note),color=androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        // CAM-R4-004 prior: Text("Clarity adjusts photo contrast only. Stabilization affects preview where supported; it does not restore blurred detail. Document scanning has its own crop review.", color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.camera_clarity_note), color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun OptionChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier, enabled: Boolean = true) {
    Box(modifier.heightIn(min=48.dp).clip(com.example.chat.ui.kit.ChatyActionShape).background(if (selected) androidx.compose.material3.MaterialTheme.colorScheme.primary else androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant, com.example.chat.ui.kit.ChatyActionShape)
        .clearAndSetSemantics {
            this.text = AnnotatedString(text)
            this.selected = selected
            role = Role.Button
            if(!enabled) disabled() else onClick { onClick(); true }
        }
        // CAM-R4-034 previous: .clickable(enabled = enabled, onClick = onClick).padding(horizontal=10.dp,vertical=12.dp), contentAlignment = Alignment.Center) {
        // CAM-R4-030 previous spacing: .cameraActionFocusRing().clickable(enabled = enabled, onClick = onClick).padding(horizontal=10.dp,vertical=12.dp), contentAlignment = Alignment.Center) {
        .cameraActionFocusRing().clickable(enabled = enabled, onClick = onClick).padding(horizontal=12.dp,vertical=12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (selected) androidx.compose.material3.MaterialTheme.colorScheme.onPrimary else if (enabled) androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant else androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
    }
}

@Composable
fun CameraGridAndLevel(grid: Boolean, level: Boolean, modifier: Modifier = Modifier) {
    // Resolve theme tokens during composition, not inside Canvas drawing.
    val overlayColors = rememberCameraOverlayColors()
    val context = LocalContext.current
    var roll by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(level) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size >= 3) {
                    // Display rotation determines which sensor axes are horizontal.
                    @Suppress("DEPRECATION")
                    val rotation = (context.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager)?.defaultDisplay?.rotation ?: 0
                    val x = event.values[0].toDouble()
                    val y = event.values[1].toDouble()
                    val angle = when (rotation) {
                        android.view.Surface.ROTATION_90 -> atan2(y, x)
                        android.view.Surface.ROTATION_180 -> atan2(x, -y)
                        android.view.Surface.ROTATION_270 -> atan2(-y, -x)
                        else -> atan2(-x, y)
                    }
                    roll = if (kotlin.math.hypot(x,y) < 1.0) null else Math.toDegrees(angle).toFloat()
                }
            }
        }
        if (level && sensor != null) manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager?.unregisterListener(listener) }
    }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            if (grid) for (n in 1..2) {
                // Previous value: Color.White.copy(alpha = .4f)
                drawLine(overlayColors.content.copy(alpha = .4f), Offset(size.width * n / 3, 0f), Offset(size.width * n / 3, size.height), 1f)
                // Previous value: Color.White.copy(alpha = .4f)
                drawLine(overlayColors.content.copy(alpha = .4f), Offset(0f, size.height * n / 3), Offset(size.width, size.height * n / 3), 1f)
            }
        }
        // CAM-R4-004 prior: if (level) Text(roll?.let { "Level ${it.toInt()}°" } ?: "Level sensor unavailable", color = if (roll != null && abs(roll!!) < 2) Color.Green else Color.White,
        // Previous value: Color.Green / Color.White
        if (level) Text(if (roll != null) stringResource(R.string.camera_level_degrees, roll!!.toInt()) else stringResource(R.string.camera_level_unavailable), color = if (roll != null && abs(roll!!) < 2) overlayColors.success else overlayColors.content,
            // Previous value: Color(0x88000000)
            modifier = Modifier.align(Alignment.Center).background(overlayColors.scrimStrong, RoundedCornerShape(10.dp)).padding(8.dp))
    }
}

// CAM-R4-034 prior UI modifier lines retained inactive:
//             androidx.compose.material3.TextButton(shape = com.example.chat.ui.kit.ChatyActionShape, onClick=onClose){Text("Close",color=androidx.compose.material3.MaterialTheme.colorScheme.onSurface)}


/**
 * Camera options, redesigned (owner, 2026-12-25: "settings in the camera look ugly, make them simple").
 * A dark frosted card: a sliding segmented control for ratio and timer, then one row per switch with a
 * small icon, and the long explanations folded into one quiet line under the switch they explain.
 */
@Composable
fun CameraOptionsPanel(
    options: CameraCaptureOptions,
    stabilizationSupported: Boolean,
    nightSupported: Boolean,
    onChange: (CameraCaptureOptions) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    showPhotoTimer: Boolean = true,
    frontCamera: Boolean = false,
) {
    val panelLabel = stringResource(R.string.camera_options_panel)
    val accent = rememberCameraOverlayColors().accent
    val shape = RoundedCornerShape(28.dp)
    val appear = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 420f)) }
    Column(
        modifier
            .graphicsLayer {
                alpha = appear.value.coerceIn(0f, 1f)
                scaleX = 0.94f + 0.06f * appear.value; scaleY = 0.94f + 0.06f * appear.value
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.92f, 0f)
            }
            .clip(shape)
            .background(Color(0xE6121418))
            .border(0.8.dp, Color.White.copy(alpha = 0.12f), shape)
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .semantics { contentDescription = panelLabel }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.camera_options_title), color = Color.White, fontSize = 17.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.10f))
                    .cameraActionFocusRing().clickable(onClick = onClose)
                    .semantics { contentDescription = "Close camera options" },
                contentAlignment = Alignment.Center,
            ) { CameraGlyph("close", Color.White, 18.dp) }
        }
        GlassLabel(stringResource(R.string.camera_ratio))
        GlassSegments(CaptureAspect.entries.map { it.label }, CaptureAspect.entries.indexOf(options.aspect), accent) {
            onChange(options.copy(aspect = CaptureAspect.entries[it]))
        }
        if (showPhotoTimer) {
            GlassLabel(stringResource(R.string.camera_timer))
            val timers = listOf(0, 3, 5, 10)
            GlassSegments(timers.map { if (it == 0) stringResource(R.string.camera_timer_off) else stringResource(R.string.camera_timer_seconds, it) },
                timers.indexOf(options.timerSeconds).coerceAtLeast(0), accent) { onChange(options.copy(timerSeconds = timers[it])) }
        }
        Spacer(Modifier.height(2.dp))
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.06f))) {
            if (showPhotoTimer) GlassSwitchRow("mirror", stringResource(R.string.camera_mirror), if (frontCamera) null else "Front camera only",
                options.mirrorSelfies, frontCamera, accent) { onChange(options.copy(mirrorSelfies = !options.mirrorSelfies)) }
            GlassSwitchRow("grid", stringResource(R.string.camera_grid), null, options.grid, true, accent) { onChange(options.copy(grid = !options.grid)) }
            GlassSwitchRow("level", stringResource(R.string.camera_level), null, options.level, true, accent) { onChange(options.copy(level = !options.level)) }
            GlassSwitchRow("stabilize", if (stabilizationSupported) stringResource(R.string.camera_stabilization) else "Stabilization",
                if (stabilizationSupported) "Steadies the preview" else "Not available on this camera",
                options.stabilization && stabilizationSupported, stabilizationSupported, accent) { onChange(options.copy(stabilization = !options.stabilization)) }
            GlassSwitchRow("clarity", stringResource(R.string.camera_clarity), "Adds photo contrast", options.clarity, true, accent) { onChange(options.copy(clarity = !options.clarity)) }
            GlassSwitchRow("night", "Night mode", if (nightSupported) "Hold still; replaces HDR while on" else "Not available on this camera",
                options.night && nightSupported, nightSupported, accent) { onChange(options.copy(night = !options.night)) }
            GlassSwitchRow("watermark", stringResource(R.string.camera_watermark), null, options.watermark, true, accent, last = true) { onChange(options.copy(watermark = !options.watermark)) }
        }
    }
}

@Composable
private fun GlassLabel(text: String) {
    Text(text.uppercase(), color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, letterSpacing = 1.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
}

/** A segmented control whose highlight slides between choices with a spring. */
@Composable
private fun GlassSegments(labels: List<String>, selected: Int, accent: Color, onSelect: (Int) -> Unit) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.08f)).padding(3.dp)) {
        val cell = maxWidth / labels.size
        val x by androidx.compose.animation.core.animateDpAsState(cell * selected,
            androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 520f), label = "segment")
        Box(Modifier.offset(x = x).width(cell).fillMaxHeight().clip(RoundedCornerShape(17.dp)).background(accent))
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(17.dp))
                        .clickable { if (i != selected) { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onSelect(i) } }
                        .semantics { this.selected = i == selected; role = Role.Tab },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (i == selected) Color.Black else Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                        fontWeight = if (i == selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
private fun GlassSwitchRow(icon: String, title: String, note: String?, checked: Boolean, enabled: Boolean, accent: Color,
                           last: Boolean = false, onToggle: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled, onClick = onToggle)
                .semantics(mergeDescendants = true) { role = Role.Switch; this.selected = checked; if (!enabled) disabled() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                OptionGlyph(icon, Color.White.copy(alpha = if (enabled) 0.95f else 0.4f))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White.copy(alpha = if (enabled) 1f else 0.45f), fontSize = 15.sp)
                if (note != null) Text(note, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
            }
            GlassSwitch(checked && enabled, accent)
        }
        if (!last) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(0.6.dp).background(Color.White.copy(alpha = 0.08f)))
    }
}

/** Small custom switch: the knob glides with a spring and the track fills with the accent. */
@Composable
private fun GlassSwitch(on: Boolean, accent: Color) {
    val t by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 600f), label = "switch")
    Box(Modifier.size(width = 44.dp, height = 26.dp).clip(RoundedCornerShape(13.dp))
        .background(androidx.compose.ui.graphics.lerp(Color.White.copy(alpha = 0.18f), accent, t)).padding(3.dp)) {
        Box(Modifier.offset(x = 18.dp * t).size(20.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White))
    }
}

@Composable
private fun OptionGlyph(kind: String, color: Color) {
    Canvas(Modifier.size(16.dp)) {
        val w = size.width; val st = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.09f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        when (kind) {
            "grid" -> { for (n in 1..2) { drawLine(color, Offset(w * n / 3, 0f), Offset(w * n / 3, w), st.width); drawLine(color, Offset(0f, w * n / 3), Offset(w, w * n / 3), st.width) } }
            "level" -> { drawLine(color, Offset(0f, w / 2), Offset(w, w / 2), st.width); drawCircle(color, w * 0.16f, Offset(w / 2, w / 2), style = st) }
            "mirror" -> { drawLine(color, Offset(w / 2, 0f), Offset(w / 2, w), st.width); drawCircle(color, w * 0.18f, Offset(w * 0.25f, w / 2), style = st); drawCircle(color, w * 0.18f, Offset(w * 0.75f, w / 2), style = st) }
            "stabilize" -> { drawRoundRect(color, Offset(w * 0.18f, w * 0.18f), androidx.compose.ui.geometry.Size(w * 0.64f, w * 0.64f), androidx.compose.ui.geometry.CornerRadius(w * 0.14f), style = st); drawCircle(color, w * 0.08f, Offset(w / 2, w / 2)) }
            "clarity" -> { drawCircle(color, w * 0.4f, Offset(w / 2, w / 2), style = st); drawArc(color, -90f, 180f, true, Offset(w * 0.1f, w * 0.1f), androidx.compose.ui.geometry.Size(w * 0.8f, w * 0.8f)) }
            "night" -> { drawCircle(color, w * 0.38f, Offset(w * 0.5f, w * 0.5f)); drawCircle(Color(0xFF2A2D33), w * 0.32f, Offset(w * 0.68f, w * 0.36f)) }
            else -> { drawRoundRect(color, Offset(w * 0.1f, w * 0.25f), androidx.compose.ui.geometry.Size(w * 0.8f, w * 0.5f), androidx.compose.ui.geometry.CornerRadius(w * 0.1f), style = st) }
        }
    }
}

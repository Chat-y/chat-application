package com.example.chat.island.engine

import androidx.compose.runtime.collectAsState
import com.example.chat.island.core.IslandSettings
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.SystemClock
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import com.example.chat.ui.kit.specOrSnap
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.R
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.island.rememberIslandHostResumed
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.springInteractiveScale
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import kotlin.math.ceil

/**
 * The island is black in every theme, because it has to run into the camera hole. The accent and
 * the colours of the call buttons come from the theme.
 */
@Immutable
internal class IslandPalette(
    val accent: Color, val positive: Color, val negative: Color,
    /** The island's own colour. Black unless the person picked another dark tone or some transparency. */
    val ink: Color = Color.Black,
    /** True while battery saving holds looping motion still. */
    val still: Boolean = false,
) {
    val text = Color.White
    val muted = text.copy(alpha = .68f)
    val faint = text.copy(alpha = .16f)
}

@Composable
internal fun rememberIslandPalette(accent: Color?, ink: Color = Color.Black, still: Boolean = false): IslandPalette {
    val colors = LocalAppColors.current
    return remember(colors, accent, ink, still) {
        IslandPalette(readable(accent ?: colors.accent), readable(colors.success), readable(colors.error), ink, still)
    }
}

/** The dark tones the island can take. Index matches IslandSettings.fillTone. */
internal val IslandTones = listOf(Color.Black, Color(0xFF1F2227), Color(0xFF101B33), Color(0xFF241433))

internal fun islandInk(tone: Int, opacity: Float): Color =
    IslandTones.getOrElse(tone) { Color.Black }.copy(alpha = opacity.coerceIn(0.7f, 1f))

/** Follows the phone's battery saver while the island is shown. */
@Composable
internal fun rememberPhoneBatterySaver(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val power = remember(context) { context.getSystemService(android.os.PowerManager::class.java) }
    var saving by remember(power) { androidx.compose.runtime.mutableStateOf(power?.isPowerSaveMode == true) }
    androidx.compose.runtime.DisposableEffect(context, power) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) { saving = power?.isPowerSaveMode == true }
        }
        val filter = android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        val registered = runCatching { context.registerReceiver(receiver, filter) }.isSuccess
        onDispose { if (registered) runCatching { context.unregisterReceiver(receiver) } }
    }
    return saving
}

/** Dark theme colours are lifted until they can be seen on black. */
private fun readable(color: Color): Color {
    val opaque = color.copy(alpha = 1f)
    val light = opaque.luminance()
    return if (light >= .22f) opaque else lerp(opaque, Color.White, ((.22f - light) * 2.2f).coerceIn(0f, .6f))
}

private fun onColor(fill: Color): Color = if (fill.luminance() > .4f) Color.Black else Color.White

// ---- words --------------------------------------------------------------------------------------

@Composable
internal fun islandTitle(content: IslandMode): String = when (content) {
    IslandMode.Idle -> stringResource(R.string.home_status_title)
    is IslandMode.Notification -> content.title.ifBlank { content.app }
    is IslandMode.Media -> content.title
    is IslandMode.Call -> content.name
    is IslandMode.Timer -> stringResource(R.string.island_timer)
    is IslandMode.Recording -> stringResource(R.string.isl_recording)
    is IslandMode.Live -> content.title.ifBlank { content.app }
    is IslandMode.Device -> content.name
    is IslandMode.Charging -> stringResource(if (content.connected) R.string.island_charging else R.string.island_unplugged)
    is IslandMode.LowBattery -> stringResource(R.string.island_low_battery)
    is IslandMode.Toggle -> stringResource(when (content.kind) {
        ToggleKind.Silent -> R.string.island_silent
        ToggleKind.Vibrate -> R.string.island_vibrate
        ToggleKind.Dnd -> R.string.island_dnd
        ToggleKind.Flashlight -> R.string.island_flashlight
    })
}

@Composable
private fun islandDetail(content: IslandMode): String = when (content) {
    is IslandMode.Notification -> if (IslandSettings.hideCodes.collectAsState().value) maskIslandCodes(content.text) else content.text
    is IslandMode.Media -> content.artist
    is IslandMode.Call -> content.status ?: stringResource(when {
        content.incoming -> R.string.island_incoming_call
        content.since > 0L -> R.string.island_call_active
        else -> R.string.isl_calling
    })
    is IslandMode.Live -> content.text
    is IslandMode.Device -> stringResource(if (content.headphones) R.string.island_headphones_connected else R.string.island_device_connected)
    is IslandMode.Toggle -> stringResource(if (content.on) R.string.island_on else R.string.island_off)
    is IslandMode.LowBattery -> stringResource(R.string.island_remaining, content.percent)
    is IslandMode.Charging -> "${content.percent}%"
    is IslandMode.Recording -> if (content.since > 0L) "" else stringResource(R.string.isl_recording_paused)
    is IslandMode.Timer, IslandMode.Idle -> ""
}

private fun iconOf(content: IslandMode): ChatyIconId = when (content) {
    IslandMode.Idle -> ChatyIconId.schedule
    is IslandMode.Notification -> ChatyIconId.chats
    is IslandMode.Media -> ChatyIconId.musicNote
    is IslandMode.Call -> ChatyIconId.callAudio
    is IslandMode.Timer -> ChatyIconId.timer
    is IslandMode.Recording -> ChatyIconId.microphone
    is IslandMode.Charging -> ChatyIconId.bolt
    is IslandMode.LowBattery -> ChatyIconId.warning
    is IslandMode.Device -> if (content.headphones) ChatyIconId.headphones else ChatyIconId.bluetooth
    is IslandMode.Toggle -> when (content.kind) {
        ToggleKind.Silent -> ChatyIconId.notificationsOff
        ToggleKind.Vibrate -> ChatyIconId.ringVolume
        ToggleKind.Dnd -> ChatyIconId.shieldMoon
        ToggleKind.Flashlight -> ChatyIconId.lightbulb
    }
    is IslandMode.Live -> when (content.kind) {
        LiveKind.Navigation -> ChatyIconId.navigation
        LiveKind.Tracking -> ChatyIconId.location
        LiveKind.Download -> ChatyIconId.download
        LiveKind.Upload -> ChatyIconId.upload
    }
}

private fun tintOf(content: IslandMode, palette: IslandPalette): Color = when (content) {
    is IslandMode.Call, is IslandMode.Charging -> palette.positive
    is IslandMode.LowBattery, is IslandMode.Recording -> palette.negative
    else -> palette.accent
}

// ---- small parts ----------------------------------------------------------------------------------

@Composable
private fun Line(text: String, color: Color, size: TextUnit, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.W600, lines: Int = 1) {
    Text(text, modifier, color = color, fontSize = size, lineHeight = size * 1.32f, letterSpacing = 0.sp,
        fontWeight = weight, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** The leading picture: cover, sender's letter, app icon or a glyph. */
@Composable
private fun Glyph(content: IslandMode, size: Dp, palette: IslandPalette) {
    val art = (content as? IslandMode.Media)?.art?.takeUnless { it.isRecycled }
    val name = when (content) {
        is IslandMode.Notification -> content.title.takeUnless { content.brief }
        is IslandMode.Call -> content.name.takeIf { size >= 36.dp }
        else -> null
    }
    val tint = tintOf(content, palette)
    when {
        // The small island shows the face the person picked, at the left (owner, 2026-12-25).
        content == IslandMode.Idle -> if (size < 36.dp) IslandMiniFace(size, palette) else ClockFace(size, tint, palette)
        art != null -> Image(remember(art) { art.asImageBitmap() }, stringResource(R.string.island_artwork),
            Modifier.size(size).clip(RoundedCornerShape(size * .28f)), contentScale = ContentScale.Crop)
        !name.isNullOrBlank() -> Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().clip(LocalChatyForm.current.avatarShape(size)).background(lerp(palette.ink, tint, .32f)),
                contentAlignment = Alignment.Center) {
                val letter = remember(name) { String(Character.toChars(name.trim().codePointAt(0))).uppercase() }
                Line(letter, palette.text, with(LocalDensity.current) { (size * .44f).toSp() }, weight = FontWeight.W700)
            }
            val source = (content as? IslandMode.Notification)?.appPackage?.takeIf { size >= 36.dp }?.let { rememberSourceApp(it) }
            if (source != null) Image(source.first, source.second,
                Modifier.align(Alignment.BottomEnd).size(size * .4f).clip(CircleShape).background(palette.ink))
        }
        size >= 36.dp -> Box(Modifier.size(size).clip(LocalChatyForm.current.wellShape(size)).background(lerp(palette.ink, tint, .26f)),
            contentAlignment = Alignment.Center) { ChatyIcon(iconOf(content), size = size * .54f, color = tint) }
        else -> ChatyIcon(iconOf(content), size = size * .86f, color = tint)
    }
}

/** The source app's own icon and name, or null when it is not visible to Chaty. Never a stand-in. */
@Composable
private fun rememberSourceApp(appPackage: String): Pair<ImageBitmap, String>? {
    val context = LocalContext.current
    return remember(appPackage) {
        try {
            val manager = context.packageManager
            val info = manager.getApplicationInfo(appPackage, 0)
            val bitmap = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
            manager.getApplicationIcon(info).apply { setBounds(0, 0, 72, 72); draw(android.graphics.Canvas(bitmap)) }
            bitmap.asImageBitmap() to manager.getApplicationLabel(info).toString()
        } catch (_: Exception) { null }
    }
}

/** Moves only while music plays on a screen that is on. Everything happens in the draw pass. */
@Composable
private fun SoundBars(playing: Boolean, color: Color, still: Boolean = false) {
    val moving = playing && !still && !rememberChatyReduceMotion() && rememberIslandHostResumed()
    val phase: State<Float>? = if (!moving) null else rememberInfiniteTransition(label = "islandBars")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "islandBar")
    Box(Modifier.size(width = 21.dp, height = 18.dp).drawBehind {
        val bar = 3.dp.toPx()
        val step = (size.width - bar) / 3f
        for (i in 0..3) {
            val p = phase?.value
            val part = when {
                p == null -> if (playing) .6f - .1f * (i % 2) else .22f
                i % 2 == 0 -> .35f + .65f * p
                else -> 1f - .6f * p
            }
            val height = size.height * part
            drawRoundRect(color, Offset(i * step, (size.height - height) / 2f), Size(bar, height), CornerRadius(bar / 2f))
        }
    })
}

@Composable
private fun wallClock(): State<Long> {
    val context = LocalContext.current
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                now.longValue = System.currentTimeMillis()
            }
        }
        // Android sends one broadcast a minute. There is no timer of our own.
        val filter = android.content.IntentFilter(android.content.Intent.ACTION_TIME_TICK).apply {
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
            // No ticks arrive while the screen is off, so the time is read again the moment it comes back on.
            addAction(android.content.Intent.ACTION_SCREEN_ON)
            addAction(android.content.Intent.ACTION_USER_PRESENT)
        }
        androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        now.longValue = System.currentTimeMillis()
        onDispose { context.unregisterReceiver(receiver) }
    }
    return now
}

/** Seconds since [start], or until it, ticking once a second and only while somebody can see it. */
@Composable
private fun secondsFrom(start: Long, down: Boolean): State<Long> {
    val visible = rememberIslandHostResumed()
    fun read(): Long {
        val now = SystemClock.elapsedRealtime()
        return (if (down) (start - now + 999L) / 1000L else (now - start) / 1000L).coerceAtLeast(0L)
    }
    return produceState(read(), start, down, visible) {
        value = read()
        while (visible) {
            val beyond = Math.floorMod((if (down) start - SystemClock.elapsedRealtime() else SystemClock.elapsedRealtime() - start), 1000L)
            delay((if (down) beyond else 1000L - beyond).coerceAtLeast(20L))
            value = read()
        }
    }
}

private fun timeLabel(seconds: Long): String {
    val hours = seconds / 3600
    return if (hours == 0L) "%d:%02d".format(seconds / 60, seconds % 60)
    else "%d:%02d:%02d".format(hours, seconds / 60 % 60, seconds % 60)
}

@Composable
private fun Track(fraction: Float, color: Color, palette: IslandPalette) {
    Box(Modifier.fillMaxWidth().height(6.dp).drawBehind {
        val round = CornerRadius(size.height / 2f)
        drawRoundRect(palette.faint, cornerRadius = round)
        drawRoundRect(color, size = Size((size.width * fraction.coerceIn(0f, 1f)).coerceAtLeast(size.height), size.height), cornerRadius = round)
    }.semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f) })
}

@Composable
private fun RowScope.PillButton(label: String, fill: Color, onClick: () -> Unit) {
    Box(
        Modifier.weight(1f).heightIn(min = 48.dp).springInteractiveScale(.96f, enableHaptic = false).clip(CircleShape)
            .background(fill).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Line(label, if (fill.alpha < 1f) Color.White else onColor(fill), 15.sp, weight = FontWeight.W700) }
}

@Composable
private fun RoundButton(icon: ChatyIconId, label: String, fill: Color, onClick: () -> Unit, size: Dp = 48.dp, state: String? = null) {
    Box(
        Modifier.size(size).springInteractiveScale(.94f, enableHaptic = false).clip(CircleShape).background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label; if (state != null) stateDescription = state },
        contentAlignment = Alignment.Center,
    ) { ChatyIcon(icon, size = 22.dp, color = if (fill.alpha < 1f) Color.White else onColor(fill)) }
}

/** A round call button with its word under it. */
@Composable
private fun CallChoice(icon: ChatyIconId, label: String, fill: Color, palette: IslandPalette, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(icon, label, fill, onClick, size = 56.dp)
        Spacer(Modifier.height(5.dp))
        Text(label, color = palette.muted, fontSize = 12.sp, maxLines = 1)
    }
}

/**
 * Previous and next track: a pair of chevrons pointing the way the song moves, mirrored for previous, so both
 * buttons read as one set. A press nudges the chevrons that way and springs back.
 */
@Composable
private fun SkipButton(forward: Boolean, label: String, fill: Color, onClick: () -> Unit) {
    val nudge = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val reduce = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val ink = if (fill.alpha < 1f) Color.White else onColor(fill)
    Box(
        Modifier.size(48.dp).springInteractiveScale(.94f, enableHaptic = false).clip(CircleShape).background(fill)
            .clickable(role = Role.Button) {
                onClick()
                if (!reduce) scope.launch {
                    nudge.snapTo(0f)
                    nudge.animateTo(1f, androidx.compose.animation.core.tween(110))
                    nudge.animateTo(0f, com.example.chat.ui.kit.ChatySprings.swipeReturn.specOrSnap(false))
                }
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.graphicsLayer {
                rotationZ = if (forward) 0f else 180f
                translationX = nudge.value * 4.dp.toPx() * (if (forward) 1f else -1f)
            },
            horizontalArrangement = Arrangement.spacedBy((-10).dp),
        ) {
            ChatyIcon(ChatyIconId.chevronRight, size = 20.dp, color = ink)
            ChatyIcon(ChatyIconId.chevronRight, size = 20.dp, color = ink)
        }
    }
}

// ---- the pill and the round one beside it -----------------------------------------------------------

/** One thing at each end. The middle belongs to the camera. */
@Composable
internal fun IslandPill(content: IslandMode, waiting: Int, palette: IslandPalette) {
    val title = islandTitle(content)
    Row(
        Modifier.fillMaxSize().padding(start = 7.dp, end = 12.dp).semantics { contentDescription = title },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(content, 22.dp, palette)
        Spacer(Modifier.weight(1f).widthIn(min = 20.dp))
        when (content) {
            is IslandMode.Media -> SoundBars(content.playing, palette.accent, palette.still)
            is IslandMode.Call -> if (content.since > 0L) {
                val elapsed by secondsFrom(content.since, down = false)
                Line(timeLabel(elapsed), palette.positive, 14.sp)
            } else Line(islandDetail(content), palette.positive, 12.sp, Modifier.widthIn(max = 78.dp))
            is IslandMode.Timer -> {
                val left by secondsFrom(content.endAt, down = true)
                Line(timeLabel(left), palette.accent, 14.sp)
            }
            is IslandMode.Recording -> RecordedTime(content, palette.negative, 14.sp)
            is IslandMode.Charging -> Line("${content.percent}%", palette.positive, 14.sp)
            is IslandMode.LowBattery -> Line("${content.percent}%", palette.negative, 14.sp)
            is IslandMode.Live -> Line(if (content.progress >= 0) "${content.progress}%" else title, palette.text, 13.sp, Modifier.widthIn(max = 92.dp))
            is IslandMode.Toggle -> Line(islandDetail(content), palette.text, 13.sp)
            is IslandMode.Device -> ChatyIcon(ChatyIconId.check, size = 18.dp, color = palette.accent)
            is IslandMode.Notification -> if (waiting == 0) ChatyIcon(ChatyIconId.chats, size = 18.dp, color = palette.accent)
            IslandMode.Idle -> {
                val now by wallClock()
                val festival = rememberIslandFestival()
                if (festival != null) com.example.chat.ui.kit.ChatyFestivalMark(festival, Modifier.padding(end = 6.dp).size(14.dp))
                Line(remember(now) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)) }, palette.text, 13.sp, weight = FontWeight.W700)
            }
        }
        if (waiting > 0) Line("+$waiting", palette.accent, 12.sp, Modifier.padding(start = 6.dp), weight = FontWeight.W700)
    }
}

/** Ticks only while it records. */
@Composable
private fun RecordedTime(content: IslandMode.Recording, color: Color, size: TextUnit) {
    if (content.since > 0L) {
        val elapsed by secondsFrom(content.since, down = false)
        Line(timeLabel(elapsed), color, size)
    } else Line(timeLabel(content.seconds.toLong()), color, size)
}

@Composable
internal fun IslandBubble(content: IslandMode, palette: IslandPalette) {
    when (content) {
        is IslandMode.Timer -> {
            val left by secondsFrom(content.endAt, down = true)
            Line(if (left >= 60) "${ceil(left / 60.0).toInt()}m" else "$left", palette.accent, 12.sp, weight = FontWeight.W700)
        }
        else -> Glyph(content, 22.dp, palette)
    }
}

// ---- the wide card ------------------------------------------------------------------------------------

@Composable
internal fun IslandCard(
    activity: IslandActivity, banner: Boolean, stack: List<IslandActivity>, waiting: Int,
    palette: IslandPalette, handlers: IslandHandlers, musicControls: Boolean, replying: Boolean, cameraDepth: Float, padding: Float,
) {
    val content = activity.content
    // The camera hole sits over the top edge. The first line starts below it when the hole reaches that far.
    val clear = with(LocalDensity.current) { cameraDepth.toDp() }.value.coerceIn(0f, 34f)
    if (content is IslandMode.Media && !banner && musicControls) {
        MusicCard(content, palette, handlers, activity.key, top = maxOf(padding, clear + 2f), bottom = padding)
        return
    }
    if (content == IslandMode.Idle && !banner) {
        IslandWatchCard(palette, top = maxOf(padding, clear + 2f), bottom = padding)
        return
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 16.dp, top = maxOf(padding, clear + 2f).dp, bottom = padding.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(content, if (content is IslandMode.Media && !banner) 52.dp else 40.dp, palette)
            Spacer(Modifier.width(12.dp))
            Heading(content, banner, palette, Modifier.weight(1f))
            when (content) {
                is IslandMode.Media -> { Spacer(Modifier.width(10.dp)); SoundBars(content.playing, palette.accent, palette.still) }
                is IslandMode.Charging -> Line("${content.percent}%", palette.positive, 18.sp, weight = FontWeight.W700)
                is IslandMode.LowBattery -> Line("${content.percent}%", palette.negative, 18.sp, weight = FontWeight.W700)
                is IslandMode.Live -> if (content.progress >= 0) Line("${content.progress}%", palette.accent, 16.sp, weight = FontWeight.W700)
                else -> Unit
            }
            if (content is IslandMode.Recording) RecordedTime(content, palette.negative, 18.sp)
            if (banner && waiting > 0) Line("+$waiting", palette.accent, 13.sp, Modifier.padding(start = 8.dp), weight = FontWeight.W700)
        }
        if (!banner && (musicControls || content !is IslandMode.Media)) Details(activity, stack, palette, handlers, replying)
        if (!banner && waiting > stack.size.coerceAtMost(STACK_ROWS))
            Line(stringResource(R.string.island_waiting, waiting - stack.size.coerceAtMost(STACK_ROWS)), palette.muted, 12.sp)
    }
}

private const val STACK_ROWS = 2

@Composable
private fun Heading(content: IslandMode, banner: Boolean, palette: IslandPalette, modifier: Modifier) {
    Column(if (banner) modifier.semantics { liveRegion = LiveRegionMode.Polite } else modifier) {
        if (content == IslandMode.Idle) {
            val now by wallClock()
            Line(remember(now) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)) }, palette.text, 22.sp, weight = FontWeight.W700)
            Line(remember(now) { DateFormat.getDateInstance(DateFormat.FULL).format(Date(now)) }, palette.muted, 13.sp, weight = FontWeight.W500)
            return@Column
        }
        if (content is IslandMode.Timer) {
            val left by secondsFrom(content.endAt, down = true)
            Line(timeLabel(left), palette.text, 22.sp, weight = FontWeight.W700)
            Line(stringResource(R.string.island_timer), palette.muted, 13.sp, weight = FontWeight.W500)
            return@Column
        }
        Line(islandTitle(content), palette.text, 16.sp, weight = FontWeight.W700, lines = if (banner) 1 else 2)
        if (content is IslandMode.Call && content.since > 0L) {
            val elapsed by secondsFrom(content.since, down = false)
            Line(timeLabel(elapsed), palette.positive, 14.sp)
        } else {
            val detail = if (content is IslandMode.Notification && !banner && !content.brief) content.app else islandDetail(content)
            if (detail.isNotBlank()) Line(detail, palette.muted, 14.sp, weight = FontWeight.W500, lines = if (content is IslandMode.Media) 1 else 2)
        }
    }
}

@Composable
private fun Details(activity: IslandActivity, stack: List<IslandActivity>, palette: IslandPalette, handlers: IslandHandlers, replying: Boolean) {
    fun act(pick: (IslandActions) -> (() -> Unit)?): () -> Unit = { handlers.touched(); pick(handlers.actions(activity.key))?.invoke() }
    when (val content = activity.content) {
        is IslandMode.Notification -> {
            // Every message from the same person shows together, oldest first (owner, 2026-12-25). While typing a
            // reply, a tap on the messages puts the reply away.
            val sameSender = if (content.brief) emptyList() else stack.mapNotNull { it.content as? IslandMode.Notification }
                .filter { it.title == content.title && !it.brief && it.text.isNotBlank() }.reversed()
            Column(Modifier.fillMaxWidth().then(if (replying) Modifier.clickable { handlers.cancelReply() } else Modifier),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val hide = IslandSettings.hideCodes.collectAsState().value
                fun shown(t: String) = if (hide) maskIslandCodes(t) else t
                sameSender.takeLast(4).forEach { older -> Line(shown(older.text), palette.text.copy(alpha = .78f), 14.sp, weight = FontWeight.W500, lines = 3) }
                if (!content.brief && content.text.isNotBlank()) Line(shown(content.text), palette.text, 15.sp, weight = FontWeight.W500, lines = 6)
                // A hidden code can still be copied with one tap.
                val code = if (hide && shown(content.text) != content.text) Regex("(?<![0-9])[0-9]{4,8}(?![0-9])").find(content.text)?.value else null
                if (code != null) {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(palette.text.copy(alpha = .12f))
                        .clickable {
                            (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("Code", code).apply {
                                    if (android.os.Build.VERSION.SDK_INT >= 24) description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                                })
                        }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Line("Copy code", palette.text, 13.sp, weight = FontWeight.W700)
                    }
                }
            }
            when {
                replying -> ReplyEditor(palette, handlers)
                content.canReply || content.canMarkRead -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (content.canMarkRead) PillButton(stringResource(R.string.island_mark_read), palette.faint) { handlers.markRead(activity.key) }
                    if (content.canReply) PillButton(stringResource(R.string.island_reply), palette.accent) { handlers.startReply() }
                }
            }
            if (!replying) stack.filter { (it.content as? IslandMode.Notification)?.title != content.title }.take(STACK_ROWS).forEach { older ->
                val note = older.content as? IslandMode.Notification ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(note, 24.dp, palette)
                    Spacer(Modifier.width(10.dp))
                    Line(note.title, palette.text, 13.sp, Modifier.widthIn(max = 120.dp))
                    Spacer(Modifier.width(8.dp))
                    Line(note.text, palette.muted, 13.sp, Modifier.weight(1f), weight = FontWeight.W500)
                }
            }
        }
        // Owner, 2026-12-25: an incoming call showed one long Decline bar. Now round icon buttons, red hang-up on the
        // left and green answer (a camera for video) on the right, as call screens do, each with its word under it.
        // Previous: PillButton(Decline) and PillButton(Answer) side by side.
        is IslandMode.Call -> if (content.incoming) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (content.canDecline) CallChoice(ChatyIconId.callEnd, stringResource(R.string.island_decline), palette.negative, palette, act { it.decline })
            else Spacer(Modifier.width(60.dp))
            if (content.canAnswer) CallChoice(if (content.video) ChatyIconId.videoCam else ChatyIconId.voiceCall, stringResource(R.string.island_answer), palette.positive, palette, act { it.answer })
        } else if (content.canDecline || content.canMute || content.canSpeaker) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
                // The sound button shows where the sound goes now; a press moves it to the next place.
                if (content.canSpeaker) RoundButton(when (content.output) {
                        "Bluetooth" -> ChatyIconId.bluetooth
                        "Headphones" -> ChatyIconId.headphones
                        else -> ChatyIconId.speaker
                    }, stringResource(R.string.isl_speaker),
                    if (content.speaker || content.output == "Bluetooth" || content.output == "Headphones") palette.text else palette.faint,
                    act { it.speaker }, state = content.output)
                if (content.canMute) RoundButton(if (content.muted) ChatyIconId.microphoneOff else ChatyIconId.microphone,
                    stringResource(if (content.muted) R.string.isl_unmute else R.string.isl_mute),
                    if (content.muted) palette.text else palette.faint, act { it.mute })
                if (content.canDecline) RoundButton(ChatyIconId.callEnd, stringResource(R.string.island_end_call), palette.negative, act { it.decline })
            }
        }
        is IslandMode.Media -> MediaControls(content, palette, handlers, activity.key)
        is IslandMode.Timer -> {
            val left by secondsFrom(content.endAt, down = true)
            Track(left.toFloat() / content.totalSec.coerceAtLeast(1), palette.accent, palette)
        }
        is IslandMode.Charging -> Track(content.percent / 100f, palette.positive, palette)
        is IslandMode.LowBattery -> Track(content.percent / 100f, palette.negative, palette)
        is IslandMode.Live -> if (content.progress >= 0) Track(content.progress / 100f, palette.accent, palette)
        IslandMode.Idle -> {
            val context = LocalContext.current
            val battery = remember {
                (context.getSystemService(android.content.Context.BATTERY_SERVICE) as? BatteryManager)
                    ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            }
            if (battery != null) Track(battery / 100f, palette.positive, palette)
        }
        is IslandMode.Device, is IslandMode.Toggle, is IslandMode.Recording -> Unit
    }
}

/** Buttons exist only for what the player says it supports. */
@Composable
private fun MediaControls(media: IslandMode.Media, palette: IslandPalette, handlers: IslandHandlers, key: String) {
    fun act(pick: (IslandActions) -> (() -> Unit)?): () -> Unit = { handlers.touched(); pick(handlers.actions(key))?.invoke() }
    if (media.durationMs > 0) {
        val position by mediaPosition(media)
        SeekTrack(position, media, palette) { ms -> handlers.touched(); handlers.actions(key).seek?.invoke(ms) }
    }
    if (media.canPrevious || media.canPlayPause || media.canNext) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            if (media.canPrevious) SkipButton(forward = false, stringResource(R.string.island_previous), palette.faint, act { it.previous })
            if (media.canPlayPause) RoundButton(if (media.playing) ChatyIconId.pause else ChatyIconId.playArrow,
                stringResource(if (media.playing) R.string.island_pause else R.string.island_play), palette.accent, act { it.playPause }, 56.dp)
            if (media.canNext) SkipButton(forward = true, stringResource(R.string.island_next), palette.faint, act { it.next })
        }
    }
}

@Composable
private fun mediaPosition(media: IslandMode.Media): State<Long> {
    val visible = rememberIslandHostResumed()
    return produceState(media.positionMs, media, visible) {
        do {
            val since = if (media.playing && media.updatedAt > 0L) SystemClock.elapsedRealtime() - media.updatedAt else 0L
            value = (media.positionMs + (since * media.speed).toLong()).coerceIn(0L, media.durationMs)
            delay(500)
        } while (visible && media.playing)
    }
}

@Composable
private fun SeekTrack(position: Long, media: IslandMode.Media, palette: IslandPalette, seek: (Long) -> Unit) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val send by rememberUpdatedState(seek)
    val total = media.durationMs
    val fraction = dragged ?: (position.toFloat() / total)
    val label = "${timeLabel(position / 1000)} / ${timeLabel(total / 1000)}"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Line(timeLabel((fraction * total).toLong() / 1000), palette.muted, 12.sp)
        Box(
            Modifier.weight(1f).height(if (media.canSeek) 40.dp else 16.dp).padding(horizontal = 10.dp)
                .then(if (!media.canSeek) Modifier else Modifier
                    .semantics {
                        stateDescription = label
                        setProgress { target -> send((target.coerceIn(0f, 1f) * total).toLong()); true }
                    }
                    .pointerInput(total) { detectTapGestures { send((it.x / size.width * total).toLong().coerceIn(0L, total)) } }
                    .pointerInput(total) {
                        detectHorizontalDragGestures(
                            onDragCancel = { dragged = null },
                            onDragEnd = { dragged?.let { send((it * total).toLong()) }; dragged = null },
                        ) { change, _ ->
                            dragged = (change.position.x / size.width).coerceIn(0f, 1f)
                            change.consume()
                        }
                    }),
            contentAlignment = Alignment.Center,
        ) { Track(fraction, palette.accent, palette) }
        Line(timeLabel(total / 1000), palette.muted, 12.sp)
    }
}

@Composable
private fun ReplyEditor(palette: IslandPalette, handlers: IslandHandlers) {
    var draft by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    fun submit() { if (draft.isNotBlank()) failed = !handlers.sendReply(draft) }
    LaunchedEffect(Unit) {
        // The window takes the keyboard only after it has been told that it may.
        delay(80)
        runCatching { focus.requestFocus() }
    }
    val hint = stringResource(R.string.isl_reply_hint)
    // A slim message box with a send icon inside it (owner, 2026-12-25); no big Cancel and Send buttons.
    Row(verticalAlignment = Alignment.CenterVertically) {
    BasicTextField(
        value = draft, onValueChange = { draft = it; failed = false; handlers.touched() },
        modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = hint },
        textStyle = TextStyle(color = palette.text, fontSize = 15.sp), cursorBrush = SolidColor(palette.accent), maxLines = 4,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { submit() }),
        decorationBox = { input ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.faint).heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (draft.isEmpty()) Line(hint, palette.muted, 15.sp, weight = FontWeight.W500)
                input()
            }
        },
    )
    Spacer(Modifier.width(8.dp))
    val canSend = draft.isNotBlank()
    Box(Modifier.size(44.dp).clip(CircleShape).background(if (canSend) palette.accent else palette.faint)
        .clickable(enabled = canSend, role = androidx.compose.ui.semantics.Role.Button) { submit() }
        .semantics { contentDescription = "Send reply" }, contentAlignment = Alignment.Center) {
        ChatyIcon(ChatyIconId.send, size = 20.dp, color = if (canSend) palette.ink else palette.muted)
    }
    }
    if (failed) Line(stringResource(R.string.isl_reply_failed), palette.negative, 13.sp, lines = 2)
}


// ---- the music player ---------------------------------------------------------------------------------

/**
 * The open music player: the cover fills the card behind a dark veil, the playing app's icon sits top left
 * and the sound output top right when it is not the phone's speaker. Title and artist on the left, a large
 * play or pause on the right, and a row of previous, a wave seek line and next at the bottom. A sideways
 * swipe on the card changes the track.
 */
@Composable
private fun MusicCard(media: IslandMode.Media, palette: IslandPalette, handlers: IslandHandlers, key: String, top: Float, bottom: Float) {
    fun act(pick: (IslandActions) -> (() -> Unit)?): () -> Unit = { handlers.touched(); pick(handlers.actions(key))?.invoke() }
    val art = media.art?.takeUnless { it.isRecycled }
    val lightArt = remember(art) { art?.let { artIsLight(it) } }
    val ink = when (lightArt) { true -> Color(0xFF111111); false -> Color.White; null -> palette.text }
    val inkSoft = when (lightArt) { true -> Color(0xFF111111).copy(alpha = .78f); false -> Color.White.copy(alpha = .86f); null -> palette.muted }
    val halo = when (lightArt) { true -> Color.White; false -> Color.Black; null -> Color.Transparent }
    Box(Modifier.fillMaxWidth()) {
        if (art != null) {
            // Owner, 2026-12-25: the cover shows clearly with no dark veil. Text takes black or white from how bright the
            // cover is where the text sits, with a thin opposite outline, so it reads on any picture.
            // Previous: a black gradient veil (45 to 78 per cent) over the whole cover.
            Image(remember(art) { art.asImageBitmap() }, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(lerp(palette.ink, palette.accent, .35f), palette.ink))))
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = top.dp + 4.dp, bottom = bottom.dp + 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val source = media.appPackage?.let { rememberSourceApp(it) }
                if (source != null) Image(source.first, source.second, Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
                else ChatyIcon(ChatyIconId.musicNote, size = 20.dp, color = palette.text)
                Spacer(Modifier.weight(1f))
                rememberAudioOutput()?.let { output ->
                    Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = .86f)).padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        ChatyIcon(output.second, size = 16.dp, color = Color.Black)
                        Spacer(Modifier.width(6.dp))
                        Line(output.first, Color.Black, 13.sp, Modifier.widthIn(max = 120.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    OutlinedLine(media.title, ink, halo, 17.sp, FontWeight.W700)
                    if (media.artist.isNotBlank()) OutlinedLine(media.artist, inkSoft, halo, 14.sp, FontWeight.W500)
                }
                if (media.canPlayPause) {
                    Spacer(Modifier.width(12.dp))
                    Box(
                        Modifier.size(56.dp).springInteractiveScale(.94f, enableHaptic = false).clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = .9f)).clickable(role = Role.Button, onClick = act { it.playPause })
                            .semantics { contentDescription = if (media.playing) "Pause" else "Play" },
                        contentAlignment = Alignment.Center,
                    ) { ChatyIcon(if (media.playing) ChatyIconId.pause else ChatyIconId.playArrow, size = 26.dp, color = Color.Black) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (media.canPrevious) SkipButton(forward = false, stringResource(R.string.island_previous), Color.Transparent, act { it.previous })
                Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    if (media.durationMs > 0) {
                        val position by mediaPosition(media)
                        WaveSeek(position, media, palette) { ms -> handlers.touched(); handlers.actions(key).seek?.invoke(ms) }
                    }
                }
                if (media.canNext) SkipButton(forward = true, stringResource(R.string.island_next), Color.Transparent, act { it.next })
            }
        }
    }
}

/** Text with a thin outline in [halo], so it reads on any picture. */
@Composable
private fun OutlinedLine(text: String, color: Color, halo: Color, size: TextUnit, weight: FontWeight) {
    Box {
        if (halo.alpha > 0f) Text(text, color = halo.copy(alpha = .55f), fontSize = size, lineHeight = size * 1.32f, fontWeight = weight, maxLines = 1,
            overflow = TextOverflow.Ellipsis, style = androidx.compose.ui.text.TextStyle(drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f,
                join = androidx.compose.ui.graphics.StrokeJoin.Round)))
        Text(text, color = color, fontSize = size, lineHeight = size * 1.32f, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(halo.copy(alpha = .35f), blurRadius = 6f)))
    }
}

/** Whether the lower left of a cover, where the title sits, is bright. */
private fun artIsLight(art: android.graphics.Bitmap): Boolean = runCatching {
    val small = android.graphics.Bitmap.createScaledBitmap(art, 12, 12, true)
    var sum = 0.0; var n = 0
    for (y in 4 until 12) for (x in 0 until 8) {
        val c = small.getPixel(x, y)
        sum += 0.2126 * android.graphics.Color.red(c) + 0.7152 * android.graphics.Color.green(c) + 0.0722 * android.graphics.Color.blue(c); n++
    }
    if (small !== art) small.recycle()
    sum / n > 150.0
}.getOrDefault(false)

/** The seek line: the part already played moves as a gentle wave while the song plays, the rest lies flat. */
@Composable
private fun WaveSeek(position: Long, media: IslandMode.Media, palette: IslandPalette, seek: (Long) -> Unit) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val send by rememberUpdatedState(seek)
    val total = media.durationMs
    val fraction = (dragged ?: (position.toFloat() / total)).coerceIn(0f, 1f)
    val moving = media.playing && !palette.still && !rememberChatyReduceMotion() && rememberIslandHostResumed()
    val phase: State<Float>? = if (!moving) null else rememberInfiniteTransition(label = "islandWave")
        .animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(1400, easing = androidx.compose.animation.core.LinearEasing)), label = "islandWavePhase")
    Box(
        Modifier.fillMaxWidth().height(36.dp)
            .then(if (!media.canSeek) Modifier else Modifier
                .semantics {
                    stateDescription = "${timeLabel(position / 1000)} / ${timeLabel(total / 1000)}"
                    setProgress { target -> send((target.coerceIn(0f, 1f) * total).toLong()); true }
                }
                .pointerInput(total) { detectTapGestures { send((it.x / size.width * total).toLong().coerceIn(0L, total)) } }
                .pointerInput(total) {
                    detectHorizontalDragGestures(
                        onDragCancel = { dragged = null },
                        onDragEnd = { dragged?.let { send((it * total).toLong()) }; dragged = null },
                    ) { change, _ -> dragged = (change.position.x / size.width).coerceIn(0f, 1f); change.consume() }
                })
            .drawBehind {
                val mid = size.height / 2f
                val stroke = 2.6.dp.toPx()
                val split = size.width * fraction
                drawLine(palette.text.copy(alpha = .32f), Offset(split, mid), Offset(size.width, mid), stroke, androidx.compose.ui.graphics.StrokeCap.Round)
                val wave = androidx.compose.ui.graphics.Path()
                val amp = if (media.playing) 3.2.dp.toPx() else 0f
                val length = 16.dp.toPx()
                val p = phase?.value ?: 0f
                var x = 0f
                wave.moveTo(0f, mid)
                while (x <= split) {
                    wave.lineTo(x, mid + amp * kotlin.math.sin(x / length * 2f * Math.PI.toFloat() - p))
                    x += 2f
                }
                drawPath(wave, palette.text, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawRoundRect(palette.text, Offset(split - 2.dp.toPx(), mid - 9.dp.toPx()), Size(4.dp.toPx(), 18.dp.toPx()), CornerRadius(2.dp.toPx()))
            },
    )
}

/** Where the sound goes when it is not the phone's own speaker, with an icon for its kind. Kept current as devices come and go. */
@Composable
private fun rememberAudioOutput(): Pair<String, ChatyIconId>? {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(android.media.AudioManager::class.java) }
    fun read(): Pair<String, ChatyIconId>? = runCatching {
        audio?.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).orEmpty().firstNotNullOfOrNull { device ->
            val name = device.productName?.toString()?.takeIf { it.isNotBlank() }
            when (device.type) {
                android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
                android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER -> (name ?: "Bluetooth") to ChatyIconId.headphones
                android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
                android.media.AudioDeviceInfo.TYPE_USB_HEADSET -> (name ?: "Headphones") to ChatyIconId.headphones
                else -> null
            }
        }
    }.getOrNull()
    var output by remember { mutableStateOf(read()) }
    DisposableEffect(audio) {
        val callback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>?) { output = read() }
            override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>?) { output = read() }
        }
        runCatching { audio?.registerAudioDeviceCallback(callback, android.os.Handler(android.os.Looper.getMainLooper())) }
        onDispose { runCatching { audio?.unregisterAudioDeviceCallback(callback) } }
    }
    return output
}

/** A small clock face drawn for the island itself: the hands show the real time. */
@Composable
private fun ClockFace(size: Dp, tint: Color, palette: IslandPalette) {
    val now by wallClock()
    Box(Modifier.size(size).then(if (size >= 36.dp) Modifier.clip(CircleShape).background(lerp(palette.ink, tint, .22f)) else Modifier)
        .drawBehind {
            val c = this.size.center
            val r = this.size.minDimension / 2f * (if (size >= 36.dp) .62f else .9f)
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
            val minutes = cal.get(java.util.Calendar.MINUTE) + cal.get(java.util.Calendar.SECOND) / 60f
            val hours = cal.get(java.util.Calendar.HOUR) + minutes / 60f
            drawCircle(tint, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(r * .16f))
            for (i in 0 until 12 step 3) {
                val a = Math.toRadians(i * 30.0 - 90.0)
                drawCircle(tint.copy(alpha = .7f), r * .07f, Offset(c.x + (r * .74f * kotlin.math.cos(a)).toFloat(), c.y + (r * .74f * kotlin.math.sin(a)).toFloat()))
            }
            fun hand(turns: Float, length: Float, width: Float) {
                val a = Math.toRadians(turns * 360.0 - 90.0)
                drawLine(palette.text, c, Offset(c.x + (length * kotlin.math.cos(a)).toFloat(), c.y + (length * kotlin.math.sin(a)).toFloat()),
                    width, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            hand(hours / 12f, r * .5f, r * .17f)
            hand(minutes / 60f, r * .72f, r * .12f)
            drawCircle(tint, r * .12f, c)
        })
}


/** One-time codes (4 to 8 digits next to words like code, OTP or verification) show as dots in the island. */
internal fun maskIslandCodes(text: String): String {
    if (!Regex("(?i)\\b(otp|code|verification|verify|passcode|pin|one[- ]time)\\b").containsMatchIn(text)) return text
    return Regex("(?<![0-9])[0-9]{4,8}(?![0-9])").replace(text) { "•".repeat(it.value.length) }
}

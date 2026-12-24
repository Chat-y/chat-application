package com.example.chat.island.engine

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
internal class IslandPalette(val accent: Color, val positive: Color, val negative: Color) {
    val ink = Color.Black
    val text = Color.White
    val muted = text.copy(alpha = .68f)
    val faint = text.copy(alpha = .16f)
}

@Composable
internal fun rememberIslandPalette(accent: Color?): IslandPalette {
    val colors = LocalAppColors.current
    return remember(colors, accent) {
        IslandPalette(readable(accent ?: colors.accent), readable(colors.success), readable(colors.error))
    }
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
    is IslandMode.Notification -> content.text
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
private fun SoundBars(playing: Boolean, color: Color) {
    val moving = playing && !rememberChatyReduceMotion() && rememberIslandHostResumed()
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
        }
        androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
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
            is IslandMode.Media -> SoundBars(content.playing, palette.accent)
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
                Line(remember(now) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)) }, palette.text, 13.sp)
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
    Column(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 16.dp, top = maxOf(padding, clear + 2f).dp, bottom = padding.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(content, if (content is IslandMode.Media && !banner) 52.dp else 40.dp, palette)
            Spacer(Modifier.width(12.dp))
            Heading(content, banner, palette, Modifier.weight(1f))
            when (content) {
                is IslandMode.Media -> { Spacer(Modifier.width(10.dp)); SoundBars(content.playing, palette.accent) }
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
            if (!content.brief && content.text.isNotBlank()) Line(content.text, palette.text, 15.sp, weight = FontWeight.W500, lines = 6)
            when {
                replying -> ReplyEditor(palette, handlers)
                content.canReply || content.canMarkRead -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (content.canMarkRead) PillButton(stringResource(R.string.island_mark_read), palette.faint) { handlers.markRead(activity.key) }
                    if (content.canReply) PillButton(stringResource(R.string.island_reply), palette.accent) { handlers.startReply() }
                }
            }
            if (!replying) stack.take(STACK_ROWS).forEach { older ->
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
        is IslandMode.Call -> if (content.incoming) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (content.canDecline) PillButton(stringResource(R.string.island_decline), palette.negative, act { it.decline })
            if (content.canAnswer) PillButton(stringResource(R.string.island_answer), palette.positive, act { it.answer })
        } else if (content.canDecline || content.canMute || content.canSpeaker) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
                if (content.canSpeaker) RoundButton(ChatyIconId.speaker, stringResource(R.string.isl_speaker),
                    if (content.speaker) palette.text else palette.faint, act { it.speaker })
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
            if (media.canPrevious) RoundButton(ChatyIconId.back, stringResource(R.string.island_previous), palette.faint, act { it.previous })
            if (media.canPlayPause) RoundButton(if (media.playing) ChatyIconId.pause else ChatyIconId.playArrow,
                stringResource(if (media.playing) R.string.island_pause else R.string.island_play), palette.accent, act { it.playPause }, 56.dp)
            if (media.canNext) RoundButton(ChatyIconId.arrowRight, stringResource(R.string.island_next), palette.faint, act { it.next })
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
    BasicTextField(
        value = draft, onValueChange = { draft = it; failed = false; handlers.touched() },
        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = hint },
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
    if (failed) Line(stringResource(R.string.isl_reply_failed), palette.negative, 13.sp, lines = 2)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(stringResource(R.string.island_cancel), palette.faint) { handlers.cancelReply() }
        PillButton(stringResource(R.string.island_send), palette.accent) { submit() }
    }
}

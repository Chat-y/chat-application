package com.example.chat.island.engine

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.island.core.IslandSettings
import com.example.chat.ui.kit.rememberChatyReduceMotion
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private val FACE_NAMES = listOf("Chronometer", "Digital", "Split glass", "Horizon")

/**
 * The opened idle clock (owner, 2026-12-25): a watch face instead of a plain time line. Tap the face, or swipe it,
 * to move to the next face; the choice is remembered. The seconds move only while the card is open.
 */
@Composable
internal fun IslandWatchCard(palette: IslandPalette, top: Float, bottom: Float) {
    val face by IslandSettings.watchFace.collectAsState()
    val still = rememberChatyReduceMotion() || palette.still
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(still) {
        while (true) {
            now.longValue = System.currentTimeMillis()
            delay(if (still) 30_000L else 1000L - now.longValue % 1000L)
        }
    }
    fun next(step: Int) {
        IslandSettings.watchFace.value = Math.floorMod(face + step, FACE_NAMES.size); IslandSettings.save()
    }
    val cal = Calendar.getInstance().apply { timeInMillis = now.longValue }
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = top.dp, bottom = bottom.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        var dragged = 0f
        val festival = rememberIslandFestival()
        if (festival != null) Text("${festival.emoji}  ${festival.greeting}", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.W600)
        Box(
            Modifier.fillMaxWidth().height(132.dp)
                .pointerInput(face) {
                    detectHorizontalDragGestures(onDragStart = { dragged = 0f }, onDragEnd = {
                        if (dragged < -60f) next(1) else if (dragged > 60f) next(-1)
                    }) { change, amount -> change.consume(); dragged += amount }
                }
                .clickable(role = Role.Button, onClickLabel = "Next watch face") { next(1) }
                .semantics { contentDescription = "${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now.longValue))}, ${FACE_NAMES[face.coerceIn(0, 3)]} face" },
            contentAlignment = Alignment.Center,
        ) {
            if (festival != null) com.example.chat.ui.kit.ChatyFestivalScene(festival, Modifier.matchParentSize(), intensity = 0.8f)
            AnimatedContent(targetState = face.coerceIn(0, 3), label = "watchFace",
                transitionSpec = { (fadeIn(tween(220)) + scaleIn(spring(0.72f, 380f), initialScale = .86f)) togetherWith (fadeOut(tween(140)) + scaleOut(targetScale = 1.08f)) }) { f ->
                when (f) {
                    0 -> ChronometerFace(cal, palette, still)
                    1 -> DigitalFace(now.longValue, cal, palette)
                    2 -> SplitGlassFace(cal, palette, still)
                    else -> HorizonFace(now.longValue, cal, palette, still)
                }
            }
        }
        // Which face, as small dots.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FACE_NAMES.indices.forEach { i ->
                Box(Modifier.size(width = if (i == face) 16.dp else 6.dp, height = 6.dp).clip(CircleShape)
                    .background(if (i == face) palette.accent else palette.faint))
            }
        }
    }
}

@Composable
private fun AnalogFace(cal: Calendar, palette: IslandPalette, still: Boolean) {
    val seconds = cal.get(Calendar.SECOND).toFloat()
    val minutes = cal.get(Calendar.MINUTE) + seconds / 60f
    val hours = cal.get(Calendar.HOUR) + minutes / 60f
    Canvas(Modifier.size(128.dp)) {
        val c = center; val r = size.minDimension / 2f
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .10f), Color.White.copy(alpha = .02f)), c, r), r, c)
        drawCircle(Color.White.copy(alpha = .22f), r - 1.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0 - 90.0)
            val major = i % 5 == 0
            val inner = r * (if (major) .80f else .88f)
            drawLine(if (major) palette.text else palette.text.copy(alpha = .35f),
                Offset(c.x + inner * cos(a).toFloat(), c.y + inner * sin(a).toFloat()),
                Offset(c.x + r * .93f * cos(a).toFloat(), c.y + r * .93f * sin(a).toFloat()),
                if (major) 2.4.dp.toPx() else 1.dp.toPx(), StrokeCap.Round)
        }
        fun hand(turns: Float, length: Float, width: Float, color: Color) {
            val a = Math.toRadians(turns * 360.0 - 90.0)
            drawLine(color, c, Offset(c.x + length * cos(a).toFloat(), c.y + length * sin(a).toFloat()), width, StrokeCap.Round)
        }
        hand(hours / 12f, r * .48f, 5.dp.toPx(), palette.text)
        hand(minutes / 60f, r * .70f, 3.5.dp.toPx(), palette.text)
        if (!still) hand(seconds / 60f, r * .80f, 1.5.dp.toPx(), palette.accent)
        drawCircle(palette.accent, 4.dp.toPx(), c)
        drawCircle(palette.ink, 1.6.dp.toPx(), c)
    }
}

@Composable
private fun DigitalFace(now: Long, cal: Calendar, palette: IslandPalette) {
    val is24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
    val h = if (is24) cal.get(Calendar.HOUR_OF_DAY) else (cal.get(Calendar.HOUR).takeIf { it != 0 } ?: 12)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("%d:%02d".format(h, cal.get(Calendar.MINUTE)), color = palette.text, fontSize = 58.sp, fontWeight = FontWeight.W800, letterSpacing = (-2).sp)
            Spacer(Modifier.width(6.dp))
            Column(Modifier.padding(bottom = 12.dp)) {
                Text("%02d".format(cal.get(Calendar.SECOND)), color = palette.accent, fontSize = 18.sp, fontWeight = FontWeight.W700, fontFamily = FontFamily.Monospace)
                if (!is24) Text(if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.W700)
            }
        }
        Text(DateFormat.getDateInstance(DateFormat.FULL).format(Date(now)), color = palette.muted, fontSize = 13.sp, fontWeight = FontWeight.W500)
    }
}

@Composable
private fun OrbitFace(now: Long, cal: Calendar, palette: IslandPalette) {
    val seconds = cal.get(Calendar.SECOND) / 60f
    val minutes = (cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f) / 60f
    Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(128.dp)) {
            val w = 7.dp.toPx(); val inset = w / 2f
            drawArc(palette.faint, 0f, 360f, false, Offset(inset, inset), Size(size.width - w, size.height - w), style = Stroke(w))
            drawArc(Brush.sweepGradient(listOf(palette.accent.copy(alpha = .4f), palette.accent)), -90f, 360f * minutes, false,
                Offset(inset, inset), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
            val r = size.minDimension / 2f - w * 2.2f
            val a = Math.toRadians(seconds * 360.0 - 90.0)
            drawCircle(palette.positive, 3.5.dp.toPx(), Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)), color = palette.text, fontSize = 24.sp, fontWeight = FontWeight.W800)
            Text(java.text.SimpleDateFormat("EEE d", java.util.Locale.getDefault()).format(Date(now)), color = palette.muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CalendarFace(cal: Calendar, palette: IslandPalette) {
    val loc = java.util.Locale.getDefault()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.width(92.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .08f)),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().background(palette.negative).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                Text(cal.getDisplayName(Calendar.MONTH, Calendar.SHORT, loc)?.uppercase() ?: "", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.W800)
            }
            Text("${cal.get(Calendar.DAY_OF_MONTH)}", color = palette.text, fontSize = 44.sp, fontWeight = FontWeight.W800, modifier = Modifier.padding(vertical = 2.dp))
        }
        Column {
            Text(cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, loc) ?: "", color = palette.text, fontSize = 20.sp, fontWeight = FontWeight.W700)
            Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(cal.time), color = palette.accent, fontSize = 30.sp, fontWeight = FontWeight.W800)
            Text("Week ${cal.get(Calendar.WEEK_OF_YEAR)}", color = palette.muted, fontSize = 12.sp)
        }
    }
}

/** Today's festival for the island, when festival decorations are on. */
@Composable
internal fun rememberIslandFestival(): com.example.chat.ui.kit.ChatyFestivals.Festival? {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember { if (com.example.chat.ui.kit.festivalDecorationsOn(context)) com.example.chat.ui.kit.ChatyFestivals.on() else null }
}

/** The picked watch face, small, for the closed island's left end. */
@Composable
internal fun IslandMiniFace(size: androidx.compose.ui.unit.Dp, palette: IslandPalette) {
    val face by IslandSettings.watchFace.collectAsState()
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now.longValue = System.currentTimeMillis(); delay(60_000L - now.longValue % 60_000L) } }
    val cal = Calendar.getInstance().apply { timeInMillis = now.longValue }
    val minutes = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
    val hours = cal.get(Calendar.HOUR) + minutes / 60f
    when (face) {
        // The left end shows today's date, so the closed island tells the day as well as the time (owner, 2026-12-25).
        1 -> Box(Modifier.size(size).clip(RoundedCornerShape(size * .3f)).background(palette.accent.copy(alpha = .22f)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (size >= 22.dp) Text(cal.getDisplayName(Calendar.MONTH, Calendar.SHORT, java.util.Locale.getDefault())?.uppercase() ?: "",
                    color = palette.accent, fontSize = (size.value * .2f).sp, fontWeight = FontWeight.W800, lineHeight = (size.value * .22f).sp)
                Text("${cal.get(Calendar.DAY_OF_MONTH)}", color = palette.accent, fontSize = (size.value * (if (size >= 22.dp) .38f else .44f)).sp,
                    fontWeight = FontWeight.W800, lineHeight = (size.value * .42f).sp)
            }
        }
        2 -> Row(Modifier.size(size), horizontalArrangement = Arrangement.spacedBy(size * .06f), verticalAlignment = Alignment.CenterVertically) {
            val tile = Modifier.weight(1f).height(size * .78f).clip(RoundedCornerShape(size * .16f)).background(Color.White.copy(alpha = .14f))
            Box(tile, contentAlignment = Alignment.Center) { Text("%02d".format(cal.get(Calendar.HOUR_OF_DAY)), color = palette.text, fontSize = (size.value * .3f).sp, fontWeight = FontWeight.W800) }
            Box(tile, contentAlignment = Alignment.Center) { Text("%02d".format(cal.get(Calendar.MINUTE)), color = palette.accent, fontSize = (size.value * .3f).sp, fontWeight = FontWeight.W800) }
        }
        3 -> Canvas(Modifier.size(size).clip(CircleShape)) {
            val sky = horizonSky(cal)
            drawRect(Brush.verticalGradient(sky.first))
            val sunArc = horizonSunPosition(cal)
            drawCircle(sky.second, this.size.minDimension * .16f, Offset(this.size.width * sunArc.first, this.size.height * (0.78f - 0.5f * sunArc.second)))
            drawRect(Color.Black.copy(alpha = .35f), Offset(0f, this.size.height * .72f), Size(this.size.width, this.size.height * .28f))
        }
        else -> Canvas(Modifier.size(size)) {
            val c = center; val r = this.size.minDimension / 2f * .9f
            drawCircle(palette.text.copy(alpha = .9f), r, c, style = Stroke(r * .16f))
            fun hand(t: Float, l: Float, w: Float) { val a = Math.toRadians(t * 360.0 - 90.0); drawLine(palette.text, c, Offset(c.x + l * cos(a).toFloat(), c.y + l * sin(a).toFloat()), w, StrokeCap.Round) }
            hand(hours / 12f, r * .5f, r * .18f); hand(minutes / 60f, r * .72f, r * .13f)
            drawCircle(palette.accent, r * .14f, c)
        }
    }
}


/** Face 1, redesigned: a precision chronometer. Hairline minute track, numerals at 12, 3, 6 and 9, slim baton hands
 *  with a lit tip, a date window at three, and a seconds hand that sweeps smoothly with a counterweight. */
@Composable
private fun ChronometerFace(cal: Calendar, palette: IslandPalette, still: Boolean) {
    // A smooth sweep: read the clock every frame while the face is showing.
    val ms = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        while (true) { androidx.compose.runtime.withFrameMillis { ms.longValue = System.currentTimeMillis() } }
    }
    val c2 = Calendar.getInstance().apply { timeInMillis = if (still) cal.timeInMillis else ms.longValue }
    val secs = c2.get(Calendar.SECOND) + c2.get(Calendar.MILLISECOND) / 1000f
    val minutes = c2.get(Calendar.MINUTE) + secs / 60f
    val hours = c2.get(Calendar.HOUR) + minutes / 60f
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val day = "${c2.get(Calendar.DAY_OF_MONTH)}"
    Canvas(Modifier.size(132.dp)) {
        val c = center; val r = size.minDimension / 2f
        // Dial: deep centre, faint rim light.
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1C1F25), Color(0xFF0C0D10)), c, r), r, c)
        drawCircle(Brush.sweepGradient(listOf(Color.White.copy(alpha = .28f), Color.White.copy(alpha = .04f), Color.White.copy(alpha = .18f), Color.White.copy(alpha = .04f), Color.White.copy(alpha = .28f)), c),
            r - .6.dp.toPx(), c, style = Stroke(1.2.dp.toPx()))
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0 - 90.0)
            val major = i % 5 == 0
            val outer = r * .94f; val inner = if (major) r * .84f else r * .90f
            drawLine(if (major) palette.text.copy(alpha = .9f) else palette.text.copy(alpha = .28f),
                Offset(c.x + inner * cos(a).toFloat(), c.y + inner * sin(a).toFloat()),
                Offset(c.x + outer * cos(a).toFloat(), c.y + outer * sin(a).toFloat()),
                if (major) 1.6.dp.toPx() else .7.dp.toPx(), StrokeCap.Round)
        }
        listOf(12 to -90.0, 3 to 0.0, 6 to 90.0, 9 to 180.0).forEach { (n, deg) ->
            if (n == 3) return@forEach // the date window sits at three
            val lay = measurer.measure(n.toString(), androidx.compose.ui.text.TextStyle(color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.W300))
            val rr = r * .68f; val a = Math.toRadians(deg)
            drawText(lay, topLeft = Offset(c.x + rr * cos(a).toFloat() - lay.size.width / 2f, c.y + rr * sin(a).toFloat() - lay.size.height / 2f))
        }
        // Date window at three.
        val dw = 20.dp.toPx(); val dh = 15.dp.toPx(); val dx = c.x + r * .58f - dw / 2f; val dy = c.y - dh / 2f
        drawRoundRect(Color.White.copy(alpha = .10f), Offset(dx, dy), Size(dw, dh), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        val dl = measurer.measure(day, androidx.compose.ui.text.TextStyle(color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.W700))
        drawText(dl, topLeft = Offset(dx + (dw - dl.size.width) / 2f, dy + (dh - dl.size.height) / 2f))
        fun baton(turns: Float, length: Float, width: Float) {
            val a = Math.toRadians(turns * 360.0 - 90.0)
            val tip = Offset(c.x + length * cos(a).toFloat(), c.y + length * sin(a).toFloat())
            drawLine(palette.text, c, tip, width, StrokeCap.Round)
            val lit = Offset(c.x + length * .78f * cos(a).toFloat(), c.y + length * .78f * sin(a).toFloat())
            drawLine(palette.accent.copy(alpha = .9f), lit, tip, width * .45f, StrokeCap.Round)
        }
        baton(hours / 12f, r * .48f, 3.6.dp.toPx())
        baton(minutes / 60f, r * .72f, 2.4.dp.toPx())
        if (!still) {
            val a = Math.toRadians(secs / 60.0 * 360.0 - 90.0)
            val tip = Offset(c.x + r * .86f * cos(a).toFloat(), c.y + r * .86f * sin(a).toFloat())
            val tail = Offset(c.x - r * .2f * cos(a).toFloat(), c.y - r * .2f * sin(a).toFloat())
            drawLine(palette.accent, tail, tip, 1.dp.toPx(), StrokeCap.Round)
            drawCircle(palette.accent, 2.6.dp.toPx(), tail)
        }
        drawCircle(palette.text, 3.2.dp.toPx(), c)
        drawCircle(palette.accent, 1.4.dp.toPx(), c)
    }
}

/** Face 3, redesigned: two frosted glass tiles for hours and minutes that flip when they change, a breathing colon,
 *  and a thin seconds line under them. */
@Composable
private fun SplitGlassFace(cal: Calendar, palette: IslandPalette, still: Boolean) {
    val is24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
    val h = if (is24) cal.get(Calendar.HOUR_OF_DAY) else (cal.get(Calendar.HOUR).takeIf { it != 0 } ?: 12)
    val breath = if (still) null else androidx.compose.animation.core.rememberInfiniteTransition(label = "splitColon").animateFloat(
        .35f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1000), androidx.compose.animation.core.RepeatMode.Reverse), label = "splitColonA")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassTile("%02d".format(h), palette, palette.text)
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(2) { Box(Modifier.size(6.dp).clip(CircleShape).background(palette.accent.copy(alpha = breath?.value ?: 1f))) }
            }
            GlassTile("%02d".format(cal.get(Calendar.MINUTE)), palette, palette.accent)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.width(150.dp).height(3.dp).clip(CircleShape).background(palette.faint)) {
            Box(Modifier.fillMaxWidth(cal.get(Calendar.SECOND) / 60f).height(3.dp).clip(CircleShape).background(palette.accent))
        }
        Spacer(Modifier.height(6.dp))
        Text(java.text.SimpleDateFormat("EEEE, d MMM", java.util.Locale.getDefault()).format(cal.time) + if (!is24) "  ·  " + (if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM") else "",
            color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.W500)
    }
}

@Composable
private fun GlassTile(text: String, palette: IslandPalette, ink: Color) {
    Box(
        Modifier.size(width = 70.dp, height = 82.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.White.copy(alpha = .05f))))
            .androidxBorder(),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(targetState = text, label = "glassTile", transitionSpec = {
            (androidx.compose.animation.slideInVertically(spring(0.75f, 420f)) { -it / 2 } + fadeIn(tween(160))) togetherWith
                (androidx.compose.animation.slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(120)))
        }) { v -> Text(v, color = ink, fontSize = 44.sp, fontWeight = FontWeight.W700, letterSpacing = (-1).sp) }
        // A hairline across the middle, like the fold of a flip tile.
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.Black.copy(alpha = .35f)))
    }
}

private fun Modifier.androidxBorder(): Modifier = this.then(Modifier.border(0.8.dp, Color.White.copy(alpha = .16f), RoundedCornerShape(20.dp)))

/** Face 4, redesigned: an atmospheric horizon. The sky follows the time of day (dawn rose, clear day, amber dusk,
 *  starry night), the sun or moon travels along an arc, and the time sits over the horizon. */
@Composable
private fun HorizonFace(now: Long, cal: Calendar, palette: IslandPalette, still: Boolean) {
    val sky = horizonSky(cal)
    val sun = horizonSunPosition(cal)
    val night = sun.second < 0f
    Box(Modifier.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(24.dp)), contentAlignment = Alignment.BottomStart) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.verticalGradient(sky.first))
            if (night) for (i in 0 until 28) {
                val x = size.width * ((i * 0.618034f) % 1f); val y = size.height * .62f * ((i * 0.3819f) % 1f)
                drawCircle(Color.White.copy(alpha = .3f + .5f * ((i % 5) / 4f)), (.6f + (i % 3) * .5f) * density, Offset(x, y))
            }
            // The arc the sun (or moon) travels, and the body itself.
            val arcTop = size.height * .14f; val horizon = size.height * .72f
            drawArc(Color.White.copy(alpha = .14f), 180f, 180f, false, Offset(size.width * .08f, arcTop), Size(size.width * .84f, (horizon - arcTop) * 2f),
                style = Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f, 6f))))
            val bx = size.width * (.08f + .84f * sun.first)
            val by = horizon - (horizon - arcTop) * kotlin.math.abs(sun.second).coerceIn(0f, 1f)
            drawCircle(sky.second.copy(alpha = .25f), 18.dp.toPx(), Offset(bx, by))
            drawCircle(sky.second, 9.dp.toPx(), Offset(bx, by))
            if (night) drawCircle(sky.first.first(), 7.dp.toPx(), Offset(bx + 4.dp.toPx(), by - 2.dp.toPx()))
            // Ground with a soft hill line.
            val hill = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, horizon); cubicTo(size.width * .3f, horizon - 10.dp.toPx(), size.width * .6f, horizon + 6.dp.toPx(), size.width, horizon - 4.dp.toPx())
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(hill, Color.Black.copy(alpha = .45f))
        }
        Column(Modifier.padding(start = 16.dp, bottom = 10.dp)) {
            Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.W800)
            Text(java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.getDefault()).format(Date(now)), color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
        }
    }
}

/** Sky colours (top to bottom) and the colour of the sun or moon for the hour. */
internal fun horizonSky(cal: Calendar): Pair<List<Color>, Color> {
    val h = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f
    return when {
        h < 5f || h >= 20.5f -> listOf(Color(0xFF050814), Color(0xFF101A3A), Color(0xFF1C2A55)) to Color(0xFFE8EEF8)
        h < 7.5f -> listOf(Color(0xFF2B2E62), Color(0xFFB86A8C), Color(0xFFF6B48A)) to Color(0xFFFFD9A0)
        h < 16.5f -> listOf(Color(0xFF2F7FD8), Color(0xFF6BB2F0), Color(0xFFBFE2FF)) to Color(0xFFFFF4C2)
        h < 19f -> listOf(Color(0xFF3B2F6B), Color(0xFFD9724A), Color(0xFFFFC36B)) to Color(0xFFFFB347)
        else -> listOf(Color(0xFF151A3C), Color(0xFF4A3270), Color(0xFF8A4F7D)) to Color(0xFFF3E5F5)
    }
}

/** Across (0..1) and height (-1..1, below zero at night) of the sun, from 6:00 to 18:00; the moon at night. */
internal fun horizonSunPosition(cal: Calendar): Pair<Float, Float> {
    val h = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f
    return if (h in 6f..18f) {
        val f = (h - 6f) / 12f; f to kotlin.math.sin(f * Math.PI).toFloat()
    } else {
        val f = (((h - 18f) + 24f) % 24f) / 12f; f.coerceIn(0f, 1f) to -kotlin.math.sin(f.coerceIn(0f, 1f) * Math.PI).toFloat()
    }
}


/** A live, small copy of each watch face for the picker in island settings (owner, 2026-12-25). */
@Composable
internal fun IslandWatchFacePreviews(selected: Int, onPick: (Int) -> Unit) {
    val palette = rememberIslandPalette(null)
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now.longValue = System.currentTimeMillis(); delay(1000L - now.longValue % 1000L) } }
    val cal = Calendar.getInstance().apply { timeInMillis = now.longValue }
    Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FACE_NAMES.forEachIndexed { i, name ->
            val on = i == selected
            val lift by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, spring(0.65f, 420f), label = "facePick")
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(132.dp)
                .graphicsLayer { scaleX = 0.96f + 0.04f * lift; scaleY = 0.96f + 0.04f * lift }
                .clip(RoundedCornerShape(22.dp)).clickable(role = Role.RadioButton, onClickLabel = "Use $name") { onPick(i) }
                .semantics { contentDescription = "$name watch face" + if (on) ", selected" else "" }) {
                Box(Modifier.size(132.dp, 104.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black)
                    .border(if (on) 2.dp else 0.8.dp, if (on) palette.accent else Color.White.copy(alpha = .12f), RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center) {
                    // Each face is drawn at its real size, then scaled down, so the preview is the face itself.
                    Box(Modifier.requiredSize(width = 260.dp, height = 150.dp).graphicsLayer { scaleX = .5f; scaleY = .5f }, contentAlignment = Alignment.Center) {
                        when (i) {
                            0 -> ChronometerFace(cal, palette, true)
                            1 -> DigitalFace(now.longValue, cal, palette)
                            2 -> SplitGlassFace(cal, palette, true)
                            else -> HorizonFace(now.longValue, cal, palette, true)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(name, color = if (on) palette.accent else com.example.chat.ui.theme.LocalAppColors.current.foreground,
                    fontSize = 13.sp, fontWeight = if (on) FontWeight.W700 else FontWeight.W500)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

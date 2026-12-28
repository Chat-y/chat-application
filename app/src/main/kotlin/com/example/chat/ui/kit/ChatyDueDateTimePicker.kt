package com.example.chat.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Chaty's own date and time picker for a task's due date: a round-day month grid with today ringed, then hour and
 * minute wheels (and AM or PM on a 12-hour phone). Nothing changes until Set is pressed.
 */
@Composable
fun ChatyDueDateTimePicker(initial: Instant?, onDismiss: () -> Unit, onConfirm: (Instant) -> Unit) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val start = initial?.atZone(zone) ?: java.time.ZonedDateTime.now(zone).plusHours(1).withMinute(0)
    var date by remember { mutableStateOf(start.toLocalDate().coerceAtLeast(today)) }
    var hour by remember { mutableStateOf(start.hour) }
    var minute by remember { mutableStateOf((start.minute / 5) * 5) }
    var month by remember { mutableStateOf(YearMonth.from(date)) }
    val first = YearMonth.from(today)
    val last = YearMonth.from(today.plusDays(3650))
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val colors = LocalAppColors.current
    val chosen = date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant()
    val inPast = chosen.isBefore(Instant.now())

    ChatyConfirmationDialog(
        onDismissRequest = onDismiss,
        accessibilityLabel = "Due date and time",
        title = { Text("Due date and time") },
        dismissButton = { ChatyChoiceTile("Cancel", onDismiss) },
        confirmButton = { ChatyChoiceTile("Set", { onConfirm(chosen) }, enabled = !inPast, prominent = true) },
        text = {
            Column {
                // Month header with round arrows.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RoundArrow("Previous month", month > first, mirrored = true) { month = month.minusMonths(1) }
                    Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f),
                        color = colors.foreground, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = TextAlign.Center)
                    RoundArrow("Next month", month < last, mirrored = false) { month = month.plusMonths(1) }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                        Text(it, Modifier.weight(1f), color = colors.foregroundSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Column(Modifier.selectableGroup()) {
                    ChatyTaskDateRules.cells(month).chunked(7).forEach { week ->
                        Row(Modifier.fillMaxWidth()) {
                            week.forEach { day ->
                                Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                                    if (day != null) DayCell(day, day == date, day == today,
                                        ChatyTaskDateRules.selectable(day, today)) { date = day }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.foreground.copy(alpha = 0.08f)))
                Spacer(Modifier.height(10.dp))
                // Time wheels.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    val hourValues = if (is24) (0..23).toList() else (1..12).toList()
                    val shownHour = if (is24) hour else ((hour + 11) % 12) + 1
                    Wheel("Hour", hourValues, shownHour, { "%02d".format(it) }) { picked ->
                        hour = if (is24) picked else (picked % 12) + if (hour >= 12) 12 else 0
                    }
                    Text(":", color = colors.foreground, fontSize = 26.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp))
                    Wheel("Minute", (0..55 step 5).toList(), minute, { "%02d".format(it) }) { minute = it }
                    if (!is24) {
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MeridiemChip("AM", hour < 12) { if (hour >= 12) hour -= 12 }
                            MeridiemChip("PM", hour >= 12) { if (hour < 12) hour += 12 }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (inPast) "Pick a time later than now."
                    else chosen.atZone(zone).format(DateTimeFormatter.ofPattern(if (is24) "EEE d MMM, HH:mm" else "EEE d MMM, h:mm a")),
                    color = if (inPast) colors.error else colors.foregroundSecondary, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().semantics { },
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}

private fun LocalDate.coerceAtLeast(min: LocalDate): LocalDate = if (isBefore(min)) min else this

@Composable
private fun RoundArrow(label: String, enabled: Boolean, mirrored: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(colors.foreground.copy(alpha = 0.06f))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .alpha(if (enabled) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) {
        ChatyIcon(ChatyIconId.chevronRight, semanticLabel = null, color = colors.foreground,
            modifier = Modifier.size(18.dp).graphicsLayer { scaleX = if (mirrored) -1f else 1f })
    }
}

@Composable
private fun DayCell(day: LocalDate, selected: Boolean, today: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val fill by animateColorAsState(if (selected) colors.primary else Color.Transparent, label = "dueDayFill")
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(fill)
            .then(if (today && !selected) Modifier.border(1.5.dp, colors.primary.copy(alpha = 0.7f), CircleShape) else Modifier)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected; contentDescription = day.format(DateTimeFormatter.ofPattern("EEEE d MMMM")) },
        contentAlignment = Alignment.Center,
    ) {
        Text(day.dayOfMonth.toString(), fontSize = 14.sp,
            fontWeight = if (selected || today) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                selected -> colors.onPrimary
                !enabled -> colors.foreground.copy(alpha = 0.28f)
                else -> colors.foreground
            })
    }
}

@Composable
private fun MeridiemChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Box(
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primary.copy(alpha = 0.18f) else colors.foreground.copy(alpha = 0.06f))
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(label, color = if (selected) colors.primary else colors.foregroundSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
}

/** A snapping wheel of values; the middle row is the pick, rows above and below fade away. */
@Composable
private fun <T> Wheel(label: String, values: List<T>, current: T, text: (T) -> String, onPick: (T) -> Unit) {
    val colors = LocalAppColors.current
    val rowHeight = 40.dp
    val startIndex = values.indexOf(current).coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val centre by remember { derivedStateOf {
        val offsetRows = if (state.firstVisibleItemScrollOffset > 0) {
            val size = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
            if (state.firstVisibleItemScrollOffset > size / 2) 1 else 0
        } else 0
        (state.firstVisibleItemIndex + offsetRows).coerceIn(0, values.lastIndex)
    } }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress to centre }.collect { (moving, index) -> if (!moving) onPick(values[index]) }
    }
    LaunchedEffect(current) {
        val target = values.indexOf(current)
        if (target >= 0 && target != centre && !state.isScrollInProgress) state.scrollToItem(target)
    }
    Box(Modifier.width(72.dp).height(rowHeight * 3).semantics { contentDescription = "$label ${text(values[centre])}" },
        contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(rowHeight).clip(RoundedCornerShape(14.dp)).background(colors.primary.copy(alpha = 0.12f)))
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(vertical = rowHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(values.size) { i ->
                val distance = abs(i - centre)
                Box(Modifier.height(rowHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(text(values[i]), fontSize = if (distance == 0) 24.sp else 18.sp,
                        fontWeight = if (distance == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (distance == 0) colors.primary else colors.foreground.copy(alpha = if (distance == 1) 0.45f else 0.2f))
                }
            }
        }
    }
}

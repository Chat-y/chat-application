package com.example.chat.island.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.island.core.IslandSettings
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyChoiceTile
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.settings.ChatySliderTile
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

internal fun Modifier.heightInTouch(): Modifier = heightIn(min = 48.dp)

@Composable
internal fun IslandGroup(title: String?, note: String? = null, content: @Composable () -> Unit) {
    Column {
        if (title != null) ConnectedGroupHeading(title)
        ConnectedGroup(content = content)
        if (note != null) IslandNote(note)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
internal fun IslandNote(text: String) {
    Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), color = LocalAppColors.current.foregroundSecondary,
        fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
internal fun IslandSwitch(icon: ChatyIconId, title: String, subtitle: String?, checked: Boolean, onChanged: (Boolean) -> Unit) {
    GbSettingRow(title = title, subtitle = subtitle, iconContent = { RowIcon(icon) }, switchValue = checked, onSwitchChanged = onChanged)
}

/** A switch bound to one saved setting. */
@Composable
internal fun IslandSwitch(icon: ChatyIconId, title: String, subtitle: String?, setting: MutableStateFlow<Boolean>) {
    val checked by setting.collectAsState()
    IslandSwitch(icon, title, subtitle, checked) { setting.value = it; IslandSettings.save() }
}

@Composable
internal fun IslandLink(icon: ChatyIconId, title: String, subtitle: String?, onClick: () -> Unit) {
    GbSettingRow(title = title, subtitle = subtitle, iconContent = { RowIcon(icon) }, onTap = onClick, showChevron = true)
}

@Composable
private fun RowIcon(icon: ChatyIconId) = ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.accent)

/** A few named choices in one tile. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> IslandChoice(title: String, subtitle: String?, options: List<Pair<T, String>>, selected: T?, onSelected: (T) -> Unit) {
    val colors = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text(title, color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.W600)
            if (subtitle != null) Text(subtitle, color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                ChatyChoiceTile(label = label, selected = value == selected, role = Role.RadioButton,
                    onClick = { onSelected(value) }, modifier = Modifier.heightInTouch())
            }
        }
    }
}

/** The value applies while the finger moves. It is written to storage once it rests. */
@Composable
internal fun IslandSlider(
    title: String, subtitle: String?, value: Float, min: Float, max: Float, divisions: Int? = null,
    label: (Float) -> String, onChanged: (Float) -> Unit,
) {
    var touched by remember { mutableStateOf(false) }
    LaunchedEffect(value) { if (touched) { delay(350); IslandSettings.save(); touched = false } }
    DisposableEffect(Unit) { onDispose { if (touched) IslandSettings.save() } }
    ChatySliderTile(title = title, subtitle = subtitle, value = value, min = min, max = max, divisions = divisions,
        valueFormatter = label, onChanged = { touched = true; onChanged(it) })
}

@Composable
internal fun IslandSlider(title: String, subtitle: String?, setting: MutableStateFlow<Float>, min: Float, max: Float, label: (Float) -> String) {
    val value by setting.collectAsState()
    IslandSlider(title, subtitle, value, min, max, null, label) { setting.value = it }
}

internal val percent: (Float) -> String = { "${(it * 100).roundToInt()}%" }

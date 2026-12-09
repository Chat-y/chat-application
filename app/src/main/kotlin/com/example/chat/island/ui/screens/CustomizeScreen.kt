@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.chat.island.ui.screens

import com.example.chat.island.ui.components.IslandIcon as Icon
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.chat.R
import com.example.chat.island.core.AppLanguage
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.SwipeAction
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CustomizeScreen() {
    val scroll = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        ShapeSection()
        KindCustomizeCard()
        AnimationSection()
        PositionSection()
        BehaviorSection()
        EffectsSection()
        SoundsSection()
        SwipeSection()
        AccentSection()
        BackgroundSection()
        ThemeSection()
        LanguageSection()
        ResetSection()
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** Slider bound live to a settings flow; persists when editing completes. */
@Composable
private fun FlowSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: @Composable (Float) -> String = { String.format(Locale.US, "%.2f", it) },
    onLiveChange: (Float) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                format(value),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onLiveChange,
            onValueChangeFinished = { IslandSettings.save() },
            valueRange = range,
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = {
                onChecked(it)
                IslandSettings.save()
            },
        )
    }
}

// ---------------------------------------------------------------- Shape

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ShapeSection() {
    val scale by IslandSettings.scale.collectAsState()
    val widthScale by IslandSettings.widthScale.collectAsState()
    val heightScale by IslandSettings.heightScale.collectAsState()
    val corner by IslandSettings.corner.collectAsState()

    SectionCard(stringResource(R.string.customize_shape_title)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Omni parity (batch 11, 2026-12-09): Omni "shapes" gallery choices.
            PresetButton(stringResource(R.string.shape_capsule)) {
                IslandSettings.capsuleShape.value = 0
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.shape_circle)) {
                IslandSettings.capsuleShape.value = 1
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.shape_rounded)) {
                IslandSettings.capsuleShape.value = 2
                IslandSettings.save()
            }
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetButton(stringResource(R.string.customize_preset_small)) {
                IslandSettings.scale.value = 0.8f
                IslandSettings.widthScale.value = 0.85f
                IslandSettings.heightScale.value = 1f
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.customize_preset_normal)) {
                IslandSettings.resetShape()
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.customize_preset_large)) {
                IslandSettings.scale.value = 1.2f
                IslandSettings.widthScale.value = 1.1f
                IslandSettings.heightScale.value = 1.1f
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.customize_preset_wide)) {
                IslandSettings.scale.value = 1f
                IslandSettings.widthScale.value = 1.45f
                IslandSettings.heightScale.value = 1f
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.customize_preset_tall)) {
                IslandSettings.scale.value = 1f
                IslandSettings.widthScale.value = 1f
                IslandSettings.heightScale.value = 1.5f
                IslandSettings.save()
            }
        }
        FlowSlider(
            label = stringResource(R.string.customize_scale),
            value = scale,
            range = 0.5f..1.8f,
        ) { IslandSettings.scale.value = it }
        FlowSlider(
            label = stringResource(R.string.customize_width),
            value = widthScale,
            range = 0.6f..1.6f,
        ) { IslandSettings.widthScale.value = it }
        FlowSlider(
            label = stringResource(R.string.customize_height),
            value = heightScale,
            range = 0.7f..1.6f,
        ) { IslandSettings.heightScale.value = it }
        FlowSlider(
            label = stringResource(R.string.customize_corner),
            value = corner,
            range = 0.2f..1f,
        ) { IslandSettings.corner.value = it }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun EffectsSection() {
    // Omni parity (batch 9, 2026-12-09): island face, weather effects, capsule
    // photo fill (cores: Blink, WeatherEffect; renderers: IslandDecorations.kt).
    val islandFace by IslandSettings.islandFace.collectAsState()
    val weatherFx by IslandSettings.weatherEffect.collectAsState()
    val capsulePhoto by IslandSettings.capsulePhoto.collectAsState()
    val context = LocalContext.current
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            // Keep read access to the picked image across reboots.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            IslandSettings.capsulePhoto.value = uri.toString()
        }
        IslandSettings.save()
    }

    SectionCard(stringResource(R.string.customize_effects_title)) {
        ToggleRow(
            label = stringResource(R.string.customize_island_face),
            checked = islandFace,
        ) { IslandSettings.islandFace.value = it }
        Text(
            stringResource(R.string.customize_weather) + " (" + when (com.example.chat.island.core.WeatherEffect.from(weatherFx)) {
                com.example.chat.island.core.WeatherEffect.None -> stringResource(R.string.weather_none)
                com.example.chat.island.core.WeatherEffect.Rain -> stringResource(R.string.weather_rain)
                com.example.chat.island.core.WeatherEffect.Lightning -> stringResource(R.string.weather_lightning)
                com.example.chat.island.core.WeatherEffect.Snow -> stringResource(R.string.weather_snow)
                com.example.chat.island.core.WeatherEffect.Sun -> stringResource(R.string.weather_sun)
            } + ")",
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetButton(stringResource(R.string.weather_none)) {
                IslandSettings.weatherEffect.value = com.example.chat.island.core.WeatherEffect.None.key
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.weather_rain)) {
                IslandSettings.weatherEffect.value = com.example.chat.island.core.WeatherEffect.Rain.key
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.weather_lightning)) {
                IslandSettings.weatherEffect.value = com.example.chat.island.core.WeatherEffect.Lightning.key
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.weather_snow)) {
                IslandSettings.weatherEffect.value = com.example.chat.island.core.WeatherEffect.Snow.key
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.weather_sun)) {
                IslandSettings.weatherEffect.value = com.example.chat.island.core.WeatherEffect.Sun.key
                IslandSettings.save()
            }
        }
        Text(
            stringResource(R.string.customize_photo_fill) + " (" +
                (if (capsulePhoto.isEmpty()) stringResource(R.string.weather_none) else stringResource(R.string.customize_photo_set)) + ")",
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetButton(stringResource(R.string.customize_photo_choose)) {
                pickPhoto.launch(arrayOf("image/*"))
            }
            PresetButton(stringResource(R.string.customize_photo_clear)) {
                IslandSettings.capsulePhoto.value = ""
                IslandSettings.save()
            }
        }
    }
}

// ---------------------------------------------------------------- Sounds

/** Omni parity (batch 12, 2026-12-09): per-event sounds (Omni "Sound" rows). */
@Composable
private fun SoundsSection() {
    val sounds by IslandSettings.islandSounds.collectAsState()
    SectionCard(stringResource(R.string.customize_sounds_title)) {
        ToggleRow(
            label = stringResource(R.string.customize_sounds_enabled),
            checked = sounds,
        ) { IslandSettings.islandSounds.value = it }
        for (event in com.example.chat.island.core.SoundEvent.entries) {
            SoundRow(event)
        }
    }
}

@Composable
private fun SoundRow(event: com.example.chat.island.core.SoundEvent) {
    val flow = IslandSettings.soundUris[event] ?: return
    val picked by flow.collectAsState()
    val label = stringResource(when (event) {
        com.example.chat.island.core.SoundEvent.Notification -> R.string.sound_notification
        com.example.chat.island.core.SoundEvent.Charging -> R.string.sound_charging
        com.example.chat.island.core.SoundEvent.Unplugged -> R.string.sound_unplugged
        com.example.chat.island.core.SoundEvent.Call -> R.string.sound_call
        com.example.chat.island.core.SoundEvent.Timer -> R.string.sound_timer
        com.example.chat.island.core.SoundEvent.LowBattery -> R.string.sound_lowbattery
    })
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri: android.net.Uri? = if (Build.VERSION.SDK_INT >= 33) {
            result.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI, android.net.Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            result.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        flow.value = uri?.toString() ?: ""
        IslandSettings.save()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            if (picked.isEmpty()) stringResource(R.string.sound_default) else stringResource(R.string.sound_custom),
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = {
            val intent = android.content.Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_NOTIFICATION)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, label)
            if (picked.isNotEmpty()) {
                intent.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, android.net.Uri.parse(picked))
            }
            picker.launch(intent)
        }) { Text(stringResource(R.string.customize_choose)) }
    }
}

@Composable
private fun PresetButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) { Text(label) }
}

// ---------------------------------------------------------------- Animation

@Composable
private fun AnimationSection() {
    val animSpeed by IslandSettings.animSpeed.collectAsState()
    val glow by IslandSettings.glow.collectAsState()
    val haptics by IslandSettings.haptics.collectAsState()

    SectionCard(stringResource(R.string.customize_animation_title)) {
        FlowSlider(
            label = stringResource(R.string.customize_anim_speed),
            value = animSpeed,
            range = 0.5f..2f,
        ) { IslandSettings.animSpeed.value = it }
        ToggleRow(
            label = stringResource(R.string.customize_glow),
            checked = glow,
        ) { IslandSettings.glow.value = it }
        ToggleRow(
            label = stringResource(R.string.customize_haptics),
            checked = haptics,
        ) { IslandSettings.haptics.value = it }
    }
}

// ---------------------------------------------------------------- Position

@Composable
private fun PositionSection() {
    val offsetX by IslandSettings.offsetX.collectAsState()
    val offsetY by IslandSettings.offsetY.collectAsState()

    SectionCard(stringResource(R.string.customize_position_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.customize_offset_x),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = {
                IslandSettings.offsetX.value = (offsetX - 1f).coerceIn(-180f, 180f)
                IslandSettings.save()
            }) { Icon(Icons.Outlined.Remove, contentDescription = null) }
            Text(
                stringResource(R.string.customize_dp_value, offsetX.roundToInt()),
                style = MaterialTheme.typography.bodySmall,
            )
            IconButton(onClick = {
                IslandSettings.offsetX.value = (offsetX + 1f).coerceIn(-180f, 180f)
                IslandSettings.save()
            }) { Icon(Icons.Outlined.Add, contentDescription = null) }
            IconButton(onClick = {
                IslandSettings.offsetX.value = 0f
                IslandSettings.save()
            }) { Icon(Icons.Outlined.CenterFocusStrong, contentDescription = null) }
        }
        FlowSlider(
            label = stringResource(R.string.customize_offset_x),
            value = offsetX,
            range = -180f..180f,
            format = { stringResource(R.string.customize_dp_value, it.roundToInt()) },
        ) { IslandSettings.offsetX.value = it }
        FlowSlider(
            label = stringResource(R.string.customize_offset_y),
            value = offsetY,
            range = 0f..300f,
            format = { stringResource(R.string.customize_dp_value, it.roundToInt()) },
        ) { IslandSettings.offsetY.value = it }
        // Omni parity (batch 14, 2026-12-09): thumb mode (bottom reach).
        val thumbMode by IslandSettings.thumbMode.collectAsState()
        ToggleRow(
            label = stringResource(R.string.customize_thumb_mode),
            checked = thumbMode,
        ) { IslandSettings.thumbMode.value = it }
        // Omni parity (batch 16, 2026-12-09): tugging.
        val tugExpand by IslandSettings.tugExpand.collectAsState()
        ToggleRow(
            label = stringResource(R.string.customize_tug_expand),
            checked = tugExpand,
        ) { IslandSettings.tugExpand.value = it }
        // Omni parity (batch 18, 2026-12-09): long-press action choice.
        val longPress by IslandSettings.longPressAction.collectAsState()
        Text(
            stringResource(R.string.customize_long_press) + " (" +
                stringResource(if (longPress == 1) R.string.longpress_fan else R.string.longpress_large) + ")",
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetButton(stringResource(R.string.longpress_large)) {
                IslandSettings.longPressAction.value = 0
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.longpress_fan)) {
                IslandSettings.longPressAction.value = 1
                IslandSettings.save()
            }
        }
        // Omni parity (batch 21, 2026-12-09): reminder - pick minutes, the
        // countdown island starts (Chaty's established Timer mode).
        Text(
            stringResource(R.string.customize_reminder),
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (minutes in listOf(5, 10, 15, 30, 60)) {
                PresetButton(stringResource(R.string.customize_minutes_value, minutes)) {
                    com.example.chat.island.engine.IslandController.startTimer(minutes * 60)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Behavior

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BehaviorSection() {
    val autoCollapseSec by IslandSettings.autoCollapseSec.collectAsState()
    val idlePill by IslandSettings.idlePill.collectAsState()
    val stickyNotif by IslandSettings.stickyNotif.collectAsState()
    val islandAppAccent by IslandSettings.islandAppAccent.collectAsState()
    val swipeSkip by IslandSettings.swipeSkip.collectAsState()
    // Omni parity (batch 8, 2026-12-09): sleep timer + headphone icon choice.
    val sleepTimer by IslandSettings.sleepTimerMinutes.collectAsState()
    val headphoneIcon by IslandSettings.headphoneIcon.collectAsState()

    SectionCard(stringResource(R.string.customize_behavior_title)) {
        FlowSlider(
            label = stringResource(R.string.customize_collapse_delay),
            value = autoCollapseSec.toFloat(),
            range = 0f..15f,
            format = {
                val sec = it.roundToInt()
                if (sec == 0) {
                    stringResource(R.string.customize_collapse_disabled)
                } else {
                    stringResource(R.string.customize_seconds_value, sec)
                }
            },
        ) { IslandSettings.autoCollapseSec.value = it.roundToInt() }
        ToggleRow(
            label = stringResource(R.string.customize_idle_pill),
            checked = idlePill,
        ) { IslandSettings.idlePill.value = it }
        ToggleRow(
            label = stringResource(R.string.customize_sticky_notif),
            checked = stickyNotif,
        ) { IslandSettings.stickyNotif.value = it }
        ToggleRow(
            label = stringResource(R.string.customize_app_accent),
            checked = islandAppAccent,
        ) { IslandSettings.islandAppAccent.value = it }
        ToggleRow(
            label = stringResource(R.string.customize_swipe_skip),
            checked = swipeSkip,
        ) { IslandSettings.swipeSkip.value = it }
        // Omni parity (batch 8, 2026-12-09): fades music out and pauses it after
        // the chosen minutes (SleepTimer core, IslandController sleep timer).
        FlowSlider(
            label = stringResource(R.string.customize_sleep_timer),
            value = sleepTimer.toFloat(),
            range = 0f..120f,
            format = {
                val min = it.roundToInt()
                if (min == 0) {
                    stringResource(R.string.customize_sleep_timer_off)
                } else {
                    stringResource(R.string.customize_minutes_value, min)
                }
            },
        ) { IslandSettings.sleepTimerMinutes.value = it.roundToInt() }
        // Omni parity (batch 8, 2026-12-09): icon for the headphone island
        // (HeadphoneIcon core). Omni list order: Automatic, In-ear, Headband,
        // Over-ear, Neckband.
        Text(
            stringResource(R.string.customize_headphone_icon) + " (" + when (com.example.chat.island.core.HeadphoneIcon.from(headphoneIcon)) {
                com.example.chat.island.core.HeadphoneIcon.Automatic -> stringResource(R.string.customize_headphone_auto)
                com.example.chat.island.core.HeadphoneIcon.InEar -> stringResource(R.string.customize_headphone_inear)
                com.example.chat.island.core.HeadphoneIcon.Headband -> stringResource(R.string.customize_headphone_headband)
                com.example.chat.island.core.HeadphoneIcon.OverEar -> stringResource(R.string.customize_headphone_overear)
                com.example.chat.island.core.HeadphoneIcon.Neckband -> stringResource(R.string.customize_headphone_neckband)
            } + ")",
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetButton(stringResource(R.string.customize_headphone_auto)) {
                IslandSettings.headphoneIcon.value = com.example.chat.island.core.HeadphoneIcon.Automatic.key
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.customize_headphone_inear)) {
                IslandSettings.headphoneIcon.value = com.example.chat.island.core.HeadphoneIcon.InEar.key
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.customize_headphone_headband)) {
                IslandSettings.headphoneIcon.value = com.example.chat.island.core.HeadphoneIcon.Headband.key
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.customize_headphone_overear)) {
                IslandSettings.headphoneIcon.value = com.example.chat.island.core.HeadphoneIcon.OverEar.key
                IslandSettings.save()
            }
            PresetButton(stringResource(R.string.customize_headphone_neckband)) {
                IslandSettings.headphoneIcon.value = com.example.chat.island.core.HeadphoneIcon.Neckband.key
                IslandSettings.save()
            }
        }
    }
}

// ---------------------------------------------------------------- Swipe

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeActionChooser(
    label: String,
    current: SwipeAction,
    onSelected: (SwipeAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = stringResource(current.label),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SwipeAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(stringResource(action.label)) },
                    onClick = {
                        onSelected(action)
                        IslandSettings.save()
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun SwipeSection() {
    val swipeUp by IslandSettings.swipeUp.collectAsState()
    val swipeDown by IslandSettings.swipeDown.collectAsState()
    val swipeLeft by IslandSettings.swipeLeft.collectAsState()
    val swipeRight by IslandSettings.swipeRight.collectAsState()

    SectionCard(stringResource(R.string.customize_swipe_title)) {
        SwipeActionChooser(stringResource(R.string.customize_swipe_up), swipeUp) {
            IslandSettings.swipeUp.value = it
        }
        SwipeActionChooser(stringResource(R.string.customize_swipe_down), swipeDown) {
            IslandSettings.swipeDown.value = it
        }
        SwipeActionChooser(stringResource(R.string.customize_swipe_left), swipeLeft) {
            IslandSettings.swipeLeft.value = it
        }
        SwipeActionChooser(stringResource(R.string.customize_swipe_right), swipeRight) {
            IslandSettings.swipeRight.value = it
        }
    }
}

// ---------------------------------------------------------------- Accent

private val ACCENT_PRESETS: List<Long> = listOf(
    0xFF7B3DF5, // Chaty default purple
    0xFF3B82F6, // blue
    0xFF10B981, // green
    0xFFF59E0B, // amber
    0xFFEF4444, // red
    0xFFEC4899, // pink
)

@Composable
private fun AccentSection() {
    val accentSource by IslandSettings.accentSource.collectAsState()
    val accentSeed by IslandSettings.accentSeed.collectAsState()

    SectionCard(stringResource(R.string.customize_accent_title)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = accentSource == 0,
                onClick = {
                    IslandSettings.accentSource.value = 0
                    IslandSettings.save()
                },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            ) { Text(stringResource(R.string.customize_accent_wallpaper)) }
            SegmentedButton(
                selected = accentSource == 1,
                onClick = {
                    IslandSettings.accentSource.value = 1
                    IslandSettings.save()
                },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) { Text(stringResource(R.string.customize_accent_custom)) }
        }

        if (accentSource == 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ACCENT_PRESETS.forEach { argb ->
                    ColorSwatch(argb = argb, selected = accentSeed == argb.toInt()) {
                        IslandSettings.accentSeed.value = argb.toInt()
                        IslandSettings.save()
                    }
                }
            }

            val hsv = remember(accentSeed) {
                FloatArray(3).also { android.graphics.Color.colorToHSV(accentSeed.toInt(), it) }
            }
            FlowSlider(
                label = stringResource(R.string.customize_hue),
                value = hsv[0],
                range = 0f..360f,
                format = { "${it.roundToInt()}\u00B0" },
            ) { newHue ->
                IslandSettings.accentSeed.value =
                    android.graphics.Color.HSVToColor(floatArrayOf(newHue, hsv[1], hsv[2]))
            }
        }
    }
}

@Composable
private fun ColorSwatch(argb: Long, selected: Boolean, onClick: () -> Unit) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color(argb))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = borderColor,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
    )
}

// ---------------------------------------------------------------- Background

@Composable
private fun BackgroundSection() {
    val bgStyle by IslandSettings.bgStyle.collectAsState()
    val bgColor by IslandSettings.bgColor.collectAsState()

    SectionCard(stringResource(R.string.customize_background_title)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val labels = listOf(
                R.string.customize_bg_default,
                R.string.customize_bg_tinted,
                R.string.customize_bg_custom,
            )
            labels.forEachIndexed { index, labelRes ->
                SegmentedButton(
                    selected = bgStyle == index,
                    onClick = {
                        IslandSettings.bgStyle.value = index
                        IslandSettings.save()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                ) { Text(stringResource(labelRes)) }
            }
        }

        if (bgStyle == 2) {
            CustomBackgroundControls(bgColor)
        }
    }
}

/**
 * Independent hue / saturation / brightness sliders for the custom island
 * background. The hue survives saturation or brightness hitting zero because
 * it is tracked separately from the stored color.
 */
@Composable
private fun CustomBackgroundControls(bgColor: Int) {
    val current = remember(bgColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(bgColor.toInt(), it) }
    }
    // -1 until the stored color carries a usable hue (saturation & value > 0).
    var rememberedHue by rememberSaveable { mutableFloatStateOf(-1f) }
    if (current[1] > 0.02f && current[2] > 0.02f) {
        rememberedHue = current[0]
    }
    val hue = if (rememberedHue >= 0f) rememberedHue else 0f

    fun write(h: Float, s: Float, v: Float) {
        IslandSettings.bgColor.value =
            android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
    }

    FlowSlider(
        label = stringResource(R.string.customize_hue),
        value = hue,
        range = 0f..360f,
        format = { "${it.roundToInt()}\u00B0" },
    ) { newHue ->
        rememberedHue = newHue
        write(newHue, current[1], current[2])
    }
    FlowSlider(
        label = stringResource(R.string.customize_saturation),
        value = current[1],
        range = 0f..1f,
    ) { write(hue, it, current[2]) }
    FlowSlider(
        label = stringResource(R.string.customize_brightness),
        value = current[2],
        range = 0f..1f,
    ) { write(hue, current[1], it) }
}

// ---------------------------------------------------------------- Theme

@Composable
private fun ThemeSection() {
    val theme by IslandSettings.theme.collectAsState()
    val labels = listOf(
        R.string.theme_system,
        R.string.theme_light,
        R.string.theme_dark,
        R.string.theme_amoled,
    )
    SectionCard(stringResource(R.string.customize_theme_title)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { index, labelRes ->
                SegmentedButton(
                    selected = theme == index,
                    onClick = {
                        IslandSettings.theme.value = index
                        IslandSettings.save()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                ) { Text(stringResource(labelRes)) }
            }
        }
    }
}

// ---------------------------------------------------------------- Language

@Composable
private fun LanguageSection() {
    val context = LocalContext.current
    val current by AppLanguage.language.collectAsState()
    val options = listOf(
        AppLanguage.SYSTEM to R.string.lang_system,
        AppLanguage.ENGLISH to R.string.lang_english,
        AppLanguage.HINDI to R.string.lang_hindi,
    )
    SectionCard(stringResource(R.string.customize_language_title)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (language, labelRes) ->
                SegmentedButton(
                    selected = current == language,
                    onClick = {
                        AppLanguage.set(context, language)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                ) { Text(stringResource(labelRes)) }
            }
        }
    }
}

// ---------------------------------------------------------------- Reset

@Composable
private fun ResetSection() {
    var confirm by remember { mutableStateOf(false) }

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            TextButton(onClick = { confirm = true }) {
                Text(
                    stringResource(R.string.customize_reset_all),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.customize_reset_all)) },
            text = { Text(stringResource(R.string.customize_reset_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    IslandSettings.resetAll()
                    IslandSettings.save()
                    confirm = false
                }) { Text(stringResource(R.string.customize_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(R.string.customize_cancel))
                }
            },
        )
    }
}

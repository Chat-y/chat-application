package com.example.chat.island.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.chat.R
import com.example.chat.island.core.IslandKind
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.KindStyle
import com.example.chat.island.core.SwipeAction
import com.example.chat.island.core.SwipeDir
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyActionButton
import com.example.chat.ui.kit.ChatyButtonTone
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.theme.LocalAppColors
import kotlin.math.roundToInt

/** Shown only in developer mode. Turning that off hides the page and keeps what was set here. */
@Composable
internal fun IslandAdvancedPage(onBack: () -> Unit) {
    ChatySettingsPage(title = stringResource(R.string.isl_advanced), onBack = onBack) {
        Column(Modifier.navigationBarsPadding()) {
            IslandPreviewCard()
            IslandGroup(stringResource(R.string.customize_shape_title)) {
                IslandSlider(stringResource(R.string.customize_scale), null, IslandSettings.scale, .5f, 1.8f, percent)
                IslandSlider(stringResource(R.string.customize_width), null, IslandSettings.widthScale, .6f, 1.6f, percent)
                IslandSlider(stringResource(R.string.customize_height), null, IslandSettings.heightScale, .7f, 1.6f, percent)
                IslandSlider(stringResource(R.string.customize_corner), null, IslandSettings.corner, .2f, 1f, percent)
                IslandSlider(stringResource(R.string.customize_anim_speed), null, IslandSettings.animSpeed, .5f, 2f, percent)
            }

            val ownAccent by IslandSettings.islandAppAccent.collectAsState()
            val seed by IslandSettings.accentSeed.collectAsState()
            IslandGroup(stringResource(R.string.customize_accent_title)) {
                IslandSwitch(ChatyIconId.palette, stringResource(R.string.isl_fixed_accent), stringResource(R.string.isl_fixed_accent_body), IslandSettings.islandAppAccent)
                if (ownAccent) {
                    val hue = remember(seed) { FloatArray(3).also { android.graphics.Color.colorToHSV(seed, it) }[0] }
                    IslandSlider(stringResource(R.string.customize_hue), null, hue, 0f, 359f, null, { "${it.roundToInt()}\u00B0" }) {
                        IslandSettings.accentSeed.value = android.graphics.Color.HSVToColor(floatArrayOf(it, .7f, .95f))
                    }
                }
            }

            IslandGroup(stringResource(R.string.customize_swipe_title), stringResource(R.string.isl_swipe_note)) {
                SwipeChoice(R.string.customize_swipe_up, SwipeDir.Up)
                SwipeChoice(R.string.customize_swipe_down, SwipeDir.Down)
                SwipeChoice(R.string.customize_swipe_left, SwipeDir.Left)
                SwipeChoice(R.string.customize_swipe_right, SwipeDir.Right)
            }

            KindSizes()
        }
    }
}

@Composable
internal fun IslandResetDialog(onDone: () -> Unit) {
    val colors = LocalAppColors.current
    ChatyConfirmationDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.customize_reset_all), color = colors.foreground) },
        text = { Text(stringResource(R.string.isl_reset_body), color = colors.foregroundSecondary) },
        confirmButton = { ChatyActionButton(onClick = { IslandSettings.resetAll(); onDone() },
            label = stringResource(R.string.customize_reset), tone = ChatyButtonTone.Destructive) },
        dismissButton = { ChatyTextButton(onClick = onDone, label = stringResource(R.string.customize_cancel)) },
    )
}

@Composable
private fun SwipeChoice(title: Int, dir: SwipeDir) {
    val setting = IslandSettings.swipeFlow(dir)
    val current by setting.collectAsState()
    IslandChoice(stringResource(title), null, SwipeAction.entries.map { it to stringResource(it.label) }, current) {
        setting.value = it
        IslandSettings.save()
    }
}

/** Size, text and time for one kind of activity at a time. */
@Composable
private fun KindSizes() {
    val styles by IslandSettings.kindStyles.collectAsState()
    var name by rememberSaveable { mutableStateOf(IslandKind.Notification.name) }
    val kind = IslandKind.valueOf(name)
    val style = styles[kind.key] ?: KindStyle()
    fun set(next: KindStyle) = IslandSettings.setKindStyle(kind, next)
    val automatic = stringResource(R.string.isl_automatic)
    IslandGroup(stringResource(R.string.isl_kinds_title)) {
        IslandChoice(stringResource(R.string.isl_kinds_pick), null, IslandKind.entries.map { it to stringResource(it.label) }, kind) { name = it.name }
        IslandSlider(stringResource(R.string.kinds_width), null, style.w, .8f, 1.8f, null, percent) { set(style.copy(w = it)) }
        IslandSlider(stringResource(R.string.kinds_height), null, style.h, .8f, 2f, null, percent) { set(style.copy(h = it)) }
        IslandSlider(stringResource(R.string.kinds_expanded_width), null, style.cardW, .7f, 1.3f, null, percent) { set(style.copy(cardW = it)) }
        IslandSlider(stringResource(R.string.kinds_expanded_height), null, style.cardH, .7f, 1.6f, null, percent) { set(style.copy(cardH = it)) }
        IslandSlider(stringResource(R.string.kinds_text_scale), null, style.text, .8f, 1.8f, null, percent) { set(style.copy(text = it)) }
        IslandSlider(stringResource(R.string.kinds_roundness), null, if (style.corner < 0f) .1f else style.corner, .1f, 1f, null,
            { if (it < .2f) automatic else percent(it) }) { set(style.copy(corner = if (it < .2f) -1f else it)) }
        if (kind.popup) IslandSlider(stringResource(R.string.kinds_popup_duration), null, style.durationSec.toFloat(), 0f, 10f, 10,
            { if (it.roundToInt() == 0) automatic else "${it.roundToInt()} s" }) { set(style.copy(durationSec = it.roundToInt())) }
        IslandLink(ChatyIconId.reset, stringResource(R.string.isl_kinds_reset), null) { IslandSettings.resetKinds() }
    }
}

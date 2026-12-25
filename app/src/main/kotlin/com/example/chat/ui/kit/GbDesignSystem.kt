package com.example.chat.ui.kit

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

import androidx.compose.foundation.selection.toggleable

import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Circle
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalThemeConfig

/**
 * Port of lib/ui/core/design_system/gb_design_system.dart rows/cards used by the conversation,
 * header, notifications and GB feature screens: GbCustomSwitch, GbSettingRow, GbSwitchTile,
 * GbSliderTile, GbSectionDivider, GbCardContainer, GbLivePreviewCard.
 * UNCOMPILED (Compose).
 */

@Composable
fun GbCustomSwitch(
    value: Boolean,
    onChanged: (Boolean) -> Unit,
    activeColor: Color? = null,
    interactive: Boolean = true,
) {
    val colors = LocalAppColors.current
    val config = LocalThemeConfig.current
    val view = androidx.compose.ui.platform.LocalView.current
    val active = activeColor ?: Color(config.accentColor)
    val track by animateColorAsState(if (value) active else colors.foregroundSecondary.copy(alpha = 0.22f), tween(200), label = "gbTrack")
    val reduceMotion = rememberChatyReduceMotion()
    val travel = androidx.compose.animation.core.animateFloatAsState(
        if (value) 1f else 0f, ChatySprings.toggle.specOrSnap(reduceMotion), label = "gbThumb")
    val thumbColor = if (value) colors.onPrimary else colors.foregroundSecondary
    val thumbShadow = colors.shadow
    Box(
        Modifier.size(width = 52.dp, height = 30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(track)
            .border(1.2.dp, if (value) active else colors.foregroundSecondary.copy(alpha = 0.7f), RoundedCornerShape(15.dp))
            .then(if (interactive) Modifier.clickable { ChatyHapticsPort.selection(view); onChanged(!value) } else Modifier)
            .padding(3.dp),
    ) {
        // The thumb stretches toward its destination and settles round. Drawing and the glyph's
        // placement read the spring; the 52 x 30 dp control is never re-measured.
        Box(Modifier.matchParentSize().drawBehind {
            val diameter = 22.dp.toPx()
            val f = travel.value.coerceIn(0f, 1f)
            val run = size.width - diameter
            val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
            val span = LiquidIndicatorPolicy.span(
                LiquidSpan(if (rtl) run else 0f, if (rtl) run + diameter else diameter),
                LiquidSpan(if (rtl) 0f else run, if (rtl) diameter else run + diameter), f)
            // A quarter of the full stretch reads as elastic without smearing across the track.
            val centre = (span.left + span.right) / 2f
            val width = diameter + (span.width - diameter) * 0.25f
            val left = (centre - width / 2f).coerceIn(0f, size.width - width)
            val top = (size.height - diameter) / 2f
            val radius = androidx.compose.ui.geometry.CornerRadius(diameter / 2f)
            drawRoundRect(thumbShadow, androidx.compose.ui.geometry.Offset(left, top + 1.dp.toPx()),
                androidx.compose.ui.geometry.Size(width, diameter), radius)
            drawRoundRect(thumbColor, androidx.compose.ui.geometry.Offset(left, top),
                androidx.compose.ui.geometry.Size(width, diameter), radius)
        })
        Box(
            Modifier.offset { androidx.compose.ui.unit.IntOffset((22.dp.toPx() * travel.value.coerceIn(0f, 1f)).toInt(), 0) }
                .size(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (value) com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.check, semanticLabel = null, color = active, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * GbSettingRow. [icon] as ImageVector, or [iconContent] for the Dart `Widget` icon variant.
 * Trailing priority matches Dart: switch, color dot, trailing, chevron.
 */
@Composable
fun GbSettingRow(
    title: String,
    icon: ImageVector? = null,
    iconContent: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    switchValue: Boolean? = null,
    onSwitchChanged: ((Boolean) -> Unit)? = null,
    colorValue: Long? = null,
    colorHex: Any? = null,
    onColorTap: (() -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    showChevron: Boolean = false,
    hasSubScreen: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    iconColor: Color? = null,
    iconBgColor: Color? = null,
    subtitleMaxLines: Int = Int.MAX_VALUE,
) {
    val config = LocalThemeConfig.current
    val colors = LocalAppColors.current
    val view = androidx.compose.ui.platform.LocalView.current
    val accent = Color(config.accentColor)
    val effIcon = iconColor ?: accent
    val effBg = iconBgColor ?: effIcon.copy(alpha = 0.15f)
    var effColor: Long? = colorValue
    if (effColor == null && colorHex != null) {
        effColor = when (colorHex) {
            is Long -> colorHex
            is Int -> colorHex.toLong() and 0xFFFFFFFFL
            is String -> {
                val h = colorHex.replace("#", "")
                when (h.length) {
                    6 -> h.toLongOrNull(16)?.let { 0xFF000000L or it }
                    8 -> h.toLongOrNull(16)
                    else -> null
                }
            }
            else -> null
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .then(if (onSwitchChanged != null && switchValue != null) {
                Modifier.toggleable(value = switchValue, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = {
                    ChatyHapticsPort.selection(view); onSwitchChanged(it)
                })
            } else Modifier.clickable {
                ChatyHapticsPort.selection(view)
                if (onColorTap != null) onColorTap() else onTap?.invoke()
            })
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).background(effBg, com.example.chat.ui.theme.LocalChatyForm.current.wellShape(42.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                iconContent != null -> iconContent()
                icon != null -> Icon(icon, null, tint = effIcon, modifier = Modifier.size(20.dp))
                else -> Icon(com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.presenceDot), null, tint = effIcon, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(config.primaryTextColor), fontSize = 16.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.1).sp)
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(3.dp))
                // Previous subtitle used unlimited lines; default remains unlimited.
                Text(subtitle, color = Color(config.secondaryTextColor), fontSize = 13.sp, lineHeight = 17.sp,
                    maxLines = subtitleMaxLines.coerceAtLeast(1), overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        // Keeps long titles and subtitles clear of the switch, dot or chevron.
        Spacer(Modifier.width(12.dp))
        when {
            switchValue != null && onSwitchChanged != null -> Box(Modifier.clearAndSetSemantics { }) {
                GbCustomSwitch(switchValue, onSwitchChanged, interactive = false)
            }
            effColor != null -> Box(
                Modifier.size(26.dp).background(Color(effColor), CircleShape).border(1.5.dp, colors.borderSubtle, CircleShape)
                    .clickable { onColorTap?.invoke() },
            )
            trailing != null -> trailing()
            showChevron || hasSubScreen -> com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.chevronRight, semanticLabel = null, color = colors.foregroundSecondary.copy(alpha = 0.72f), modifier = Modifier.padding(start = 8.dp).size(18.dp))
        }
    }
}

@Composable
fun GbSwitchTile(icon: ImageVector, title: String, value: Boolean, onChanged: (Boolean) -> Unit, subtitle: String? = null) {
    GbSettingRow(title = title, icon = icon, subtitle = subtitle, switchValue = value, onSwitchChanged = onChanged)
}

@Composable
fun GbSliderTile(
    title: String,
    value: Float,
    onChanged: (Float) -> Unit,
    icon: ImageVector? = null,
    subtitle: String? = null,
    min: Float = 10f,
    max: Float = 24f,
    divisions: Int? = null,
    suffix: String = "",
    unit: String? = null,
) {
    val config = LocalThemeConfig.current
    val colors = LocalAppColors.current
    val accent = Color(config.accentColor)
    val steps = ((divisions ?: (max - min).toInt()) - 1).coerceAtLeast(0)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(title, Modifier.weight(1f), color = Color(config.primaryTextColor), fontSize = 14.sp, fontWeight = FontWeight.W600)
            Box(Modifier.background(accent.copy(alpha = 0.15f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text("${value.toInt()}${unit ?: suffix}", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (!subtitle.isNullOrEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = Color(config.secondaryTextColor), fontSize = 12.sp)
        }
        com.example.chat.ui.kit.ChatyFluidSlider(
            modifier = Modifier.semantics { stateDescription = "${value.toInt()}${unit ?: suffix}" },
            value = value.coerceIn(min, max),
            onValueChange = onChanged,
            valueRange = min..max,
            steps = steps,
            colors = SliderDefaults.colors(
                activeTrackColor = accent, inactiveTrackColor = colors.borderSubtle, thumbColor = accent,
                activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
            ),
        )
    }
}

@Composable
fun GbSectionDivider(label: String, accent: Color? = null) {
    ConnectedGroupHeading(label, color = accent ?: Color(LocalThemeConfig.current.accentColor))
}

@Composable
fun GbCardContainer(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(vertical = 4.dp),
    margin: PaddingValues = PaddingValues(vertical = 6.dp),
    headerText: String? = null,
    content: @Composable () -> Unit,
) {
    GbCardContainer(
        containerColor = chatyTileColor(),
        modifier = modifier, padding = padding, margin = margin, headerText = headerText, content = content,
    )
}

/** Explicit tone overload; the original positional/trailing-content signature remains available. */
@Composable
fun GbCardContainer(
    containerColor: Color,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(vertical = 4.dp),
    margin: PaddingValues = PaddingValues(vertical = 6.dp),
    headerText: String? = null,
    content: @Composable () -> Unit,
) {
    // Rows become connected tiles. A card with its own side padding is free-form and stays one surface.
    val rows = padding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) == 0.dp
    val shape = com.example.chat.ui.theme.LocalChatyForm.current.tileShape(first = true, last = true)
    Column {
        if (!headerText.isNullOrEmpty()) ConnectedGroupHeading(headerText)
        if (rows) ConnectedGroup(modifier.padding(margin), containerColor, content)
        else Column(modifier.fillMaxWidth().padding(margin).clip(shape).background(containerColor).padding(padding)) { content() }
    }
}

@Composable
fun GbLivePreviewCard(
    modifier: Modifier = Modifier,
    label: String = "LIVE INTERACTIVE PREVIEW",
    height: Dp? = null,
    padding: PaddingValues = PaddingValues(12.dp),
    showLabel: Boolean = true,
    content: @Composable () -> Unit,
) {
    val config = LocalThemeConfig.current
    val colors = LocalAppColors.current
    val accent = Color(config.accentColor)
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth().padding(bottom = 12.dp)
            .shadow(12.dp, shape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .background(colors.surfaceElevated, shape)
            .border(1.2.dp, accent.copy(alpha = 0.35f), shape),
    ) {
        if (showLabel) Row(
            Modifier.fillMaxWidth()
                .background(accent.copy(alpha = 0.12f), RoundedCornerShape(topStart = 19.dp, topEnd = 19.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(accent, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.W800, letterSpacing = 0.6.sp)
        }
        Box(Modifier.padding(padding).let { if (height != null) it.height(height) else it }) { content() }
    }
}

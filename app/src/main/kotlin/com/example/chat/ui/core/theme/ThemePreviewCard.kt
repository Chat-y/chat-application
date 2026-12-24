package com.example.chat.ui.core.theme

import com.example.chat.ui.kit.chatyDepth
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.templates.PreviewLayout
import com.example.chat.core.theme.ThemeConfig

/** Port of lib/ui/core/theme/theme_preview_card.dart. Uncompiled; no pixel check. */
@Composable
fun ThemePreviewCard(
    themeConfig: ThemeConfig,
    isSelected: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    layout: PreviewLayout? = null,
) {
    val shape = RoundedCornerShape(20.dp)
    val t = themeConfig
    Box(
        modifier
            // BoxShadow(blur 14/8) approximated by elevation shadow; exact blur/offset pending pixel comparison.
            .shadow(if (isSelected) 8.dp else 4.dp, shape, clip = false,
                ambientColor = if (isSelected) tc(t.accentColor).alpha(0.28f) else Color.Black.alpha(0.08f),
                spotColor = if (isSelected) tc(t.accentColor).alpha(0.28f) else Color.Black.alpha(0.08f))
            .background(tc(t.backgroundColor), shape)
            .border(
                BorderStroke(
                    if (isSelected) 2.2.dp else 1.1.dp,
                    if (isSelected) tc(t.accentColor) else tc(t.secondaryTextColor).alpha(0.25f),
                ),
                shape,
            )
            .clip(shape)
            .clickable(onClick = onTap),
    ) {
        Column(Modifier.padding(12.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(18.dp)
                        .background(if (isSelected) tc(t.accentColor) else Color.Transparent, CircleShape)
                        .border(2.dp, if (isSelected) tc(t.accentColor) else tc(t.secondaryTextColor).alpha(0.6f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    // Prior fixed dot: if (t.isDark) Color.Black else Color.White
                    if (isSelected) Box(Modifier.size(6.dp).background(tc(t.onAccentColor), CircleShape))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    t.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = tc(t.primaryTextColor), fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp,
                )
                Box(
                    Modifier
                        .background(tc(t.surfaceColor), RoundedCornerShape(6.dp))
                        .border(1.dp, tc(t.secondaryTextColor).alpha(0.2f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 1.5.dp),
                ) {
                    Text(if (t.isDark) "DARK" else "LIGHT", color = tc(t.secondaryTextColor), fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Spacer(Modifier.size(8.dp))
            // Shape and typeface are part of a theme now, so the sample draws both.
            com.example.chat.ui.theme.ChatyTheme(t) { ThemeFormSample(t, Modifier.weight(1f)) }
            Spacer(Modifier.size(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(tc(t.backgroundColor), "Bg", t); Spacer(Modifier.width(4.dp))
                ColorDot(tc(t.surfaceColor), "Surface", t); Spacer(Modifier.width(4.dp))
                ColorDot(tc(t.accentColor), "Accent", t); Spacer(Modifier.width(4.dp))
                ColorDot(tc(t.outgoingBubbleColor), "Bubble", t)
                Spacer(Modifier.weight(1f))
                Text(
                    if (isSelected) "\u25CF Active" else "Apply",
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (isSelected) tc(t.accentColor) else tc(t.secondaryTextColor),
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

/** Two joined chat rows and a short exchange in the theme's own shapes and typeface. Sample text only. */
@Composable
private fun ThemeFormSample(t: ThemeConfig, modifier: Modifier) {
    val form = com.example.chat.ui.theme.LocalChatyForm.current
    val tile = tc(com.example.chat.ui.theme.chatyTileArgb(t))
    Column(modifier.fillMaxWidth()) {
        for ((i, row) in listOf(Triple("AN", "Anika", "Gate 3, on the left"), Triple("ST", "Studio", "Kiran shared a photo")).withIndex()) {
            Row(
                Modifier.fillMaxWidth().background(tile, form.tileShape(first = i == 0, last = i == 1)).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tone = com.example.chat.ui.theme.chatyAvatarTone(row.first, t.isDark)
                Box(Modifier.size(34.dp).background(tone.container, form.avatarShape(34.dp)), contentAlignment = Alignment.Center) {
                    Text(row.first, color = tone.content, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.W600)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.second, maxLines = 1, color = tc(t.primaryTextColor), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.W700)
                    Text(row.third, maxLines = 1, overflow = TextOverflow.Ellipsis, color = tc(t.secondaryTextColor), fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
            if (i == 0) Spacer(Modifier.size(form.groupGap))
        }
        Spacer(Modifier.weight(1f))
        ThemeSampleBubble(form, false, "Are you near?", tc(t.incomingBubbleColor), tc(t.incomingTextColor), Modifier.align(Alignment.Start))
        Spacer(Modifier.size(5.dp))
        ThemeSampleBubble(form, true, "Two minutes away", tc(t.outgoingBubbleColor), tc(t.outgoingTextColor), Modifier.align(Alignment.End))
    }
}

@Composable
private fun ThemeSampleBubble(form: com.example.chat.ui.theme.ChatyForm, mine: Boolean, text: String, fill: Color, ink: Color, modifier: Modifier) {
    val r = minOf(form.bubbleOuter, 16.dp)
    val tail = minOf(form.bubbleTail, r)
    Text(text, modifier.background(fill, RoundedCornerShape(r, r, if (mine) tail else r, if (mine) r else tail))
        .padding(horizontal = 12.dp, vertical = 6.dp), color = ink, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1)
}

/** Dart Tooltip: long-press shows the plain tooltip text. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ColorDot(color: Color, tooltip: String, t: ThemeConfig) {
    // m3 1.3.1 ships PlainTooltip only in Tooltip_androidKt (not on the
    // metadata compile path), so the plain tooltip body is spelled out with
    // the same surface/shape/text the PlainTooltip composable wraps.
    // Tooltip chrome follows the previewed theme's tokens (was a fixed
    // 0xFF3B3F44 surface with white text).
    androidx.compose.material3.TooltipBox(
        positionProvider = androidx.compose.material3.TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = {
            androidx.compose.material3.Surface(
                modifier = Modifier.chatyDepth(2.dp, RoundedCornerShape(4.dp)),
                shape = RoundedCornerShape(4.dp),
                color = tc(t.surfaceColor),
                // Previous (default black shadow): shadowElevation = 2.dp,
                shadowElevation = 0.dp,
            ) {
                Text(
                    tooltip,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = tc(t.primaryTextColor),
                    fontSize = 12.sp,
                )
            }
        },
        state = androidx.compose.material3.rememberTooltipState(),
    ) {
        // Prior fixed border: Color.Black.alpha(0.15f)
        Box(Modifier.size(14.dp).background(color, CircleShape).border(1.dp, tc(t.secondaryTextColor).alpha(0.25f), CircleShape))
    }
}

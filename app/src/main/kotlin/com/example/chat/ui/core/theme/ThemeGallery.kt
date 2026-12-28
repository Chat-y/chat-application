package com.example.chat.ui.core.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors

/** Which themes the gallery shows. */
enum class ThemeGalleryFilter(val label: String) { All("All"), Light("Light"), Dark("Dark") }

/**
 * Themes as a grid of small cards, each a little chat in that theme's own colours and corners, so they can be
 * compared at a glance. Two columns on a phone, more on wider screens. The selected card carries a check and the
 * theme's accent ring; nothing is saved by this view, [onPick] decides.
 */
@Composable
fun ThemeGallery(
    themes: List<ThemeConfig>,
    selectedId: String,
    onPick: (ThemeConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = when {
            maxWidth >= 900.dp -> 5
            maxWidth >= 600.dp -> 4
            maxWidth >= 360.dp -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            themes.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { theme ->
                        ThemeSwatchCard(theme, theme.id == selectedId, { onPick(theme) }, Modifier.weight(1f))
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** A row of chips that filters the gallery. Counts let people see how many they are choosing from. */
@Composable
fun ThemeGalleryFilterRow(selected: ThemeGalleryFilter, counts: Map<ThemeGalleryFilter, Int>, onSelected: (ThemeGalleryFilter) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeGalleryFilter.entries.forEach { filter ->
            com.example.chat.ui.kit.ChatyChoiceTile(
                label = "${filter.label} ${counts[filter] ?: 0}", selected = filter == selected,
                role = Role.RadioButton, onClick = { onSelected(filter) },
            )
        }
    }
}

@Composable
private fun ThemeSwatchCard(theme: ThemeConfig, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val accent = Color(theme.accentColor)
    val ring by animateColorAsState(if (selected) accent else colors.border.copy(alpha = 0.45f), label = "themeRing")
    val radius = theme.cornerRadius.coerceIn(6.0, 22.0).toFloat().dp
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(colors.surface)
            .border(if (selected) 2.dp else 1.dp, ring, shape)
            .clickable(role = Role.RadioButton, onClickLabel = "Choose ${theme.name}", onClick = onClick)
            .semantics { this.selected = selected; contentDescription = theme.name }
            .padding(8.dp),
    ) {
        // The little chat: the theme's own page, bubbles and corners.
        Column(
            Modifier.fillMaxWidth().heightIn(min = 104.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(theme.backgroundColor)).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(16.dp).clip(CircleShape).background(accent.copy(alpha = 0.85f)))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.height(6.dp).width(44.dp).clip(CircleShape).background(Color(theme.primaryTextColor).copy(alpha = 0.55f)))
            }
            Box(
                Modifier.widthIn(max = 96.dp).fillMaxWidth(0.72f).height(18.dp).clip(RoundedCornerShape(radius))
                    .background(Color(theme.incomingBubbleColor)),
            )
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Box(
                    Modifier.fillMaxWidth(0.6f).height(18.dp).clip(RoundedCornerShape(radius))
                        .background(Color(theme.outgoingBubbleColor)),
                )
            }
            Box(
                Modifier.fillMaxWidth().height(14.dp).clip(CircleShape)
                    .background(Color(theme.surfaceColor)).border(1.dp, Color(theme.secondaryTextColor).copy(alpha = 0.2f), CircleShape),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                theme.name, Modifier.weight(1f), color = colors.foreground, fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.W700 else FontWeight.W600, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (selected) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                    ChatyIcon(ChatyIconId.check, semanticLabel = null, color = Color.White, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

package com.example.chat.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.theme.LocalAppColors

/**
 * A titled group of settings rows, drawn as one rounded card.
 *
 * The shape and colours are the ones Settings already renders: the accent colour for the group
 * label, the surface for the card, a subtle border, a 24dp radius. Rows are separated by the
 * caller's dividers so a group can hold a row that is not a plain row (a slider, a colour tile, a
 * preview) without this component guessing.
 *
 * The label is a heading for assistive technology, which is what makes TalkBack's heading
 * navigation walk a long settings page by group instead of row by row.
 */
@Composable
fun ChatySettingsGroup(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val cardShape = RoundedCornerShape(24.dp)
    Column(modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 8.dp)) {
        if (!title.isNullOrEmpty()) {
            ChatyText(
                text = title,
                modifier = Modifier
                    .padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 8.dp)
                    .semantics { heading() },
                tone = com.example.chat.ui.kit.ChatyTextTone.Accent,
                size = 13.sp,
                weight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface, cardShape)
                .border(1.dp, colors.borderSubtle, cardShape)
                .clip(cardShape),
            content = content,
        )
    }
}

package com.example.chat.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Row timestamp label. 12sp, weight 700 when the row has unread messages and 500 otherwise, so
 * an unread row reads as unread without a second colour or a badge.
 *
 * One line, ellipsised, with the line height pinned to the size so a row's metadata column cannot
 * grow taller than the row it labels.
 */
@Composable
fun ChatyTimestampLabel(
    text: String,
    highlighted: Boolean,
    color: Color,
    highlightColor: Color,
    modifier: Modifier = Modifier,
    size: TextUnit = 12.sp,
) {
    ChatyText(
        text = text,
        modifier = modifier,
        color = if (highlighted) highlightColor else color,
        size = size,
        weight = if (highlighted) FontWeight.W700 else FontWeight.W500,
        lineHeight = size,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

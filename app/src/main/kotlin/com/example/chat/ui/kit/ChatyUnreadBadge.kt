package com.example.chat.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Unread counter pill. Full-round, 20dp minimum edge, 12sp bold digits, and a cap that becomes
 * "99+" so a large count cannot stretch the row's metadata column.
 *
 * The colours are the caller's: the row resolves them from the user's own counter preferences,
 * which is why this takes them instead of reading the theme.
 */
@Composable
fun ChatyUnreadBadge(
    count: Int,
    color: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    cap: Int = 99,
    textSize: TextUnit = 12.sp,
) {
    if (count <= 0) return
    Box(
        modifier = modifier
            .widthIn(min = 20.dp)
            .heightIn(min = 20.dp)
            .background(color, RoundedCornerShape(999.dp))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        ChatyText(
            text = if (count > cap) "$cap+" else count.toString(),
            color = textColor,
            size = textSize,
            weight = FontWeight.W700,
            lineHeight = textSize,
            maxLines = 1,
        )
    }
}

package com.example.chat.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors

/**
 * A designed empty state for a destination that has nothing to show yet.
 *
 * A destination the dock offers must never read as broken: no blank page, no raw exception text.
 * This says what the destination is for and that its content will appear here. It draws no
 * button, because an empty state that offers an action it cannot complete is worse than one that
 * offers none.
 */
@Composable
fun ChatyEmptyState(
    icon: ChatyIconId,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(colors.primary.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            ChatyIcon(icon, semanticLabel = null, color = colors.primary, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(16.dp))
        ChatyText(
            text = title,
            color = colors.foreground,
            size = 17.sp,
            weight = FontWeight.W600,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        ChatyText(
            text = body,
            color = colors.foregroundSecondary,
            size = 14.sp,
            weight = FontWeight.W400,
            textAlign = TextAlign.Center,
        )
    }
}

package com.example.chat.ui.kit.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.kit.ChatyDimens
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.kit.ChatyTextTone
import com.example.chat.ui.theme.LocalAppColors

/**
 * The action lane of a Chaty header: one row, a fixed height from the dimension tokens, an
 * optional leading control, a title block that takes the remaining width, and the actions.
 *
 * The overflow control is a separate slot outside the action row on purpose. On a narrow window
 * the action row may scroll horizontally (Home already bounds it that way), and an overflow
 * button that scrolls out of reach is the bug that produces. Here it is anchored.
 *
 * The title is a slot rather than a String because the two headers that will use it disagree on
 * what a title is: Home passes a name plus a presence line, a destination passes a label.
 */
@Composable
fun ChatyToolbar(
    modifier: Modifier = Modifier,
    laneHeight: androidx.compose.ui.unit.Dp = ChatyDimens.actionBarHeightDp.dp,
    background: Color = Color.Transparent,
    leading: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    overflow: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(laneHeight)
            .background(background)
            .padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(4.dp))
        }
        if (title != null) {
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                title()
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        if (overflow != null) {
            Spacer(Modifier.width(4.dp))
            overflow()
        }
    }
}

/** Title block for [ChatyToolbar]: one line, ellipsised, with an optional quieter second line. */
@Composable
fun ChatyToolbarTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = LocalAppColors.current.foreground,
    titleSizeSp: Float = 20f,
    titleWeight: FontWeight = FontWeight.W700,
) {
    ChatyText(
        text = title,
        modifier = modifier,
        color = titleColor,
        size = titleSizeSp.sp,
        weight = titleWeight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    if (!subtitle.isNullOrEmpty()) {
        ChatyText(
            text = subtitle,
            tone = ChatyTextTone.Secondary,
            size = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

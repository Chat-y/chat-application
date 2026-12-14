package com.example.chat.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.chat.ui.theme.LocalAppColors

/**
 * One-line conversation preview under a chat title.
 *
 * The row decides three things about that line and nothing else: whether the chat is unread
 * (drawn in the contact name colour), whether something is happening right now (typing or
 * recording, drawn in the success colour and bold), and whether the line is really a draft
 * (a "Draft: " prefix in the danger colour followed by the text). All three were inline in the
 * conversation row; this is the same rule with one owner.
 */
@Composable
fun ChatyPreviewText(
    text: String,
    modifier: Modifier = Modifier,
    unread: Boolean = false,
    active: Boolean = false,
    draftPrefix: String? = null,
    draftText: String? = null,
    size: TextUnit = 13.5.sp,
    primaryColor: Color = LocalAppColors.current.foreground,
    secondaryColor: Color = LocalAppColors.current.foregroundSecondary,
) {
    val colors = LocalAppColors.current
    if (draftText != null && draftPrefix != null) {
        ChatyAnnotatedText(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = colors.error, fontWeight = FontWeight.W700)) { append(draftPrefix) }
                withStyle(SpanStyle(color = secondaryColor)) { append(draftText) }
            },
            modifier = modifier,
            size = size,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    ChatyText(
        text = text,
        modifier = modifier,
        color = when {
            active -> colors.success
            unread -> primaryColor
            else -> secondaryColor
        },
        size = size,
        weight = if (active) FontWeight.W700 else FontWeight.W400,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

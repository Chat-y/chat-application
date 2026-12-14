package com.example.chat.ui.kit

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.example.chat.ui.theme.LocalAppColors

/**
 * The one text primitive for the Chaty UI system.
 *
 * Built on foundation [BasicText], not a Material text, so no Material type scale, colour or
 * inheritance rule can leak into a screen. Colour comes from the active theme through
 * [ChatyTextTone], never from a copied palette, and a caller can still pass an explicit colour
 * for a one-off (a preview thumbnail, a swatch label).
 *
 * Size and weight are nullable on purpose: null means "inherit from the surrounding text style",
 * which is what a caller nesting inside a styled row expects, while a token still wins when given.
 * Nothing calls this yet; screens migrate one at a time.
 */
enum class ChatyTextTone {
    Primary,
    Secondary,
    Tertiary,
    Accent,
    OnAccent,
    Error,
    Success,
    Warning,
    Link,
    Disabled,
}

/** Resolves a tone against the active theme. The only place a text colour is chosen. */
@Composable
fun chatyTextColor(tone: ChatyTextTone): Color {
    val colors = LocalAppColors.current
    return when (tone) {
        ChatyTextTone.Primary -> colors.foreground
        ChatyTextTone.Secondary -> colors.foregroundSecondary
        ChatyTextTone.Tertiary -> colors.foregroundTertiary
        ChatyTextTone.Accent -> colors.accent
        ChatyTextTone.OnAccent -> colors.onAccent
        ChatyTextTone.Error -> colors.error
        ChatyTextTone.Success -> colors.success
        ChatyTextTone.Warning -> colors.warning
        ChatyTextTone.Link -> colors.link
        ChatyTextTone.Disabled -> colors.disabledForeground
    }
}

@Composable
fun ChatyText(
    text: String,
    modifier: Modifier = Modifier,
    tone: ChatyTextTone = ChatyTextTone.Primary,
    size: TextUnit? = null,
    weight: FontWeight? = null,
    lineHeight: TextUnit? = null,
    letterSpacing: TextUnit? = null,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    color: Color = chatyTextColor(tone),
    /**
     * The semantic role, which wins over [size], [weight], [lineHeight] and [letterSpacing] when
     * given. A screen should pass a role; the individual overrides stay for the handful of genuinely
     * bespoke pieces (the call timer, the QR caption) and for a migration that has not reached a
     * call site yet.
     */
    role: ChatyTypeRole? = null,
    /** Theme and user text scale, folded in the same way the geometry resolver folds it. */
    fontScale: Float = 1f,
) {
    val resolved = resolveChatyTextRole(role, fontScale, size, weight, lineHeight, letterSpacing)
    BasicText(
        text = text,
        modifier = modifier,
        style = chatyTextStyle(color, resolved.size, resolved.weight, resolved.lineHeight, resolved.tracking, textAlign),
        overflow = overflow,
        softWrap = true,
        maxLines = maxLines,
        minLines = minLines,
    )
}

/** Annotated variant, for the one place a row needs two styles in one line (a draft prefix). */
@Composable
fun ChatyAnnotatedText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    tone: ChatyTextTone = ChatyTextTone.Primary,
    size: TextUnit? = null,
    weight: FontWeight? = null,
    lineHeight: TextUnit? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    color: Color = chatyTextColor(tone),
    /** The semantic role, which wins over [size], [weight] and [lineHeight], as in [ChatyText]. */
    role: ChatyTypeRole? = null,
    /** Theme and user text scale, folded exactly as [ChatyText] folds it. */
    fontScale: Float = 1f,
) {
    val resolved = resolveChatyTextRole(role, fontScale, size, weight, lineHeight, null)
    BasicText(
        text = text,
        modifier = modifier,
        style = chatyTextStyle(color, resolved.size, resolved.weight, resolved.lineHeight, resolved.tracking, textAlign),
        overflow = overflow,
        softWrap = true,
        maxLines = maxLines,
    )
}

/**
 * A role folded over a call site's own overrides: the role wins wherever it has a value, and the
 * caller's value stands in where it does not. This is the single precedence rule for kit text, so a
 * primitive cannot grow its own.
 */
internal data class ChatyResolvedText(
    val size: TextUnit?,
    val weight: FontWeight?,
    val lineHeight: TextUnit?,
    val tracking: TextUnit?,
)

/**
 * The one place a [ChatyTypeRole] is resolved for text. [ChatyText] and [ChatyAnnotatedText] both
 * come through here; [ChatyTimestampLabel] gets the same rule by delegating to [ChatyText], so no
 * primitive repeats the scale arithmetic.
 */
internal fun resolveChatyTextRole(
    role: ChatyTypeRole?,
    fontScale: Float,
    size: TextUnit? = null,
    weight: FontWeight? = null,
    lineHeight: TextUnit? = null,
    letterSpacing: TextUnit? = null,
): ChatyResolvedText = ChatyResolvedText(
    size = role?.size(fontScale) ?: size,
    weight = role?.weight() ?: weight,
    lineHeight = role?.lineHeight(fontScale) ?: lineHeight,
    tracking = role?.tracking() ?: letterSpacing,
)

private fun chatyTextStyle(
    color: Color,
    size: TextUnit?,
    weight: FontWeight?,
    lineHeight: TextUnit?,
    letterSpacing: TextUnit?,
    textAlign: TextAlign?,
): TextStyle = TextStyle(
    color = color,
    fontSize = size ?: TextUnit.Unspecified,
    fontWeight = weight,
    lineHeight = lineHeight ?: TextUnit.Unspecified,
    letterSpacing = letterSpacing ?: TextUnit.Unspecified,
    textAlign = textAlign ?: TextAlign.Unspecified,
)

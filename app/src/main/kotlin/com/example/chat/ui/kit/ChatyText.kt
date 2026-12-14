package com.example.chat.ui.kit

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.sp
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

/**
 * The appearance layer's typography, in the four pieces the kit needs.
 *
 * `ChatyTypography.apply` bakes the chosen font family, weight, italic and letter-spacing delta into
 * Material's fifteen slots, and a Material `Text` inherits them. A `BasicText` inherits nothing, so
 * before this the kit's text dropped the user's chosen font and tracking on every surface migrated
 * to it: the glyphs came out in the default family at the role's weight, and a single-weight family
 * had its bold synthesised.
 *
 * The values are provided by the appearance layer, from the same resolution that builds the Material
 * slots, rather than read back out of Material: the kit must not import a Material surface. The
 * default is empty, which renders exactly as the kit did before this existed.
 */
internal data class ChatyTextAppearance(
    val family: FontFamily? = null,
    val weight: FontWeight? = null,
    val italic: Boolean = false,
    /** The appearance letter-spacing delta, additive to a role's or a caller's own tracking. */
    val letterSpacingDelta: Float = 0f,
    /** Weights the family actually declares. Empty means a platform family: ask for anything. */
    val declaredWeights: Set<Int> = emptySet(),
)

/**
 * Where the appearance layer hands the kit the typography it resolved.
 *
 * Provided once, at the same place the Material typography is built, so both readers consume one
 * resolution. No provider means the default above, which is the kit's behaviour without this feature.
 */
internal val LocalChatyTextAppearance = staticCompositionLocalOf { ChatyTextAppearance() }

/** The weights a family actually declares, so the kit never asks for one it does not have. */
private fun declaredWeightsOf(family: FontFamily?): Set<Int> =
    (family as? FontListFontFamily)
        ?.fonts
        ?.map { it.weight.weight }
        ?.toSet()
        .orEmpty()

@Composable
internal fun chatyTextAppearance(): ChatyTextAppearance {
    val provided = LocalChatyTextAppearance.current
    return remember(provided) {
        if (provided.declaredWeights.isEmpty()) {
            provided.copy(declaredWeights = declaredWeightsOf(provided.family))
        } else {
            provided
        }
    }
}

/**
 * The weight to ask the renderer for.
 *
 * A family with one face cannot serve another weight, and Compose answers by synthesising a bold,
 * which is the thick, struck look this defect produced. So the requested weight snaps to the
 * nearest one the family declares: Bebas Neue is declared at 900 and a user's custom font at 400, so
 * both render as the face was designed instead of as a fake bold of it. A platform family declares
 * every weight, so nothing snaps there and synthesis stays available where it is normal.
 */
private fun snapToDeclaredWeight(requested: FontWeight?, declared: Set<Int>): FontWeight? {
    if (requested == null || declared.isEmpty() || requested.weight in declared) return requested
    val nearest = declared.minByOrNull { kotlin.math.abs(it - requested.weight) } ?: return requested
    return FontWeight(nearest)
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
    val appearance = chatyTextAppearance()
    BasicText(
        text = text,
        modifier = modifier,
        style = chatyTextStyle(
            color, resolved.size, resolved.weight, resolved.lineHeight, resolved.tracking, textAlign, appearance,
        ),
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
    val appearance = chatyTextAppearance()
    BasicText(
        text = text,
        modifier = modifier,
        style = chatyTextStyle(
            color, resolved.size, resolved.weight, resolved.lineHeight, resolved.tracking, textAlign, appearance,
        ),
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
    appearance: ChatyTextAppearance,
): TextStyle = TextStyle(
    color = color,
    fontFamily = appearance.family,
    fontSize = size ?: TextUnit.Unspecified,
    // A role or an explicit weight still wins; the appearance weight is the fallback a Material
    // slot would have supplied. Then the family's own weights decide, so nothing is synthesised.
    fontWeight = snapToDeclaredWeight(weight ?: appearance.weight, appearance.declaredWeights),
    fontStyle = if (appearance.italic) FontStyle.Italic else null,
    lineHeight = lineHeight ?: TextUnit.Unspecified,
    // Additive, exactly as ChatyTypography.apply adds the delta to each slot's own tracking.
    letterSpacing = ((if (letterSpacing?.type == TextUnitType.Sp) letterSpacing.value else 0f) +
        appearance.letterSpacingDelta).sp,
    textAlign = textAlign ?: TextAlign.Unspecified,
)

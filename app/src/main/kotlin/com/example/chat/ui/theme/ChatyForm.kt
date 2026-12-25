package com.example.chat.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.chat.core.theme.ThemeConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * What a theme changes besides colour: the silhouette of rows, avatars, bubbles and actions, the
 * dock, and the typeface. Colours stay in [ThemeConfig]; the form is derived from the saved theme
 * ID, so nothing new is stored and an existing choice is never rewritten.
 */
enum class ChatyFormId {
    /** Even, continuous-looking corners on every surface. The default pair. */
    Speech,
    /** Separate, very round cards. */
    Soft,
    /** Full capsules. */
    Capsule,
    /** Small radii and hairline joins. */
    Crisp,
    /** Flat list, round portraits, tailed bubbles. */
    Classic,
    /** Round tiles, and a clear bar the page passes behind. */
    Glass,
}

fun chatyFormIdFor(themeId: String): ChatyFormId = when (themeId) {
    "sunset", "lavender", "rose", "violet_night" -> ChatyFormId.Soft
    "forest", "sage", "coffee", "burgundy" -> ChatyFormId.Capsule
    "monochrome_dark", "monochrome_light", "graphite", "paper", "daylight", "arctic", "amoled", "high_contrast" -> ChatyFormId.Crisp
    "whatsapp_ios_light", "whatsapp_ios_dark" -> ChatyFormId.Classic
    "liquid_glass", "liquid_glass_dark" -> ChatyFormId.Glass
    else -> ChatyFormId.Speech
}

@Immutable
data class ChatyForm(
    val id: ChatyFormId,
    /** Corners at the ends of a group, and where two tiles meet. */
    val groupOuter: Dp,
    val groupInner: Dp,
    val groupGap: Dp,
    val listInset: Dp,
    /** False keeps the plain list with dividers. */
    val tiles: Boolean,
    val bubbleOuter: Dp,
    val bubbleInner: Dp,
    val bubbleTail: Dp,
    val dockFloating: Boolean,
) {
    val dockHeight: Dp get() = if (dockFloating) 64.dp else 62.dp
    /** Space a page keeps clear for the dock. */
    val dockReserve: Dp get() = if (dockFloating) dockHeight + 18.dp else dockHeight

    fun tileShape(first: Boolean, last: Boolean): Shape {
        val top = if (first) groupOuter else groupInner
        val bottom = if (last) groupOuter else groupInner
        return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
    }

    fun avatarShape(size: Dp): Shape = when (id) {
        ChatyFormId.Speech -> RoundedCornerShape(size * 0.36f)
        ChatyFormId.Glass -> CircleShape
        ChatyFormId.Soft -> RoundedCornerShape(size * 0.38f)
        ChatyFormId.Crisp -> RoundedCornerShape(size * 0.2f)
        ChatyFormId.Capsule, ChatyFormId.Classic -> CircleShape
    }

    /** Tonal box behind a settings or call glyph. */
    fun wellShape(size: Dp): Shape = when (id) {
        ChatyFormId.Speech -> RoundedCornerShape(size * 0.32f)
        ChatyFormId.Glass -> CircleShape
        ChatyFormId.Soft -> RoundedCornerShape(size * 0.42f)
        ChatyFormId.Crisp -> RoundedCornerShape(size * 0.18f)
        ChatyFormId.Capsule, ChatyFormId.Classic -> CircleShape
    }

    /** Floating and send actions. */
    val actionShape: Shape get() = when (id) {
        ChatyFormId.Speech -> RoundedCornerShape(20.dp)
        ChatyFormId.Glass -> CircleShape
        ChatyFormId.Soft -> RoundedCornerShape(24.dp)
        ChatyFormId.Crisp -> RoundedCornerShape(12.dp)
        ChatyFormId.Capsule, ChatyFormId.Classic -> CircleShape
    }
}

/** The chosen Home template, so its shapes reach every screen. */
val LocalHomeStyle = compositionLocalOf { "" }

/** Shapes a Home template brings with it. Null leaves them to the theme. */
fun chatyFormIdForHomeStyle(style: String): ChatyFormId? = when (style.trim().lowercase()) {
    "material expressive" -> ChatyFormId.Soft
    "minimal" -> ChatyFormId.Crisp
    "liquid glass" -> ChatyFormId.Glass
    else -> null
}

fun chatyFormOf(config: ThemeConfig, homeStyle: String = ""): ChatyForm {
    // The corner slider in the theme editor still scales every group.
    val k = (config.cornerRadius / 16.0).coerceIn(0.0, 1.6).toFloat()
    // Owner, 2026-12-25: a theme changes colours only. Shapes now come from the layout template (Home style) and
    // otherwise stay the default, whatever theme is picked. Previous: ?: chatyFormIdFor(config.id)
    return when (val id = chatyFormIdForHomeStyle(homeStyle) ?: ChatyFormId.Speech) {
        ChatyFormId.Speech -> ChatyForm(id, 26.dp * k, 7.dp * k, 3.dp, 12.dp, true, 20.dp, 7.dp, 4.dp, true)
        ChatyFormId.Glass -> ChatyForm(id, 28.dp * k, 6.dp * k, 2.dp, 12.dp, true, 22.dp, 8.dp, 6.dp, true)
        ChatyFormId.Soft -> ChatyForm(id, 28.dp * k, 28.dp * k, 7.dp, 14.dp, true, 24.dp, 12.dp, 12.dp, true)
        ChatyFormId.Capsule -> ChatyForm(id, 38.dp * k, 38.dp * k, 6.dp, 12.dp, true, 22.dp, 18.dp, 18.dp, true)
        ChatyFormId.Crisp -> ChatyForm(id, 12.dp * k, 2.dp * k, 1.dp, 10.dp, true, 10.dp, 3.dp, 2.dp, false)
        ChatyFormId.Classic -> ChatyForm(id, 14.dp * k, 0.dp, 1.dp, 0.dp, false, 20.dp, 5.dp, 0.dp, false)
    }
}

val LocalChatyForm = compositionLocalOf { chatyFormOf(com.example.chat.core.theme.ThemePresets.getSystemDefaultTheme(true)) }

/**
 * Space the bottom bar covers on a root page. Zero where the page already ends above the bar; in the glass
 * form the page runs underneath, so each list ends with this much room.
 */
val LocalDockClearance = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** Tile fill that stays distinct from the page in both brightnesses. */
fun chatyTileArgb(config: ThemeConfig): Long = if (config.isDark) config.cardColor else config.surfaceColor

/** Backend placeholder, not a colour the person picked. */
private const val PlaceholderAvatarArgb = 0xFF6366F1L

@Immutable
data class AvatarTone(val container: Color, val content: Color)

/**
 * Letters step round the hue circle by the golden angle, so neighbours in a list rarely look
 * alike. The first letter decides, which keeps one person the same colour in Chats and Calls.
 */
fun chatyAvatarTone(initials: String, dark: Boolean): AvatarTone {
    val first = initials.trim().ifEmpty { "U" }.codePointAt(0)
    val hue = (232.0 + (Character.toUpperCase(first) - 'A'.code) * 137.50776).mod(360.0)
    return if (dark) AvatarTone(oklch(0.40, 0.075, hue), oklch(0.92, 0.055, hue))
    else AvatarTone(oklch(0.87, 0.065, hue), oklch(0.34, 0.085, hue))
}

/** A saved avatar colour wins. Only the shared placeholder is replaced by a tone. */
fun chatyAvatarToneOrNull(color: Color, initials: String, dark: Boolean): AvatarTone? =
    if (color == Color(PlaceholderAvatarArgb)) chatyAvatarTone(initials, dark) else null

private fun oklch(l: Double, chroma: Double, hue: Double): Color {
    val a = chroma * cos(hue * PI / 180); val b = chroma * sin(hue * PI / 180)
    val x = (l + 0.3963377774 * a + 0.2158037573 * b).pow(3)
    val y = (l - 0.1055613458 * a - 0.0638541728 * b).pow(3)
    val z = (l - 0.0894841775 * a - 1.2914855480 * b).pow(3)
    fun ch(v: Double): Float {
        val c = v.coerceIn(0.0, 1.0)
        return (if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055).toFloat()
    }
    return Color(
        ch(4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z),
        ch(-1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z),
        ch(-0.0041960863 * x - 0.7034186147 * y + 1.7076147010 * z),
    )
}

package com.example.chat.ui.icons

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.res.painterResource
import com.example.chat.core.preferences.ChatyPreferencesController
import androidx.compose.ui.graphics.Color

/** The icon pack in use, from the saved universal.iconTheme preference. */
val LocalChatyIconTheme = compositionLocalOf { ChatyIconThemeId.original }
val LocalChatyIconVariants = compositionLocalOf<Map<String, String>> { emptyMap() }

/** Observes global and per-icon preferences and provides them to every ChatyIcon descendant. */
@Composable
fun ProvideChatyIconTheme(preferences: ChatyPreferencesController, content: @Composable () -> Unit) {
    var version by remember(preferences) { mutableIntStateOf(0) }
    DisposableEffect(preferences) {
        val l: () -> Unit = { version += 1 }
        preferences.addListener(l)
        onDispose { preferences.removeListener(l) }
    }
    @Suppress("UNUSED_EXPRESSION") version
    val theme = ChatyIconThemeId.fromString(preferences.universal.iconTheme)
    val variants = preferences.universal.iconVariants
    CompositionLocalProvider(
        LocalChatyIconTheme provides theme,
        LocalChatyIconVariants provides variants,
        content = content,
    )
}

/**
 * An icon in the chosen pack, tinted with [color] or the current content colour. [selected] shows the filled drawing
 * for navigation icons. Changing the pack preference redraws every icon at once.
 */
@Composable
fun ChatyIcon(
    icon: ChatyIconId,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color? = null,
    themeOverride: ChatyIconThemeId? = null,
    semanticLabel: String? = null,
    selected: Boolean = false,
) {
    val theme = themeOverride
        ?: LocalChatyIconVariants.current[icon.name]?.let(ChatyIconThemeId::fromString)
        ?: LocalChatyIconTheme.current
    Icon(
        painter = painterResource(ChatyAssetIcons.drawable(theme, icon, selected)),
        contentDescription = semanticLabel?.takeIf { it.isNotEmpty() },
        tint = color ?: LocalContentColor.current,
        modifier = modifier.then(Modifier.size(size)),
    )
}

/** Port of ChatyAnimatedIcon: scale to 0.93 on press over 160ms with Cubic(0.23, 1, 0.32, 1); onTap fires on release. */
@Composable
fun ChatyAnimatedIcon(
    icon: ChatyIconId,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color? = null,
    themeOverride: ChatyIconThemeId? = null,
    onTap: (() -> Unit)? = null,
    tooltip: String? = null,
) {
    var pressed by remember { mutableStateOf(false) }
    val reducedMotion = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = tween(if (reducedMotion) 0 else 160, easing = CubicBezierEasing(0.23f, 1.0f, 0.32f, 1.0f)),
        label = "chatyIconScale",
    )
    val gesture = if (onTap != null) Modifier.pointerInput(onTap) {
        detectTapGestures(
            onPress = {
                pressed = true
                val released = tryAwaitRelease()
                pressed = false
                if (released) onTap()
            },
        )
    } else Modifier
    ChatyIcon(icon, modifier.then(gesture).scale(s), size, color, themeOverride, tooltip)
}

/** Port of main_navigation_shell._registryIconIdForNavDestination; null keeps the template glyph. */
fun chatyIconIdForNavDestination(destinationId: String): ChatyIconId? = when (destinationId) {
    "chats" -> ChatyIconId.chats
    "updates" -> ChatyIconId.updates
    "calls" -> ChatyIconId.calls
    "tasks" -> ChatyIconId.tasks
    "settings" -> ChatyIconId.settings
    "groups" -> ChatyIconId.groups
    "desktop" -> ChatyIconId.desktop
    else -> null
}

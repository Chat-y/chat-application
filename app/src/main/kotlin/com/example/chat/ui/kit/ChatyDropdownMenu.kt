package com.example.chat.ui.kit

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.chat.ui.theme.LocalAppColors

/** One presentation mapping for the root, navigation shell, and real previews. */
fun referenceLayoutStyleFor(mode: com.example.chat.core.theme.AppNavigationMode): ReferenceLayoutStyle = when (mode) {
    com.example.chat.core.theme.AppNavigationMode.oneUi -> ReferenceLayoutStyle.Default
    com.example.chat.core.theme.AppNavigationMode.topWhatsAppBar -> ReferenceLayoutStyle.Old
    com.example.chat.core.theme.AppNavigationMode.iosStyle -> ReferenceLayoutStyle.Ios
    else -> ReferenceLayoutStyle.Other
}

val LocalReferenceLayoutPresentation = androidx.compose.runtime.staticCompositionLocalOf { ReferenceLayoutPresentation() }

/** Content-sized popup, bounded to the device width and 80% of its available height.
 * Intrinsic width prevents weighted menu labels from expanding to the full popup constraint.
 * Foundation handles scrolling and Popup handles Back/outside dismissal.
 */
/** Session-scoped scroll memory for menus that opt in via rememberKey: reopening
 *  lands on the same option area instead of the top (user directive: reopen from
 *  the last used option, not from the start). */
private val chatyMenuScrollMemory = HashMap<String, Int>()

@Composable
fun ChatyDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    rememberKey: String? = null,
    shape: Shape = ChatyModalShape,
    containerColor: Color = androidx.compose.ui.graphics.lerp(LocalAppColors.current.surface, LocalAppColors.current.primary, 0.035f),
    border: BorderStroke? = null,
    // Keep existing menus below; bottom-anchored controls opt into above fallback.
    preferBelow: Boolean = true,
    // Previous shared fallback: Color.Black. Use the current theme shadow token.
    shadowColor: Color = LocalAppColors.current.shadow,
    // A dimmed layer behind the menu that blocks the screen and closes the menu on tap, like a modal.
    blocker: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val presentation = LocalReferenceLayoutPresentation.current
    val menuVisibility = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    menuVisibility.targetState = expanded
    if (!menuVisibility.currentState && !menuVisibility.targetState) return
    // Existing callers using the shared default shape opt into the active layout.
    // An explicit custom shape remains the caller's choice.
    val effectiveShape = if (shape == ChatyModalShape)
        androidx.compose.foundation.shape.RoundedCornerShape(presentation.menuCornerDp.dp) else shape
    val (adaptiveWidthDp, adaptiveHeightDp) = rememberAdaptiveWindowSize()
    val maxMenuWidth = (adaptiveWidthDp.dp - 16.dp).coerceAtLeast(1.dp)
    var availableBelowPx by remember { androidx.compose.runtime.mutableIntStateOf(Int.MAX_VALUE) }
    val density = LocalDensity.current
    val maxMenuHeight = minOf((adaptiveHeightDp.dp * 0.8f), with(density) { availableBelowPx.toDp() }).coerceAtLeast(1.dp)
    val margin = with(LocalDensity.current) { 8.dp.roundToPx() }
    // User directive: the menu scales/fades out from the tapped anchor, not a
    // fixed corner. The position provider reports where the anchor's centre falls
    // inside the placed popup; that point becomes the transform origin.
    var menuTransformOrigin by remember { mutableStateOf(TransformOrigin.Center) }
    val position = remember(margin, preferBelow) {
        ChatyMenuPositionProvider(margin, preferBelow = preferBelow, onAvailableHeight = { availableBelowPx = it }) { ox, oy -> menuTransformOrigin = TransformOrigin(ox, oy) }
    }
    val menuScrollState = remember(rememberKey) { ScrollState(rememberKey?.let { chatyMenuScrollMemory[it] } ?: 0) }
    if (rememberKey != null) {
        LaunchedEffect(menuScrollState.value) { chatyMenuScrollMemory[rememberKey] = menuScrollState.value }
    }
    if (blocker) {
        val scrim by androidx.compose.animation.core.animateFloatAsState(if (expanded) 1f else 0f,
            androidx.compose.animation.core.tween(if (presentation.menuEnterMs == 0) 0 else 220), label = "menuBlocker")
        // Placed at the window's own corner, not the button's, so the dim layer covers the whole screen.
        Popup(popupPositionProvider = ChatyWindowOriginPosition, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = scrim }
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onDismissRequest() },
            )
        }
    }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visibleState = menuVisibility,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(presentation.menuEnterMs)) +
                androidx.compose.animation.scaleIn(
                    // Grows out of the control that opened it. Disabled motion still arrives at once.
                    ChatySprings.arrive.specOrSnap(reduceMotion = presentation.menuEnterMs == 0),
                    initialScale = 0.88f, transformOrigin = menuTransformOrigin),
            exit = if (presentation.menuEnterMs == 0) androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(presentation.menuExitMs))
                // Stays on screen while the cell shrinks back into the control, then fades at the very end.
                else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(240, easing = { ((it - 0.7f) / 0.3f).coerceIn(0f, 1f) })),
        ) {
        // Cell division: the menu buds off the control that opened it as a small round cell and swells into the
        // menu; on close it shrinks back into the control, as if fusing.
        val budStill = presentation.menuEnterMs == 0
        val budState = transition.animateFloat(
            transitionSpec = {
                if (targetState == androidx.compose.animation.EnterExitState.Visible) androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 380f)
                else androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutLinearInEasing)
            }, label = "menuBud",
        ) { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
        val bud by budState
        val reveal = remember(budState) { ChatyMenuReveal(budState, budStill) }
        val budShape = remember(menuTransformOrigin, effectiveShape, bud, budStill) {
            if (budStill || bud >= 0.999f) effectiveShape else ChatyBudRevealShape(effectiveShape, menuTransformOrigin, bud)
        }
        Column(
            modifier.shadow(8.dp, budShape, ambientColor = shadowColor, spotColor = shadowColor).clip(budShape)
                .background(containerColor)
                .border(border ?: BorderStroke(1.dp, colors.border), budShape)
                .widthIn(max = maxMenuWidth)
                .width(IntrinsicSize.Max)
                .heightIn(max = maxMenuHeight)
                .verticalScroll(menuScrollState)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) { CompositionLocalProvider(LocalChatyMenuReveal provides reveal) { content() } }
        }
    }
}

/** A single 48dp touch target; caller-owned text/icon content and actions stay unchanged. */
@Composable
fun ChatyDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
) {
    val colors = LocalAppColors.current
    val rowShape = androidx.compose.foundation.shape.RoundedCornerShape(
        LocalReferenceLayoutPresentation.current.menuCornerDp.coerceAtMost(12).dp)
    // Each row buds in after the one above it as the menu cell swells, and fuses back first on close.
    val reveal = LocalChatyMenuReveal.current
    val revealIndex = remember(reveal) { reveal?.let { it.next++ } ?: 0 }
    val revealModifier = if (reveal == null || reveal.still) Modifier else Modifier.graphicsLayer {
        val p = ((reveal.progress.value - revealIndex * 0.07f) / 0.55f).coerceIn(0f, 1f)
        alpha = p; scaleX = 0.86f + 0.14f * p; scaleY = scaleX; translationY = (1f - p) * -10.dp.toPx()
    }
    CompositionLocalProvider(LocalContentColor provides if (enabled) colors.foreground else colors.disabledForeground) {
        Row(
            modifier.then(revealModifier).defaultMinSize(minHeight = 48.dp)
                .clip(rowShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingIcon?.let { it(); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) { text() }
            trailingIcon?.let { Spacer(Modifier.width(12.dp)); it() }
        }
    }
}

/** Keeps menus on screen and flips above the anchor when there is no room below. */
internal class ChatyMenuPositionProvider(
    private val margin: Int,
    private val preferBelow: Boolean = false,
    private val onAvailableHeight: ((Int) -> Unit)? = null,
    private val onOrigin: ((Float, Float) -> Unit)? = null,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val preferredX = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.left
            else anchorBounds.right - popupContentSize.width
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
        val below = anchorBounds.bottom + margin
        val belowSpace = (windowSize.height - below - margin).coerceAtLeast(1)
        val aboveSpace = (anchorBounds.top - 2 * margin).coerceAtLeast(1)
        onAvailableHeight?.invoke(if (preferBelow) belowSpace else maxOf(belowSpace, aboveSpace))
        val preferredY = if (preferBelow || below + popupContentSize.height <= windowSize.height - margin) below
            else anchorBounds.top - popupContentSize.height - margin
        val placed = IntOffset(preferredX.coerceIn(margin, maxX), preferredY.coerceIn(margin, if (preferBelow) (windowSize.height - margin).coerceAtLeast(margin) else maxY))
        if (onOrigin != null && popupContentSize.width > 0 && popupContentSize.height > 0) {
            val anchorCenterX = (anchorBounds.left + anchorBounds.right) / 2f
            val originX = ((anchorCenterX - placed.x) / popupContentSize.width).coerceIn(0f, 1f)
            // Below the anchor the menu grows downward from it; above, upward.
            val originY = if (placed.y >= anchorBounds.bottom) 0f else 1f
            onOrigin(originX, originY)
        }
        return placed
    }
}


/** The menu's own shape, cut to a circle that grows from the control's point until it covers the whole menu. */
internal class ChatyBudRevealShape(
    private val base: Shape,
    private val origin: TransformOrigin,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                               density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val ox = size.width * origin.pivotFractionX
        val oy = size.height * origin.pivotFractionY
        val far = listOf(androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f),
            androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height))
            .maxOf { (it - androidx.compose.ui.geometry.Offset(ox, oy)).getDistance() }
        val start = with(density) { 14.dp.toPx() }
        val r = start + (far - start) * progress.coerceIn(0f, 1f)
        val circle = androidx.compose.ui.graphics.Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset(ox, oy), r))
        }
        val shapePath = androidx.compose.ui.graphics.Path().apply {
            when (val o = base.createOutline(size, layoutDirection, density)) {
                is androidx.compose.ui.graphics.Outline.Rectangle -> addRect(o.rect)
                is androidx.compose.ui.graphics.Outline.Rounded -> addRoundRect(o.roundRect)
                is androidx.compose.ui.graphics.Outline.Generic -> addPath(o.path)
            }
        }
        val out = androidx.compose.ui.graphics.Path()
        out.op(shapePath, circle, androidx.compose.ui.graphics.PathOperation.Intersect)
        return androidx.compose.ui.graphics.Outline.Generic(out)
    }
}


/**
 * The same budding reveal for any surface: [progress] 0 is a small round cell at [origin] (fractions of the
 * surface), 1 is the whole shape. Used where a control grows out of a header button.
 */
fun Modifier.chatyBudReveal(progress: () -> Float, origin: TransformOrigin, base: Shape = androidx.compose.ui.graphics.RectangleShape): Modifier =
    this.graphicsLayer {
        val p = progress()
        if (p < 0.999f) {
            shape = ChatyBudRevealShape(base, origin, p)
            clip = true
        }
    }

internal class ChatyMenuReveal(val progress: androidx.compose.runtime.State<Float>, val still: Boolean) { var next = 0 }
internal val LocalChatyMenuReveal = androidx.compose.runtime.staticCompositionLocalOf<ChatyMenuReveal?> { null }

/** Puts a popup at the window's top left corner, whatever its anchor. */
internal object ChatyWindowOriginPosition : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset = IntOffset.Zero
}

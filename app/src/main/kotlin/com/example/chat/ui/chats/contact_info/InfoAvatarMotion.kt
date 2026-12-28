package com.example.chat.ui.chats.contact_info

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.chat.ui.navigation.ReferenceLayoutMetrics as Metrics
import com.example.chat.ui.kit.ChatyMotionTokens
import com.example.chat.ui.theme.LocalAppColors

/** Presentation only. Scroll is already owned by the details screen; no list/data state changes. */
@Composable
internal fun infoHeaderFraction(scroll: ScrollState, measuredHeaderPx: Float): State<Float> {
    return remember(scroll, measuredHeaderPx) { derivedStateOf {
        // Short content still reaches the compact state at its real maximum scroll.
        val range = minOf(measuredHeaderPx, scroll.maxValue.toFloat())
        if (range <= 0f) 0f else (scroll.value / range).coerceIn(0f, 1f)
    } }
}

/** Same existing URL, a bounded Coil request, and layer-only scroll movement. */
@Composable
internal fun InfoAvatarHero(
    identity: Any,
    url: String?,
    initials: String,
    avatarColor: Color,
    name: String,
    collapsedSize: androidx.compose.ui.unit.Dp,
    fraction: State<Float>,
    badge: (@Composable () -> Unit)? = null,
    /** How far the person has pulled down at the top, in pixels; a long pull opens the photo. */
    pull: State<Float>? = null,
    /** When set, a tap or a long pull opens the photo in the full-screen viewer instead of growing in place. */
    onOpen: (() -> Unit)? = null,
    /** When set, the photo hands over to the flying copy as soon as the page scrolls. */
    flight: InfoFlight? = null,
    scroll: ScrollState? = null,
) {
    val reduced = com.example.chat.ui.kit.rememberChatyReduceMotion() ||
        com.example.chat.ui.theme.LocalThemeConfig.current.animationLevel <= 0.0
    var expanded by remember(identity) { mutableStateOf(false) }
    var dragDistance by remember(identity) { mutableFloatStateOf(0f) }
    androidx.activity.compose.BackHandler(expanded) { expanded = false }
    val density = LocalDensity.current
    val openAt = with(density) { 96.dp.toPx() }
    if (pull != null) androidx.compose.runtime.LaunchedEffect(pull) {
        androidx.compose.runtime.snapshotFlow { pull.value }.collect { if (it >= openAt && !expanded) { if (onOpen != null) onOpen() else expanded = true } }
    }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val wide = maxWidth.coerceAtMost(Metrics.identityExpandedMaxWidthDp.dp)
        // The same outline this person has everywhere else in the app.
        // Always a true circle here (owner, 2026-12-25): the squircle looked uneven on contact info.
        val restingCorner = collapsedSize / 2
        val width by animateDpAsState(if (expanded) wide else collapsedSize,
            tween(if (reduced) 0 else ChatyMotionTokens.BASE_MS, easing = ChatyMotionTokens.enter), label = "infoAvatarWidth")
        val height by animateDpAsState(if (expanded) wide.coerceAtMost(Metrics.identityExpandedMaxHeightDp.dp) else collapsedSize,
            tween(if (reduced) 0 else ChatyMotionTokens.BASE_MS, easing = ChatyMotionTokens.enter), label = "infoAvatarHeight")
        val corner by animateDpAsState(if (expanded) 0.dp else restingCorner,
            tween(if (reduced) 0 else ChatyMotionTokens.BASE_MS, easing = ChatyMotionTokens.enter), label = "infoAvatarCorner")
        // Decode for the largest displayed state, not every intermediate animation frame.
        val target = with(density) { wide.roundToPx().coerceAtLeast(1) }
        // Drag threshold follows the real displayed hero height, not a fixed phone-only value.
        val dismissThreshold = with(density) { height.toPx().coerceAtLeast(1f) * Metrics.identityDismissFraction }
        val latestDismissThreshold by rememberUpdatedState(dismissThreshold)
        val fallback: @Composable () -> Unit = {
            // Owner, 2026-12-25: the space around the letters showed raw purple when the photo opened. It now takes the
            // avatar's own circle colour, so the open view is one colour. Previous: .background(avatarColor)
            val dark = com.example.chat.ui.theme.LocalThemeConfig.current.isDark
            val tone = com.example.chat.ui.theme.chatyAvatarToneOrNull(avatarColor, initials.ifBlank { "?" }, dark)
            Box(Modifier.fillMaxSize().background(tone?.container ?: avatarColor), contentAlignment = Alignment.Center) {
                com.example.chat.ui.chats.home.HomeAvatar(initials.ifBlank { "?" }, avatarColor,
                    minOf(width, height).value, "circle")
            }
        }
        Box(
            Modifier.size(width, height)
                .then(if (flight != null && scroll != null) Modifier.onGloballyPositioned {
                    if (scroll.value == 0 && !expanded) flight.heroRest = it.windowRect()
                } else Modifier)
                .graphicsLayer {
                    val progress = fraction.value
                    if (flight != null && flight.ready && !reduced && !expanded && progress > 0f) { alpha = 0f; return@graphicsLayer }
                    alpha = 1f
                    scaleX = 1f
                    scaleY = 1f
                    translationY = 0f
                    if (!reduced && expanded) {
                        translationY = dragDistance * 0.35f
                        scaleX = 1f - (dragDistance / (dismissThreshold * 5)).coerceIn(0f, 0.12f)
                        scaleY = scaleX
                    }
                    if (!reduced && !expanded) {
                        val stretch = ((pull?.value ?: 0f) / openAt).coerceIn(0f, 1f)
                        scaleX = 1f - progress * 0.2f + stretch * 0.28f
                        scaleY = scaleX
                        translationY = -progress * Metrics.identityScrollLiftDp.dp.toPx() + stretch * 14.dp.toPx()
                    }
                }
                .then(if (expanded) Modifier.pointerInput(identity) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragDistance >= latestDismissThreshold) expanded = false
                            dragDistance = 0f
                        },
                        onDragCancel = { dragDistance = 0f },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            dragDistance = (dragDistance + amount).coerceAtLeast(0f)
                        },
                    )
                } else Modifier)
                .semantics { stateDescription = if (expanded) "Expanded photo" else "Profile photo" }
                .clickable(role = Role.Button, onClickLabel = if (expanded) "Collapse photo" else "Expand photo") { if (onOpen != null && !expanded) onOpen() else expanded = !expanded },
        ) {
            // Clip only the photograph; the status badge must remain outside the circular mask.
            Box(Modifier.matchParentSize().clip(RoundedCornerShape(corner))) {
                com.example.chat.ui.theme.ChatyAsyncImage(
                    url, "$name photo", Modifier.fillMaxSize(), placeholder = fallback, error = fallback,
                    requestSize = coil.size.Size(target, target),
                )
            }
            // The online dot sits on the circle's lower right edge, not in the empty corner of the square.
            if (badge != null && !expanded) Box(Modifier.align(Alignment.BottomEnd).padding(end = collapsedSize * 0.06f, bottom = collapsedSize * 0.06f)) { badge() }
        }
    }
}

/** Toolbar identity fades in only once the main identity scrolls away. */
@Composable
internal fun InfoToolbarIdentity(name: String, subtitle: String?, url: String?, initials: String,
    color: Color, fraction: State<Float>, modifier: Modifier = Modifier, flight: InfoFlight? = null) {
    val colors = LocalAppColors.current
    val reduced = com.example.chat.ui.kit.rememberChatyReduceMotion() ||
        com.example.chat.ui.theme.LocalThemeConfig.current.animationLevel <= 0.0
    // A threshold keeps invisible duplicate text out of TalkBack traversal.
    // The name glides up into the bar as the big one scrolls away (owner, 2026-12-25), starting half way.
    val visible by remember(fraction) { derivedStateOf { fraction.value >= 0.55f } }
    // With the flight, the bar is always laid out (invisible) so the landing spots are known; the photo and name show
    // only once the flying copies have landed on them.
    val flying = flight != null && !reduced
    if (!visible && !flying) { Spacer(modifier); return }
    // The original name owns accessibility identity. This repeated compact caption is decorative.
    Row(modifier.clearAndSetSemantics { }.graphicsLayer {
        val progress = ((fraction.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
        if (!flying) {
            alpha = if (reduced) 1f else progress
            translationY = if (reduced) 0f else (1f - progress) * Metrics.identityToolbarLiftDp.dp.toPx()
        }
    },
        verticalAlignment = Alignment.CenterVertically) {
        val pixels = with(LocalDensity.current) { Metrics.identityToolbarAvatarDp.dp.roundToPx().coerceAtLeast(1) }
        val fallback: @Composable () -> Unit = {
            com.example.chat.ui.chats.home.HomeAvatar(initials.ifBlank { "?" }, color,
                Metrics.identityToolbarAvatarDp.toFloat(), "circle")
        }
        val landed: Modifier = if (flying) Modifier.graphicsLayer { alpha = if (fraction.value >= 0.999f || flight?.ready != true) (if (fraction.value >= 0.55f) 1f else 0f) else 0f } else Modifier
        Box(Modifier.size(Metrics.identityToolbarAvatarDp.dp)
            .then(if (flight != null) Modifier.onGloballyPositioned { flight.barAvatar = it.windowRect() } else Modifier)
            .then(landed)
            .clip(androidx.compose.foundation.shape.CircleShape)) {
            com.example.chat.ui.theme.ChatyAsyncImage(url, null, Modifier.fillMaxSize(),
                placeholder = fallback, error = fallback, requestSize = coil.size.Size(pixels, pixels))
        }
        Spacer(Modifier.width(Metrics.identityToolbarGapDp.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = colors.foreground, style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                fontWeight = if (flying) androidx.compose.ui.text.font.FontWeight.Bold else null,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.then(if (flight != null) Modifier.onGloballyPositioned { flight.barName = it.windowRect() } else Modifier).then(landed))
            if (!subtitle.isNullOrBlank()) Text(subtitle, color = colors.foregroundSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = if (flying) Modifier.graphicsLayer {
                    val progress = ((fraction.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
                    alpha = progress; translationY = (1f - progress) * 6.dp.toPx()
                } else Modifier)
        }
    }
}

/**
 * Where the photo and name sit when the page is at rest, and where they land in the top bar. Window coordinates.
 * Owner, 2026-12-28 (Telegram recording): the photo and the name must travel into the bar in one continuous
 * movement as you scroll, never fade out in one place and in at another.
 */
@Stable
internal class InfoFlight {
    var root by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    var heroRest by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var nameRest by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var barAvatar by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var barName by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    val ready: Boolean get() = heroRest != null && nameRest != null && barAvatar != null && barName != null
}

internal fun androidx.compose.ui.layout.LayoutCoordinates.windowRect(): androidx.compose.ui.geometry.Rect {
    val p = positionInWindow()
    return androidx.compose.ui.geometry.Rect(p.x, p.y, p.x + size.width, p.y + size.height)
}

/** Eased scroll progress used by every flying piece, so they move together. */
internal fun infoFlightProgress(f: Float): Float = androidx.compose.animation.core.FastOutSlowInEasing.transform(f.coerceIn(0f, 1f))

/**
 * The flying photo and name, drawn above the page. While the page is at rest they are hidden and the real ones show;
 * as soon as you scroll they take over at exactly the same spot, so nothing jumps. The photo stretches a little in
 * the middle of its trip, like a drop of water, and lands as the small round photo in the bar; the name shrinks
 * from the big centred title into the bar's title, letter spacing and all.
 */
@Composable
internal fun InfoFlightOverlay(flight: InfoFlight, scroll: ScrollState, fraction: State<Float>, url: String?, initials: String,
    color: Color, name: String, heroSize: androidx.compose.ui.unit.Dp) {
    val reduced = com.example.chat.ui.kit.rememberChatyReduceMotion() ||
        com.example.chat.ui.theme.LocalThemeConfig.current.animationLevel <= 0.0
    if (reduced || !flight.ready) return
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val big = androidx.compose.material3.MaterialTheme.typography.titleLarge
    val small = androidx.compose.material3.MaterialTheme.typography.titleMedium
    val ratio = (small.fontSize.value / big.fontSize.value).takeIf { it.isFinite() && it > 0f } ?: 0.72f
    Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val pixels = with(density) { heroSize.roundToPx().coerceAtLeast(1) }
        val fallback: @Composable () -> Unit = {
            com.example.chat.ui.chats.home.HomeAvatar(initials.ifBlank { "?" }, color, heroSize.value, "circle")
        }
        Box(Modifier.size(heroSize).graphicsLayer {
            val p = fraction.value
            val hero = flight.heroRest; val bar = flight.barAvatar
            if (p <= 0f || p >= 0.999f || hero == null || bar == null) { alpha = 0f; return@graphicsLayer }
            val e = infoFlightProgress(p)
            val start = androidx.compose.ui.geometry.Offset(hero.center.x, hero.center.y - scroll.value) - flight.root
            val end = bar.center - flight.root
            val c = androidx.compose.ui.geometry.lerp(start, end, e)
            val s = (1f + (bar.width / hero.width.coerceAtLeast(1f) - 1f) * e) * (hero.width / size.width.coerceAtLeast(1f))
            val drop = kotlin.math.sin(Math.PI * e).toFloat()
            scaleX = s * (1f - 0.06f * drop); scaleY = s * (1f + 0.12f * drop)
            translationX = c.x - size.width / 2f; translationY = c.y - size.height / 2f
            shape = androidx.compose.foundation.shape.CircleShape; clip = true
        }) {
            com.example.chat.ui.theme.ChatyAsyncImage(url, null, Modifier.fillMaxSize(), placeholder = fallback, error = fallback,
                requestSize = coil.size.Size(pixels, pixels))
        }
        var textSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        Text(name, color = colors.foreground, style = big, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = with(density) { (flight.nameRest?.width ?: 1000f).toDp() })
                .onSizeChanged { textSize = it }
                .graphicsLayer {
                    val p = fraction.value
                    val rest = flight.nameRest; val bar = flight.barName
                    if (p <= 0f || p >= 0.999f || rest == null || bar == null || textSize.width == 0) { alpha = 0f; return@graphicsLayer }
                    val e = infoFlightProgress(p)
                    val s = 1f + (ratio - 1f) * e
                    val start = androidx.compose.ui.geometry.Offset(rest.center.x, rest.top + textSize.height / 2f - scroll.value) - flight.root
                    val end = androidx.compose.ui.geometry.Offset(bar.left + textSize.width * ratio / 2f, bar.center.y) - flight.root
                    val c = androidx.compose.ui.geometry.lerp(start, end, e)
                    scaleX = s; scaleY = s
                    translationX = c.x - size.width / 2f; translationY = c.y - size.height / 2f
                })
    }
}

package com.example.chat.ui.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import com.example.chat.R
import com.example.chat.core.i18n.rememberAuthCopy
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.ui.core.components.auth.AuthInputPrivacy
import com.example.chat.ui.core.components.auth.ChatyUiTokens
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.kit.rememberChatyReduceMotion
import com.example.chat.ui.kit.specOrSnap
import com.example.chat.ui.theme.ChatyFormId
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm

/** Same corners as the app's other text fields. */
@Composable
internal fun authFieldShape(): Shape =
    RoundedCornerShape(if (LocalChatyForm.current.id == ChatyFormId.Crisp) 8.dp else 18.dp)

/** The launcher icon's chat bubble on a tile in the theme's accent. */
@Composable
fun AuthBrandMark(size: Dp, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    // The app icon itself, in a glass bezel: the accent fading deeper, light along the top edge, the white root mark.
    val shape = RoundedCornerShape(size * 0.3f)
    Box(
        modifier.size(size)
            .shadow(18.dp, shape, ambientColor = colors.primary.copy(alpha = 0.5f), spotColor = colors.primary.copy(alpha = 0.5f))
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(colors.primary, androidx.compose.ui.graphics.lerp(colors.primary, androidx.compose.ui.graphics.Color.Black, 0.45f))))
            .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.45f), androidx.compose.ui.graphics.Color.White.copy(alpha = 0.04f))), shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.18f), androidx.compose.ui.graphics.Color.Transparent), endY = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.5f).toPx() })))
        com.example.chat.ui.settings.appicon.ChatyBrandMark(size = size * 0.62f, color = androidx.compose.ui.graphics.Color.White)
        // Previous: Icon(painterResource(R.drawable.chaty_launch_mark), tint = colors.onPrimary, modifier = Modifier.requiredSize(size * 1.65f))
    }
}

/**
 * Page for every sign-in and sign-up step: a back button that stays put, a large title, then the form in one column.
 * The form scrolls above the keyboard and at any text size. On a wide window the title sits beside the form.
 */
@Composable
fun AuthScreenFrame(
    theme: ThemeConfig,
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    showLegal: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val copy = rememberAuthCopy()
    val colors = LocalAppColors.current
    val still = rememberChatyReduceMotion()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val enter = remember { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(Unit) { enter.animateTo(0f, ChatySprings.page.specOrSnap(still)) }
    val header: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.fillMaxWidth()) {
            Text(title, Modifier.semantics { heading() }, color = authReadable(theme, theme.primaryTextColor),
                fontSize = ChatyUiTokens.text30, lineHeight = 36.sp, fontWeight = FontWeight.W800, letterSpacing = (-0.5).sp)
            subtitle?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = authReadable(theme, theme.secondaryTextColor), fontSize = ChatyUiTokens.text15, lineHeight = 22.sp)
            }
        }
    }
    AuthInputPrivacy {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            val wide = AuthPresentationPolicy.twoPane(maxWidth.value, maxHeight.value, LocalDensity.current.fontScale)
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                    if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        ChatyIcon(ChatyIconId.back, size = 24.dp, color = colors.foreground, semanticLabel = copy("Back"))
                    }
                }
                Row(
                    Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                        translationX = enter.value * 40.dp.toPx() * if (rtl) -1f else 1f
                    },
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (wide) Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(40.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        AuthCellHero(Modifier.fillMaxWidth().height(220.dp), markSize = 72.dp)
                        Spacer(Modifier.height(24.dp))
                        header(Modifier)
                    }
                    Column(
                        Modifier.widthIn(max = ChatyUiTokens.contentMaxWidth).fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp),
                    ) {
                        if (!wide) {
                            // The same living cells as the welcome page, smaller, so every sign-in step belongs together.
                            AuthCellHero(Modifier.fillMaxWidth().height(132.dp), markSize = 56.dp, showChatter = false)
                            Spacer(Modifier.height(8.dp))
                            header(Modifier)
                            Spacer(Modifier.height(24.dp))
                        }
                        content()
                        if (showLegal) AuthLocalLegalFooter(theme)
                    }
                }
            }
        }
    }
}

/** Personal account or one that belongs to an organization. The caller owns the choice. */
@Composable
internal fun AuthAccountTypeSelector(useOrganization: Boolean, onSelect: (Boolean) -> Unit) {
    val copy = rememberAuthCopy()
    val colors = LocalAppColors.current
    val still = rememberChatyReduceMotion()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val place by animateFloatAsState(if (useOrganization) 1f else 0f, ChatySprings.toggle.specOrSnap(still), label = "authAccountType")
    val corner = if (LocalChatyForm.current.id == ChatyFormId.Crisp) 8.dp else 18.dp
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(corner)).background(chatyTileColor()).padding(4.dp)
            .drawBehind {
                val half = size.width / 2f
                val at = if (rtl) 1f - place else place
                val round = CornerRadius((corner - 4.dp).toPx())
                drawRoundRect(colors.primary, Offset(half * at, 0f), Size(half, size.height), round)
            }.selectableGroup(),
    ) {
        for (organization in listOf(false, true)) {
            val selected = organization == useOrganization
            val ink = if (selected) colors.onPrimary else colors.foregroundSecondary
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(corner - 4.dp))
                    .selectable(selected, role = Role.Tab) { onSelect(organization) }.padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                ChatyIcon(if (organization) ChatyIconId.organization else ChatyIconId.profile, size = 20.dp, color = ink)
                Text(if (organization) copy("Organization") else copy("Personal"), Modifier.padding(start = 8.dp),
                    color = ink, fontSize = ChatyUiTokens.text14, fontWeight = FontWeight.W700, textAlign = TextAlign.Center)
            }
        }
    }
}

internal enum class AuthNoticeTone { Neutral, Success, Error }

/** One message on a tinted tile, read aloud when it appears. */
@Composable
internal fun AuthNotice(message: String, theme: ThemeConfig, tone: AuthNoticeTone, modifier: Modifier = Modifier, icon: ChatyIconId? = null) {
    val colors = LocalAppColors.current
    val accent = when (tone) {
        AuthNoticeTone.Neutral -> colors.primary
        AuthNoticeTone.Success -> colors.success
        AuthNoticeTone.Error -> colors.error
    }
    Row(
        modifier.fillMaxWidth().padding(vertical = 6.dp).clip(authFieldShape())
            .background(accent.copy(alpha = 0.12f).compositeOver(colors.background))
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChatyIcon(icon ?: when (tone) {
            AuthNoticeTone.Neutral -> ChatyIconId.info
            AuthNoticeTone.Success -> ChatyIconId.checkCircle
            AuthNoticeTone.Error -> ChatyIconId.errorOutline
        }, size = 20.dp, color = accent)
        Text(message, Modifier.weight(1f), color = authReadable(theme, theme.primaryTextColor), fontSize = ChatyUiTokens.text14, lineHeight = 20.sp)
    }
}

@Composable
internal fun AuthOfflineNotice(online: Boolean, theme: ThemeConfig) {
    if (!online) AuthNotice(rememberAuthCopy()("You're offline. Your form is kept. Reconnect to continue."), theme, AuthNoticeTone.Neutral, icon = ChatyIconId.wifiOff)
}

/** A failed request. The entered address never appears in the text. */
@Composable
internal fun AuthErrorNotice(message: String?, theme: ThemeConfig, enteredIdentifier: String = "") {
    if (message.isNullOrBlank()) return
    val copy = rememberAuthCopy()
    val prefix = when (AuthFormPolicy.errorKind(message)) {
        AuthFormPolicy.ErrorKind.Connection -> "Connection problem. Your form is kept. "
        AuthFormPolicy.ErrorKind.Server -> "Server unavailable. Your form is kept. "
        AuthFormPolicy.ErrorKind.RateLimit -> "Please wait before trying again. "
        AuthFormPolicy.ErrorKind.Other -> ""
    }
    AuthNotice((if (prefix.isEmpty()) "" else copy(prefix)) + copy(AuthFormPolicy.privateError(message, enteredIdentifier)), theme, AuthNoticeTone.Error)
}

/** Show or hide a password. */
@Composable
internal fun AuthPasswordToggle(hidden: Boolean, showLabel: String, hideLabel: String, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.size(48.dp)) {
        ChatyIcon(if (hidden) ChatyIconId.eyeOff else ChatyIconId.eye, size = 22.dp, color = LocalAppColors.current.foregroundSecondary,
            semanticLabel = if (hidden) showLabel else hideLabel)
    }
}

@Composable
internal fun AuthFieldIcon(icon: ChatyIconId) {
    ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.foregroundSecondary)
}

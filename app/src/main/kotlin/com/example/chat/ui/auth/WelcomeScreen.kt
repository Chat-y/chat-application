package com.example.chat.ui.auth

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.example.chat.core.i18n.rememberAuthCopy
import com.example.chat.ui.core.components.auth.ChatyUiTokens
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalThemeConfig

/** First screen for someone who is not signed in: what Chaty is, then the two ways in, within thumb reach. */
@Composable
fun WelcomeScreen(onLogin: () -> Unit, onRegister: () -> Unit) {
    val copy = rememberAuthCopy()
    val theme = LocalThemeConfig.current
    BoxWithConstraints(
        Modifier.fillMaxSize().background(LocalAppColors.current.background).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        val page = maxHeight
        // Fills the page when there is room, scrolls when a small window or large text needs more.
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.widthIn(max = ChatyUiTokens.contentMaxWidth).fillMaxWidth().heightIn(min = page).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Living cells around the brand mark, then the words and the two ways in rise one after another.
                val still = com.example.chat.ui.kit.rememberChatyReduceMotion()
                val rise = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (still) 1f else 0f) }
                androidx.compose.runtime.LaunchedEffect(Unit) { rise.animateTo(1f, androidx.compose.animation.core.tween(900)) }
                fun Modifier.stagger(step: Int) = this.graphicsLayer {
                    val p = ((rise.value - step * 0.12f) / 0.6f).coerceIn(0f, 1f)
                    alpha = p; translationY = (1f - p) * 24.dp.toPx()
                }
                AuthCellHero(Modifier.fillMaxWidth().height((page * 0.42f).coerceIn(220.dp, 380.dp)).stagger(0), markSize = 96.dp)
                Column(Modifier.fillMaxWidth().stagger(1)) {
                    Text(copy("Welcome to Chaty"), Modifier.semantics { heading() }, color = authReadable(theme, theme.primaryTextColor),
                        fontSize = ChatyUiTokens.text30 * 1.2f, lineHeight = 1.15.em, fontWeight = FontWeight.W800, letterSpacing = (-0.02).em)
                    Spacer(Modifier.height(12.dp))
                    Text(copy("Chat and call in your own workspace."), color = authReadable(theme, theme.secondaryTextColor),
                        fontSize = ChatyUiTokens.text16, lineHeight = 1.45.em)
                    Spacer(Modifier.height(32.dp))
                }
                Column(Modifier.fillMaxWidth().stagger(3)) {
                    AuthPrimaryButton(text = copy("Log In"), theme = theme, onClick = onLogin, capsule = true)
                    AuthSecondaryButton(text = copy("Register"), theme = theme, onClick = onRegister)
                }
            }
        }
    }
}

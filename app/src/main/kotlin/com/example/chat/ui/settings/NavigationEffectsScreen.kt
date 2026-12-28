package com.example.chat.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Speed
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.ui.effects.ListEntranceAnimations
import com.example.chat.ui.theme.LocalAppColors
import androidx.compose.ui.Modifier

private val clickSymbols = listOf("\u2728", "\u2764\uFE0F", "\uD83D\uDD25", "\u26A1", "\u2B50", "\uD83C\uDF38")
private val fallingObjects = listOf("Stars", "Hearts", "Snowflakes", "Leaves")
private val fallingScopes = listOf("Home only", "Chat only", "Both")

/** Port of navigation_effects_page.dart (NavigationEffectsPage) on the Chaty settings primitives. Uncompiled. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NavigationEffectsScreen(preferences: ChatyPreferencesController, onBack: () -> Unit) {
    rememberPreferencesVersion(preferences)
    val colors = LocalAppColors.current
    val fx = preferences.effects
    // Which effect the full emoji picker is choosing for: "tap", "fall" or none.
    var picking by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    picking?.let { target ->
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { picking = null },
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            dragHandle = { com.example.chat.ui.kit.ChatySheetGrabber() },
        ) {
            com.example.chat.ui.chats.detail.ChatyEmojiPickerSheet(
                theme = com.example.chat.ui.theme.LocalThemeConfig.current, reactionMode = true, composerMode = false,
                onEmojiPicked = { emoji ->
                    if (emoji.isNotBlank()) {
                        val now = preferences.effects
                        if (target == "tap") preferences.updateEffects(now.copy(clickParticleSymbol = emoji), logTitle = "Particle Symbol")
                        else preferences.updateEffects(now.copy(fallingParticleObject = emoji), logTitle = "Falling Object")
                    }
                    picking = null
                },
            )
        }
    }
    ChatySettingsPage("Touch effects", "Tap particles, falling shapes and list motion", onBack = onBack) {
        ChatySettingsSection("When you tap") {
            ChatySwitchTile(
                "Tap particles", fx.enableClickParticles,
                { preferences.updateEffects(fx.copy(enableClickParticles = it), logTitle = "Click Particles") },
                Icons.Rounded.AutoAwesome, colors.accent, "A small burst where your finger lands",
            )
            if (fx.enableClickParticles) {
                ChatySettingsRowDivider()
                ChatyChoiceTile("Shape", (clickSymbols + fx.clickParticleSymbol).distinct(), fx.clickParticleSymbol, { it }, {
                    preferences.updateEffects(fx.copy(clickParticleSymbol = it), logTitle = "Particle Symbol")
                })
                ChatySettingsRowDivider()
                com.example.chat.ui.kit.GbSettingRow(
                    title = "Any emoji", subtitle = "Pick from every emoji, the same picker as in chats",
                    trailing = { androidx.compose.material3.Text(fx.clickParticleSymbol, fontSize = 22.sp) },
                    onTap = { picking = "tap" },
                )
                ChatySettingsRowDivider()
                ChatySliderTile(
                    title = "Speed", value = fx.clickParticleSpeed.toFloat(),
                    onChanged = { preferences.updateEffects(fx.copy(clickParticleSpeed = it.toDouble()), logTitle = "Particle Speed") },
                    icon = Icons.Rounded.Speed, min = 0.5f, max = 2.0f, divisions = 6,
                    valueFormatter = { "${it.toDouble()}x" },
                )
            }
        }
        ChatySettingsSection("Falling shapes") {
            ChatySwitchTile(
                "Falling shapes", fx.enableFallingParticles,
                { preferences.updateEffects(fx.copy(enableFallingParticles = it), logTitle = "Falling Particles") },
                Icons.Rounded.AcUnit, colors.info, "Shapes drift down behind what you read",
            )
            if (fx.enableFallingParticles) {
                ChatySettingsRowDivider()
                ChatyChoiceTile("Shape", (fallingObjects + fx.fallingParticleObject).distinct(), fx.fallingParticleObject, { it }, {
                    preferences.updateEffects(fx.copy(fallingParticleObject = it), logTitle = "Falling Object")
                })
                ChatySettingsRowDivider()
                com.example.chat.ui.kit.GbSettingRow(
                    title = "Any emoji", subtitle = "Pick from every emoji, the same picker as in chats",
                    trailing = { androidx.compose.material3.Text(com.example.chat.ui.core.effects.FallingSim.symbolFor(fx.fallingParticleObject), fontSize = 22.sp) },
                    onTap = { picking = "fall" },
                )
                ChatySettingsRowDivider()
                ChatyChoiceTile("Where", fallingScopes, fx.fallingParticleScope, { it }, {
                    preferences.updateEffects(fx.copy(fallingParticleScope = it), logTitle = "Falling Scope")
                })
            }
        }
        ChatySettingsSection("How lists appear") {
            ChatyChoiceTile("Chat list", ListEntranceAnimations.styles, fx.homeListAnimation, { it }, {
                preferences.updateEffects(fx.copy(homeListAnimation = it), logTitle = "Chats List Animation")
            })
            ChatySettingsRowDivider()
            ChatyChoiceTile("Messages", ListEntranceAnimations.styles, fx.conversationListAnimation, { it }, {
                preferences.updateEffects(fx.copy(conversationListAnimation = it), logTitle = "Conversation Animation")
            })
        }
    }
}

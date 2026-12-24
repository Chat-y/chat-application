package com.example.chat.ui.settings.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.ui.kit.ChatyBackButton
import com.example.chat.ui.kit.GbCardContainer
import com.example.chat.ui.kit.GbLivePreviewCard
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.kit.GbSliderTile
import com.example.chat.ui.kit.GbSwitchTile
import com.example.chat.ui.kit.rememberGbPickers
import com.example.chat.ui.theme.LocalThemeConfig

private fun colorOr(v: Long?, fallback: Color) = v?.let { Color(it) } ?: fallback

/**
 * Port of HomeRowsSettingsScreen. Kotlin HomePreferences names the Dart textColor /
 * contactNameColor fields rowTextColor / rowContactNameColor. UNCOMPILED (Compose).
 */
@Composable
fun HomeRowsSettingsScreen(preferences: ChatyPreferencesController, onBack: () -> Unit) {
    val config = LocalThemeConfig.current
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(preferences) {
        val l: () -> Unit = { version += 1 }
        preferences.addListener(l)
        onDispose { preferences.removeListener(l) }
    }
    @Suppress("UNUSED_VARIABLE") val v = version
    val p = preferences.home
    val pickers = rememberGbPickers()
    fun pickColor(title: String, current: Long?, apply: (Long) -> Unit) =
        pickers.showColor(title, current ?: config.accentColor) { apply(it) }
    val accent = Color(config.accentColor)
    val fs = config.fontScale.toFloat()
    val textSize = p.screenTextSize.toFloat()

    Column(Modifier.fillMaxSize().background(Color(config.backgroundColor))) {
        com.example.chat.ui.kit.ChatyAppBar(title = "Chat rows", onBack = onBack)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp)) {
            GbLivePreviewCard(showLabel = false) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        Box(Modifier.size(48.dp).background(accent.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                            Text("JD", fontWeight = FontWeight.Bold, color = Color(config.primaryTextColor))
                        }
                        if (!p.disableOnlineDot) {
                            Box(
                                Modifier.align(Alignment.BottomEnd).size(13.dp)
                                    .background(colorOr(p.onlineDotColor, Color(config.successColor)), CircleShape)
                                    .border(2.dp, Color(config.surfaceColor), CircleShape),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
                            Text("John Doe", color = colorOr(p.rowContactNameColor, Color(config.primaryTextColor)), fontSize = textSize.sp, fontWeight = FontWeight.W700)
                            Text(if (p.elapsedTime) "5m ago" else "10:42 AM", color = colorOr(p.contactOnlineColor, Color(config.secondaryTextColor)), fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Hey, are you free for a call?", maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = colorOr(p.rowTextColor, Color(config.secondaryTextColor)),
                                fontSize = (textSize - 2f).coerceIn(10f, 22f).sp, modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.background(colorOr(p.unreadCounterColor, accent), RoundedCornerShape(10.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text("3", color = colorOr(p.unreadCounterTextColor, Color(config.onAccentColor)), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(5.dp))
                            Box(Modifier.size(18.dp).background(colorOr(p.mentionIndicatorBgColor, accent.copy(alpha = 0.14f)), CircleShape), contentAlignment = Alignment.Center) {

//Icon(Icons.Rounded.AlternateEmail, null, tint = colorOr(p.mentionIconColor, accent), modifier = Modifier.size(11.dp))
                                com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.atSign, Icons.Rounded.AlternateEmail, null, tint = colorOr(p.mentionIconColor, accent), modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                }
            }
            GbCardContainer {
                GbSliderTile(
                    title = "Text size", subtitle = "Names and previews in the chat list",
                    value = p.screenTextSize.toFloat(), min = 10f, max = 24f, divisions = 14,
                    onChanged = { preferences.updateHome(preferences.home.copy(screenTextSize = it.toDouble())) },
                )
            }
            Spacer(Modifier.height(14.dp))
            GbCardContainer {
                GbSettingRow(
                    icon = Icons.Outlined.Palette, title = "Message preview colour", subtitle = "The line under each name", colorValue = p.rowTextColor,
                    onColorTap = { pickColor("Home Screen Text Color", p.rowTextColor) { c -> preferences.updateHome(preferences.home.copy(rowTextColor = c)) } },
                )
                GbSettingRow(
                    icon = Icons.Rounded.Person, title = "Name colour", subtitle = "Contact and group names", colorValue = p.rowContactNameColor,
                    onColorTap = { pickColor("Contact Name Color", p.rowContactNameColor) { c -> preferences.updateHome(preferences.home.copy(rowContactNameColor = c)) } },
                )
                GbSettingRow(
                    icon = Icons.Rounded.MarkChatUnread, title = "Unread badge colour", subtitle = "Behind the number of new messages", colorValue = p.unreadCounterColor,
                    onColorTap = { pickColor("Unread Counter Background", p.unreadCounterColor) { c -> preferences.updateHome(preferences.home.copy(unreadCounterColor = c)) } },
                )
                GbSettingRow(
                    icon = Icons.Rounded.FormatColorText, title = "Unread number colour", subtitle = "The number inside the badge", colorValue = p.unreadCounterTextColor,
                    onColorTap = { pickColor("Unread Counter Text Color", p.unreadCounterTextColor) { c -> preferences.updateHome(preferences.home.copy(unreadCounterTextColor = c)) } },
                )
                GbSettingRow(
                    icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.onlineRing), title = "Online colour", subtitle = "The word Online under a name", colorValue = p.contactOnlineColor,
                    onColorTap = { pickColor("Contact Online Color", p.contactOnlineColor) { c -> preferences.updateHome(preferences.home.copy(contactOnlineColor = c)) } },
                )
                GbSettingRow(
                    icon = Icons.Rounded.History, title = "Last seen colour", subtitle = "The last seen line under a name", colorValue = p.lastSeenColor,
                    onColorTap = { pickColor("Last Seen Color", p.lastSeenColor) { c -> preferences.updateHome(preferences.home.copy(lastSeenColor = c)) } },
                )
                GbSettingRow(
                    icon = Icons.Rounded.AlternateEmail, title = "Mention badge colour", subtitle = "Behind the @ when someone mentions you", colorValue = p.mentionIndicatorBgColor,
                    onColorTap = { pickColor("Mention Indicator Background", p.mentionIndicatorBgColor) { c -> preferences.updateHome(preferences.home.copy(mentionIndicatorBgColor = c)) } },
                )
                GbSettingRow(
                    icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.atSign), title = "Mention symbol colour", subtitle = "The @ itself", colorValue = p.mentionIconColor,
                    onColorTap = { pickColor("Mention Icon Color", p.mentionIconColor) { c -> preferences.updateHome(preferences.home.copy(mentionIconColor = c)) } },
                )
            }
            Spacer(Modifier.height(14.dp))
            GbCardContainer {
                GbSwitchTile(
                    icon = Icons.Outlined.Archive, title = "Hide archived chats", subtitle = "Removes the Archived row from the chat list", value = p.hideArchivedChats,
                    onChanged = { preferences.updateHome(preferences.home.copy(hideArchivedChats = it)) },
                )
                GbSwitchTile(
                    icon = Icons.Rounded.Unarchive, title = "Archived chats on top", subtitle = "Shows the Archived row above your chats", value = p.archiveChatsOnTop,
                    onChanged = { preferences.updateHome(preferences.home.copy(archiveChatsOnTop = it)) },
                )
                GbSwitchTile(
                    icon = Icons.Rounded.VisibilityOff, title = "Hide online and last seen", subtitle = "Removes that line from each chat", value = p.disableContactOnlineLastSeen,
                    onChanged = { preferences.updateHome(preferences.home.copy(disableContactOnlineLastSeen = it)) },
                )
                GbSwitchTile(
                    icon = Icons.Rounded.DoNotDisturbOn, title = "Hide the online dot", subtitle = "The small dot on a contact's photo", value = p.disableOnlineDot,
                    onChanged = { preferences.updateHome(preferences.home.copy(disableOnlineDot = it)) },
                )
                GbSettingRow(
                    icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.presenceDot), title = "Online dot colour", subtitle = "The small dot on a contact's photo", colorValue = p.onlineDotColor,
                    onColorTap = { pickColor("Online Dot Color", p.onlineDotColor) { c -> preferences.updateHome(preferences.home.copy(onlineDotColor = c)) } },
                )
                GbSwitchTile(
                    icon = Icons.Rounded.AccessTime, title = "Show time as 5m ago", subtitle = "Instead of the clock time", value = p.elapsedTime,
                    onChanged = { preferences.updateHome(preferences.home.copy(elapsedTime = it)) },
                )
            }
        }
    }
    pickers.Host()
}

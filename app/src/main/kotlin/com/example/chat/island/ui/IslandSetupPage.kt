package com.example.chat.island.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.R
import com.example.chat.island.core.IslandPermissionAccess
import com.example.chat.island.core.IslandPermissionDisclosure
import com.example.chat.island.core.Perms
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyActionButton
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm

private enum class Standing { Allowed, Required, Optional }

/** One required permission, the rest optional, and a button that waits only for the required one. */
@Composable
internal fun IslandSetupPage(access: IslandAccess, requestBluetooth: () -> Unit, onBack: () -> Unit, onTurnOn: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var disclosure by remember { mutableStateOf<IslandPermissionAccess?>(null) }
    // Asked for on this visit. One that comes back still off gets an explanation instead of silence.
    var asked by rememberSaveable { mutableStateOf("") }
    fun ask(name: String, open: () -> Unit) { asked = "$asked,$name"; open() }
    disclosure?.let { which ->
        IslandPermissionDisclosure(which,
            onContinue = { disclosure = null; ask(which.name) { which.open(context) } },
            onDismiss = { disclosure = null })
    }

    ChatySettingsPage(
        title = stringResource(R.string.home_status_title),
        subtitle = stringResource(R.string.isl_setup_subtitle),
        onBack = onBack,
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(colors.background).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (!access.canDraw) {
                    Text(stringResource(R.string.isl_setup_blocked), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
                        color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                }
                ChatyActionButton(onClick = onTurnOn, enabled = access.canDraw, label = stringResource(R.string.isl_turn_on),
                    modifier = Modifier.fillMaxWidth())
            }
        },
    ) {
        Column {
            IslandPreviewCard()
            IslandNote(stringResource(R.string.isl_setup_intro))

            ConnectedGroupHeading(stringResource(R.string.isl_setup_needed))
            ConnectedGroup {
                PermissionTile(
                    icon = ChatyIconId.layers, title = stringResource(R.string.isl_perm_overlay_title),
                    reason = stringResource(if (!access.overlay && access.accessibility) R.string.isl_perm_overlay_covered else R.string.isl_perm_overlay_why),
                    standing = if (access.canDraw) Standing.Allowed else Standing.Required,
                    denied = !access.canDraw && "overlay" in asked,
                    onAllow = { ask("overlay") { Perms.openOverlaySettings(context) } },
                )
            }

            ConnectedGroupHeading(stringResource(R.string.isl_setup_optional))
            ConnectedGroup {
                PermissionTile(
                    icon = ChatyIconId.notifications, title = stringResource(R.string.isl_perm_listener_title),
                    reason = stringResource(R.string.isl_perm_listener_why),
                    standing = if (access.notifications) Standing.Allowed else Standing.Optional,
                    denied = !access.notifications && IslandPermissionAccess.Notifications.name in asked,
                    onAllow = { disclosure = IslandPermissionAccess.Notifications },
                    restricted = true,
                )
                PermissionTile(
                    icon = ChatyIconId.touch, title = stringResource(R.string.isl_perm_a11y_title),
                    reason = stringResource(R.string.isl_perm_a11y_why),
                    standing = if (access.accessibility) Standing.Allowed else Standing.Optional,
                    denied = !access.accessibility && IslandPermissionAccess.Accessibility.name in asked,
                    onAllow = { disclosure = IslandPermissionAccess.Accessibility },
                    restricted = true,
                )
                if (Build.VERSION.SDK_INT >= 31) PermissionTile(
                    icon = ChatyIconId.bluetooth, title = stringResource(R.string.isl_perm_bluetooth_title),
                    reason = stringResource(R.string.isl_perm_bluetooth_why),
                    standing = if (access.bluetooth) Standing.Allowed else Standing.Optional,
                    denied = !access.bluetooth && "bluetooth" in asked,
                    onAllow = { ask("bluetooth", requestBluetooth) },
                )
            }
            IslandNote(stringResource(R.string.isl_setup_change_later))
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionTile(
    icon: ChatyIconId, title: String, reason: String, standing: Standing, denied: Boolean, onAllow: () -> Unit,
    /** Android 13 and later can block this one for apps that were not installed from a store. */
    restricted: Boolean = false,
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val tint = if (standing == Standing.Allowed) colors.success else colors.accent
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(tint.copy(alpha = .15f), LocalChatyForm.current.wellShape(42.dp)), contentAlignment = Alignment.Center) {
                ChatyIcon(if (standing == Standing.Allowed) ChatyIconId.check else icon, size = 20.dp, color = tint)
            }
            Spacer(Modifier.width(14.dp))
            Text(title, Modifier.weight(1f), color = colors.foreground, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.W600)
            Spacer(Modifier.width(10.dp))
            val badge = when (standing) {
                Standing.Allowed -> colors.success
                Standing.Required -> colors.foreground
                Standing.Optional -> colors.foregroundSecondary
            }
            Text(
                stringResource(when (standing) {
                    Standing.Allowed -> R.string.isl_state_allowed
                    Standing.Required -> R.string.onboarding_required_badge
                    Standing.Optional -> R.string.onboarding_optional_badge
                }),
                Modifier.background(badge.copy(alpha = .13f), RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 4.dp),
                color = badge, fontSize = 12.sp, fontWeight = FontWeight.W700, maxLines = 1,
            )
        }
        Text(reason, Modifier.padding(top = 10.dp), color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 19.sp)
        if (standing != Standing.Allowed) {
            if (denied) Text(
                stringResource(if (restricted && Build.VERSION.SDK_INT >= 33) R.string.isl_perm_still_off_restricted else R.string.isl_perm_still_off),
                Modifier.padding(top = 8.dp), color = colors.error, fontSize = 13.sp, lineHeight = 18.sp)
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChatyActionButton(onClick = onAllow, label = stringResource(R.string.isl_allow), modifier = Modifier.widthIn(min = 112.dp))
                if (denied) ChatyTextButton(onClick = { Perms.openAppInfo(context) }, label = stringResource(R.string.home_app_info))
            }
        }
    }
}

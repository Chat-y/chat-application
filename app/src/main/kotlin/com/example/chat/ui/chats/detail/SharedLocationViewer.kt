package com.example.chat.ui.chats.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.ui.chats.location.GeoLibreLocationMapView
import com.example.chat.ui.chats.location.LocationCoordinate
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors

/**
 * A shared location opened inside Chaty (owner, 2026-12-25: tapping the card jumped straight to Google Maps). The
 * place shows on Chaty's own map with its pin, how far it is from you when Chaty may read your location, and buttons
 * to copy it or get directions. Turn-by-turn routes need a routing service Chaty does not have yet, so Directions hands
 * the place to your maps app, and the screen says so.
 */
@Composable
internal fun SharedLocationViewer(location: SharedLocation, title: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val point = remember(location) { LocationCoordinate(location.latitude, location.longitude) }
    var map by remember { mutableStateOf<GeoLibreLocationMapView?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    val distance = remember(location) {
        runCatching {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) return@runCatching null
            val lm = context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
            @Suppress("MissingPermission")
            val last = lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } ?: return@runCatching null
            val out = FloatArray(1)
            android.location.Location.distanceBetween(last.latitude, last.longitude, location.latitude, location.longitude, out)
            val m = out[0]
            if (m < 1000) "${m.toInt()} m from you" else String.format(java.util.Locale.getDefault(), "%.1f km from you", m / 1000f)
        }.getOrNull()
    }
    DisposableEffect(Unit) { onDispose { map?.disposeMap() } }
    val hostBars = com.example.chat.ui.kit.rememberHostSystemBars()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val dialogView = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setLayout(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        }
        Box(Modifier.fillMaxSize().background(colors.background)) {
            AndroidView(
                factory = { ctx ->
                    GeoLibreLocationMapView(ctx, onPinSelected = {}, onUnavailable = { failed = it }, onAttributionLink = { uri ->
                        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)) }
                    }, nativeLayers = true, onMapReady = { map?.showPin(point) }).also { view -> map = view; view.showPin(point) }
                },
                modifier = Modifier.fillMaxSize(),
            )
            failed?.let {
                Text(it, color = colors.foregroundSecondary, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center).padding(24.dp))
            }
            Row(Modifier.padding(top = hostBars.calculateTopPadding()).padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(colors.surface)
                    .clickable(role = Role.Button, onClickLabel = "Close map", onClick = onDismiss), contentAlignment = Alignment.Center) {
                    ChatyIcon(ChatyIconId.back, size = 22.dp, color = colors.foreground)
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.shadow(6.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(colors.surface).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(title, color = colors.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = hostBars.calculateBottomPadding()).padding(12.dp).fillMaxWidth()
                .shadow(12.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(colors.surface).padding(18.dp)) {
                Text("Shared location", color = colors.foreground, fontSize = 17.sp, fontWeight = FontWeight.W700)
                Text("%.5f, %.5f".format(java.util.Locale.US, location.latitude, location.longitude), color = colors.foregroundSecondary, fontSize = 13.sp)
                if (distance != null) Text(distance, color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(colors.primary)
                        .clickable(role = Role.Button) {
                            val uri = android.net.Uri.parse("google.navigation:q=${location.latitude},${location.longitude}")
                            val geo = android.net.Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}")
                            if (runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)) }.isFailure)
                                runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, geo)) }
                        }, contentAlignment = Alignment.Center) {
                        Text("Directions", color = colors.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.W700)
                    }
                    Box(Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(colors.primary.copy(alpha = 0.14f))
                        .clickable(role = Role.Button) {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Location", "%.6f, %.6f".format(java.util.Locale.US, location.latitude, location.longitude)))
                            android.widget.Toast.makeText(context, "Coordinates copied", android.widget.Toast.LENGTH_SHORT).show()
                        }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                        Text("Copy", color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.W700)
                    }
                }
                Text("Directions open in your maps app.", color = colors.foregroundSecondary, fontSize = 11.5.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

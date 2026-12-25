package com.example.chat.ui.chats.detail

import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A shared location as Chaty sends it: "📍 Location" plus an OpenStreetMap link with mlat/mlon. */
internal data class SharedLocation(val latitude: Double, val longitude: Double)

internal object SharedLocationParser {
    private val pattern = Regex("""openstreetmap\.org/\?mlat=(-?\d{1,3}(?:\.\d+)?)&mlon=(-?\d{1,3}(?:\.\d+)?)""")
    fun parse(text: String?): SharedLocation? {
        if (text.isNullOrBlank() || text.length > 400) return null
        val m = pattern.find(text) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lng = m.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        return SharedLocation(lat, lng)
    }
}

/**
 * The location card in a chat (owner, 2026-12-25: "sharing location looks random").
 * A contour-line panel with a pulsing pin (decorative, drawn on the phone, so the chat sends nothing to a map
 * company just to show it), the coordinates in degrees, and two actions: open it in a maps app, or copy it.
 */
@Composable
internal fun LocationMessageCard(location: SharedLocation, textColor: Color, accent: Color, senderId: String? = null) {
    // Redesign (owner, 2026-12-25): a small street map, the sender's photo as the pin (as other messengers do), no
    // pulsing rings, and one row under it that opens the place in your maps app.
    val context = LocalContext.current
    val shape = RoundedCornerShape(16.dp)
    val lat = location.latitude; val lng = location.longitude
    val coords = remember(lat, lng) {
        "%.5f° %s, %.5f° %s".format(java.util.Locale.US, kotlin.math.abs(lat), if (lat >= 0) "N" else "S", kotlin.math.abs(lng), if (lng >= 0) "E" else "W")
    }
    val seed = remember(lat, lng) { ((lat * 1000).toLong() * 31 + (lng * 1000).toLong()).toInt() }
    val sender = remember(senderId) {
        runCatching {
            val api = com.example.chat.ServiceLocator.apiBackend
            val me = api.currentUser
            if (senderId == null || senderId == me?.id) me?.let { it.avatarInitials to it.avatarUrl }
            else api.users.firstOrNull { it.id == senderId }?.let { it.avatarInitials to it.avatarUrl }
        }.getOrNull()
    }
    fun openMaps() {
        val uri = android.net.Uri.parse("geo:$lat,$lng?q=$lat,$lng")
        val ok = runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)) }.isSuccess
        if (!ok) runCatching {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("https://www.openstreetmap.org/?mlat=$lat&mlon=$lng#map=17/$lat/$lng")))
        }
    }
    var viewing by remember { androidx.compose.runtime.mutableStateOf(false) }
    if (viewing) SharedLocationViewer(location, "Shared location") { viewing = false }
    Column(Modifier.widthIn(min = 236.dp, max = 272.dp).clip(shape).border(0.8.dp, textColor.copy(alpha = 0.10f), shape)
        // Opens on Chaty's own map; Directions there hands off to a maps app.
        .clickable(role = Role.Button, onClickLabel = "Open map") { viewing = true }
        .semantics(mergeDescendants = true) { contentDescription = "Shared location, $coords" }) {
        Box(Modifier.fillMaxWidth().height(138.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val rnd = java.util.Random(seed.toLong())
                val land = androidx.compose.ui.graphics.lerp(accent, Color(0xFF8A9BA8), 0.75f).copy(alpha = 0.22f)
                drawRect(land)
                // A park and some water, placed from the coordinates so each place looks a little different.
                drawCircle(Color(0xFF4CAF50).copy(alpha = 0.18f), size.minDimension * (0.25f + rnd.nextFloat() * 0.1f),
                    Offset(size.width * rnd.nextFloat(), size.height * (0.1f + 0.3f * rnd.nextFloat())))
                drawCircle(Color(0xFF29B6F6).copy(alpha = 0.20f), size.minDimension * (0.35f + rnd.nextFloat() * 0.15f),
                    Offset(size.width * (0.8f + rnd.nextFloat() * 0.4f), size.height * (0.8f + rnd.nextFloat() * 0.3f)))
                // Streets: a loose grid of light roads, one wider main road.
                val road = Color.White.copy(alpha = 0.55f)
                val minor = Color.White.copy(alpha = 0.30f)
                var x = -20f + rnd.nextFloat() * 40f
                while (x < size.width) { drawLine(minor, Offset(x, 0f), Offset(x + 18f, size.height), 2.dp.toPx()); x += 46.dp.toPx() + rnd.nextFloat() * 20f }
                var y = rnd.nextFloat() * 30f
                while (y < size.height) { drawLine(minor, Offset(0f, y), Offset(size.width, y - 10f), 2.dp.toPx()); y += 38.dp.toPx() + rnd.nextFloat() * 16f }
                drawLine(road, Offset(0f, size.height * 0.62f), Offset(size.width, size.height * 0.38f), 6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                // A soft shadow where the pin stands.
                drawOval(Color.Black.copy(alpha = 0.22f), Offset(size.width / 2f - 9.dp.toPx(), size.height / 2f + 22.dp.toPx()),
                    androidx.compose.ui.geometry.Size(18.dp.toPx(), 6.dp.toPx()))
            }
            // The pin: the sender's photo in a white ring with a point underneath.
            Column(Modifier.padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(46.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Color.White).padding(3.dp)) {
                    com.example.chat.ui.chats.home.HomeAvatar(initials = sender?.first?.ifBlank { null } ?: "?", color = Color(0xFF6366F1),
                        size = 40f, shape = "circle", url = sender?.second)
                }
                Canvas(Modifier.size(12.dp, 8.dp)) {
                    drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height); close() }, Color.White)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(textColor.copy(alpha = 0.05f)).padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Shared location", color = textColor, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                Text(coords, color = textColor.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1)
            }
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Copy coordinates") {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Location", "%.6f, %.6f".format(java.util.Locale.US, lat, lng)))
                android.widget.Toast.makeText(context, "Coordinates copied", android.widget.Toast.LENGTH_SHORT).show()
            }, contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.ContentCopy, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun LocationAction(label: String, accent: Color, modifier: Modifier, primary: Boolean, onClick: () -> Unit) {
    Box(
        modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
            .background(if (primary) accent else accent.copy(alpha = 0.16f))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (primary) com.example.chat.ui.kit.themeGlyphColor(accent, com.example.chat.ui.theme.LocalThemeConfig.current) else accent,
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

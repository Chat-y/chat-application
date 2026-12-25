package com.example.chat.ui.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.ChatyCallSession

/** The call as it shows in Android's floating window: avatar, name and status or timer, nothing to press. */
@Composable
internal fun CompactPipCallView(session: ChatyCallSession) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.connectedAt) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    val status = when (session.state) {
        CallSessionState.initiating -> "Calling"
        CallSessionState.ringing -> "Calling"
        CallSessionState.incoming -> "Incoming call"
        CallSessionState.connecting -> "Connecting"
        CallSessionState.reconnecting -> "Reconnecting"
        CallSessionState.connected -> session.connectedAt?.let {
            val secs = ((now - it.toEpochMilli()) / 1000).coerceAtLeast(0)
            if (secs >= 3600) "%d:%02d:%02d".format(secs / 3600, secs / 60 % 60, secs % 60) else "%d:%02d".format(secs / 60, secs % 60)
        } ?: "Connected"
        else -> "Call ended"
    }
    val accent = session.remoteAvatarColorHex?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: Color(0xFF3D7DFF)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF16202A), Color(0xFF0B1016)))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.padding(8.dp)) {
            Box(Modifier.size(52.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                Text((session.remoteAvatarInitials ?: session.remoteDisplayName.take(1)).uppercase(), color = Color.White,
                    fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(session.remoteDisplayName, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(if (session.isMuted) "$status, muted" else status, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp,
                maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

package com.example.chat.ui.calls

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.domain.models.CallRecord
import com.example.chat.ui.theme.LocalThemeConfig

/** The person behind a call-log row: portrait, recent calls together, and separate Voice and Video buttons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CallPersonSheet(
    name: String, initials: String, colorHex: String?, username: String?,
    history: List<CallRecord>, canCall: Boolean, describe: (CallRecord) -> String,
    onDismiss: () -> Unit, onVoice: () -> Unit, onVideo: () -> Unit,
) {
    val theme = LocalThemeConfig.current
    val accent = Color(theme.accentColor)
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, spring(0.72f, 320f)) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(com.example.chat.ui.theme.chatyTileArgb(theme)), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.graphicsLayer { val v = 0.7f + 0.3f * rise.value; scaleX = v; scaleY = v; alpha = rise.value }) {
                CallAvatar(initials = initials, colorHex = colorHex, size = 88.dp)
            }
            Spacer(Modifier.height(12.dp))
            Text(name, color = Color(theme.primaryTextColor), fontSize = 21.sp, fontWeight = FontWeight.W700, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { translationY = (1f - rise.value) * 24f; alpha = rise.value })
            username?.takeIf { it.isNotBlank() }?.let {
                Text("@$it", color = Color(theme.secondaryTextColor), fontSize = 14.sp, modifier = Modifier.graphicsLayer { alpha = rise.value })
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                @Composable fun action(label: String, video: Boolean, onClick: () -> Unit) {
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(accent.copy(alpha = if (canCall) 0.14f else 0.06f))
                        .clickable(enabled = canCall, role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(if (video) Icons.Rounded.Videocam else Icons.Rounded.Call, contentDescription = null, tint = accent.copy(alpha = if (canCall) 1f else 0.4f), modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(label, color = Color(theme.primaryTextColor).copy(alpha = if (canCall) 1f else 0.5f), fontSize = 14.sp, fontWeight = FontWeight.W600)
                    }
                }
                action("Voice call", false, onVoice)
                action("Video call", true, onVideo)
            }
            if (history.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text("Recent calls", color = Color(theme.secondaryTextColor), fontSize = 13.sp, fontWeight = FontWeight.W600, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                history.forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(if (r.direction == com.example.chat.domain.models.CallDirection.missed) Color(theme.dangerColor) else accent, CircleShape))
                        Spacer(Modifier.width(10.dp))
                        Text(describe(r), color = Color(theme.primaryTextColor), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

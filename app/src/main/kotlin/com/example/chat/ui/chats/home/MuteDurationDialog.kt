package com.example.chat.ui.chats.home

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors
import java.time.Instant

/** How long to mute: 8 hours, 1 week, until a picked date and time, or always. [onPick] gets the end, or null for always. */
@Composable
fun MuteDurationDialog(count: Int, onDismiss: () -> Unit, onPick: (Instant?) -> Unit) {
    val colors = LocalAppColors.current
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        com.example.chat.ui.kit.ChatyDueDateTimePicker(initial = Instant.now().plusSeconds(24 * 3600), onDismiss = { picking = false },
            onConfirm = { at -> picking = false; onPick(at) })
        return
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.widthIn(max = 340.dp).clip(RoundedCornerShape(24.dp)).background(colors.surfaceElevated).padding(vertical = 14.dp)) {
            Text(if (count > 1) "Mute $count chats" else "Mute notifications", Modifier.padding(horizontal = 22.dp, vertical = 6.dp).semantics { heading() },
                color = colors.foreground, fontSize = 18.sp, fontWeight = FontWeight.W700)
            Text("You won't hear from these until the time you pick. You can unmute any time.", Modifier.padding(horizontal = 22.dp).padding(bottom = 8.dp),
                color = colors.foregroundSecondary, fontSize = 13.sp)
            @Composable fun option(icon: ChatyIconId, label: String, onClick: () -> Unit) {
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
                    ChatyIcon(icon, size = 22.dp, semanticLabel = null, color = colors.primary)
                    Spacer(Modifier.width(16.dp))
                    Text(label, color = colors.foreground, fontSize = 16.sp)
                }
            }
            option(ChatyIconId.schedule, "8 hours") { onPick(Instant.now().plusSeconds(8 * 3600)) }
            option(ChatyIconId.calendar, "1 week") { onPick(Instant.now().plusSeconds(7 * 24 * 3600)) }
            option(ChatyIconId.calendar, "Until a date…") { picking = true }
            option(ChatyIconId.notificationsOff, "Always") { onPick(null) }
        }
    }
}

/** When each muted chat should unmute by itself, kept on this phone. Missing means muted with no end. */
object MuteUntilStore {
    private fun prefs(c: Context) = c.getSharedPreferences("chaty_mute_until", Context.MODE_PRIVATE)
    fun set(c: Context, conversationId: String, until: Instant?) {
        prefs(c).edit().apply { if (until == null) remove(conversationId) else putLong(conversationId, until.toEpochMilli()) }.apply()
    }
    fun clear(c: Context, conversationId: String) = prefs(c).edit().remove(conversationId).apply()
    /** Chats whose mute has run out. */
    fun expired(c: Context, now: Long = System.currentTimeMillis()): List<String> =
        prefs(c).all.mapNotNull { (k, v) -> if ((v as? Long ?: Long.MAX_VALUE) <= now) k else null }
}

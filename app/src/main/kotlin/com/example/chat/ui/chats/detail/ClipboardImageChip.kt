package com.example.chat.ui.chats.detail

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.theme.LocalAppColors

/**
 * Paste a picture (owner, 2026-12-25). When the clipboard holds an image, a small "Paste image" chip floats above the
 * message box; a tap opens it in the usual photo review before sending. Only the clipboard's description is read to
 * decide whether to show the chip, so Android does not report a paste until the person taps it. Each copied image is
 * offered once; Dismiss hides it.
 */
@Composable
fun ClipboardImageChip(onPaste: (Uri) -> Unit) {
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager } ?: return
    var offered by remember { mutableStateOf(false) }
    var dismissedStamp by remember { mutableStateOf(-1L) }
    fun check() {
        val desc = runCatching { clipboard.primaryClipDescription }.getOrNull()
        val stamp = if (android.os.Build.VERSION.SDK_INT >= 26) desc?.timestamp ?: -1L else -1L
        offered = desc != null && (0 until desc.mimeTypeCount).any { desc.getMimeType(it).startsWith("image/") } && stamp != dismissedStamp
    }
    DisposableEffect(clipboard) {
        check()
        val listener = ClipboardManager.OnPrimaryClipChangedListener { check() }
        clipboard.addPrimaryClipChangedListener(listener)
        onDispose { clipboard.removePrimaryClipChangedListener(listener) }
    }
    val colors = LocalAppColors.current
    Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(bottom = 78.dp, end = 14.dp), contentAlignment = Alignment.BottomEnd) {
        AnimatedVisibility(offered, enter = scaleIn(initialScale = 0.7f) + fadeIn(), exit = scaleOut(targetScale = 0.7f) + fadeOut()) {
            Row(Modifier.shadow(8.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(colors.surfaceElevated),
                verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clickable {
                    val uri = runCatching { clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri }.getOrNull()
                    dismissedStamp = if (android.os.Build.VERSION.SDK_INT >= 26) clipboard.primaryClipDescription?.timestamp ?: -1L else -1L
                    offered = false
                    if (uri != null) onPaste(uri)
                }.padding(start = 12.dp, end = 8.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChatyIcon(ChatyIconId.gallery, size = 18.dp, semanticLabel = null, color = colors.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Paste image", color = colors.foreground, fontSize = 13.5.sp, fontWeight = FontWeight.W600)
                }
                Box(Modifier.size(34.dp).clip(CircleShape).clickable {
                    dismissedStamp = if (android.os.Build.VERSION.SDK_INT >= 26) clipboard.primaryClipDescription?.timestamp ?: -1L else -1L
                    offered = false
                }, contentAlignment = Alignment.Center) {
                    ChatyIcon(ChatyIconId.close, size = 14.dp, semanticLabel = "Dismiss", color = colors.foregroundSecondary)
                }
            }
        }
    }
}

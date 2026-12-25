package com.example.chat.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId

/**
 * Your photo or cover, full size, before changing it (owner, 2026-12-25: tapping the photo went straight to "Take photo
 * / Choose from gallery"). You see the picture first, can pinch to look closer, and change it from here with a new
 * photo or one from the gallery. With no picture yet, the change choices show straight away.
 */
@Composable
fun ProfileImageViewer(
    url: String?,
    cover: Boolean,
    onTakePhoto: () -> Unit,
    onGallery: () -> Unit,
    onDismiss: () -> Unit,
    /** False for someone else's photo or cover: view only, with no Edit or Change. */
    editable: Boolean = true,
) {
    var choosing by remember { mutableStateOf(editable && url.isNullOrBlank()) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val hostBars = com.example.chat.ui.kit.rememberHostSystemBars()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val dialogView = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setLayout(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (!url.isNullOrBlank()) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTransformGestures { _, p, z, _ ->
                        zoom = (zoom * z).coerceIn(1f, 5f)
                        pan = if (zoom <= 1.01f) Offset.Zero else pan + p
                    }
                }, contentAlignment = Alignment.Center) {
                    val shape = if (cover) RoundedCornerShape(0.dp) else RoundedCornerShape(0.dp)
                    // Root cause of the black cover (owner, 2026-12-25): covers are profile media that can be a GIF or a
                    // video and need the profile media address, which contact info already used. The viewer loaded the
                    // raw address as a plain image. It now uses the same loaders as contact info and Settings.
                    val viewMod = Modifier.fillMaxWidth().then(if (cover) Modifier.aspectRatio(16f / 9f) else Modifier.aspectRatio(1f)).clip(shape)
                        .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y }
                    if (cover) ProfileBannerMedia(url = url, contentDescription = "Cover photo", modifier = viewMod, selected = true)
                    else ProfileSizedImage(url, "Profile photo", viewMod, contentScale = ContentScale.Crop)
                    /* Previous: ChatyAsyncImage(url, ...) with the raw address for both. */
                }
            }
            Row(Modifier.padding(top = hostBars.calculateTopPadding()).padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(role = Role.Button, onClickLabel = "Close", onClick = onDismiss),
                    contentAlignment = Alignment.Center) { ChatyIcon(ChatyIconId.back, size = 22.dp, color = Color.White) }
                Spacer(Modifier.width(12.dp))
                Text(if (cover) "Cover photo" else "Profile photo", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.W700, modifier = Modifier.weight(1f))
                if (editable && !url.isNullOrBlank() && !choosing) Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f))
                    .clickable(role = Role.Button) { choosing = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("Edit", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.W700)
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = hostBars.calculateBottomPadding()).padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (choosing) {
                    Text(if (url.isNullOrBlank()) "Add a ${if (cover) "cover" else "photo"}" else "Change ${if (cover) "cover" else "photo"}",
                        color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ViewerAction("Take photo", ChatyIconId.camera, Modifier.weight(1f)) { onDismiss(); onTakePhoto() }
                        ViewerAction("Gallery", ChatyIconId.gallery, Modifier.weight(1f)) { onDismiss(); onGallery() }
                    }
                } else if (editable) {
                    ViewerAction("Change ${if (cover) "cover" else "photo"}", ChatyIconId.edit, Modifier.fillMaxWidth()) { choosing = true }
                }
            }
        }
    }
}

@Composable
private fun ViewerAction(label: String, icon: ChatyIconId, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.16f))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        ChatyIcon(icon, size = 20.dp, color = Color.White)
        Spacer(Modifier.width(10.dp))
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.W600)
    }
}

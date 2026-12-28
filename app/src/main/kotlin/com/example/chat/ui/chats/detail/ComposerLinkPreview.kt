package com.example.chat.ui.chats.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.data.links.LinkPreviewService
import com.example.chat.data.links.sharedLinkPreviewService
import com.example.chat.core.links.MessageLinkPolicy

/**
 * A preview of the first link in the message box, shown while typing (owner, 2026-12-25), the way other messengers
 * do: the page's picture, title and site, with a close button to send the link without it. It waits until typing
 * pauses before it fetches, and nothing is sent until you press Send.
 */
@Composable
fun ComposerLinkPreview(text: String, theme: ThemeConfig, service: LinkPreviewService = sharedLinkPreviewService) {
    var settled by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(text) {
        kotlinx.coroutines.delay(450)
        settled = MessageLinkPolicy.extractUrls(text).firstOrNull()
    }
    val url = settled
    var dismissed by remember { mutableStateOf<String?>(null) }
    val preview by produceState<LinkPreviewService.Preview?>(null, url) {
        value = null
        if (url != null) value = runCatching { service.preview(url) }.getOrNull()
    }
    val image by produceState<ImageBitmap?>(null, preview?.imageUrl) {
        value = null
        val img = preview?.imageUrl ?: return@produceState
        val bytes = runCatching { service.image(img) }.getOrNull() ?: return@produceState
        value = decodePreviewThumbnail(bytes)
    }
    val p = preview
    val show = url != null && url != dismissed && p != null && (p.title != null || p.description != null || image != null)
    AnimatedVisibility(show, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        if (p == null) return@AnimatedVisibility
        val ink = Color(theme.primaryTextColor)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
                .background(Color(theme.cardColor)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(44.dp).clip(RoundedCornerShape(2.dp)).background(Color(theme.accentColor)))
            Spacer(Modifier.width(10.dp))
            image?.let {
                Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(p.title ?: p.siteName ?: url.orEmpty(), color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                p.description?.let { Text(it, color = ink.copy(alpha = .65f), fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Text(p.siteName ?: runCatching { java.net.URI(p.url).host }.getOrNull().orEmpty(), color = Color(theme.accentColor), fontSize = 11.5.sp, maxLines = 1)
            }
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).clickable { dismissed = url }, contentAlignment = Alignment.Center) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close, semanticLabel = "Hide link preview", color = ink.copy(alpha = .6f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

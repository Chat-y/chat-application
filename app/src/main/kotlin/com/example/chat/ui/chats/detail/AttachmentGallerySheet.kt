package com.example.chat.ui.chats.detail

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.chat.core.theme.ThemeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class AttachmentGalleryItem(val uri: Uri, val name: String)

/** Read-only projection of authorized images; no background access, capture, upload or send. */
internal suspend fun readAttachmentGallery(context: Context): List<AttachmentGalleryItem> = withContext(Dispatchers.IO) {
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val result = mutableListOf<AttachmentGalleryItem>()
    context.contentResolver.query(collection, arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME),
        null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC")?.use { cursor ->
        val id = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val name = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
        while (cursor.moveToNext() && result.size < 300) result += AttachmentGalleryItem(
            ContentUris.withAppendedId(collection, cursor.getLong(id)), cursor.getString(name) ?: "Photo")
    }
    result
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun AttachmentGallerySheet(theme: ThemeConfig, onAction: (AttachmentAction) -> Unit,
    onCamera: () -> Unit, onReviewImages: ((List<Uri>) -> Unit)?,
    onDirectSendImages: ((List<Uri>, String, Boolean) -> Unit)? = null, maxSelection: Int = 30,
    secondReference: Boolean = false, onVoiceNote: (() -> Unit)? = null,
    // Host-driven: opens half screen; the sheet grows when the user pulls up.
    heightFraction: Float = 0.5f,
    // Deterministic fixture injection. Production never provides items here.
    fixtureItems: List<AttachmentGalleryItem>? = null,
) {
    val bundleDesign = com.example.chat.ui.chats.bundles.rememberMessageBundleDesign()
    val attachmentRadius = (bundleDesign?.radius ?: 28.0).dp
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    fun allowed() = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED ||
        (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(context, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED") == PackageManager.PERMISSION_GRANTED)
    var canRead by remember { mutableStateOf(allowed()) }
    var reload by remember { mutableIntStateOf(0) }
    var images by remember { mutableStateOf(fixtureItems ?: emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var galleryCaption by remember { mutableStateOf("") }
    var galleryViewOnce by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canRead = allowed()
                reload++ // Reconcile limited-library changes and revoked access too.
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(maxSelection) {
        selected = selected.take(maxSelection.coerceIn(1, 100))
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { canRead = allowed(); reload++ }
    LaunchedEffect(canRead, reload, fixtureItems) {
        if (fixtureItems != null) { images = fixtureItems; loading = false; failed = false; return@LaunchedEffect }
        if (!canRead) { images = emptyList(); selected = emptyList(); loading = false; failed = false; return@LaunchedEffect }
        loading = true; failed = false
        try { images = readAttachmentGallery(context); selected = selected.filter { uri -> images.any { it.uri == uri } } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: SecurityException) { canRead = false; images = emptyList(); selected = emptyList() }
        catch (_: Exception) { failed = true; images = emptyList(); selected = emptyList() }
        finally { loading = false }
    }
    val foreground = Color(theme.primaryTextColor)
    val accent = Color(theme.accentColor)
    Column(Modifier.fillMaxWidth().fillMaxHeight(heightFraction).background(Color(theme.surfaceColor), com.example.chat.ui.kit.ChatyModalShape)
        .navigationBarsPadding().imePadding().semantics { contentDescription = "Attachment gallery sheet" }) {
        Box(Modifier.padding(10.dp).size(32.dp, 4.dp).align(Alignment.CenterHorizontally)
            .background(Color(theme.secondaryTextColor).copy(alpha = 0.4f), CircleShape))
        // Owner, 2026-12-25: Gallery and Browse sat on two different lines. One row: title on the left, Browse on the right,
        // both centred on the same line. Previous: a FlowRow that wrapped the button below the title.
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Gallery", color = foreground, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { onAction(AttachmentAction.image) }) { Text("Browse", color = accent) }
            // Review and Send now sit at the bottom, within thumb reach, once something is picked.
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (secondReference) {
            val capsules = listOf(Triple("Gallery", Icons.Rounded.PhotoLibrary, AttachmentAction.image),
                Triple("Camera", Icons.Rounded.PhotoCamera, null), Triple("Location", Icons.Rounded.LocationOn, AttachmentAction.location),
                Triple("Contact", Icons.Rounded.Person, AttachmentAction.contact), Triple("Document", Icons.Rounded.InsertDriveFile, AttachmentAction.document),
                Triple("Poll", Icons.Rounded.Poll, AttachmentAction.poll), Triple("Audio", Icons.Rounded.GraphicEq, AttachmentAction.audio),
                Triple("Voice note", Icons.Rounded.Mic, null)).filter { it.first != "Voice note" || onVoiceNote != null }
                // Polls need the server's poll support, which is not ready; the entry stays hidden until it is (ReleaseFeatures.POLLS).
                .filter { it.third != AttachmentAction.poll || com.example.chat.ReleaseFeatures.POLLS }
                .filter { remoteAttachmentAllowed(it.third) }
            // Wrap at large fonts rather than forcing four clipped labels into a narrow viewport.
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(8.dp),
                maxItemsInEachRow = 4, horizontalArrangement = Arrangement.SpaceEvenly) {
                for ((label, icon, action) in capsules) Column(Modifier.widthIn(min = 72.dp).clickable {
                    when (label) { "Camera" -> onCamera(); "Voice note" -> onVoiceNote?.invoke(); "Gallery" -> reload++; else -> action?.let(onAction) }
                }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(shape = RoundedCornerShape(attachmentRadius), color = Color(theme.cardColor),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(theme.dividerColor))) {
                        Box(Modifier.size(60.dp, 48.dp), contentAlignment = Alignment.Center) { Icon(icon, label, tint = accent) }
                    }
                    Text(label, color = foreground, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        // Supplied reference: fixed three-column media grid (was adaptive 100.dp).
        LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = "Recent attachment photos" },
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item(key = "gallery-status", span = { GridItemSpan(maxLineSpan) }) {
                Column {
        if (!canRead && fixtureItems == null) {
            Text("Choose photos with Browse, or allow gallery access to see recent photos here.", color = foreground,
                modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { request.launch(if (Build.VERSION.SDK_INT >= 34) arrayOf(permission, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED") else arrayOf(permission)) }) { Text("Allow gallery access") }
        }
        if (failed) Text("Gallery unavailable. Use Browse to choose photos.", color = foreground, modifier = Modifier.padding(12.dp))
                }
            }
            item(key = "camera") {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(theme.cardColor)).clickable(onClick = onCamera)
                    .semantics { contentDescription = "Open camera" }, contentAlignment = Alignment.Center) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.camera, semanticLabel = null, color = accent, modifier = Modifier.size(36.dp))
                }
            }
            items(images, key = { it.uri.toString() }) { item ->
                val index = selected.indexOf(item.uri)
                val thumbnailRequest = remember(item.uri) {
                    ImageRequest.Builder(context).data(item.uri).size(256, 256).crossfade(false).build()
                }
                val choose: () -> Unit = {
                    val currentIndex = selected.indexOf(item.uri)
                    selected = if (currentIndex >= 0) selected - item.uri else if (selected.size < maxSelection.coerceIn(1, 100)) selected + item.uri else selected
                }
                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(theme.cardColor))
                    .clickable(enabled = index >= 0 || selected.size < maxSelection.coerceIn(1, 100), onClick = choose).semantics {
                        contentDescription = "Photo ${item.name}"; this.selected = index >= 0
                        stateDescription = if (index >= 0) "Selected ${index + 1}" else "Not selected"
                    }) {
                    AsyncImage(thumbnailRequest, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Surface(Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp), shape = CircleShape,
                        color = if (index >= 0) accent else Color(theme.surfaceColor).copy(alpha = 0.85f), border = androidx.compose.foundation.BorderStroke(1.dp, Color(theme.primaryTextColor))) {
                        Box(contentAlignment = Alignment.Center) { Text(if (index >= 0) "${index + 1}" else "", color = if (index >= 0) Color(theme.onAccentColor) else Color(theme.primaryTextColor)) }
                    }
                }
            }
        }
        if (selected.size >= maxSelection.coerceIn(1, 100)) Text("Selection limit reached. Review or remove a photo.", color = foreground,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
        // While photos are picked: their thumbnails in order, Edit and review on the left, a round Send with the count
        // on the right, all at the bottom where the thumb rests. The attachment types come back when nothing is picked.
        androidx.compose.animation.AnimatedVisibility(selected.isNotEmpty(),
            enter = androidx.compose.animation.expandVertically(expandFrom = Alignment.Bottom) + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically(shrinkTowards = Alignment.Bottom) + androidx.compose.animation.fadeOut()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    items(selected.size, key = { selected[it].toString() }) { i ->
                        val uri = selected[i]
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)).clickable { selected = selected - uri }
                            .semantics { contentDescription = "Remove photo ${i + 1}" }) {
                            AsyncImage(ImageRequest.Builder(context).data(uri).size(128, 128).build(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                                contentAlignment = Alignment.Center) {
                                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close, semanticLabel = null, color = Color.White, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // Type a message to go with the photos, as in other messaging apps. The pencil opens edit and review.
                    Row(
                        Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(Color(theme.cardColor)).padding(start = 18.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                            if (galleryCaption.isEmpty()) Text("Add a message", color = foreground.copy(alpha = 0.5f), style = MaterialTheme.typography.bodyLarge)
                            androidx.compose.foundation.text.BasicTextField(galleryCaption, { galleryCaption = it.take(1024) }, maxLines = 4,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = foreground),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Message with the photos" })
                        }
                        // View once: the photos open once for the person who gets them, then go.
                        Box(Modifier.size(40.dp).clip(CircleShape).background(if (galleryViewOnce) accent else Color.Transparent)
                            .clickable(onClickLabel = if (galleryViewOnce) "Turn off view once" else "Send as view once") { galleryViewOnce = !galleryViewOnce },
                            contentAlignment = Alignment.Center) {
                            Text("1", color = if (galleryViewOnce) Color(theme.onAccentColor) else accent, style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.border(1.5.dp, if (galleryViewOnce) Color.Transparent else accent, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp))
                        }
                        if (onReviewImages != null) Box(Modifier.size(40.dp).clip(CircleShape)
                            .clickable(onClickLabel = "Edit and review photos") { onReviewImages(selected.toList()) }, contentAlignment = Alignment.Center) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.edit, semanticLabel = "Edit and review", color = accent, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    if (onDirectSendImages != null) Box {
                        Box(Modifier.size(60.dp).clip(CircleShape).background(accent)
                            .clickable(onClickLabel = "Send ${selected.size} photos") { onDirectSendImages(selected.toList(), galleryCaption, galleryViewOnce) }
                            .semantics { contentDescription = "Send ${selected.size} photos" }, contentAlignment = Alignment.Center) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.send, semanticLabel = null, color = Color(theme.onAccentColor), modifier = Modifier.size(24.dp))
                        }
                        Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(22.dp).background(Color(theme.surfaceColor), CircleShape)
                            .padding(2.dp).background(Color(theme.onAccentColor), CircleShape), contentAlignment = Alignment.Center) {
                            Text("${selected.size}", color = accent, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (selected.isEmpty() && !secondReference && onVoiceNote != null) TextButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = onVoiceNote) { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.microphone, semanticLabel = null); Text("Record voice note") }
        if (selected.isEmpty() && !secondReference) BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Five primary actions fit the initial viewport; additional actions still scroll.
        // Keep a 48dp touch target in exceptionally narrow split windows.
        val optionWidth = ((maxWidth - 24.dp) / 5).coerceAtLeast(48.dp)
        Row(Modifier.padding(8.dp).fillMaxWidth().semantics { contentDescription = "Attachment type options" }.clip(RoundedCornerShape(attachmentRadius)).background(Color(theme.cardColor))
            .horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
            val actions = listOf(Triple("Gallery", Icons.Rounded.PhotoLibrary, AttachmentAction.image),
                Triple("File", Icons.Rounded.InsertDriveFile, AttachmentAction.document), Triple("Location", Icons.Rounded.LocationOn, AttachmentAction.location),
                Triple("Poll", Icons.Rounded.Poll, AttachmentAction.poll), Triple("Contact", Icons.Rounded.Person, AttachmentAction.contact),
                Triple("Chaty Direct", Icons.Rounded.Send, AttachmentAction.chatyDirect),
                Triple("Audio", Icons.Rounded.GraphicEq, AttachmentAction.audio), Triple("Video", Icons.Rounded.Videocam, AttachmentAction.video),
                Triple("Task", Icons.Rounded.TaskAlt, AttachmentAction.task))
                .filter { it.third != AttachmentAction.poll || com.example.chat.ReleaseFeatures.POLLS }
                .filter { remoteAttachmentAllowed(it.third) }
            // Keep original dock styling/spacing. Direct gets enough width for its
            // longer label at large fonts; the existing horizontal scroll reveals it.
            val directWidth = (104f * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
            for ((label, icon, action) in actions) Column(Modifier.width(if (action == AttachmentAction.chatyDirect) directWidth else optionWidth)
                .semantics { contentDescription = "Attachment option $label" }
                .clickable { if (action == AttachmentAction.image) reload++ else onAction(action) }
                .padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, label, tint = if (action == AttachmentAction.image) accent else foreground)
                Text(label, color = if (action == AttachmentAction.image) accent else foreground, style = MaterialTheme.typography.labelMedium)
            }
        }
        } // Measured primary-action dock.
    }
}

// Previous source retained for source-only media polish:
//         if (fixtureItems != null) { images = fixtureItems; return@LaunchedEffect }
//         if (!canRead) { images = emptyList(); selected = emptyList(); return@LaunchedEffect }
//         Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
//             Text("Gallery", color = foreground, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
//         if (!canRead && fixtureItems == null) {
//             Text("Choose photos with Browse, or allow gallery access to see recent photos here.", color = foreground,
//                 modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
//             TextButton(onClick = { request.launch(if (Build.VERSION.SDK_INT >= 34) arrayOf(permission, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED") else arrayOf(permission)) }) { Text("Allow gallery access") }
//         }
//         if (failed) Text("Gallery unavailable. Use Browse to choose photos.", color = foreground, modifier = Modifier.padding(12.dp))
//                         color = if (index >= 0) accent else Color.Black.copy(alpha = 0.45f), border = androidx.compose.foundation.BorderStroke(1.dp, Color.White)) {
//                         Box(contentAlignment = Alignment.Center) { Text(if (index >= 0) "${index + 1}" else "", color = if (index >= 0) Color(theme.onAccentColor) else Color.White) }

// Previous source retained for source-only media polish:
//         if (!secondReference) Row(Modifier.padding(8.dp).fillMaxWidth().semantics { contentDescription = "Attachment type options" }.clip(RoundedCornerShape(attachmentRadius)).background(Color(theme.cardColor))
//             for ((label, icon, action) in actions) Column(Modifier.widthIn(min = if (action == AttachmentAction.chatyDirect) directWidth else 76.dp)

// Previous inert-voice affordance source retained:
//     secondReference: Boolean = false, onVoiceNote: () -> Unit = {},
//                 Triple("Voice note", Icons.Rounded.Mic, null))
//                     when (label) { "Camera" -> onCamera(); "Voice note" -> onVoiceNote(); "Gallery" -> reload++; else -> action?.let(onAction) }
//         if (!secondReference) TextButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = onVoiceNote) { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.microphone, semanticLabel = null); Text("Record voice note") }

// Previous click-state source retained for review:
//                     selected = if (index >= 0) selected - item.uri else if (selected.size < maxSelection.coerceIn(1, 100)) selected + item.uri else selected
//                     .clickable(onClick = choose).semantics {


/** Server switches (owner, 2026-12-25): a paused feature drops its attachment entry. */
internal fun remoteAttachmentAllowed(action: AttachmentAction?): Boolean {
    val rf = com.example.chat.data.api.RemoteFeatures
    return when (action) {
        AttachmentAction.poll -> rf.polls
        AttachmentAction.location -> rf.locationSharing
        AttachmentAction.chatyDirect -> rf.chatyDirect
        AttachmentAction.document, AttachmentAction.audio, AttachmentAction.video -> rf.fileSharing
        else -> true
    }
}

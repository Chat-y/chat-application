package com.example.chat.island.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.island.core.IslandSettings
import kotlin.math.roundToInt

/**
 * Pick and crop your own island picture (owner, 2026-12-25). Pinch and drag the photo inside the frame of the open
 * island; the slim band in the middle is what the closed pill shows. A switch previews the closed and open island
 * before you apply. The crop is saved on the phone only, as island_bg.png.
 */
@Composable
internal fun IslandPictureCropper(uri: android.net.Uri, onDone: () -> Unit) {
    val context = LocalContext.current
    val source by produceState<Bitmap?>(null, uri) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
                var sample = 1
                while (opts.outWidth / sample > 2400 || opts.outHeight / sample > 2400) sample *= 2
                context.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }.getOrNull()
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var showClosed by remember { mutableStateOf(false) }
    var frame by remember { mutableStateOf(Size.Zero) }
    var shapeAspect by remember { mutableFloatStateOf(IslandSettings.customImageAspect.value.takeIf { it in setOf(2.4f, 1.6f, 1.0f) } ?: 2.4f) }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF0B0C0F)).systemBarsPadding().padding(20.dp)) {
            Text("Island picture", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.W800)
            Text("Pinch and drag to place it. The bright band is what the closed island shows.", color = Color.White.copy(alpha = .6f), fontSize = 13.sp)
            Spacer(Modifier.height(24.dp))
            val bmp = source
            val image: ImageBitmap? = remember(bmp) { bmp?.asImageBitmap() }
            Box(
                Modifier.fillMaxWidth().aspectRatio(shapeAspect).clip(RoundedCornerShape(36.dp)).background(Color.Black)
                    .border(1.dp, Color.White.copy(alpha = .2f), RoundedCornerShape(36.dp))
                    .pointerInput(image) {
                        detectTransformGestures { _, p, z, _ -> scale = (scale * z).coerceIn(1f, 6f); pan += p }
                    },
            ) {
                if (image != null) Canvas(Modifier.fillMaxSize()) {
                    frame = size
                    val base = maxOf(size.width / image.width, size.height / image.height)
                    val s = base * scale
                    val w = image.width * s; val h = image.height * s
                    // Keep the photo covering the frame while panning.
                    val maxX = (w - size.width) / 2f; val maxY = (h - size.height) / 2f
                    val px = pan.x.coerceIn(-maxX, maxX); val py = pan.y.coerceIn(-maxY, maxY)
                    drawImage(image, dstOffset = IntOffset(((size.width - w) / 2f + px).roundToInt(), ((size.height - h) / 2f + py).roundToInt()),
                        dstSize = IntSize(w.roundToInt(), h.roundToInt()))
                    val band = size.height * .32f
                    val dim = Color.Black.copy(alpha = if (showClosed) .85f else .35f)
                    drawRect(dim, Offset.Zero, Size(size.width, (size.height - band) / 2f))
                    drawRect(dim, Offset(0f, (size.height + band) / 2f), Size(size.width, (size.height - band) / 2f))
                    drawRect(Color.Black.copy(alpha = .3f), Offset(0f, (size.height - band) / 2f), Size(size.width, band))
                } else Text("Loading…", color = Color.White.copy(alpha = .6f), modifier = Modifier.align(Alignment.Center))
                Text(if (showClosed) "9:41" else "", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.W700, modifier = Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.height(16.dp))
            // The open island takes the shape picked here (owner, 2026-12-25).
            Row(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .08f)).padding(3.dp)) {
                listOf(2.4f to "Wide", 1.6f to "Card", 1.0f to "Square").forEach { (a, label) ->
                    Box(Modifier.clip(RoundedCornerShape(17.dp)).background(if (shapeAspect == a) Color.White else Color.Transparent)
                        .clickable { shapeAspect = a; scale = 1f; pan = Offset.Zero }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text(label, color = if (shapeAspect == a) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.W600)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .08f)).padding(3.dp)) {
                listOf(false to "Open island", true to "Closed island").forEach { (closed, label) ->
                    Box(Modifier.clip(RoundedCornerShape(17.dp)).background(if (showClosed == closed) Color.White else Color.Transparent)
                        .clickable { showClosed = closed }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text(label, color = if (showClosed == closed) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.W600)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = .1f)).clickable(onClick = onDone),
                    contentAlignment = Alignment.Center) { Text("Cancel", color = Color.White, fontWeight = FontWeight.W600) }
                Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White).clickable(enabled = bmp != null && frame.width > 0f) {
                    val b = bmp ?: return@clickable
                    val base = maxOf(frame.width / b.width, frame.height / b.height)
                    val s = base * scale
                    val w = b.width * s; val h = b.height * s
                    val maxX = (w - frame.width) / 2f; val maxY = (h - frame.height) / 2f
                    val px = pan.x.coerceIn(-maxX, maxX); val py = pan.y.coerceIn(-maxY, maxY)
                    val left = ((w - frame.width) / 2f - px) / s; val top = ((h - frame.height) / 2f - py) / s
                    val cw = frame.width / s; val ch = frame.height / s
                    runCatching {
                        val crop = Bitmap.createBitmap(b, left.roundToInt().coerceIn(0, b.width - 1), top.roundToInt().coerceIn(0, b.height - 1),
                            cw.roundToInt().coerceIn(1, b.width - left.roundToInt().coerceIn(0, b.width - 1)),
                            ch.roundToInt().coerceIn(1, b.height - top.roundToInt().coerceIn(0, b.height - 1)))
                        val out = Bitmap.createScaledBitmap(crop, 960, (960 / shapeAspect).roundToInt(), true)
                        IslandSettings.customImageAspect.value = shapeAspect
                        java.io.File(context.filesDir, "island_bg.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        IslandSettings.customImage.value = true
                        IslandSettings.customImageRev.value = IslandSettings.customImageRev.value + 1
                        IslandSettings.save()
                    }
                    onDone()
                }, contentAlignment = Alignment.Center) { Text("Apply", color = Color.Black, fontWeight = FontWeight.W700) }
            }
        }
    }
}

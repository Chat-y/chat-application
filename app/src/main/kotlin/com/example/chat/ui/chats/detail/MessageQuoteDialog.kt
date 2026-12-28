package com.example.chat.ui.chats.detail

import androidx.compose.ui.draw.clip
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import com.example.chat.domain.models.ChatMessage
import com.example.chat.ui.kit.ChatyConfirmationDialog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/** Whole canonical message from the selected bubble, never a highlighted text range. */
internal object MessageQuoteRenderer {
    // Owner, 2026-12-25: redesigned, Telegram style. A soft gradient backdrop, the sender's photo at the lower left and
    // a white chat bubble beside it with their name, the message and its time, and a small Chaty mark at the bottom.
    // Previous: a black card with the name and photo top right, "Message Quote" and a rule over white text.
    fun render(message: ChatMessage, senderName: String, avatar: Bitmap? = null): Bitmap {
        require(SelectionAction.copy in SelectionActionPolicy.available(listOf(message)))
        require(message.text.length <= 12000) { "This message is too long for one quote image." }
        val w = 1080
        val bubbleLeft = 200f; val bubbleRight = w - 64f
        val inner = (bubbleRight - bubbleLeft - 88f).toInt()
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff17212b.toInt(); textSize = 46f }
        val layout = StaticLayout.Builder.obtain(message.text, 0, message.text.length, bodyPaint, inner)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(14f, 1f).setIncludePad(false).build()
        val bubbleH = 44f + 52f + 16f + layout.height + 20f + 40f + 36f
        val height = (96f + bubbleH + 150f).toInt().coerceAtLeast(520)
        require(height <= 8192) { "This message is too long for one quote image." }
        val bitmap = Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(0f, 0f, w.toFloat(), height.toFloat(),
                intArrayOf(0xff2b5876.toInt(), 0xff4e4376.toInt(), 0xff1f3b4d.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), height.toFloat(), bg)
        // Soft light spots
        val spot = Paint(Paint.ANTI_ALIAS_FLAG)
        spot.shader = android.graphics.RadialGradient(w * 0.85f, 120f, 420f, 0x33ffffff, 0x00ffffff, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawCircle(w * 0.85f, 120f, 420f, spot)
        spot.shader = android.graphics.RadialGradient(120f, height - 80f, 360f, 0x22ffffff, 0x00ffffff, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawCircle(120f, height - 80f, 360f, spot)

        val top = 96f
        val bottom = top + bubbleH
        // Bubble with a small tail at the lower left
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0x33000000; canvas.drawRoundRect(RectF(bubbleLeft, top + 8f, bubbleRight, bottom + 8f), 46f, 46f, paint)
        paint.color = android.graphics.Color.WHITE
        canvas.drawRoundRect(RectF(bubbleLeft, top, bubbleRight, bottom), 46f, 46f, paint)
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(bubbleLeft + 20f, bottom - 46f); lineTo(bubbleLeft - 22f, bottom); lineTo(bubbleLeft + 46f, bottom - 6f); close()
        }, paint)
        // Photo, or the first letter on a tone
        val ax = 110f; val ay = bottom - 50f; val r = 50f
        paint.color = 0xff5b8def.toInt(); canvas.drawCircle(ax, ay, r, paint)
        paint.color = android.graphics.Color.WHITE; paint.textSize = 44f; paint.textAlign = Paint.Align.CENTER; paint.isFakeBoldText = true
        canvas.drawText(senderName.trim().take(1).uppercase().ifEmpty { "?" }, ax, ay + 16f, paint)
        paint.isFakeBoldText = false
        if (avatar != null) {
            canvas.save()
            canvas.clipPath(android.graphics.Path().apply { addCircle(ax, ay, r, android.graphics.Path.Direction.CW) })
            canvas.drawBitmap(avatar, null, RectF(ax - r, ay - r, ax + r, ay + r), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        }
        // Name
        paint.textAlign = Paint.Align.LEFT; paint.color = 0xff3a7bd5.toInt(); paint.textSize = 40f; paint.isFakeBoldText = true
        val name = android.text.TextUtils.ellipsize(senderName, TextPaint(paint), inner.toFloat(), android.text.TextUtils.TruncateAt.END).toString()
        canvas.drawText(name, bubbleLeft + 44f, top + 44f + 36f, paint)
        paint.isFakeBoldText = false
        // Message
        canvas.save(); canvas.translate(bubbleLeft + 44f, top + 44f + 52f + 16f); layout.draw(canvas); canvas.restore()
        // Time
        paint.textAlign = Paint.Align.RIGHT; paint.color = 0xff8a96a3.toInt(); paint.textSize = 30f
        val time = runCatching { java.time.format.DateTimeFormatter.ofPattern("h:mm a").format(java.time.LocalDateTime.ofInstant(message.createdAt, java.time.ZoneId.systemDefault())) }.getOrDefault("")
        canvas.drawText(time, bubbleRight - 36f, bottom - 30f, paint)
        // Mark
        paint.textAlign = Paint.Align.CENTER; paint.color = 0x99ffffff.toInt(); paint.textSize = 30f; paint.isFakeBoldText = true
        canvas.drawText("Chaty", w / 2f, height - 54f, paint)
        return bitmap
    }
}

@Composable
internal fun MessageQuoteDialog(message: ChatMessage, profile: com.example.chat.domain.models.UserProfile?, fallbackName: String, currentMessage: () -> ChatMessage?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestMessage by rememberUpdatedState(currentMessage)
    val pendingExport = remember { java.util.concurrent.atomic.AtomicReference<File?>(null) }
    DisposableEffect(message) { onDispose { pendingExport.getAndSet(null)?.delete() } }
    val senderName = profile?.displayName?.takeIf { it.isNotBlank() } ?: fallbackName
    val avatarUrl = profile?.avatarUrl

    var preview by remember(message, senderName, avatarUrl) { mutableStateOf<Bitmap?>(null) }
    var error by remember(message) { mutableStateOf<String?>(null) }
    var sharing by remember(message) { mutableStateOf(false) }
    LaunchedEffect(message, senderName, avatarUrl) {
        runCatching {
            val avatar = withContext(Dispatchers.IO) {
                avatarUrl?.let { url -> runCatching {
                    val request = coil.request.ImageRequest.Builder(context).data(url).size(104).allowHardware(false).build()
                    (coil.Coil.imageLoader(context).execute(request) as? coil.request.SuccessResult)?.drawable?.let {
                        it.toBitmap(104, 104)
                    }
                }.getOrNull() }
            }
            withContext(Dispatchers.Default) { MessageQuoteRenderer.render(message, senderName, avatar) }
        }
            .onSuccess { preview = it }.onFailure { error = it.message ?: "Could not create quote image." }
    }
    ChatyConfirmationDialog(onDismissRequest = onClose, title = { Text("Image quote") },
        text = { Column {
            // The image itself, rounded, with no explanation under it (owner, 2026-12-25).
            preview?.let { Image(it.asImageBitmap(), "Message quote image", Modifier.fillMaxWidth().heightIn(max = 480.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))) }
            error?.let { Text(it) }
        } },
        confirmButton = { TextButton(enabled = preview != null && !sharing, onClick = {
            sharing = true
            scope.launch {
                try {
                    val live = latestMessage()
                    require(live != null && live == message && SelectionAction.copy in SelectionActionPolicy.available(listOf(live))) { "Message changed or is no longer shareable." }
                    val image = requireNotNull(preview)
                    val file = withContext(Dispatchers.IO) {
                        val folder = File(context.cacheDir, "message_quotes").apply { mkdirs() }
                        folder.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
                        File.createTempFile("quote-", ".png", folder).also { out -> pendingExport.set(out); out.outputStream().use { require(image.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
                    }
                    require(latestMessage() == message) { "Message changed or is no longer shareable." }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newRawUri("Message quote", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share message quote"))
                    pendingExport.set(null) // The recipient needs the granted URI; keep until bounded cache cleanup.
                } catch (failure: Exception) { pendingExport.getAndSet(null)?.delete(); if (failure is kotlinx.coroutines.CancellationException) throw failure; error = failure.message ?: "Could not share quote image." }
                finally { sharing = false }
            }
        }) { Text(if (sharing) "Preparing…" else "Share") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } })
}

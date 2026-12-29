package com.example.chat.data.backup

import com.example.chat.data.local.SnapshotCodec
import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.Conversation
import com.example.chat.domain.models.UserProfile
import com.example.chat.ui.settings.universal.BackupRestoreLogic
import java.io.ByteArrayOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * The plaintext inside a cloud chat backup: a ZIP written and read as a stream (so a large backup never has to fit in
 * memory), which is then encrypted by [CloudBackupCrypto].
 *
 *   chats.json            chat list, people, per-chat local state (pinned/muted/archived), starred and pinned
 *                         messages, drafts
 *   messages/NNN.json     messages, a few chats per entry, each message in the snapshot cache's own format
 *   media.json            which media file belongs to which message attachment (before the files)
 *   media/NNN             the media files themselves (only ones already on the phone; nothing is downloaded)
 *   manifest.json         written last: kind, version, account, and the size and SHA-256 of every other entry
 *
 * Records reuse the app's existing serialisers: [SnapshotCodec] for chats and messages (the same format as the
 * encrypted snapshot cache, so view-once text is redacted exactly as it is there), [UserProfile.toJson], and
 * [BackupRestoreLogic.toJson]/[BackupRestoreLogic.fromJson] for the JSON text.
 *
 * Reading checks entry names against a fixed list, caps every entry and the total, and verifies the manifest at the
 * end. Chats are handed back only after the whole archive checked out; media goes to [read]'s sink as it is read, and
 * the caller removes it again if the read fails.
 */
object CloudBackupArchive {
    const val KIND = "chaty_cloud_backup"
    const val SCHEMA_VERSION = 1
    const val MAX_JSON_ENTRY_BYTES = 64L * 1024 * 1024
    const val MAX_MEDIA_FILE_BYTES = 48L * 1024 * 1024
    const val MAX_TOTAL_BYTES = 4L * 1024 * 1024 * 1024
    private const val MAX_ENTRIES = 200_000
    private const val ROOM_BATCH_JSON_BYTES = 4 * 1024 * 1024
    private val ENTRY_NAME = Regex("^(manifest\\.json|chats\\.json|media\\.json|messages/\\d{1,6}\\.json|media/\\d{1,7})$")

    class InvalidArchive(message: String) : IOException(message)

    data class Content(
        val accountId: String,
        val createdAt: String,
        val conversations: List<Conversation>,
        val users: List<UserProfile>,
        val messages: Map<String, List<ChatMessage>>,
        /** Per-chat local state as stored by ApiBackendService ("conv"): {chatId: {pinned, muted, archived}}. */
        val conversationState: Map<String, Any?> = emptyMap(),
        /** Per-message local state ("msg"): {chatId: {messageId: {starred, pinned}}}. */
        val messageState: Map<String, Any?> = emptyMap(),
        val drafts: Map<String, String> = emptyMap(),
    ) {
        val messageCount: Int get() = messages.values.sumOf { it.size }
    }

    /** One media file to include. [open] reads it from the phone's own cache; null skips it. */
    class MediaItem(
        val conversationId: String,
        val messageId: String,
        val attachmentId: String,
        val open: () -> ByteArray?,
    )

    data class MediaRef(val conversationId: String, val messageId: String, val attachmentId: String)

    data class WriteSummary(val chats: Int, val messages: Int, val mediaFiles: Int, val mediaBytes: Long, val mediaSkipped: Int)

    /** Writes the archive to [out] (which this closes). */
    fun write(out: OutputStream, content: Content, media: List<MediaItem> = emptyList(),
              maxMediaBytes: Long = Long.MAX_VALUE, checkActive: () -> Unit = {}): WriteSummary {
        val manifestEntries = JSONArray()
        var mediaFiles = 0
        var mediaBytes = 0L
        var skipped = 0
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, level: Int, body: (OutputStream) -> Unit) {
                checkActive()
                zip.setLevel(level)
                zip.putNextEntry(ZipEntry(name))
                val hashing = HashingOutputStream(zip)
                body(hashing)
                zip.closeEntry()
                manifestEntries.put(JSONObject().put("name", name).put("bytes", hashing.count).put("sha256", hashing.hex()))
            }
            fun jsonEntry(name: String, value: Any?) = entry(name, Deflater.DEFAULT_COMPRESSION) {
                it.write(BackupRestoreLogic.toJson(value).toByteArray(Charsets.UTF_8))
            }

            jsonEntry("chats.json", linkedMapOf(
                "conversations" to content.conversations.map { SnapshotCodec.conversationToJson(it) },
                "users" to content.users.map { it.toJson() },
                "conversation_state" to content.conversationState,
                "message_state" to content.messageState,
                "drafts" to content.drafts,
            ))

            // Messages: several chats per entry, each entry kept to a few MB of JSON.
            var batch = linkedMapOf<String, Any?>()
            var batchBytes = 0
            var batchIndex = 0
            fun flushBatch() {
                if (batch.isEmpty()) return
                jsonEntry("messages/%03d.json".format(batchIndex++), mapOf("rooms" to batch))
                batch = linkedMapOf()
                batchBytes = 0
            }
            for ((roomId, list) in content.messages) {
                if (roomId.isBlank() || list.isEmpty()) continue
                val rows = list.map { SnapshotCodec.chatMessageToJson(it) }
                val size = rows.size * 400
                if (batch.isNotEmpty() && batchBytes + size > ROOM_BATCH_JSON_BYTES) flushBatch()
                batch[roomId] = rows
                batchBytes += size
            }
            flushBatch()

            // Media: the index first (so a reader can place each file as it streams past), then the files, stored
            // without compression (they are already compressed formats). A file that cannot be read or does not fit
            // is skipped; its index line then simply has no file.
            val names = media.mapIndexed { i, item -> item to "media/%07d".format(i) }
            val index = JSONArray()
            for ((item, name) in names) {
                index.put(JSONObject().put("name", name).put("conversation_id", item.conversationId)
                    .put("message_id", item.messageId).put("attachment_id", item.attachmentId))
            }
            entry("media.json", Deflater.DEFAULT_COMPRESSION) { it.write(JSONObject().put("files", index).toString().toByteArray(Charsets.UTF_8)) }
            for ((item, name) in names) {
                checkActive()
                val bytes = runCatching { item.open() }.getOrNull()
                if (bytes == null || bytes.isEmpty() || bytes.size > MAX_MEDIA_FILE_BYTES || mediaBytes + bytes.size > maxMediaBytes) {
                    skipped++
                    continue
                }
                entry(name, Deflater.NO_COMPRESSION) { it.write(bytes) }
                mediaFiles++
                mediaBytes += bytes.size
            }

            checkActive()
            zip.setLevel(Deflater.DEFAULT_COMPRESSION)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(JSONObject()
                .put("kind", KIND)
                .put("schemaVersion", SCHEMA_VERSION)
                .put("createdAt", content.createdAt)
                .put("accountId", content.accountId)
                .put("entries", manifestEntries)
                .toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return WriteSummary(content.conversations.size, content.messageCount, mediaFiles, mediaBytes, skipped)
    }

    /**
     * Reads and verifies an archive. Media files go to [mediaSink] as they are read (with their message reference);
     * if this throws, the caller must undo what the sink stored. The chats come back only once every entry matched
     * the manifest.
     */
    fun read(input: InputStream, expectedAccountId: String?, mediaSink: (MediaRef, ByteArray) -> Unit = { _, _ -> }): Content {
        val seen = LinkedHashMap<String, Pair<Long, String>>()
        val jsonEntries = HashMap<String, ByteArray>()
        var manifest: JSONObject? = null
        var mediaIndex: Map<String, MediaRef>? = null
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (!ENTRY_NAME.matches(name)) throw InvalidArchive("The backup contains an unexpected file.")
                if (seen.containsKey(name) || (name == "manifest.json" && manifest != null)) throw InvalidArchive("The backup contains a duplicate file.")
                if (seen.size >= MAX_ENTRIES) throw InvalidArchive("The backup contains too many files.")
                val isMedia = name.startsWith("media/")
                val cap = if (isMedia) MAX_MEDIA_FILE_BYTES else MAX_JSON_ENTRY_BYTES
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(64 * 1024)
                var size = 0L
                while (true) {
                    val r = zip.read(chunk)
                    if (r < 0) break
                    size += r
                    total += r
                    if (size > cap) throw InvalidArchive("A file inside the backup is too large.")
                    if (total > MAX_TOTAL_BYTES) throw InvalidArchive("The backup expands to more data than is allowed.")
                    digest.update(chunk, 0, r)
                    buffer.write(chunk, 0, r)
                }
                val bytes = buffer.toByteArray()
                if (name == "manifest.json") {
                    manifest = try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (_: Exception) {
                        throw InvalidArchive("The backup manifest is unreadable.")
                    }
                } else {
                    seen[name] = size to digest.digest().joinToString("") { "%02x".format(it) }
                    when {
                        name == "media.json" -> mediaIndex = parseMediaIndex(bytes)
                        isMedia -> {
                            // The index always comes first; a file without an index line is not placed anywhere.
                            val ref = mediaIndex?.get(name) ?: throw InvalidArchive("The backup media list is missing.")
                            mediaSink(ref, bytes)
                        }
                        else -> jsonEntries[name] = bytes
                    }
                }
                zip.closeEntry()
            }
            // Read the rest of the underlying stream (the ZIP directory), so an encrypted backup's last chunk is
            // checked too and a file cut short or extended is refused.
            val rest = ByteArray(64 * 1024)
            while (input.read(rest) >= 0) Unit
        }
        val m = manifest ?: throw InvalidArchive("The backup has no manifest.")
        if (m.optString("kind") != KIND) throw InvalidArchive("This is not a Chaty chat backup.")
        val version = m.optInt("schemaVersion", -1)
        if (version != SCHEMA_VERSION) throw InvalidArchive("This backup was made by a newer Chaty. Update the app.")
        val accountId = m.optString("accountId")
        if (expectedAccountId != null && accountId != expectedAccountId) throw InvalidArchive("This backup belongs to another account.")
        val declared = m.optJSONArray("entries") ?: throw InvalidArchive("The backup manifest lists nothing.")
        val declaredByName = HashMap<String, Pair<Long, String>>()
        for (i in 0 until declared.length()) {
            val d = declared.getJSONObject(i)
            declaredByName[d.getString("name")] = d.getLong("bytes") to d.getString("sha256")
        }
        if (declaredByName != seen) throw InvalidArchive("The backup contents do not match its manifest.")
        val chats = jsonEntries["chats.json"] ?: throw InvalidArchive("The backup has no chat list.")

        val chatsMap = BackupRestoreLogic.fromJson(String(chats, Charsets.UTF_8))
        val conversations = (chatsMap["conversations"] as? List<*>).orEmpty().mapNotNull { row ->
            asMap(row)?.let { runCatching { SnapshotCodec.conversationFromJson(it) }.getOrNull() }
        }.filter { it.id.isNotBlank() }
        val users = (chatsMap["users"] as? List<*>).orEmpty().mapNotNull { row ->
            asMap(row)?.let { runCatching { UserProfile.fromJson(it) }.getOrNull() }
        }.filter { it.id.isNotBlank() }
        val messages = LinkedHashMap<String, List<ChatMessage>>()
        for (name in jsonEntries.keys.filter { it.startsWith("messages/") }.sorted()) {
            val rooms = asMap(BackupRestoreLogic.fromJson(String(jsonEntries.getValue(name), Charsets.UTF_8))["rooms"]).orEmpty()
            for ((roomId, rows) in rooms) {
                val list = (rows as? List<*>).orEmpty().mapNotNull { row ->
                    asMap(row)?.let { runCatching { SnapshotCodec.chatMessageFromJson(it) }.getOrNull() }
                }.filter { it.id.isNotBlank() && it.conversationId == roomId }
                if (list.isNotEmpty()) messages[roomId] = (messages[roomId].orEmpty() + list).distinctBy { it.id }.sortedBy { it.createdAt }
            }
        }
        @Suppress("UNCHECKED_CAST")
        val drafts = asMap(chatsMap["drafts"]).orEmpty().mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
        return Content(
            accountId = accountId,
            createdAt = m.optString("createdAt"),
            conversations = conversations,
            users = users,
            messages = messages,
            conversationState = asMap(chatsMap["conversation_state"]).orEmpty(),
            messageState = asMap(chatsMap["message_state"]).orEmpty(),
            drafts = drafts,
        )
    }

    private fun parseMediaIndex(bytes: ByteArray): Map<String, MediaRef> {
        val files = try { JSONObject(String(bytes, Charsets.UTF_8)).getJSONArray("files") } catch (_: Exception) {
            throw InvalidArchive("The backup media list is unreadable.")
        }
        val out = HashMap<String, MediaRef>()
        for (i in 0 until files.length()) {
            val o = files.getJSONObject(i)
            val ref = MediaRef(o.optString("conversation_id"), o.optString("message_id"), o.optString("attachment_id"))
            if (ref.conversationId.isBlank() || ref.messageId.isBlank() || ref.attachmentId.isBlank()) continue
            out[o.getString("name")] = ref
        }
        return out
    }

    private fun asMap(value: Any?): Map<String, Any?>? =
        (value as? Map<*, *>)?.entries?.associate { (k, v) -> k.toString() to v }

    private class HashingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        private val digest = MessageDigest.getInstance("SHA-256")
        var count = 0L
            private set
        override fun write(b: Int) { out.write(b); digest.update(b.toByte()); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); digest.update(b, off, len); count += len }
        override fun close() { /* the zip entry is closed by the caller */ }
        fun hex(): String = digest.digest().joinToString("") { "%02x".format(it) }
    }
}

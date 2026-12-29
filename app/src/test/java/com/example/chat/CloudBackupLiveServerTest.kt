package com.example.chat

import com.example.chat.data.backup.CloudBackupArchive
import com.example.chat.data.backup.CloudBackupClient
import com.example.chat.data.backup.CloudBackupCrypto
import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.Conversation
import com.example.chat.domain.models.ConversationType
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.Proxy
import java.time.Instant
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Real end-to-end round trip of the cloud chat backup against a locally running Chaty server: the app's own archive,
 * encryption and HTTP client against the real /e2ee/backup/chats routes. Runs only when a developer has started a
 * local server and written its address and a test account's token to /tmp/cbk_e2e/live.json; skipped otherwise.
 */
class CloudBackupLiveServerTest {
    @Test fun backupUploadLatestDownloadRestoreReplaceDelete() {
        val cfgFile = File("/tmp/cbk_e2e/live.json")
        assumeTrue("no local test server configured", cfgFile.isFile)
        val cfg = JSONObject(cfgFile.readText())
        val http = OkHttpClient.Builder().proxy(Proxy.NO_PROXY).readTimeout(60, TimeUnit.SECONDS).build()
        val client = CloudBackupClient(http, cfg.getString("base"), cfg.getString("tenant"), { cfg.getString("token") })
        val userId = cfg.optString("user_id", "live-user").ifBlank { "live-user" }
        val t0 = Instant.parse("2026-12-01T10:00:00Z")
        val rooms = (1..3).associate { r ->
            "room$r" to (1..400).map { i ->
                ChatMessage(id = "r${r}m$i", conversationId = "room$r", senderId = "u$r", text = "message $i in room $r ✓",
                    createdAt = t0.plusSeconds(i * 60L))
            }
        }
        val content = CloudBackupArchive.Content(
            accountId = userId, createdAt = "2026-12-29T10:00:00Z",
            conversations = rooms.keys.map { Conversation(id = it, type = ConversationType.direct, title = it,
                participantIds = listOf("u1"), lastMessageText = "", lastMessageTime = t0, lastMessageSenderId = "u1") },
            users = emptyList(), messages = rooms,
        )
        val kdf = CloudBackupCrypto.KdfParams(CloudBackupCrypto.KdfParams.ARGON2ID, ByteArray(16) { (it * 7).toByte() }, 8 * 1024, 1, 1)
        val key = CloudBackupCrypto.deriveKey("live round trip 2026".toCharArray(), kdf)
        val dir = createTempDir("cbk-live")
        try {
            val photo = ByteArray(2_500_000) { (it % 251).toByte() }  // forces several upload parts
            val upload = File(dir, "up.chbk")
            FileOutputStream(upload).use { raw ->
                CloudBackupArchive.write(CloudBackupCrypto.encryptingStream(raw, key), content,
                    listOf(CloudBackupArchive.MediaItem("room1", "r1m5", "att-5") { photo }))
            }
            val info = CloudBackupClient.UploadInfo(kdf, key.keyCheck, "password", true, 3, 1200, "test (1)")
            var lastProgress = 0L
            val meta = client.upload(upload, info) { done, _ -> lastProgress = done }
            assertEquals(upload.length(), meta.sizeBytes)
            assertEquals(upload.length(), lastProgress)

            val latest = client.latest()!!
            assertEquals(meta.backupId, latest.backupId)
            assertEquals(kdf, latest.kdf)
            assertEquals(1200, latest.messageCount)
            // Wrong password is caught from the metadata alone, before any download.
            assertFalse(CloudBackupCrypto.deriveKey("live round trip 2025".toCharArray(), latest.kdf).matches(latest.keyCheck))
            val again = CloudBackupCrypto.deriveKey("live round trip 2026".toCharArray(), latest.kdf)
            assertTrue(again.matches(latest.keyCheck))

            // Download continues from a partial file (byte range), then decrypt and read everything back.
            val down = File(dir, "down.chbk")
            down.writeBytes(upload.readBytes().copyOf(700_000))
            client.download(latest, down)
            assertEquals(CloudBackupClient.sha256Hex(upload), CloudBackupClient.sha256Hex(down))
            val media = mutableMapOf<String, Int>()
            val back = FileInputStream(down).use {
                CloudBackupArchive.read(CloudBackupCrypto.decryptingStream(it, again), userId) { ref, bytes -> media[ref.messageId] = bytes.size }
            }
            assertEquals(1200, back.messageCount)
            assertEquals(rooms.mapValues { e -> e.value.map { it.text } }, back.messages.mapValues { e -> e.value.map { it.text } })
            assertEquals(mapOf("r1m5" to photo.size), media)

            // A second backup replaces the first; the first can no longer be downloaded.
            val second = File(dir, "up2.chbk")
            FileOutputStream(second).use { raw -> CloudBackupArchive.write(CloudBackupCrypto.encryptingStream(raw, key), content) }
            val meta2 = client.upload(second, info.copy(includesMedia = false))
            assertEquals(meta2.backupId, client.latest()!!.backupId)
            try {
                client.download(latest, File(dir, "old.chbk"))
                throw AssertionError("old backup still downloadable")
            } catch (e: CloudBackupClient.ServerException) {
                assertEquals(404, e.code)
            }
            client.delete(meta2.backupId)
            assertNull(client.latest())
        } finally {
            dir.deleteRecursively()
        }
    }
}

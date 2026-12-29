package com.example.chat

import com.example.chat.data.backup.CloudBackupArchive
import com.example.chat.data.backup.CloudBackupCrypto
import com.example.chat.data.backup.RestoredChatHistory
import com.example.chat.data.messaging.SnapshotCacheStore
import com.example.chat.domain.models.ChatMessage
import com.example.chat.domain.models.Conversation
import com.example.chat.domain.models.ConversationType
import com.example.chat.domain.models.MessageAttachment
import com.example.chat.domain.models.MessageType
import com.example.chat.domain.models.UserProfile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The backup/restore serializer (chat list, messages, local state, media) and the restored-history merge. */
class CloudBackupArchiveTest {
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")

    private fun msg(room: String, id: String, minute: Long, text: String = "hello $id", attachment: MessageAttachment? = null,
                    type: MessageType = MessageType.text) =
        ChatMessage(id = id, conversationId = room, senderId = "u1", type = type, text = text, attachment = attachment,
            createdAt = t0.plusSeconds(minute * 60), metadata = mapOf("k" to "v"))

    private fun conv(id: String, title: String) = Conversation(id = id, type = ConversationType.direct, title = title,
        participantIds = listOf("u1", "u2"), lastMessageText = "last", lastMessageTime = t0, lastMessageSenderId = "u2")

    private fun content(): CloudBackupArchive.Content {
        val photo = MessageAttachment(id = "att1", type = "image", name = "p.jpg", size = "3 KB", url = "https://x/p.jpg")
        return CloudBackupArchive.Content(
            accountId = "user-1",
            createdAt = "2026-12-29T10:00:00Z",
            conversations = listOf(conv("r1", "Asha"), conv("r2", "Team")),
            users = listOf(UserProfile(id = "u2", displayName = "Asha", username = "asha", avatarInitials = "A",
                avatarColorHex = "0xFF000000", about = "", lastSeenAt = t0)),
            messages = mapOf(
                "r1" to listOf(msg("r1", "m1", 1), msg("r1", "m2", 2, "తెలుగు ✓ emoji 🎉"),
                    msg("r1", "m3", 3, "", photo, MessageType.image)),
                "r2" to (1..250).map { msg("r2", "g$it", it.toLong(), "group message $it") },
            ),
            conversationState = mapOf("r1" to mapOf("pinned" to true, "muted" to false)),
            messageState = mapOf("r1" to mapOf("m2" to mapOf("starred" to true))),
            drafts = mapOf("r2" to "half-written"),
        )
    }

    private fun writeArchive(c: CloudBackupArchive.Content, media: List<CloudBackupArchive.MediaItem> = emptyList()): ByteArray {
        val out = ByteArrayOutputStream()
        CloudBackupArchive.write(out, c, media)
        return out.toByteArray()
    }

    @Test fun roundTripKeepsChatsMessagesStateDraftsAndMedia() {
        val photoBytes = ByteArray(3000).also(SecureRandom()::nextBytes)
        val c = content()
        val media = listOf(
            CloudBackupArchive.MediaItem("r1", "m3", "att1") { photoBytes },
            CloudBackupArchive.MediaItem("r1", "gone", "att9") { null },  // no longer on the phone: skipped
        )
        val out = ByteArrayOutputStream()
        val summary = CloudBackupArchive.write(out, c, media)
        assertEquals(2, summary.chats)
        assertEquals(253, summary.messages)
        assertEquals(1, summary.mediaFiles)
        assertEquals(1, summary.mediaSkipped)

        val placed = mutableListOf<Pair<CloudBackupArchive.MediaRef, ByteArray>>()
        val back = CloudBackupArchive.read(ByteArrayInputStream(out.toByteArray()), "user-1") { ref, bytes -> placed += ref to bytes }
        assertEquals(listOf("r1", "r2"), back.conversations.map { it.id })
        assertEquals("Asha", back.conversations[0].title)
        assertEquals("asha", back.users.single().username)
        assertEquals(c.messages.mapValues { l -> l.value.map { it.id } }, back.messages.mapValues { l -> l.value.map { it.id } })
        assertEquals("తెలుగు ✓ emoji 🎉", back.messages.getValue("r1")[1].text)
        assertEquals("att1", back.messages.getValue("r1")[2].attachment?.id)
        assertEquals(MessageType.image, back.messages.getValue("r1")[2].type)
        assertEquals(c.messages.getValue("r2")[10].createdAt, back.messages.getValue("r2")[10].createdAt)
        assertEquals(true, (back.conversationState["r1"] as Map<*, *>)["pinned"])
        assertEquals(true, ((back.messageState["r1"] as Map<*, *>)["m2"] as Map<*, *>)["starred"])
        assertEquals("half-written", back.drafts["r2"])
        assertEquals(1, placed.size)
        assertEquals(CloudBackupArchive.MediaRef("r1", "m3", "att1"), placed[0].first)
        assertArrayEquals(photoBytes, placed[0].second)
    }

    @Test fun viewOnceTextIsNeverWrittenIntoTheBackup() {
        val secret = "view once secret text"
        val vo = ChatMessage(id = "v1", conversationId = "r1", senderId = "u2", text = secret, createdAt = t0,
            metadata = mapOf("view_once" to true))
        val c = content().copy(messages = mapOf("r1" to listOf(vo)))
        val zip = writeArchive(c)
        val all = ZipInputStream(ByteArrayInputStream(zip)).use { z ->
            generateSequence { z.nextEntry }.joinToString("") { String(z.readBytes()) }
        }
        assertTrue("view-once text leaked", !all.contains(secret))
    }

    @Test fun anotherAccountsBackupIsRefused() {
        val zip = writeArchive(content())
        try {
            CloudBackupArchive.read(ByteArrayInputStream(zip), "someone-else")
            fail("restored another account's backup")
        } catch (_: CloudBackupArchive.InvalidArchive) {
        }
    }

    @Test fun changedOrUnexpectedEntriesAreRefused() {
        val zip = writeArchive(content())
        // Re-pack with one message entry changed: the manifest no longer matches.
        assertInvalid(repack(zip) { name, bytes -> if (name.startsWith("messages/")) String(bytes).replace("hello m1", "HELLO m1").toByteArray() else bytes })
        // An extra file that is not part of the format.
        assertInvalid(repack(zip, extra = "../evil.sh" to "x".toByteArray()))
        // No manifest at all.
        assertInvalid(repack(zip, drop = "manifest.json"))
        // A file dropped (but listed in the manifest).
        assertInvalid(repack(zip, drop = "chats.json"))
    }

    @Test fun encryptedBackupRoundTripAndWrongPassword() {
        val kdf = CloudBackupCrypto.KdfParams(CloudBackupCrypto.KdfParams.ARGON2ID, ByteArray(16) { it.toByte() }, 8 * 1024, 1, 1)
        val key = CloudBackupCrypto.deriveKey("family chats 2026".toCharArray(), kdf)
        val sink = ByteArrayOutputStream()
        CloudBackupArchive.write(CloudBackupCrypto.encryptingStream(sink, key), content())
        val file = sink.toByteArray()
        assertTrue(!String(file, Charsets.ISO_8859_1).contains("group message"))
        val back = CloudBackupArchive.read(CloudBackupCrypto.decryptingStream(ByteArrayInputStream(file), key), "user-1")
        assertEquals(253, back.messageCount)
        val wrong = CloudBackupCrypto.deriveKey("family chats 2025".toCharArray(), kdf)
        try {
            CloudBackupArchive.read(CloudBackupCrypto.decryptingStream(ByteArrayInputStream(file), wrong), "user-1")
            fail("wrong password accepted")
        } catch (_: CloudBackupCrypto.WrongKeyException) {
        }
        // A flipped byte deep inside: rejected, and nothing comes back.
        val bad = file.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 0x40).toByte() }
        try {
            CloudBackupArchive.read(CloudBackupCrypto.decryptingStream(ByteArrayInputStream(bad), key), "user-1")
            fail("tampered backup accepted")
        } catch (_: java.io.IOException) {
        }
    }

    @Test fun restoredHistoryShowsOnlyWhatIsOlderThanTheLiveWindow() {
        val restored = (1..10).map { msg("r1", "m$it", it.toLong()) }
        val live = listOf(msg("r1", "m8", 8, "edited on server"), msg("r1", "m9", 9), msg("r1", "m11", 11))
        val merged = RestoredChatHistory.merge(restored, live)
        assertEquals((1..7).map { "m$it" } + listOf("m8", "m9", "m11"), merged.map { it.id })
        assertEquals("edited on server", merged.first { it.id == "m8" }.text)  // the server's copy wins
        // m10 was in the window on the server and is gone there: it does not come back.
        assertTrue(merged.none { it.id == "m10" })
        assertEquals(restored, RestoredChatHistory.merge(restored, emptyList()))
        assertEquals(live, RestoredChatHistory.merge(emptyList(), live))
    }

    @Test fun restoredHistoryIsSavedPerAccountAndCleared() = runBlocking {
        val store = MemoryStore()
        val history = RestoredChatHistory().apply { attach(store) }
        history.ensureLoaded("ns-a")
        history.put("ns-a", "r1", listOf(msg("r1", "a1", 1), msg("r1", "a2", 2), msg("r2", "wrong-room", 3)))
        history.put("ns-a", "r1", listOf(msg("r1", "a2", 2), msg("r1", "a0", 0)))
        assertEquals(listOf("a0", "a1", "a2"), history.messagesFor("ns-a", "r1").map { it.id })

        // A fresh process loads it back from the encrypted snapshot store.
        val reloaded = RestoredChatHistory().apply { attach(store) }
        reloaded.ensureLoaded("ns-a")
        assertEquals(listOf("a0", "a1", "a2"), reloaded.messagesFor("ns-a", "r1").map { it.id })
        assertEquals(3, reloaded.withOlderHistory("r1", emptyList()) { "ns-a" }.size)
        // Another account never sees it.
        assertTrue(reloaded.withOlderHistory("r1", emptyList()) { "ns-b" }.isEmpty())
        assertTrue(reloaded.messagesFor("ns-b", "r1").isEmpty())

        reloaded.forget("ns-a", "r1", "a1")
        assertEquals(listOf("a0", "a2"), reloaded.messagesFor("ns-a", "r1").map { it.id })
        reloaded.clearRoom("ns-a", "r1")
        assertTrue(reloaded.messagesFor("ns-a", "r1").isEmpty())
        val again = RestoredChatHistory().apply { attach(store) }
        again.ensureLoaded("ns-a")
        assertTrue(again.isEmpty)
        // Switching accounts drops the other account's rows from memory.
        reloaded.put("ns-a", "r1", listOf(msg("r1", "x", 1)))
        reloaded.ensureLoaded("ns-b")
        assertTrue(reloaded.messagesFor("ns-a", "r1").isEmpty())
    }

    private class MemoryStore : SnapshotCacheStore {
        val data = HashMap<String, Any?>()
        override suspend fun readJson(userId: String, scope: String): Any? = data["$userId|$scope"]
        override suspend fun writeJson(userId: String, scope: String, value: Any?) {
            // Round-trip through JSON text, like the real encrypted store.
            val text = com.example.chat.ui.settings.universal.BackupRestoreLogic.toJson(mapOf("v" to value))
            data["$userId|$scope"] = com.example.chat.ui.settings.universal.BackupRestoreLogic.fromJson(text)["v"]
        }
    }

    private fun assertInvalid(zip: ByteArray) {
        try {
            CloudBackupArchive.read(ByteArrayInputStream(zip), "user-1")
            fail("invalid archive accepted")
        } catch (_: CloudBackupArchive.InvalidArchive) {
        }
    }

    private fun repack(zip: ByteArray, drop: String? = null, extra: Pair<String, ByteArray>? = null,
                       change: (String, ByteArray) -> ByteArray = { _, b -> b }): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zo ->
            ZipInputStream(ByteArrayInputStream(zip)).use { zi ->
                while (true) {
                    val e = zi.nextEntry ?: break
                    val bytes = zi.readBytes()
                    if (e.name == drop) continue
                    zo.putNextEntry(ZipEntry(e.name)); zo.write(change(e.name, bytes)); zo.closeEntry()
                }
            }
            extra?.let { (n, b) -> zo.putNextEntry(ZipEntry(n)); zo.write(b); zo.closeEntry() }
        }
        return out.toByteArray()
    }

    private fun repack(zip: ByteArray, change: (String, ByteArray) -> ByteArray): ByteArray = repack(zip, null, null, change)
}

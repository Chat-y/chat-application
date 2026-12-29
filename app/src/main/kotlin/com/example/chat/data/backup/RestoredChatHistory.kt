package com.example.chat.data.backup

import com.example.chat.data.local.SnapshotCodec
import com.example.chat.data.messaging.SnapshotCacheStore
import com.example.chat.domain.models.ChatMessage
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Messages brought back from a cloud chat backup, kept per chat in the encrypted snapshot cache of the account.
 *
 * Why a separate store: the chat screen shows the server's latest window of messages (and the server's copy wins
 * for every message in that window), so restored messages older than that window would vanish on the next sync.
 * [withOlderHistory] adds the restored messages that are older than the oldest message the app holds for the chat,
 * and only those, so anything the server still has always comes from the server, and a message deleted on the
 * server inside the window does not come back. Clearing a chat or deleting a message also removes it here.
 *
 * Bound to one account namespace at a time; switching accounts drops what is in memory and loads the other one.
 */
class RestoredChatHistory {
    @Volatile private var store: SnapshotCacheStore? = null
    @Volatile private var namespace: String? = null
    private val rooms = ConcurrentHashMap<String, List<ChatMessage>>()
    private val mutex = Mutex()

    fun attach(store: SnapshotCacheStore) { this.store = store }

    val isEmpty: Boolean get() = rooms.isEmpty()

    fun messagesFor(namespace: String?, roomId: String): List<ChatMessage> =
        if (namespace != null && namespace == this.namespace) rooms[roomId].orEmpty() else emptyList()

    /** Loads the restored history of [ns] (once; again only after another account was loaded). */
    suspend fun ensureLoaded(ns: String) = mutex.withLock {
        if (namespace == ns) return@withLock
        rooms.clear()
        namespace = ns
        val cache = store ?: return@withLock
        val ids = (runCatching { cache.readJson(ns, INDEX_SCOPE) }.getOrNull() as? List<*>).orEmpty().mapNotNull { it as? String }
        for (roomId in ids) {
            val raw = runCatching { cache.readJson(ns, roomScope(roomId)) }.getOrNull() as? List<*> ?: continue
            val list = decode(roomId, raw)
            if (list.isNotEmpty()) rooms[roomId] = list
        }
    }

    /** Adds [messages] to the restored history of [roomId] (deduplicated by id) and saves it. */
    suspend fun put(ns: String, roomId: String, messages: List<ChatMessage>) {
        if (roomId.isBlank() || messages.isEmpty()) return
        mutex.withLock {
            if (namespace != ns) { rooms.clear(); namespace = ns }
            val merged = (rooms[roomId].orEmpty() + messages.filter { it.conversationId == roomId && it.id.isNotBlank() })
                .distinctBy { it.id }.sortedBy { it.createdAt }
            rooms[roomId] = merged
            persist(ns, roomId)
        }
    }

    suspend fun clearRoom(ns: String, roomId: String) = mutex.withLock {
        if (namespace != ns || rooms.remove(roomId) == null) return@withLock
        persist(ns, roomId)
    }

    suspend fun forget(ns: String, roomId: String, messageId: String) = mutex.withLock {
        if (namespace != ns) return@withLock
        val current = rooms[roomId] ?: return@withLock
        val next = current.filterNot { it.id == messageId }
        if (next.size == current.size) return@withLock
        if (next.isEmpty()) rooms.remove(roomId) else rooms[roomId] = next
        persist(ns, roomId)
    }

    /** [live] plus the restored messages older than the oldest live one. [currentNamespace] is only asked when
     *  there is restored history at all, so chats without any cost nothing extra. */
    fun withOlderHistory(roomId: String, live: List<ChatMessage>, currentNamespace: () -> String?): List<ChatMessage> {
        if (rooms.isEmpty()) return live
        val restored = rooms[roomId] ?: return live
        if (currentNamespace() != namespace) return live
        return merge(restored, live)
    }

    private suspend fun persist(ns: String, roomId: String) {
        val cache = store ?: return
        val list = rooms[roomId]
        runCatching {
            if (list == null) cache.writeJson(ns, roomScope(roomId), emptyList<Any>())
            else cache.writeJson(ns, roomScope(roomId), list.map { SnapshotCodec.chatMessageToJson(it) })
            cache.writeJson(ns, INDEX_SCOPE, rooms.keys.sorted())
        }
    }

    companion object {
        private const val INDEX_SCOPE = "cloud_restored_index_v1"
        private fun roomScope(roomId: String) = "cloud_restored_v1_$roomId"

        fun decode(roomId: String, raw: List<*>): List<ChatMessage> = raw.mapNotNull { row ->
            (row as? Map<*, *>)?.let { map ->
                runCatching { SnapshotCodec.chatMessageFromJson(map.entries.associate { (k, v) -> k.toString() to v }) }.getOrNull()
            }
        }.filter { it.id.isNotBlank() && it.conversationId == roomId }.sortedBy { it.createdAt }

        /** Pure: restored messages strictly older than the oldest live message and not already live, then live. */
        fun merge(restored: List<ChatMessage>, live: List<ChatMessage>): List<ChatMessage> {
            if (restored.isEmpty()) return live
            if (live.isEmpty()) return restored
            val oldest = live.minOf { it.createdAt }
            val liveIds = live.asSequence().map { it.id }.toHashSet()
            val older = restored.filter { it.createdAt.isBefore(oldest) && it.id !in liveIds }
            return if (older.isEmpty()) live else older + live
        }
    }
}

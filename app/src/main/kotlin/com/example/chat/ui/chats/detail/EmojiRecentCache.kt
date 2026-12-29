package com.example.chat.ui.chats.detail

import org.json.JSONArray
import org.json.JSONObject

/** Item in the bounded recently-used emoji cache (Dart RecentEmojiItem). */
data class RecentEmojiItem(
    val unicode: String,
    val label: String,
    val lastUsedTimestamp: Long,
    /** How many times it was picked; orders the panel's "Frequently used" section. */
    val useCount: Int = 1,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("unicode", unicode)
        .put("label", label)
        .put("ts", lastUsedTimestamp)
        .put("count", useCount)

    companion object {
        fun fromJson(json: JSONObject): RecentEmojiItem = RecentEmojiItem(
            unicode = json.optString("unicode", "😊"),
            label = json.optString("label", "Smiling Face"),
            lastUsedTimestamp = json.optLong("ts", 0),
            useCount = json.optInt("count", 1).coerceAtLeast(1),
        )
    }
}

/** Persistence seam for the recents cache; the owner wires SharedPreferences
 *  (Dart pref key 'chaty_recent_emojis_v1'). Default keeps recents in memory
 *  for the process lifetime. */
interface EmojiRecentStore {
    fun load(): String?
    fun save(raw: String)

    class InMemory : EmojiRecentStore {
        private var raw: String? = null
        override fun load(): String? = raw
        override fun save(raw: String) {
            this.raw = raw
        }
    }

    /** Saved on the phone, one list per signed-in account. */
    class Prefs(private val prefs: android.content.SharedPreferences, private val key: String) : EmojiRecentStore {
        override fun load(): String? = prefs.getString(key, null)
        override fun save(raw: String) {
            prefs.edit().putString(key, raw).apply()
        }
    }

    companion object {
        const val PREFS_FILE = "chaty_emoji_recents"

        /** Pref key for one account: [EmojiRecentCache.PREF_KEY] plus a short hash of the account id. */
        fun accountKey(accountId: String): String {
            if (accountId.isBlank()) return EmojiRecentCache.PREF_KEY
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(accountId.toByteArray(Charsets.UTF_8))
            return EmojiRecentCache.PREF_KEY + "_" + digest.take(8).joinToString("") { "%02x".format(it.toInt() and 255) }
        }

        fun forAccount(context: android.content.Context, accountId: String): EmojiRecentStore =
            Prefs(context.getSharedPreferences(PREFS_FILE, android.content.Context.MODE_PRIVATE), accountKey(accountId))
    }
}

/** Port of lib/core/emoji/services/emoji_recent_cache.dart: bounded at
 *  32 entries, most-recently-used first, JSON-serialized. Each entry also
 *  counts its uses; [frequent] orders them most used first for the panel's
 *  "Frequently used" section, and a full list drops its least used entry. */
class EmojiRecentCache(
    private val store: EmojiRecentStore = EmojiRecentStore.InMemory(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val PREF_KEY = "chaty_recent_emojis_v1"
        const val MAX_CAPACITY = 32

        /** [items] is most-recently-used first; the sort is stable, so ties stay in that order. */
        fun frequentOrder(items: List<RecentEmojiItem>, limit: Int = MAX_CAPACITY): List<RecentEmojiItem> =
            items.sortedByDescending { it.useCount }.take(limit.coerceAtLeast(0))
    }

    private val items = mutableListOf<RecentEmojiItem>()
    private var initialized = false

    fun items(): List<RecentEmojiItem> = items.toList()

    @Synchronized
    fun initialize() {
        if (initialized) return
        try {
            val raw = store.load()
            if (!raw.isNullOrEmpty()) {
                val decoded = JSONArray(raw)
                items.clear()
                for (i in 0 until decoded.length()) {
                    val entry = decoded.optJSONObject(i) ?: continue
                    items.add(RecentEmojiItem.fromJson(entry))
                }
            }
        } catch (_: Exception) {
            // Corrupt cache starts empty rather than crashing the picker.
            items.clear()
        }
        initialized = true
    }

    @Synchronized
    fun recordUsage(unicode: String, label: String) {
        val previous = items.firstOrNull { it.unicode == unicode }
        items.removeAll { it.unicode == unicode }
        items.add(0, RecentEmojiItem(unicode, label, now(), (previous?.useCount ?: 0) + 1))
        while (items.size > MAX_CAPACITY) {
            // Drop the least used entry; among equals, the one used longest ago (lowest in the list).
            var drop = items.size - 1
            for (i in items.size - 1 downTo 1) if (items[i].useCount < items[drop].useCount) drop = i
            items.removeAt(drop)
        }
        persist()
    }

    /** Most used first; equal counts keep most-recently-used order. */
    fun frequent(limit: Int = MAX_CAPACITY): List<RecentEmojiItem> = frequentOrder(items(), limit)

    private fun persist() {
        val array = JSONArray()
        items.forEach { array.put(it.toJson()) }
        try {
            store.save(array.toString())
        } catch (_: Exception) {
            // Persistence failure must not break emoji selection.
        }
    }
}

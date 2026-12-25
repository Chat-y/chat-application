package com.example.chat.data.api

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Feature switches and tuning numbers sent by the server in GET /app/configuration (owner, 2026-12-25).
 * A feature the server pauses is hidden or disabled in the app at once, with no app update. Anything the server
 * has not sent stays on, so an older server, or no connection, changes nothing.
 */
object RemoteFeatures {
    private val _revision = MutableStateFlow(0)
    /** Changes whenever a new document arrives; read it in a composable to refresh. */
    val revision: StateFlow<Int> = _revision

    @Volatile private var features: JSONObject = JSONObject()
    @Volatile private var behaviour: JSONObject = JSONObject()
    @Volatile var notice: String = ""
        private set

    fun update(document: String?) {
        val doc = runCatching { JSONObject(document ?: "{}") }.getOrNull() ?: return
        features = doc.optJSONObject("feature_availability") ?: JSONObject()
        behaviour = doc.optJSONObject("behaviour") ?: JSONObject()
        notice = doc.optJSONObject("notice")?.optString("text").orEmpty().trim()
        _revision.value = _revision.value + 1
    }

    fun on(name: String): Boolean = if (features.has(name)) features.optBoolean(name, true) else true
    fun int(name: String, fallback: Int): Int = if (behaviour.has(name)) behaviour.optInt(name, fallback) else fallback

    val translation get() = on("translation")
    val voiceNotes get() = on("voice_notes")
    val reactions get() = on("reactions")
    val stickers get() = on("stickers")
    val gifs get() = on("gifs")
    val polls get() = on("polls")
    val locationSharing get() = on("location_sharing")
    val scheduledMessages get() = on("scheduled_messages")
    val messageEdit get() = on("message_edit")
    val deleteForEveryone get() = on("delete_for_everyone")
    val statusUpdates get() = on("status_updates")
    val chatyDirect get() = on("chaty_direct")
    val dynamicIsland get() = on("dynamic_island")
    val typingIndicator get() = on("typing_indicator")
    val readReceipts get() = on("read_receipts")
    val onlineStatus get() = on("online_status")
    val voiceCalls get() = on("voice_calls")
    val videoCalls get() = on("video_calls")
    val groupCalls get() = on("group_calls")
    val screenShare get() = on("screen_share")
    val fileSharing get() = on("file_sharing")
    val parallelDownloadParts get() = int("parallel_download_parts", 10).coerceIn(1, 32)
}

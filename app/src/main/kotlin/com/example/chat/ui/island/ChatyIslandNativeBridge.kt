package com.example.chat.ui.island

import android.content.Context
import android.os.SystemClock
import com.example.chat.island.core.IslandControl
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.engine.IslandActions
import com.example.chat.island.engine.IslandController
import com.example.chat.island.engine.IslandMode
import com.example.chat.island.engine.LiveKind

/**
 * Turns Chaty's own activities into island activities. Nothing leaves the phone and nothing is
 * stored. While the island is off it does nothing, and Chaty's ordinary banner shows instead.
 */
class ChatyIslandNativeBridge(context: Context) : IslandNativeBridge {
    private val appContext = context.applicationContext

    override fun show(payload: DynamicIslandPayload) = IslandController.onMain {
        IslandSettings.init(appContext)
        if (!IslandControl.isOn(appContext)) return@onMain
        attach(appContext)
        when (payload.type) {
            IslandPayloadType.chatMessage -> {
                // The banner layer repeats the latest message when Chaty comes back to the front.
                if (payload.id in keys) return@onMain
                val brief = payload.isPresence()
                // One place in the stack for each sender. A second message from them updates it.
                val key = if (brief) "status:presence" else "message:${payload.title}"
                keys[payload.id] = key
                while (keys.size > 64) keys.remove(keys.keys.first())
                postChatyMessage(key, IslandMode.Notification(
                    app = "Chaty", title = payload.title, text = payload.message,
                    canReply = !brief && payload.onQuickReply != null, canMarkRead = !brief && payload.onMarkAsRead != null, brief = brief,
                ), IslandActions(
                    open = { if (payload.onTap != null) { payload.onTap.invoke(); true } else launchApp(appContext.packageName) },
                    reply = payload.onQuickReply?.let { send -> { text: String -> send(text); true } },
                    markRead = payload.onMarkAsRead?.let { mark -> { mark(); true } },
                    dismissed = payload.onDismiss,
                ), if (brief) 2500L else 5000L)
            }
            IslandPayloadType.incomingCall, IslandPayloadType.ongoingCall -> setOngoing(payload.id, IslandMode.Call(
                name = payload.title, incoming = payload.type == IslandPayloadType.incomingCall,
                since = if (payload.callShowsDuration) startOf(payload) else 0L, status = payload.callStatusLabel.takeUnless { payload.callShowsDuration },
                canAnswer = payload.onAcceptCall != null, canDecline = payload.onDeclineCall != null,
                canMute = payload.onToggleCallMute != null, canSpeaker = payload.onToggleCallSpeaker != null,
                muted = payload.isMuted, speaker = payload.isSpeaker, output = payload.callOutput, video = payload.isVideo,
            ), IslandActions(
                open = payload.onTap?.let { tap -> { tap(); true } },
                answer = payload.onAcceptCall, decline = payload.onDeclineCall,
                mute = payload.onToggleCallMute, speaker = payload.onToggleCallSpeaker,
            ))
            IslandPayloadType.recording -> setOngoing(payload.id, IslandMode.Recording(
                since = if (payload.isPlaying) startOf(payload) else 0L, seconds = payload.durationSeconds,
            ), IslandActions(open = { launchApp(appContext.packageName) }))
            IslandPayloadType.upload, IslandPayloadType.download -> setOngoing(payload.id, IslandMode.Live(
                kind = if (payload.type == IslandPayloadType.upload) LiveKind.Upload else LiveKind.Download,
                app = "Chaty", title = payload.title, text = payload.message,
                // Below zero: the server did not say how large the file is.
                progress = if (payload.progress < 0) -1 else (payload.progress * 100).toInt().coerceIn(0, 100),
            ), IslandActions(open = { launchApp(appContext.packageName) }))
            IslandPayloadType.media, IslandPayloadType.voiceNotePlayback -> {
                val length = payload.durationSeconds * 1000L
                setOngoing(payload.id, IslandMode.Media(
                    title = payload.title, artist = payload.mediaArtist.orEmpty(), playing = payload.isPlaying,
                    durationMs = length, positionMs = (payload.progress * length).toLong(), updatedAt = SystemClock.elapsedRealtime(),
                    canPlayPause = payload.onTogglePlay != null, canSeek = payload.onSeek != null && length > 0,
                ), IslandActions(
                    open = { launchApp(appContext.packageName) },
                    playPause = payload.onTogglePlay,
                    seek = payload.onSeek?.let { seek -> { ms: Long -> if (length > 0) seek(ms.toDouble() / length) } },
                ))
            }
        }
    }

    override fun withdraw(id: String) = IslandController.onMain {
        starts.remove(id)
        withdraw(keys.remove(id) ?: id)
    }

    override fun clearAll() = IslandController.onMain { clearAll() }

    /** Payload id to the key its message has on the island. */
    private val keys = LinkedHashMap<String, String>()
    private val starts = HashMap<String, Long>()

    /** The payload repeats a growing number of seconds. The island wants one fixed starting moment. */
    private fun startOf(payload: DynamicIslandPayload): Long {
        val start = (SystemClock.elapsedRealtime() - payload.durationSeconds * 1000L).coerceAtLeast(1L)
        val known = starts[payload.id]
        if (known != null && kotlin.math.abs(known - start) < 2000L) return known
        starts[payload.id] = start
        return start
    }

    private fun DynamicIslandPayload.isPresence(): Boolean =
        iconData == IslandIconMapper.map(com.example.chat.data.realtime.EventNotificationIcon.onlinePrediction) ||
            iconData == IslandIconMapper.map(com.example.chat.data.realtime.EventNotificationIcon.keyboardAlt)
}

package com.example.chat.ui.island

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.time.Instant

/** Kinds of activity that Chaty's own screens put on the island. */
enum class IslandPayloadType { incomingCall, ongoingCall, chatMessage, voiceNotePlayback, media, recording, upload, download }

/** One activity from inside Chaty. [id] stays the same for as long as the activity goes on. */
data class DynamicIslandPayload(
    val id: String,
    val type: IslandPayloadType,
    val title: String,
    val message: String = "",
    val timestamp: Instant,
    val iconData: ImageVector? = null,
    val senderInitials: String? = null,
    val accentColor: Color? = null,

    val isPlaying: Boolean = false,
    val durationSeconds: Int = 0,
    val progress: Double = 0.0,
    val mediaArtist: String? = null,

    val isVideo: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeaker: Boolean = false,
    /** Where the call's sound goes, in words: Phone, Speaker, Headphones or Bluetooth. */
    val callOutput: String? = null,
    /** The call state in words, for example "Reconnecting". */
    val callStatusLabel: String? = null,
    val callShowsDuration: Boolean = false,
    val onToggleCallMute: (() -> Unit)? = null,
    val onToggleCallSpeaker: (() -> Unit)? = null,
    val onAcceptCall: (() -> Unit)? = null,
    val onDeclineCall: (() -> Unit)? = null,

    val canQuickReply: Boolean = false,
    val onQuickReply: ((replyText: String) -> Unit)? = null,
    val onMarkAsRead: (() -> Unit)? = null,

    val onTogglePlay: (() -> Unit)? = null,
    val onSeek: ((progress: Double) -> Unit)? = null,

    val onTap: (() -> Unit)? = null,
    val onDismiss: (() -> Unit)? = null,
) {
    /** Calls and playback go on until they are removed. A message leaves by itself. */
    val isOngoingActivity: Boolean get() = type != IslandPayloadType.chatMessage
}

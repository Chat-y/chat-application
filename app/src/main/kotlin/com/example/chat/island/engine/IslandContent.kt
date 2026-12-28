package com.example.chat.island.engine

import android.graphics.Bitmap

/** What one activity shows. The notification listener builds these, so constructor order is an API. */
sealed interface IslandMode {
    /** The resting pill with the time, drawn only when nothing else is happening. */
    data object Idle : IslandMode
    data class Notification(
        val app: String, val title: String, val text: String,
        val canReply: Boolean = false, val canMarkRead: Boolean = false,
        /** Shows the sending app's own icon. Null for Chaty's messages and for previews. */
        val appPackage: String? = null,
        /** A short status such as "online" or "Time's up". It never joins the message stack. */
        val brief: Boolean = false,
    ) : IslandMode
    data class Charging(val percent: Int, val connected: Boolean = true) : IslandMode
    data class LowBattery(val percent: Int) : IslandMode
    data class Device(val name: String, val headphones: Boolean) : IslandMode
    data class Toggle(val kind: ToggleKind, val on: Boolean) : IslandMode
    data class Call(
        val name: String, val incoming: Boolean,
        /** Elapsed-realtime start of the conversation. Zero while it is still ringing. */
        val since: Long,
        val canAnswer: Boolean = false, val canDecline: Boolean = false,
        val canMute: Boolean = false, val canSpeaker: Boolean = false,
        val muted: Boolean = false, val speaker: Boolean = false,
        /** Where the sound goes, in words, when Chaty knows: Phone, Speaker, Headphones or Bluetooth. */
        val output: String? = null,
        /** A video call: the answer button shows a camera. */
        val video: Boolean = false,
        /** Known only for Chaty's own calls, for example "Reconnecting". */
        val status: String? = null,
    ) : IslandMode
    /** [endAt] is elapsed realtime, so the countdown is worked out by whoever draws it. */
    data class Timer(val endAt: Long, val totalSec: Int) : IslandMode
    /** A voice message being recorded in Chaty. [since] is elapsed realtime, or zero while paused at [seconds]. */
    data class Recording(val since: Long, val seconds: Int) : IslandMode
    data class Media(
        val title: String, val artist: String, val playing: Boolean,
        val art: Bitmap? = null, val accent: Int? = null, val durationMs: Long = 0,
        val positionMs: Long = 0, val updatedAt: Long = 0, val speed: Float = 1f,
        val appPackage: String? = null, val hasSession: Boolean = false,
        val canPlayPause: Boolean = false, val canPrevious: Boolean = false,
        val canNext: Boolean = false, val canSeek: Boolean = false,
    ) : IslandMode
    data class Live(
        val kind: LiveKind, val app: String, val title: String, val text: String,
        val progress: Int = -1,
    ) : IslandMode
}

enum class ToggleKind { Silent, Vibrate, Dnd, Flashlight }
enum class LiveKind { Navigation, Tracking, Download, Upload }

/** What the buttons and taps of one activity do. Kept apart from the content so that a new lambda is not a new picture. */
class IslandActions(
    /** Returns false when nothing could be opened, and the card then stays. */
    val open: (() -> Boolean)? = null,
    val reply: ((String) -> Boolean)? = null,
    val markRead: (() -> Boolean)? = null,
    val answer: (() -> Unit)? = null,
    val decline: (() -> Unit)? = null,
    val mute: (() -> Unit)? = null,
    val speaker: (() -> Unit)? = null,
    val previous: (() -> Unit)? = null,
    val playPause: (() -> Unit)? = null,
    val next: (() -> Unit)? = null,
    val seek: ((Long) -> Unit)? = null,
    val dismissed: (() -> Unit)? = null,
) {
    companion object { val None = IslandActions() }
}

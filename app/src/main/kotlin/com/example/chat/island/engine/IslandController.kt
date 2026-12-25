package com.example.chat.island.engine

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import com.example.chat.R
import com.example.chat.island.core.AppLanguage
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.SwipeAction
import com.example.chat.island.core.SwipeDir
import com.example.chat.island.core.Trigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Holds everything that is going on and publishes one [IslandState] for whichever host draws it:
 * the window above other apps, or Chaty's own screen when that window is not there.
 *
 * Main thread only. Callers elsewhere go through [onMain].
 */
object IslandController {
    private const val MEDIA = "media"
    private const val IDLE = "idle"
    private const val MESSAGE_LIMIT = 20
    private const val NEVER = Long.MAX_VALUE

    private class Item(
        var content: IslandMode, var actions: IslandActions, var since: Long,
        /** Until then it is new, and wide. */
        var announceUntil: Long = 0L, var announcedAt: Long = 0L,
        /** Then it goes, unless its card is open. */
        var expiresAt: Long = NEVER,
    )

    private val main = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val items = LinkedHashMap<String, Item>()
    /** Swiped away while still going on. They come back only as something new. */
    private val sentAway = LinkedHashSet<String>()
    private var openKey: String? = null
    /** Switched to with a sideways swipe. */
    private var chosen: String? = null
    /** The card that was open when a call came in. It opens again when the call is over unanswered. */
    private var interrupted: String? = null
    private var arrived: String? = null
    private var context: Context? = null
    private var publishing: Job? = null
    private var waking: Job? = null
    private var collapsing: Job? = null
    /** Title of a paused song whose time on the island is over. */
    private var retiredSong: String? = null

    private val shown = MutableStateFlow(IslandState())
    private val editor = MutableStateFlow(false)
    private val privacy = MutableStateFlow(false)
    val state = shown.asStateFlow()
    val replying = editor.asStateFlow()
    val privacySuppressed = privacy.asStateFlow()
    var media: MediaController? = null

    /**
     * Set by the notification listener and never called. It was the signal to remove another app's
     * notification once the island had shown it, and the island leaves those entries alone.
     */
    var notificationDrawn: ((String, Long?) -> Unit)? = null

    fun attach(ctx: Context) { context = ctx.applicationContext }
    fun onMain(block: IslandController.() -> Unit) { main.launch { block() } }
    private fun now() = SystemClock.elapsedRealtime()

    // ---- publishing -----------------------------------------------------------------------------

    /**
     * Collects all changes of one main-thread turn. A source that clears and re-adds the same
     * activity, as the listener does whenever the screen comes on, therefore changes nothing.
     */
    private fun publish() {
        if (publishing?.isActive == true) return
        publishing = main.launch(Dispatchers.Main) { publishing = null; publishNow() }
    }

    private fun publishNow(before: IslandEvent? = null, after: IslandEvent.Open? = null) {
        val time = now()
        if (privacy.value) {
            openKey = null
            arrived = null
            shown.value = IslandState()
            wakeLater(time)
            return
        }
        val visible = items.filterKeys { it !in sentAway }
        if (chosen !in visible) chosen = null
        val ringing = visible.values.any { islandRank(it.content) == IslandRank.IncomingCall }
        val calling = visible.values.any { islandRank(it.content) == IslandRank.ActiveCall }
        val wasOpen = openKey
        var reopen = false
        if (!ringing) {
            if (!calling && interrupted in visible) { openKey = interrupted; reopen = true }
            interrupted = null
        }
        val announcing = visible.entries.filter { it.value.announceUntil > time }.maxByOrNull { it.value.announcedAt }?.key
        var arrangement = arrangeIsland(visible.map { (key, item) -> IslandActivity(key, item.content, item.since) }, announcing, openKey, chosen)
        if (arrangement.primary == null && IslandSettings.idlePill.value && IslandSettings.enabled.value) {
            arrangement = IslandArrangement(IslandActivity(IDLE, IslandMode.Idle, 0L))
        }
        var next = shown.value
        if (before != null) next = reduceIsland(next, before)
        next = reduceIsland(next, IslandEvent.Changed(arrangement, announcing, arrived))
        if (after != null || reopen) next = reduceIsland(next, IslandEvent.Open)
        if (ringing && wasOpen in visible && wasOpen != next.arrangement.primary?.key) interrupted = wasOpen
        arrived = null
        openKey = if (next.phase == IslandPhase.Expanded) next.arrangement.primary?.key else null
        if (editor.value && (openKey == null || openKey != wasOpen)) editor.value = false
        val opened = next.phase == IslandPhase.Expanded && shown.value.phase != IslandPhase.Expanded
        shown.value = next
        if (opened || reopen) collapseLater()
        wakeLater(time)
    }

    /** One wait for the next moment something runs out. Nothing polls. */
    private fun wakeLater(time: Long) {
        waking?.cancel()
        val next = items.entries.minOfOrNull { (key, item) ->
            val end = if (item.expiresAt > time || key != openKey) item.expiresAt else NEVER
            if (item.announceUntil > time) minOf(item.announceUntil, end) else end
        } ?: return
        if (next == NEVER) return
        waking = main.launch {
            delay((next - time).coerceAtLeast(0L) + 1L)
            waking = null
            sweep()
            publishNow()
        }
    }

    private fun sweep() {
        val time = now()
        val done = items.filter { (key, item) -> item.expiresAt <= time && key != openKey }
        for ((key, item) in done) {
            items.remove(key)
            (item.content as? IslandMode.Media)?.let { if (key == MEDIA) retiredSong = it.title }
            val timer = item.content as? IslandMode.Timer
            if (timer != null && timer.endAt <= time) timerDone()
        }
    }

    fun setPrivacySuppressed(suppressed: Boolean) {
        if (privacy.value == suppressed) return
        privacy.value = suppressed
        if (suppressed) editor.value = false
        publishNow()
    }

    fun settled() {
        val next = reduceIsland(shown.value, IslandEvent.Settled)
        if (next != shown.value) shown.value = next
    }

    // ---- arrivals -------------------------------------------------------------------------------

    /** [key] stays the same for one conversation or one kind of status, so a repeat updates it in place. */
    fun post(key: String, content: IslandMode, actions: IslandActions, durationMs: Long) {
        val time = now()
        val until = time + (IslandSettings.kindDurationMs(content) ?: durationMs)
        val message = islandRank(content) == IslandRank.Message
        val stays = message && IslandSettings.stickyNotif.value
        sentAway.remove(key)
        items[key] = Item(content, actions, since = time, announceUntil = until, announcedAt = time,
            expiresAt = if (stays) NEVER else until)
        if (message) {
            // The stack leaves together, a moment after the last message came in.
            val stack = items.filterValues { islandRank(it.content) == IslandRank.Message }
            stack.values.forEach { if (it.expiresAt != NEVER) it.expiresAt = maxOf(it.expiresAt, until) }
            if (stack.size > MESSAGE_LIMIT) {
                stack.entries.filter { it.key != openKey }.minByOrNull { it.value.since }?.let { items.remove(it.key) }
            }
        }
        arrived = key
        publish()
    }

    fun flash(m: IslandMode, durationMs: Long = 4500, open: PendingIntent? = null, pkg: String? = null,
        reply: Notification.Action? = null, markRead: PendingIntent? = null, key: String? = null,
        @Suppress("UNUSED_PARAMETER") displayReceipt: Long? = null) {
        val content = if (m is IslandMode.Notification && m.appPackage == null) m.copy(appPackage = pkg) else m
        val id = when (content) {
            is IslandMode.Notification -> if (key != null) noteKey(key) else "note:${content.app}:${content.title}"
            is IslandMode.Charging, is IslandMode.LowBattery -> "status:power"
            is IslandMode.Toggle -> "status:${content.kind}"
            else -> "status:${content.javaClass.simpleName}"
        }
        post(id, content, IslandActions(
            open = { send(open) || launchApp(pkg) },
            reply = if (reply == null) null else { text -> deliverReply(reply, text) },
            markRead = if (markRead == null) null else { -> send(markRead) },
        ), durationMs)
    }

    private fun noteKey(key: String) = "note:$key"
    private fun liveKey(key: String) = "live:$key"
    private fun callKey(key: String?) = "call:${key ?: "phone"}"
    private fun timerKey(key: String) = "timer:$key"

    /** The entry left the notification shade, so it was read or dealt with somewhere else. */
    fun notificationRemoved(key: String) {
        listOf(noteKey(key), liveKey(key), timerKey(key), callKey(key)).forEach { sentAway.remove(it) }
        val item = items[noteKey(key)] ?: return
        item.expiresAt = minOf(item.expiresAt, maxOf(item.announceUntil, now()))
        publish()
    }

    fun clearAll() {
        items.keys.removeAll { it.startsWith("note:") || it.startsWith("status:") || isChatyMessage(it) }
        if (editor.value) editor.value = false
        publishNow(before = IslandEvent.Close)
    }

    /** The island was turned off. Nothing is kept. */
    fun reset() {
        items.clear()
        sentAway.clear()
        editor.value = false
        openKey = null
        chosen = null
        interrupted = null
        arrived = null
        media = null
        collapsing?.cancel()
        waking?.cancel()
        shown.value = IslandState()
    }

    // ---- activities from Chaty itself -----------------------------------------------------------

    private const val CHATY = "chaty:"
    private fun isChatyMessage(key: String) = key.startsWith(CHATY) &&
        items[key]?.content.let { it is IslandMode.Notification }

    /** An ongoing call or track. Updating it never opens, closes or restarts anything. */
    fun setOngoing(id: String, content: IslandMode, actions: IslandActions) {
        val key = CHATY + id
        val trigger = when (content) {
            is IslandMode.Call -> Trigger.Calls
            is IslandMode.Live -> Trigger.Downloads
            is IslandMode.Recording -> Trigger.Recording
            else -> Trigger.Media
        }
        if (!IslandSettings.isOn(trigger)) { withdraw(id); return }
        ongoing(key, content, actions)
    }

    fun postChatyMessage(id: String, content: IslandMode.Notification, actions: IslandActions, durationMs: Long) {
        if (IslandSettings.isOn(Trigger.Notifications)) post(CHATY + id, content, actions, durationMs)
    }

    fun withdraw(id: String) {
        val key = CHATY + id
        sentAway.remove(key)
        if (items.remove(key) != null) publish()
    }

    private fun ongoing(key: String, content: IslandMode, actions: IslandActions, expiresAt: Long = NEVER) {
        val old = items[key]
        val before = old?.content
        if (old == null) {
            items[key] = Item(content, actions, since = now(), expiresAt = expiresAt)
        } else {
            old.actions = actions
            old.expiresAt = expiresAt
            if (before == content || (before is IslandMode.Media && content is IslandMode.Media && sameSong(before, content))) {
                wakeLater(now())
                return
            }
            old.content = content
        }
        val rang = (before as? IslandMode.Call)?.incoming == true
        val rings = (content as? IslandMode.Call)?.incoming == true
        if (rings && !rang) arrived = key
        if (rang && !rings) {
            // Answered. The buttons it opened for are gone, so it goes back to a pill.
            if (openKey == key) openKey = null
            publishNow(before = IslandEvent.Close)
        } else publish()
    }

    // ---- calls from other apps ------------------------------------------------------------------

    fun setCall(name: String, incoming: Boolean, answer: PendingIntent?, decline: PendingIntent?,
        key: String? = null, canAnswer: Boolean = answer != null,
        connectedSince: Long? = null, mute: PendingIntent? = null, speaker: PendingIntent? = null, video: Boolean = false) {
        val id = callKey(key)
        items.keys.removeAll { it.startsWith("call:") && it != id }
        // "Not incoming" can still mean an outgoing call that rings. Only a running clock starts the time.
        val start = connectedSince?.takeIf { !incoming && it > 0L } ?: 0L
        // Owner, 2026-12-25: a normal phone call opened on the island showed only Hang up. Most phone apps give no mute
        // or speaker button in their notification, so during a live call the island uses the phone's own audio
        // controls for those two instead.
        val local = !incoming && context != null
        ongoing(id, IslandMode.Call(name, incoming, start, canAnswer && answer != null, decline != null,
            mute != null || local, speaker != null || local, video = video), IslandActions(
            answer = { send(answer) }, decline = { send(decline) },
            mute = { if (mute != null) send(mute) else toggleCallMicrophone() },
            speaker = { if (speaker != null) send(speaker) else toggleCallSpeaker() },
        ))
    }

    private fun toggleCallMicrophone() {
        val audio = context?.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager ?: return
        runCatching { audio.isMicrophoneMute = !audio.isMicrophoneMute }
    }

    @Suppress("DEPRECATION")
    private fun toggleCallSpeaker() {
        val audio = context?.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager ?: return
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val current = audio.communicationDevice
                if (current?.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) audio.clearCommunicationDevice()
                else audio.availableCommunicationDevices.firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { audio.setCommunicationDevice(it) }
            } else audio.isSpeakerphoneOn = !audio.isSpeakerphoneOn
        }
    }

    fun clearCall(key: String? = null) {
        val gone = if (key == null) items.keys.filter { it.startsWith("call:") } else listOf(callKey(key))
        if (gone.any { items.remove(it) != null }) publish()
    }

    // ---- music ----------------------------------------------------------------------------------

    // Players often report "nothing playing" for a moment while they change songs. Waiting a little before taking
    // the music away keeps the open player on screen across a swipe to the next song (owner, 2026-12-25).
    private var mediaGone: kotlinx.coroutines.Job? = null

    fun setMedia(m: IslandMode.Media?) {
        if (m == null) {
            if (mediaGone?.isActive == true) return
            mediaGone = main.launch {
                delay(1500)
                mediaGone = null
                retiredSong = null
                sentAway.remove(MEDIA)
                if (items.remove(MEDIA) != null) publish()
            }
            return
        }
        mediaGone?.cancel(); mediaGone = null
        if (m.playing) retiredSong = null
        else if (m.title == retiredSong) return
        val item = items[MEDIA]
        val old = item?.content as? IslandMode.Media
        if (old != null && (old.title != m.title || old.playing != m.playing)) sentAway.remove(MEDIA)
        // A paused song stays for a moment. Later updates of it do not make that longer.
        val expiresAt = when {
            m.playing -> NEVER
            item != null && item.expiresAt != NEVER && old?.title == m.title -> item.expiresAt
            else -> now() + PAUSED_MS
        }
        ongoing(MEDIA, m, IslandActions(
            open = { send(media?.sessionActivity) || launchApp(media?.packageName) },
            previous = ::prev, playPause = ::playPause, next = ::next, seek = { media?.transportControls?.seekTo(it) },
        ), expiresAt)
    }

    /** Players repeat their position several times a second. It is the same picture as long as it can be predicted. */
    private fun sameSong(old: IslandMode.Media, new: IslandMode.Media): Boolean {
        if (old.copy(positionMs = new.positionMs, updatedAt = new.updatedAt) != new) return false
        if (!new.playing || old.updatedAt == 0L || new.updatedAt == 0L) return old.positionMs == new.positionMs
        val expected = old.positionMs + ((new.updatedAt - old.updatedAt) * old.speed).toLong()
        return abs(expected - new.positionMs) < 1500L
    }

    fun playPause() {
        val controller = media ?: return
        when (controller.playbackState?.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> controller.transportControls.pause()
            else -> controller.transportControls.play()
        }
    }
    fun prev() { media?.transportControls?.skipToPrevious() }
    fun next() { media?.transportControls?.skipToNext() }

    // ---- timers ---------------------------------------------------------------------------------

    /**
     * [needsBeat]: the source has no end time and only rewrites its text every second. When the
     * rewriting stops the timer was paused or stopped, so it is dropped without a "time's up".
     */
    fun syncClockTimer(key: String, endAt: Long, needsBeat: Boolean = false) {
        val id = timerKey(key)
        val time = now()
        if (endAt <= time) return
        val old = items[id]?.content as? IslandMode.Timer
        val remaining = ((endAt - time + 999L) / 1000L).toInt()
        // Small differences between readings are rounding, not a changed timer.
        val end = if (old != null && abs(old.endAt - endAt) < 1500L) old.endAt else endAt
        val content = IslandMode.Timer(end, maxOf(old?.totalSec ?: 0, remaining))
        ongoing(id, content, IslandActions.None, expiresAt = if (needsBeat) minOf(end, time + BEAT_MS) else end)
    }

    fun pauseClockTimer(key: String) {
        // A ticking source writes its text without a clock every second. That is not a pause.
        val item = items[timerKey(key)] ?: return
        val end = (item.content as? IslandMode.Timer)?.endAt
        if (item.expiresAt == end) clearClockTimer(key)
    }

    fun clearClockTimer(key: String? = null) {
        val gone = timers(key)
        if (gone.isEmpty()) return
        val time = now()
        val finished = gone.any { id -> ((items[id]?.content as? IslandMode.Timer)?.endAt ?: 0L) - time in 0L..2000L }
        gone.forEach { items.remove(it); sentAway.remove(it) }
        if (finished) timerDone()
        publish()
    }

    fun dropClockTimerSilently(key: String? = null) {
        val gone = timers(key)
        gone.forEach { items.remove(it) }
        if (gone.isNotEmpty()) publish()
    }

    private fun timers(key: String?): List<String> =
        if (key == null) items.keys.filter { it.startsWith("timer:") } else listOf(timerKey(key)).filter { it in items }

    private fun timerDone() {
        if (privacy.value) return
        val owner = context ?: return
        post("status:timer", IslandMode.Notification("", AppLanguage.wrap(owner).getString(R.string.isl_timer_done), "", brief = true),
            IslandActions.None, 5000L)
    }

    // ---- directions, deliveries, downloads --------------------------------------------------------

    fun setLive(m: IslandMode.Live, key: String, open: PendingIntent?, pkg: String?) =
        ongoing(liveKey(key), m, IslandActions(open = { send(open) || launchApp(pkg) }))
    fun setDownload(m: IslandMode.Live, key: String, open: PendingIntent?, pkg: String?) = setLive(m, key, open, pkg)

    fun clearLive(key: String? = null) = clearLive(key) { it.kind != LiveKind.Download }
    fun clearDownload(key: String? = null) = clearLive(key) { it.kind == LiveKind.Download }
    private fun clearLive(key: String?, matches: (IslandMode.Live) -> Boolean) {
        val gone = items.filter { (id, item) ->
            (if (key == null) id.startsWith("live:") else id == liveKey(key)) && (item.content as? IslandMode.Live)?.let(matches) == true
        }.keys
        gone.forEach { items.remove(it) }
        if (gone.isNotEmpty()) publish()
    }

    // ---- what the person does ---------------------------------------------------------------------

    private fun collapseLater() {
        collapsing?.cancel()
        val seconds = IslandSettings.autoCollapseSec.value
        if (seconds < 1 || editor.value) return
        if (shown.value.arrangement.primary?.content is IslandMode.Call) return
        collapsing = main.launch { delay(seconds * 1000L); collapsing = null; if (!editor.value) close() }
    }

    /** A finger on the open card starts its time again. */
    fun touched() { if (shown.value.phase == IslandPhase.Expanded) collapseLater() }

    fun tap() {
        val primary = shown.value.arrangement.primary ?: return
        when (shown.value.phase) {
            IslandPhase.Hidden, IslandPhase.Dismissing -> Unit
            IslandPhase.Expanded -> if (!editor.value) openApp(primary.key)
            else -> if (IslandSettings.expandOnHold.value) openAppOrCard(primary) else openCard(primary.key)
        }
    }

    fun hold() {
        val primary = shown.value.arrangement.primary ?: return
        when (shown.value.phase) {
            IslandPhase.Hidden, IslandPhase.Dismissing, IslandPhase.Expanded -> Unit
            else -> if (IslandSettings.expandOnHold.value) openCard(primary.key) else openAppOrCard(primary)
        }
    }

    fun tapSecondary() { shown.value.arrangement.secondary?.let { openCard(it.key) } }

    private fun openCard(key: String) {
        openKey = key
        publishNow(after = IslandEvent.Open)
    }

    private fun openAppOrCard(activity: IslandActivity) {
        if (items[activity.key]?.actions?.open == null || !openApp(activity.key)) openCard(activity.key)
    }

    /** Opens the source. A message has then been dealt with and leaves. A failed attempt keeps the card. */
    private fun openApp(key: String): Boolean {
        val item = items[key]
        if (key != IDLE && item?.actions?.open?.invoke() != true) return false
        if (item?.content is IslandMode.Notification) items.remove(key)
        close()
        return true
    }

    fun close() {
        if (editor.value) editor.value = false
        openKey = null
        sweep()
        publishNow(before = IslandEvent.Close)
    }

    /** Returns true when the island is now empty and leaving. */
    fun swipe(dir: SwipeDir): Boolean {
        val primary = shown.value.arrangement.primary ?: return false
        if (editor.value) { cancelReply(); return false }
        when (actionOf(dir, primary)) {
            SwipeAction.Switch -> switch(if (dir == SwipeDir.Left || dir == SwipeDir.Up) 1 else -1)
            SwipeAction.None -> Unit
            SwipeAction.Dismiss -> dismiss(primary)
            SwipeAction.ClearAll -> clearAll()
            SwipeAction.Expand -> if (shown.value.phase != IslandPhase.Expanded) openCard(primary.key)
            SwipeAction.OpenApp -> openApp(primary.key)
            // Changing the song keeps the open player up and starts its time again.
            SwipeAction.NextTrack -> { items[primary.key]?.actions?.next?.invoke(); if (shown.value.phase == IslandPhase.Expanded) collapseLater() }
            SwipeAction.PrevTrack -> { items[primary.key]?.actions?.previous?.invoke(); if (shown.value.phase == IslandPhase.Expanded) collapseLater() }
            SwipeAction.PlayPause -> items[primary.key]?.actions?.playPause?.invoke()
        }
        return shown.value.phase == IslandPhase.Dismissing || shown.value.phase == IslandPhase.Hidden
    }

    /** True when a swipe that way takes the shape along with it. */
    fun swipeRemoves(dir: SwipeDir): Boolean {
        val primary = shown.value.arrangement.primary ?: return false
        return !editor.value && islandDismissible(primary.content) && actionOf(dir, primary) == SwipeAction.Dismiss
    }

    private fun actionOf(dir: SwipeDir, primary: IslandActivity): SwipeAction =
        islandSwipeAction(IslandSettings.swipeFlow(dir).value, primary.content, dir, shown.value.arrangement.let { it.secondary != null || it.stack.isNotEmpty() })

    /** Goes to the next activity and stays open if a card is open. */
    private fun switch(step: Int) {
        val visible = items.filterKeys { it !in sentAway }.map { (key, item) -> IslandActivity(key, item.content, item.since) }
        val next = nextIslandActivity(visible, shown.value.arrangement.primary?.key, step) ?: return
        chosen = next
        // What was new has been seen now. Otherwise it would come straight back to the front.
        items.values.forEach { it.announceUntil = 0L }
        if (shown.value.phase == IslandPhase.Expanded) {
            openKey = next
            publishNow(after = IslandEvent.Open)
            collapseLater()
        } else publishNow(before = IslandEvent.Close)
    }

    private fun dismiss(activity: IslandActivity) {
        if (islandDismissible(activity.content)) {
            val item = items[activity.key]
            if (activity.content is IslandMode.Notification || activity.key.startsWith("status:")) items.remove(activity.key)
            else {
                sentAway.add(activity.key)
                if (sentAway.size > 64) sentAway.remove(sentAway.first())
            }
            item?.actions?.dismissed?.invoke()
        }
        close()
    }

    fun actionsFor(key: String): IslandActions = items[key]?.actions ?: IslandActions.None

    fun markRead(key: String) {
        if (items[key]?.actions?.markRead?.invoke() != true) return
        items.remove(key)
        close()
    }

    fun startReply() {
        val primary = shown.value.arrangement.primary ?: return
        if (items[primary.key]?.actions?.reply == null || privacy.value) return
        collapsing?.cancel()
        editor.value = true
    }

    fun cancelReply() {
        if (!editor.value) return
        editor.value = false
        collapseLater()
    }

    /** False when it could not be handed over. The editor and the text then stay. */
    fun sendReply(text: String): Boolean {
        val key = openKey ?: return false
        if (text.isBlank() || privacy.value || items[key]?.actions?.reply?.invoke(text.trim()) != true) return false
        items.remove(key)
        close()
        context?.let {
            post("status:reply", IslandMode.Notification("", AppLanguage.wrap(it).getString(R.string.isl_reply_sent), "", brief = true),
                IslandActions.None, 1800L)
        }
        return true
    }

    private fun deliverReply(action: Notification.Action, text: String): Boolean {
        val owner = context ?: return false
        val inputs = action.remoteInputs ?: return false
        return try {
            val results = Bundle()
            for (input in inputs) results.putCharSequence(input.resultKey, text)
            val delivery = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            RemoteInput.addResultsToIntent(inputs, delivery, results)
            if (Build.VERSION.SDK_INT >= 28) RemoteInput.setResultsSource(delivery, RemoteInput.SOURCE_FREE_FORM_INPUT)
            action.actionIntent.send(owner, 0, delivery)
            true
        } catch (_: Exception) { false }
    }

    private fun send(action: PendingIntent?): Boolean {
        if (action == null) return false
        return try {
            val owner = context
            if (owner == null) action.send() else {
                val options = ActivityOptions.makeBasic()
                if (Build.VERSION.SDK_INT >= 34) options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                action.send(owner, 0, null, null, null, null, options.toBundle())
            }
            true
        } catch (_: Exception) { false }
    }

    internal fun launchApp(packageName: String?): Boolean {
        val owner = context ?: return false
        return try {
            val request = owner.packageManager.getLaunchIntentForPackage(packageName ?: return false) ?: return false
            owner.startActivity(request.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) { false }
    }

    private const val PAUSED_MS = 10_000L
    private const val BEAT_MS = 3_500L

    init {
        main.launch { IslandSettings.idlePill.collect { publish() } }
        main.launch { IslandSettings.enabled.collect { publish() } }
        main.launch { IslandSettings.autoCollapseSec.collect { collapseLater() } }
    }
}

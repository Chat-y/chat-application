package com.example.chat.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings

/**
 * How the in-app call ring may behave right now (14 Dec 2026, audio audit items 4-6).
 * Pure Ints on purpose: the rule is reviewable and unit-testable without a device.
 */
data class CallRingDecision(val sound: Boolean, val vibrate: Boolean)

object CallRingGate {

    // AudioManager ringer modes.
    const val RINGER_SILENT = 0
    const val RINGER_VIBRATE = 1
    const val RINGER_NORMAL = 2
    // NotificationManager interruption filters.
    const val FILTER_ALL = 1
    const val FILTER_PRIORITY = 2
    const val FILTER_NONE = 3
    const val FILTER_ALARMS = 4

    /**
     * The in-app ring used to check ringerMode and nothing else, so it rang through Do Not
     * Disturb and rang silently for a user whose phone was on vibrate. Quiet hours are decided
     * here too, so a caller that forgets to ask cannot ring through them.
     */
    fun decide(
        ringerMode: Int,
        interruptionFilter: Int,
        vibrateWhenRinging: Boolean,
        quietHours: Boolean,
    ): CallRingDecision {
        if (quietHours) return CallRingDecision(sound = false, vibrate = false)
        if (ringerMode == RINGER_SILENT) return CallRingDecision(sound = false, vibrate = false)
        if (interruptionFilter == FILTER_NONE) return CallRingDecision(sound = false, vibrate = false)
        val vibrate = vibrateWhenRinging || ringerMode == RINGER_VIBRATE
        // Vibrate mode: never sound, whatever DND says.
        if (ringerMode == RINGER_VIBRATE) return CallRingDecision(sound = false, vibrate = vibrate)
        // Priority/alarms only: no sound for an app that is not the allowed channel, keep the buzz.
        if (interruptionFilter != FILTER_ALL) return CallRingDecision(sound = false, vibrate = vibrate)
        return CallRingDecision(sound = true, vibrate = vibrate)
    }
}

/**
 * The in-app incoming-call ring.
 *
 * 14 Dec 2026 (audio audit items 4-8):
 *  - honours Do Not Disturb and the system "Vibrate for calls" setting, not just ringerMode;
 *  - refuses to ring during quiet hours even if the caller forgets to check;
 *  - loops on every API level by using MediaPlayer, because Ringtone.isLooping only exists from
 *    API 28 and below that the old ring played once and stopped;
 *  - [stop] is synchronous, so the answer path can stop the ring before it awaits a preference
 *    restore and the ring cannot keep playing for up to three seconds after the call is answered;
 *  - plays a tone from [ChatyRingtoneCatalog] instead of a label that played nothing.
 *
 * Every failure is contained: a broken ringtone must never break the call flow.
 */
class CallRingtonePlayer(
    context: Context,
    private val toneId: () -> String? = { ChatyRingtoneCatalog.DEFAULT_ID },
    private val quietHoursActive: () -> Boolean = { false },
    private val vibrateForCalls: () -> Boolean = { true },
) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    // 14 Dec 2026 (integration review): @get: is a use-site target, so it goes on the property
    // declaration, not on the getter line. On the getter it is a compile error (run 49199909100:
    // "'@get:' annotations can only be applied to property declarations").
    @get:Synchronized
    val isPlaying: Boolean
        get() = runCatching { player?.isPlaying == true }.getOrDefault(false)

    @Synchronized
    fun start() {
        if (runCatching { player?.isPlaying == true }.getOrDefault(false)) return
        stopLocked()
        val decision = currentDecision()
        if (decision.sound) startSoundLocked()
        if (decision.vibrate) startVibrationLocked()
    }

    /** Synchronous by design: call this before any await on the answer path. */
    @Synchronized
    fun stop() {
        stopLocked()
    }

    /** The decision the ring would make right now, for diagnostics and tests. */
    fun currentDecision(): CallRingDecision {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val notifications = appContext.getSystemService(Context.NOTIFICATION_SERVICE)
            as? android.app.NotificationManager
        return CallRingGate.decide(
            ringerMode = audio?.ringerMode ?: CallRingGate.RINGER_NORMAL,
            interruptionFilter = notifications?.currentInterruptionFilter ?: CallRingGate.FILTER_ALL,
            vibrateWhenRinging = vibrateForCallsEnabled(audio),
            quietHours = runCatching { quietHoursActive() }.getOrDefault(false),
        )
    }

    private fun stopLocked() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    /** System "Vibrate for calls", then the app's own setting, then the ringer mode. */
    private fun vibrateForCallsEnabled(audio: AudioManager?): Boolean {
        val systemValue = runCatching {
            @Suppress("DEPRECATION")
            Settings.System.getInt(appContext.contentResolver, Settings.System.VIBRATE_WHEN_RINGING)
        }.getOrNull()
        if (systemValue != null) return systemValue == 1
        val appValue = runCatching { vibrateForCalls() }.getOrNull()
        if (appValue != null) return appValue
        return audio?.ringerMode == CallRingGate.RINGER_VIBRATE
    }

    private fun startSoundLocked() {
        val tone = ChatyRingtoneCatalog.byId(runCatching { toneId() }.getOrNull()) ?: return
        if (tone.silent) return
        val created = runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            if (tone.resId != null) {
                mp.setDataSource(appContext, Uri.parse("android.resource://${appContext.packageName}/${tone.resId}"))
            } else {
                mp.setDataSource(appContext, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
            }
            // Loops on every API level; Ringtone.isLooping does not exist before API 28.
            mp.isLooping = true
            // 14 Dec 2026: MediaPlayer holds no wake lock of its own, so a dozing device could stall the
            // ring once the notification alert was over. The lock is released with the player.
            mp.setWakeMode(appContext, android.os.PowerManager.PARTIAL_WAKE_LOCK)
            mp.prepare()
            mp
        }.getOrNull() ?: return
        player = created
        runCatching { created.start() }
    }

    private fun startVibrationLocked() {
        val device = appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!device.hasVibrator()) return
        val pattern = longArrayOf(0, 1_000, 800)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                device.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                device.vibrate(pattern, 0)
            }
            vibrator = device
        }
    }
}

/**
 * Drop-in [com.example.chat.notifications.RingerPlayer] for the in-app ring, so the coordinator's
 * existing ForegroundCallRinger drives this engine without a second state machine.
 */
class CallRingerPlayer(private val engine: CallRingtonePlayer) :
    com.example.chat.notifications.RingerPlayer {
    override val isPlaying: Boolean get() = engine.isPlaying
    override fun start() = engine.start()
    override fun stop() = engine.stop()
}

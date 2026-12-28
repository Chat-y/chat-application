package com.example.chat.data.services

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/** Transient loss resumes only the same live call; permanent loss never auto-resumes. */
internal class CallFocusInterruptionPolicy {
    var mayPlay: Boolean = true
        private set
    private var permanentlyLost = false
    fun update(change: Int): Boolean {
        when (change) {
            // Owner, 2026-12-28: a SIM call takes the sound; Chaty's call must come back once it ends, so a full loss
            // no longer blocks the return. Previous: { permanentlyLost = true; mayPlay = false }
            AudioManager.AUDIOFOCUS_LOSS -> mayPlay = false
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> mayPlay = false
            AudioManager.AUDIOFOCUS_GAIN -> if (!permanentlyLost) mayPlay = true
        }
        return mayPlay
    }
}

/** Request only after foreground readiness; no delayed focus starts a call later. */
internal class CallMediaAudioFocus(
    private val audioManager: AudioManager,
    private val onMayPlay: (Boolean) -> Unit,
) : AutoCloseable {
    private val policy = CallFocusInterruptionPolicy()
    @Volatile private var closed = false
    private var requested = false
    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        synchronized(this) { if (!closed) onMayPlay(policy.update(change)) }
        // A full loss (often a SIM call) is not answered with a gain later, so Chaty asks again until it gets it.
        if (change == AudioManager.AUDIOFOCUS_LOSS) retryUntilGranted()
    }
    private val request: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setWillPauseWhenDucked(true)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(listener, Handler(Looper.getMainLooper()))
            .build()
    } else null

    @Synchronized fun acquire(): Boolean {
        if (closed) return false
        requested = true // Abandon even after denied request or an exception during acquisition.
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioManager.requestAudioFocus(checkNotNull(request))
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(listener, AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private val retryHandler = Handler(Looper.getMainLooper())

    /**
     * Owner, 2026-12-28: a Chaty call failed outright while a SIM call was going, because Android refuses the sound to
     * other apps during a phone call. The call now carries on and asks again every two seconds; once the SIM call
     * ends, the sound comes to Chaty. Lost focus during the call is asked for again the same way.
     */
    fun retryUntilGranted() {
        retryHandler.removeCallbacksAndMessages(null)
        retryHandler.postDelayed(object : Runnable {
            override fun run() {
                val granted = synchronized(this@CallMediaAudioFocus) { if (closed) return; runCatching { acquire() }.getOrDefault(false) }
                if (granted) synchronized(this@CallMediaAudioFocus) { if (!closed) onMayPlay(policy.update(AudioManager.AUDIOFOCUS_GAIN)) }
                else retryHandler.postDelayed(this, 2000)
            }
        }, 2000)
    }

    @Synchronized override fun close() {
        retryHandler.removeCallbacksAndMessages(null)
        if (closed) return
        closed = true
        if (!requested) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioManager.abandonAudioFocusRequest(checkNotNull(request))
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(listener)
        }
    }
}

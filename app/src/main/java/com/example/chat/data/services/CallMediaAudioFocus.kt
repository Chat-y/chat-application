package com.example.chat.data.services

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Focus state a call UI can show (14 Dec 2026, audio audit item 7). A permanent loss used to mute
 * the call for the rest of its life with nothing on screen; the state below makes it visible and
 * the holder below re-requests focus so the mute is not permanent.
 */
internal enum class CallAudioFocusState { granted, paused, lost }

/** Transient loss resumes only the same live call; permanent loss never auto-resumes. */
internal class CallFocusInterruptionPolicy {
    var mayPlay: Boolean = true
        private set
    var state: CallAudioFocusState = CallAudioFocusState.granted
        private set
    private var permanentlyLost = false
    fun update(change: Int): Boolean {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                permanentlyLost = true
                mayPlay = false
                state = CallAudioFocusState.lost
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                mayPlay = false
                if (!permanentlyLost) state = CallAudioFocusState.paused
            }
            AudioManager.AUDIOFOCUS_GAIN -> if (!permanentlyLost) {
                mayPlay = true
                state = CallAudioFocusState.granted
            }
        }
        return mayPlay
    }

    /** A fresh request was granted: only a new request clears a permanent loss, never a stale gain. */
    fun reacquired(): Boolean {
        permanentlyLost = false
        mayPlay = true
        state = CallAudioFocusState.granted
        return mayPlay
    }
}

/**
 * Request only after foreground readiness; no delayed focus starts a call later.
 *
 * 14 Dec 2026 (audio audit item 7): a call asks for AUDIOFOCUS_GAIN, not AUDIOFOCUS_GAIN_TRANSIENT
 * - a call is not a short interruption, and a transient request lets the next app take audio back
 * at will. A permanent loss now re-requests focus (bounded) and reports [CallAudioFocusState], so
 * the call either recovers or shows why it is muted instead of staying silently dead.
 */
internal class CallMediaAudioFocus(
    private val audioManager: AudioManager,
    private val onMayPlay: (Boolean) -> Unit,
    private val onFocusState: (CallAudioFocusState) -> Unit = {},
) : AutoCloseable {
    private val policy = CallFocusInterruptionPolicy()
    @Volatile private var closed = false
    private var requested = false
    private var reacquireAttempts = 0
    private val mainHandler = Handler(Looper.getMainLooper())

    val state: CallAudioFocusState get() = synchronized(this) { policy.state }

    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        // Previous listener body retained (14 Dec 2026): it reported playability only, so a
        // permanent loss had no state to show. handleFocusChange reports both.
        //     synchronized(this) { if (!closed) onMayPlay(policy.update(change)) }
        handleFocusChange(change)
    }

    private val request: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setWillPauseWhenDucked(true)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(listener, Handler(Looper.getMainLooper()))
            .build()
    } else null

    private val reacquire = Runnable {
        val granted = synchronized(this) { if (closed || !requested) false else requestFocusLocked() }
        if (granted) {
            val mayPlay = synchronized(this) { policy.reacquired() }
            onMayPlay(mayPlay)
            onFocusState(CallAudioFocusState.granted)
        }
    }

    private fun handleFocusChange(change: Int) {
        if (closed) return
        val mayPlay: Boolean
        val state: CallAudioFocusState
        synchronized(this) {
            mayPlay = policy.update(change)
            state = policy.state
        }
        // A permanent loss is not the end of the call: ask once more shortly, then leave the
        // visible lost state in place.
        if (change == AudioManager.AUDIOFOCUS_LOSS) scheduleReacquire()
        onMayPlay(mayPlay)
        onFocusState(state)
    }

    private fun scheduleReacquire() {
        synchronized(this) {
            if (closed || reacquireAttempts >= MAX_REACQUIRE_ATTEMPTS) return
            reacquireAttempts++
        }
        mainHandler.removeCallbacks(reacquire)
        mainHandler.postDelayed(reacquire, REACQUIRE_DELAY_MS)
    }

    @Synchronized fun acquire(): Boolean {
        if (closed) return false
        return requestFocusLocked()
    }

    /** Caller holds this lock. */
    private fun requestFocusLocked(): Boolean {
        requested = true // Abandon even after denied request or an exception during acquisition.
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioManager.requestAudioFocus(checkNotNull(request))
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(listener, AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN)
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    @Synchronized override fun close() {
        if (closed) return
        closed = true
        mainHandler.removeCallbacks(reacquire)
        if (!requested) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioManager.abandonAudioFocusRequest(checkNotNull(request))
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(listener)
        }
    }

    private companion object {
        /** One retry is enough to outlast a short exclusive grab; a stubborn loss stays visible. */
        const val MAX_REACQUIRE_ATTEMPTS = 1
        const val REACQUIRE_DELAY_MS = 1_500L
    }
}

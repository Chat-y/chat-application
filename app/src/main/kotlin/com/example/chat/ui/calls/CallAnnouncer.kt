package com.example.chat.ui.calls

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.ChatyCallSession
import java.util.Locale

/**
 * Spoken outcomes for outgoing calls, read by the phone's own text-to-speech voice at a calm pace on the call
 * stream. Frontend only: it reads the call state the app already has and sends nothing.
 *
 * - Never reached their phone (still calling when it gave up, or failed): unreachable.
 * - Their phone rang but nobody answered: not answering.
 * - They are on another call: speaking to someone else.
 * - They put the call on hold: please stay on the line.
 */
object CallAnnouncer {
    const val UNREACHABLE = "The person you are trying to reach is currently unreachable. Please try again later."
    const val NO_ANSWER = "The person you have called is not answering. Please try again later."
    const val BUSY = "The person you have called is speaking to someone else. Please call again later."
    const val ON_HOLD = "The person you have called has put your call on hold. Please stay on the line."

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null
    private var lastCallId: String? = null
    private var reached = false
    private var lastState: CallSessionState? = null
    private var wasHeld = false
    private val spoken = mutableSetOf<String>()

    /** Picks the line for a change in the call, if any. Pure, so it can be tested. */
    fun lineFor(previous: CallSessionState?, next: CallSessionState, everReached: Boolean, endReason: String?,
                heldNow: Boolean, heldBefore: Boolean): String? = when {
        heldNow && !heldBefore && next == CallSessionState.connected -> ON_HOLD
        next == CallSessionState.busy && previous != CallSessionState.busy -> BUSY
        next == CallSessionState.failed && previous != null && previous != CallSessionState.connected &&
            previous != CallSessionState.reconnecting -> UNREACHABLE
        next == CallSessionState.ended && previous != null && !previous.isLiveMedia() -> when {
            endReason == "no_answer" && everReached -> NO_ANSWER
            endReason == "no_answer" || endReason == "connection_timeout" -> UNREACHABLE
            else -> null // the caller hung up themselves: no announcement
        }
        else -> null
    }

    private fun CallSessionState.isLiveMedia() = this == CallSessionState.connected || this == CallSessionState.reconnecting

    fun observe(context: Context, session: ChatyCallSession?) {
        session ?: return
        if (session.callId != lastCallId) {
            lastCallId = session.callId; reached = false; lastState = null; wasHeld = false; spoken.clear()
        }
        if (session.state == CallSessionState.ringing || session.state == CallSessionState.connecting ||
            session.state == CallSessionState.connected) reached = true
        val line = lineFor(lastState, session.state, reached, session.endReason, session.isRemotelyHeld, wasHeld)
        lastState = session.state; wasHeld = session.isRemotelyHeld
        if (line != null && spoken.add(line)) speak(context.applicationContext, line)
    }

    private fun speak(context: Context, line: String) {
        val engine = tts
        if (engine != null && ready) { say(engine, line); return }
        pending = line
        if (engine == null) tts = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            val e = tts ?: return@TextToSpeech
            if (ready) {
                runCatching { e.language = Locale.getDefault().takeIf { e.isLanguageAvailable(it) >= 0 } ?: Locale.US }
                e.setSpeechRate(0.92f); e.setPitch(1.0f)
                e.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                pending?.let { say(e, it) }; pending = null
            }
        }
    }

    private fun say(engine: TextToSpeech, line: String) {
        runCatching { engine.speak(line, TextToSpeech.QUEUE_FLUSH, null, "chaty-call-${line.hashCode()}") }
    }
}

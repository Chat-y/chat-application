package com.example.chat.island.engine

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.SoundEvent

/**
 * Omni parity (batch 12, 2026-12-09): per-event sounds (Omni "Sound" rows).
 * Each event plays the user's picked tone, or the system default notification
 * sound when none is picked. Independent Chaty implementation; tones come
 * from the system ringtone picker, no bundled audio.
 */
class IslandSoundPlayer(private val context: Context) {

    /** Play the tone for [event], honoring the master toggle. Fire-and-forget:
     *  Ringtone.play() returns immediately and the system manages playback. */
    fun play(event: SoundEvent) {
        if (!IslandSettings.islandSounds.value) return
        val picked = IslandSettings.soundUris[event]?.value.orEmpty()
        val uri: Uri? = if (picked.isNotEmpty()) Uri.parse(picked)
            else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        uri ?: return
        runCatching { RingtoneManager.getRingtone(context.applicationContext, uri)?.play() }
    }
}

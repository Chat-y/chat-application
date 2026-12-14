package com.example.chat.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import androidx.annotation.RawRes
import com.example.chat.R

/**
 * The ringtone collection the pickers were missing (14 Dec 2026, audio audit item 9).
 *
 * Before this, the tone pickers were labels: choosing "Chime Bell" stored a string and played
 * nothing, because no app-owned audio existed. This catalog is the real collection - three short
 * tones generated for this app (no third-party licence, no download) plus the system ringtone as
 * "Default" and a real "Silent". The ids match the labels already stored in preferences, so no
 * stored preference has to change.
 */
object ChatyRingtoneCatalog {

    const val DEFAULT_ID = "default"
    const val SILENT_ID = "silent"

    data class Tone(val id: String, val label: String, @RawRes val resId: Int?, val silent: Boolean)

    private val tones = listOf(
        Tone(DEFAULT_ID, "Default", null, false),
        Tone("soft_ping", "Soft Ping", R.raw.ringtone_soft_ping, false),
        Tone("pop_bubble", "Pop Bubble", R.raw.ringtone_pop_bubble, false),
        Tone("chime_bell", "Chime Bell", R.raw.ringtone_chime_bell, false),
        Tone(SILENT_ID, "Silent", null, true),
    )

    fun tones(): List<Tone> = tones

    /** Stored preferences hold either the id or the label; both resolve. */
    fun byId(id: String?): Tone? = tones.firstOrNull {
        it.id == id || it.label.equals(id, ignoreCase = true)
    }

    fun isSilent(id: String?): Boolean = byId(id)?.silent == true

    fun labelFor(id: String?): String = byId(id)?.label ?: tones.first().label

    /**
     * Plays [id] once so a picker can be heard. Deliberately not gated by ringer mode or DND:
     * the user just tapped it. Never vibrates, never loops, and releases itself when done.
     */
    fun preview(context: Context, id: String?) {
        val tone = byId(id) ?: return
        if (tone.silent) return
        val player = runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            if (tone.resId != null) {
                mp.setDataSource(context, Uri.parse("android.resource://${context.packageName}/${tone.resId}"))
            } else {
                mp.setDataSource(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
            }
            mp.setOnCompletionListener { finished -> runCatching { finished.release() } }
            mp.setOnErrorListener { failed, _, _ -> runCatching { failed.release() }; true }
            mp.prepare()
            mp
        }.getOrNull() ?: return
        runCatching { player.start() }
    }
}

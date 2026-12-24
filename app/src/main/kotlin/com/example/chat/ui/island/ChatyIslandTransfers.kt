package com.example.chat.ui.island

import com.example.chat.R
import com.example.chat.ServiceLocator
import com.example.chat.data.network.TransferDirection
import com.example.chat.data.network.TransferItem
import com.example.chat.data.network.TransferKind
import com.example.chat.data.network.TransferStatus
import com.example.chat.ui.chats.detail.VoiceUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Chaty's real uploads and downloads, measured from the bytes that were sent. One entry per direction. */
internal object ChatyIslandTransfers {
    private const val SHOW_AFTER_MS = 900L
    /** Messages and call data also count as traffic, but nobody waits for them. */
    private val files = setOf(TransferKind.image, TransferKind.video, TransferKind.audio, TransferKind.document, TransferKind.other)

    internal data class Summary(val count: Int, val name: String, val percent: Int)

    /** Pure. Null when nothing is on its way. A percentage below zero means the size is not known. */
    internal fun summarise(items: List<TransferItem>, direction: TransferDirection): Summary? {
        val running = items.filter { it.direction == direction && it.kind in files && it.status == TransferStatus.active }
        if (running.isEmpty()) return null
        val known = running.all { (it.totalBytes ?: 0L) > 0L }
        val percent = if (!known) -1
            else (running.sumOf { it.transferredBytes } * 100 / running.sumOf { it.totalBytes ?: 0L }).toInt().coerceIn(0, 100)
        return Summary(running.size, running.minBy { it.id }.name, percent)
    }

    /** Runs while the island has a window, in the scope of that window. */
    fun follow(scope: CoroutineScope, words: (Int) -> String) {
        for (direction in TransferDirection.entries) scope.launch {
            val id = "transfer_${direction.name}"
            var latest: Summary? = null
            var visible = false
            var waiting: Job? = null
            fun show() {
                val now = latest ?: return
                val title = words(if (direction == TransferDirection.upload) R.string.isl_uploading else R.string.isl_downloading)
                ServiceLocator.dynamicIslandController.postPayload(DynamicIslandPayload(
                    id = id, type = if (direction == TransferDirection.upload) IslandPayloadType.upload else IslandPayloadType.download,
                    title = title, message = if (now.count == 1) now.name else words(R.string.isl_files).format(now.count),
                    timestamp = java.time.Instant.now(), progress = if (now.percent < 0) -1.0 else now.percent / 100.0,
                ))
            }
            try {
                ServiceLocator.transferMonitor.items.map { summarise(it, direction) }.distinctUntilChanged().collect { next ->
                    latest = next
                    if (next == null) {
                        waiting?.cancel(); waiting = null
                        if (visible) { visible = false; ServiceLocator.dynamicIslandController.removePayload(id) }
                    } else if (visible) show()
                    // A short transfer is over before anyone could read about it.
                    else if (waiting == null) waiting = launch { delay(SHOW_AFTER_MS); waiting = null; visible = true; show() }
                }
            } finally {
                ServiceLocator.dynamicIslandController.removePayload(id)
            }
        }
    }
}

/** Puts a voice message that is being recorded on the island. Called with every change of the recorder. */
fun showRecordingOnIsland(state: VoiceUiState) {
    val island = ServiceLocator.dynamicIslandController
    if (state.recording) island.postPayload(DynamicIslandPayload(
        id = "voice_recording", type = IslandPayloadType.recording, title = "", timestamp = java.time.Instant.now(),
        durationSeconds = state.seconds, isPlaying = !state.paused && !state.interruptedForCall,
    )) else island.removePayload("voice_recording")
}

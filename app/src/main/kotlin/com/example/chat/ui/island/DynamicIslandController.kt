package com.example.chat.ui.island

import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun interface IslandTimerHandle {
    fun cancel()
}

/** Delays as a seam, so that tests run without waiting. */
fun interface IslandTimerScheduler {
    fun schedule(delayMs: Long, action: () -> Unit): IslandTimerHandle

    companion object {
        fun coroutine(scope: CoroutineScope): IslandTimerScheduler = IslandTimerScheduler { delayMs, action ->
            val job = scope.launch {
                delay(delayMs)
                action()
            }
            IslandTimerHandle { job.cancel() }
        }
    }
}

/** The way from Chaty's screens to the island engine. */
interface IslandNativeBridge {
    /** Shows or updates one activity. Safe to call from any thread and as often as the screen redraws. */
    fun show(payload: DynamicIslandPayload)
    fun withdraw(id: String)
    fun clearAll()
}

/**
 * What Chaty itself has on the island: calls, playback and messages. It keeps the list and hands
 * every change on. Priority, timing and drawing belong to the island engine, which also knows about
 * other apps, so there is one island and one set of rules.
 */
class DynamicIslandController(
    private val nativeBridge: IslandNativeBridge? = null,
    @Suppress("UNUSED_PARAMETER") timerScheduler: IslandTimerScheduler,
    @Suppress("UNUSED_PARAMETER") scope: CoroutineScope,
    @Suppress("UNUSED_PARAMETER") now: () -> Instant = { Instant.now() },
) {
    private val lock = Any()
    private val entries = LinkedHashMap<String, DynamicIslandPayload>()

    val queue: List<DynamicIslandPayload> get() = synchronized(lock) { entries.values.toList() }

    /** Posts or updates. [autoExpand] is accepted for older callers: a ringing call opens by itself, nothing else does. */
    fun postPayload(payload: DynamicIslandPayload, @Suppress("UNUSED_PARAMETER") autoExpand: Boolean = true) {
        synchronized(lock) {
            entries[payload.id] = payload
            // The engine decides how long a message shows. It is remembered here so that locking a
            // chat can still take it back, and the limit keeps the list from growing.
            val messages = entries.values.filter { !it.isOngoingActivity }
            messages.dropLast(MESSAGES_KEPT).forEach { entries.remove(it.id) }
        }
        nativeBridge?.show(payload)
    }

    fun removePayload(id: String) = removePayloadsWhere { it.id == id }

    fun removePayloadsWhere(test: (DynamicIslandPayload) -> Boolean) {
        val gone = synchronized(lock) {
            entries.values.filter(test).onEach { entries.remove(it.id) }
        }
        gone.forEach { nativeBridge?.withdraw(it.id) }
    }

    fun clearAll() {
        synchronized(lock) { entries.clear() }
        nativeBridge?.clearAll()
    }

    companion object {
        const val MESSAGES_KEPT = 50
    }
}

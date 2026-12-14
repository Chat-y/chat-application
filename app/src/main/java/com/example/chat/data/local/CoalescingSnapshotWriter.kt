package com.example.chat.data.local

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * P-02 (performance audit): conflates repeated snapshot writes for the same (user, scope)
 * pair into one write per window.
 *
 * Every message used to serialise the whole conversation to JSON, encrypt it, write it,
 * fsync it and fsync the directory, then do it again for the next message. A burst of
 * messages therefore cost one full-conversation encrypt per message. This writer keeps only
 * the newest value per (user, scope) and writes it once the burst settles, so a burst costs
 * one write and the final state is always the state that gets written.
 *
 * Loss window: if the process dies inside [windowMillis] of the last change, that change is
 * not on disk. These files are a cache; the server remains the source of truth and a missing
 * snapshot is a cache miss, not lost data. Nothing security-critical rides this path
 * (`writeJsonStrict` callers are untouched).
 */
internal class CoalescingSnapshotWriter(
    private val scope: CoroutineScope,
    private val windowMillis: Long = DEFAULT_WINDOW_MILLIS,
    private val write: suspend (userId: String, scopeName: String, value: Any?) -> Unit,
) {
    private val lock = Any()
    private val pending = HashMap<String, Pending>()
    private val jobs = HashMap<String, Job>()

    private class Pending(val userId: String, val scopeName: String, val value: Any?)

    /** Record [value] as the newest state for this scope and make sure one write is scheduled. */
    fun submit(userId: String, scopeName: String, value: Any?) {
        val key = keyOf(userId, scopeName)
        synchronized(lock) {
            pending[key] = Pending(userId, scopeName, value)
            val running = jobs[key]
            if (running != null && running.isActive) return
            jobs[key] = scope.launch {
                delay(windowMillis)
                flush(key)
            }
        }
    }

    /** Write whatever is pending for this key now, if anything. */
    suspend fun flush(key: String) {
        val next = synchronized(lock) {
            jobs.remove(key)
            pending.remove(key)
        } ?: return
        write(next.userId, next.scopeName, next.value)
    }

    private fun keyOf(userId: String, scopeName: String): String = userId + "\u0000" + scopeName

    companion object {
        /** Long enough to swallow a burst of incoming messages, short enough that a normal
         *  screen leave or app pause still finds the snapshot on disk. */
        const val DEFAULT_WINDOW_MILLIS = 250L
    }
}

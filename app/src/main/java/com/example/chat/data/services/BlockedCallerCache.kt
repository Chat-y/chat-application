package com.example.chat.data.services

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Security review 2026-12-28 (A11): the people this account blocked, kept in memory so the call signal
 * thread can drop their offers without waiting on the network. Refreshed in the background when older than
 * [maxAgeMs] or when the signed-in account changes; a block or unblock made in the app applies at once.
 */
class BlockedCallerCache(
    private val scope: CoroutineScope,
    private val owner: () -> String?,
    private val load: suspend () -> Set<String>,
    private val nowMs: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    private val maxAgeMs: Long = 120_000,
) {
    @Volatile private var ownerId: String? = null
    @Volatile private var ids: Set<String> = emptySet()
    @Volatile private var loadedAt: Long? = null
    private val loading = AtomicBoolean(false)

    fun isBlocked(userId: String): Boolean {
        val me = owner() ?: return false
        if (me != ownerId) synchronized(this) { if (me != ownerId) { ownerId = me; ids = emptySet(); loadedAt = null } }
        val at = loadedAt
        if (at == null || nowMs() - at > maxAgeMs) refresh()
        return userId in ids
    }

    fun refresh() {
        val me = owner() ?: return
        if (!loading.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                val fresh = load()
                synchronized(this@BlockedCallerCache) {
                    if (owner() == me) { ownerId = me; ids = fresh; loadedAt = nowMs() }
                }
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (_: Exception) {
                // Keep what we had; the next check tries again.
            } finally {
                loading.set(false)
            }
        }
    }

    fun noteChange(userId: String, blocked: Boolean) = synchronized(this) {
        ids = if (blocked) ids + userId else ids - userId
    }
}

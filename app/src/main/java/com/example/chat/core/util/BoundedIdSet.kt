package com.example.chat.core.util

/**
 * A set of ids that keeps only the newest [maxSize] entries (14 Dec 2026).
 *
 * Built for the push-notification admission set (`notifiedPushMessageIds`), which decided "have I
 * already posted a notification for this message?" and grew for the life of the process - one entry
 * per message ever seen, never released, cleared only on an account transition. On a phone left open
 * on a busy group that is unbounded memory for a question that only ever matters about recent
 * messages.
 *
 * The bound is deliberately generous: the set exists to stop a second notification for the same
 * message, and that can only happen while the message is recent. Evicting the oldest entry of a
 * couple of thousand costs nothing real - and a repeat post would replace the existing per-chat
 * notification rather than stack a second one.
 *
 * Read-only [Set] so it can be passed wherever the admission set is compared against; mutation is
 * [add] and [clear]. Every operation is synchronized on this instance: the push path calls [add] from
 * several coroutines.
 */
class BoundedIdSet(private val maxSize: Int = DEFAULT_MAX_SIZE) : AbstractSet<String>() {

    init {
        require(maxSize > 0) { "maxSize must be positive" }
    }

    private val order = LinkedHashMap<String, Boolean>(minOf(maxSize, 512), 0.75f, false)

    override val size: Int
        get() = synchronized(this) { order.size }

    /** A snapshot: iteration never holds the lock, and never fails on a concurrent [add]. */
    override fun iterator(): Iterator<String> = synchronized(this) { ArrayList(order.keys) }.iterator()

    override fun contains(element: String): Boolean = synchronized(this) { order.containsKey(element) }

    /** True when the id was not already present. Evicts the oldest entries beyond [maxSize]. */
    fun add(element: String): Boolean {
        synchronized(this) {
            if (order.containsKey(element)) return false
            order[element] = true
            while (order.size > maxSize) {
                val oldest = order.keys.iterator()
                if (!oldest.hasNext()) break
                oldest.next()
                oldest.remove()
            }
            return true
        }
    }

    fun clear() {
        synchronized(this) { order.clear() }
    }

    companion object {
        /** Far above any realistic window of "messages I have already notified about". */
        const val DEFAULT_MAX_SIZE = 2000
    }
}

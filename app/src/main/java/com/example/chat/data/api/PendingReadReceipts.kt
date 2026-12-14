package com.example.chat.data.api

/**
 * Room ids whose read acknowledgement has not reached the server yet.
 *
 * Opening a room clears the local unread badge immediately, so nothing else would ever
 * retry the acknowledgement: when the socket was down and the REST fallback failed, the
 * sender never saw "read" and the room stayed unread on the server for good. This queue
 * is that retry. ApiBackendService keeps it in memory and persists it beside the outbox,
 * so it survives a reconnect and a process kill.
 *
 * Bounded, oldest first: an old receipt is worth less than a new one, and an unbounded
 * queue would be a slow leak on a phone.
 */
class PendingReadReceipts(private val capacity: Int = MAX_ROOMS) {
    private val rooms = LinkedHashSet<String>()
    /** True while a change has not reached the store; the owner persists on this flag. */
    private var dirty = false

    val size: Int @Synchronized get() = rooms.size

    /** True when the queue changed. */
    @Synchronized
    fun add(roomId: String): Boolean {
        if (roomId.isBlank() || rooms.contains(roomId)) return false
        rooms.add(roomId)
        while (rooms.size > capacity) rooms.remove(rooms.first())
        dirty = true
        return true
    }

    @Synchronized
    fun remove(roomId: String) {
        if (rooms.remove(roomId)) dirty = true
    }

    @Synchronized
    fun isDirty(): Boolean = dirty

    /** Called after a successful store write, never after a failed one. */
    @Synchronized
    fun markPersisted() {
        dirty = false
    }

    @Synchronized
    fun snapshot(): List<String> = rooms.toList()

    /** Merge, never replace: a room queued during this session must survive a load that
     *  raced it. */
    @Synchronized
    fun restore(ids: Collection<String>) {
        for (id in ids) add(id)
    }

    @Synchronized
    fun clear() {
        rooms.clear()
        dirty = false
    }

    companion object {
        const val MAX_ROOMS = 200
    }
}

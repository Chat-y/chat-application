package com.example.chat.data.services

import com.example.chat.data.realtime.EventNotificationIcon
import java.time.Instant

/**
 * Exact port of lib/data/services/notification_service.dart
 * (ChatyNotificationService): the in-memory event-notification feed behind
 * GB-style toasts. Flutter IconData/Color map onto the existing
 * [EventNotificationIcon] enum and ARGB Longs.
 */
data class ChatyEventNotification(
    val id: String,
    val title: String,
    val body: String,
    val icon: EventNotificationIcon = EventNotificationIcon.notifications,
    val colorArgb: Long = 0xFF2563EB,
    /** Optional custom text tint for title/body (GB toast `_tc` keys). */
    val textColorArgb: Long? = null,
    val timestamp: Instant,
    val userId: String? = null,
    val avatarInitials: String? = null,
    val avatarColorHex: String? = null,
    /** The chat this event is about, when it is about one. Lets the island open that chat. */
    val roomId: String? = null,
)

class ChatyNotificationService(
    private val notifyChanged: () -> Unit = {},
) {
    private val _notifications = mutableListOf<ChatyEventNotification>()
    private val notificationsLock = Any()
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    /** Dart ChangeNotifier.addListener/removeListener. */
    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
    private fun fireListeners() { notifyChanged(); for (l in listeners) l() }

    val notifications: List<ChatyEventNotification>
        get() = synchronized(notificationsLock) { _notifications.toList() }

    /** Events that arrived after the activity feed was last opened: Home's header shows a red dot while this is above
     *  zero. Kept in memory like the feed itself. */
    private val _unseen = kotlinx.coroutines.flow.MutableStateFlow(0)
    val unseen: kotlinx.coroutines.flow.StateFlow<Int> get() = _unseen
    private val seenIds = HashSet<String>()

    /** The feed was looked at: everything in it now counts as seen. Fires no listeners, so a listener may call it. */
    fun markAllSeen() {
        synchronized(notificationsLock) {
            seenIds.clear()
            _notifications.mapTo(seenIds) { it.id }
            _unseen.value = 0
        }
    }

    private fun recountUnseenLocked() {
        seenIds.retainAll(_notifications.mapTo(HashSet()) { it.id })
        _unseen.value = _notifications.count { it.id !in seenIds }
    }

    val latest: ChatyEventNotification?
        get() = synchronized(notificationsLock) { _notifications.firstOrNull() }

    fun triggerEventNotification(
        title: String,
        body: String,
        icon: EventNotificationIcon = EventNotificationIcon.notifications,
        colorArgb: Long = 0xFF2563EB,
        textColorArgb: Long? = null,
        userId: String? = null,
        avatarInitials: String? = null,
        avatarColorHex: String? = null,
        roomId: String? = null,
    ) {
        val notification = ChatyEventNotification(
            id = "notif_${java.util.UUID.randomUUID()}",
            title = title,
            body = body,
            icon = icon,
            colorArgb = colorArgb,
            textColorArgb = textColorArgb,
            timestamp = Instant.now(),
            userId = userId,
            avatarInitials = avatarInitials,
            avatarColorHex = avatarColorHex,
            roomId = roomId,
        )
        synchronized(notificationsLock) {
            _notifications.add(0, notification)
            while (_notifications.size > 100) {
                _notifications.removeAt(_notifications.size - 1)
            }
            recountUnseenLocked()
        }
        fireListeners()
    }

    /** Clear only the records reviewed by a confirmation dialog; preserve later arrivals. */
    fun clear(ids: Set<String>) {
        val changed = synchronized(notificationsLock) { _notifications.removeAll { it.id in ids }.also { recountUnseenLocked() } }
        if (changed) fireListeners()
    }

    fun clearAll() {
        val changed = synchronized(notificationsLock) {
            if (_notifications.isEmpty()) false else {
                _notifications.clear()
                recountUnseenLocked()
                true
            }
        }
        if (changed) fireListeners()
    }
}

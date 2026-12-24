package com.example.chat.ui.island

import com.example.chat.ServiceLocator
import com.example.chat.data.realtime.EventNotificationIcon
import com.example.chat.island.core.IslandAccessWatch
import com.example.chat.ui.settings.security.ProtectedToastPolicy

/**
 * Brings Chaty's own messages to the island while Chaty is in the background. In the foreground the
 * event banner layer hands them over instead. The same switches and the same masking apply here.
 * The entry in the notification shade is posted elsewhere and is not touched.
 */
internal object ChatyIslandFeed {
    private var last: String? = null
    private val listener: () -> Unit = { deliver() }
    private var running = false

    fun start() {
        if (running) return
        running = true
        last = ServiceLocator.notifications.latest?.id
        ServiceLocator.notifications.addListener(listener)
    }

    fun stop() {
        if (!running) return
        running = false
        ServiceLocator.notifications.removeListener(listener)
    }

    private fun deliver() {
        val event = ServiceLocator.notifications.latest ?: return
        if (event.id == last) return
        last = event.id
        if (IslandAccessWatch.foreground) return
        // Presence means nothing to somebody using another app, and a ringing call has its own notification.
        if (event.icon == EventNotificationIcon.onlinePrediction || event.icon == EventNotificationIcon.keyboardAlt) return
        if (event.title.startsWith("Incoming ") && event.title.endsWith(" call")) return
        val preferences = ServiceLocator.preferencesController
        if (!preferences.notification.enableGlobalNotifications || preferences.universal.disableHeadsUpNotification) return
        val masked = !preferences.notification.showMessagePreview || ProtectedToastPolicy.conceal(
            ServiceLocator.appLock.lockRequired.value, preferences.security.hideLockNotificationContent,
            preferences.security.lockedConversationIds.isNotEmpty(),
        )
        ServiceLocator.dynamicIslandController.postPayload(DynamicIslandPayload(
            id = event.id, type = IslandPayloadType.chatMessage, timestamp = event.timestamp,
            title = if (preferences.notification.showSenderName) event.title else "Chaty",
            message = if (masked) "\u2022\u2022\u2022\u2022\u2022\u2022" else event.body,
            iconData = IslandIconMapper.map(event.icon),
        ))
    }
}

package com.example.chat.notifications

/**
 * The notification-channel ids the backend names in an FCM payload (FCM phase two, 13 Dec 2026).
 *
 * The server sends `android.notification.channel_id` = "chat_messages" for message nudges and
 * "chaty_incoming_call_v1" for call nudges (chat-backend app/services/fcm.py). FCM requires the channel to
 * exist before such a notification arrives; if it does not, and no default channel is declared in the
 * manifest, the notification lands on FCM's own fallback channel with the app's importance and sound
 * ignored. So both ids are created unconditionally at process start, and the manifest declares
 * "chat_messages" as the default for any payload that names no channel.
 *
 * Pushes are data-only now, so these channels are the safety net for a payload-displayed notification,
 * not the route the app normally uses.
 */
object ChatyPushChannels {
    /** Message channel the backend names. Also the manifest default notification channel. */
    const val SERVER_MESSAGES = "chat_messages"

    /** Incoming-call channel the backend names; the same id the app rings on. */
    const val SERVER_INCOMING_CALL = ChatyNotificationPolicy.CH_INCOMING_CALL

    /** User-visible name for the backend message channel, distinct from the app's own "Messages". */
    const val SERVER_MESSAGES_LABEL = "Messages (push)"

    const val SERVER_MESSAGES_DESCRIPTION = "Messages delivered while Chaty is closed"

    /** Created at every process start, in this order, before any push can arrive. */
    fun requiredAtStartup(): List<String> = listOf(SERVER_MESSAGES, SERVER_INCOMING_CALL)
}

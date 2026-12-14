package com.example.chat.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import com.example.chat.R

/**
 * Builds and posts system notifications. Channels are created once with the importance's system defaults;
 * sound, vibration and DND stay under the user's control in Android settings (never overridden here).
 */
object ChatyNotificationPoster {
    private const val CH_MISSED = "chaty_missed_calls_live_v1"
    private const val MISSED_ID = 7422

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(ChatyNotificationPolicy.CH_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "New chat messages"; enableVibration(true); setShowBadge(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_MISSED, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Missed voice and video calls"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            },
        )
        // FCM phase two (13 Dec 2026): the backend names this id in its payload, and FCM needs the channel
        // to exist before such a notification arrives. Created unconditionally at process start so a push can
        // never land on FCM's own fallback channel. Pushes are data-only now, so this is the safety net.
        nm.createNotificationChannel(
            NotificationChannel(
                ChatyPushChannels.SERVER_MESSAGES,
                ChatyPushChannels.SERVER_MESSAGES_LABEL,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = ChatyPushChannels.SERVER_MESSAGES_DESCRIPTION
                enableVibration(true)
                setShowBadge(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(ChatyNotificationPolicy.CH_INCOMING_CALL, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Incoming voice and video calls"; enableVibration(true); setShowBadge(false)
                setSound(
                    android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
            },
        )
    }

    private fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun smallIcon(style: ChatyNotificationStyle, call: Boolean = false): Int =
        if (call) R.drawable.ic_notif_call
        else if (style.iconVariant == ChatyNotificationStyle.ICON_BELL) R.drawable.ic_notif_bell else R.drawable.ic_notif_chat

    private fun broadcast(context: Context, action: String, nonce: String, mutable: Boolean = false): PendingIntent {
        val i = Intent(action).setClass(context, ChatyNotificationActionReceiver::class.java)
            // Previous identity used nonce.hashCode() alone; extras do not distinguish PendingIntents.
            // Full opaque nonce in data prevents hash collisions from retargeting an existing action.
            .setData(android.net.Uri.Builder().scheme("chaty").authority("notification-action").appendPath(nonce).build())
            .putExtra(ChatyNotificationPolicy.EXTRA_NONCE, nonce)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or when {
            !mutable -> PendingIntent.FLAG_IMMUTABLE
            Build.VERSION.SDK_INT >= 31 -> PendingIntent.FLAG_MUTABLE
            else -> 0 // Before Android12, omitting IMMUTABLE allows RemoteInput fill-in.
        }
        return PendingIntent.getBroadcast(context, nonce.hashCode(), i, flags)
    }

    /** Opens the existing launch activity (normal auth, app lock and incoming-call UI apply there). */
    fun openApp(context: Context, req: Int): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        } ?: return null
        return PendingIntent.getActivity(context, req, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Last style used for a message post; the summary is re-drawn on dismissal, where no style is passed. */
    @Volatile private var lastStyle: ChatyNotificationStyle = ChatyNotificationStyle()

    private data class StoredMessage(val senderName: String, val body: String, val timestampMillis: Long)
    private val messagesByTag = java.util.concurrent.ConcurrentHashMap<String, MutableList<StoredMessage>>()

    internal fun clearAllMessages() {
        messagesByTag.clear()
    }

    /** replyNonce/readNonce null means that action is not offered. [tag] carries the lane's canonical
     *  m:<generation>:<conversationId> tag. R6: internal - the Coordinator's sink implementation and the
     *  fixture are the only callers; no other call site may post or cancel. */
    internal fun postMessage(
        context: Context, style: ChatyNotificationStyle, tag: String, title: String, body: String,
        timestampMillis: Long, replyNonce: String?, readNonce: String?, messageCount: Int = 1,
    ) {
        if (!canPost(context)) return
        ensureChannels(context)
        lastStyle = style
        val nid = ChatyNotificationPolicy.messageNotificationId(tag)
        val history = synchronized(messagesByTag) {
            val list = messagesByTag.getOrPut(tag) { mutableListOf() }
            list.add(StoredMessage(title, body, timestampMillis))
            while (list.size > 25) list.removeAt(0)
            list.toList()
        }
        val msgStyle = NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
            .setConversationTitle(title)
        for (m in history) {
            val sender = Person.Builder().setName(m.senderName).build()
            msgStyle.addMessage(m.body, m.timestampMillis, sender)
        }
        val b = NotificationCompat.Builder(context, ChatyNotificationPolicy.CH_MESSAGES)
            .setSmallIcon(smallIcon(style)).setColor(style.accentArgb)
            .setStyle(msgStyle).setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setNumber(history.size.coerceAtLeast(messageCount).coerceAtLeast(1))
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setGroup(MESSAGE_GROUP)
            .setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            // 14 Dec 2026: a tap opens the conversation the message belongs to, not the app root.
            .setContentIntent(conversationIntent(context, tag, nid))
            // 14 Dec 2026: swiping a child away told nobody, so the in-memory history and the group
            // summary kept counting a conversation that was no longer in the shade.
            .setDeleteIntent(dismissedIntent(context, tag))
        if (replyNonce != null) {
            b.addAction(
                NotificationCompat.Action.Builder(R.drawable.ic_notif_reply, "Reply", broadcast(context, ChatyNotificationPolicy.ACTION_REPLY, replyNonce, mutable = true))
                    .addRemoteInput(RemoteInput.Builder(ChatyNotificationPolicy.KEY_REPLY_TEXT).setLabel("Reply").build())
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .setShowsUserInterface(false).setAuthenticationRequired(true).build(),
            )
        }
        if (readNonce != null) {
            b.addAction(
                NotificationCompat.Action.Builder(R.drawable.ic_notif_dismiss, "Dismiss", broadcast(context, ChatyNotificationPolicy.ACTION_DISMISS, readNonce))
                    .setShowsUserInterface(false).setAuthenticationRequired(true).build(),
            )
        }
        try { NotificationManagerCompat.from(context).notify(tag, nid, b.build()) } catch (_: SecurityException) {}
        // 14 Dec 2026: children were grouped but no summary was ever posted, which Android requires for
        // a group. One silent summary stands in for the pile.
        postMessageSummary(context, style, synchronized(messagesByTag) { messagesByTag.size })
    }

    /** Silent group summary for the message group. No content of its own: the children carry it. */
    private fun postMessageSummary(context: Context, style: ChatyNotificationStyle, conversations: Int) {
        val b = NotificationCompat.Builder(context, ChatyNotificationPolicy.CH_MESSAGES)
            .setSmallIcon(smallIcon(style)).setColor(style.accentArgb)
            .setContentTitle(if (conversations <= 1) "New message" else "$conversations conversations")
            .setContentIntent(openApp(context, MESSAGE_SUMMARY_ID))
            .setGroup(MESSAGE_GROUP).setGroupSummary(true).setAutoCancel(true).setSilent(true)
            .setDeleteIntent(dismissAllIntent(context))
            .setPriority(NotificationCompat.PRIORITY_LOW).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        try { NotificationManagerCompat.from(context).notify(MESSAGE_SUMMARY_TAG, MESSAGE_SUMMARY_ID, b.build()) } catch (_: SecurityException) {}
    }

    /** Swipe of one child: retires exactly the notification this tag posted. */
    private fun dismissedIntent(context: Context, tag: String): PendingIntent {
        val i = Intent(ChatyNotificationPolicy.ACTION_DISMISSED)
            .setClass(context, ChatyNotificationActionReceiver::class.java)
            .setData(android.net.Uri.Builder().scheme("chaty").authority("notification-dismissed").appendPath(tag).build())
            .putExtra(ChatyNotificationPolicy.EXTRA_TAG, tag)
        return PendingIntent.getBroadcast(context, tag.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Swipe of the summary: Android clears the whole group, so every message alert is retired with it. */
    private fun dismissAllIntent(context: Context): PendingIntent {
        val i = Intent(ChatyNotificationPolicy.ACTION_DISMISS_ALL)
            .setClass(context, ChatyNotificationActionReceiver::class.java)
            .setData(android.net.Uri.Builder().scheme("chaty").authority("notification-dismiss-all").build())
        return PendingIntent.getBroadcast(context, MESSAGE_SUMMARY_ID, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Conversation the lane tag names, m:<generation>:<conversationId>, else the app root. */
    private fun conversationIntent(context: Context, tag: String, nid: Int): PendingIntent? {
        val conversationId = if (tag.startsWith("m:")) tag.substringAfter("m:").substringAfter(":") else ""
        if (conversationId.isBlank()) return openApp(context, nid)
        // 14 Dec 2026: this used to set only EXTRA_ROOM_ID on the launch intent, and
        // ChatyNotifications.requestOpenRoom() returns unless a registered nonce names that room, so a
        // tap opened the app shell and stopped there. Mint the scoped nonce through the same registry
        // the legacy notification path uses; the owner check still runs at tap time.
        val launch = ChatyNotifications.roomOpenIntent(context, conversationId)
        return PendingIntent.getActivity(context, nid, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    internal fun cancelMessage(context: Context, tag: String) {
        val remaining = synchronized(messagesByTag) {
            messagesByTag.remove(tag)
            messagesByTag.size
        }
        NotificationManagerCompat.from(context).cancel(tag, ChatyNotificationPolicy.messageNotificationId(tag))
        // 14 Dec 2026: the count in the summary is redrawn here, because a swipe can retire a child
        // without any post running.
        if (remaining > 0) postMessageSummary(context, lastStyle, remaining)
        // The summary only exists while at least one conversation is still notified.
        if (remaining == 0) {
            try { NotificationManagerCompat.from(context).cancel(MESSAGE_SUMMARY_TAG, MESSAGE_SUMMARY_ID) } catch (_: SecurityException) {}
        }
    }

    /** Incoming call. The only action OPENS the app (accept happens in-app after auth/lock/permissions).
     *  [tag] is the lane's canonical c:<generation>:<callId> tag (null for the fixture/direct calls). */
    /** Builds the incoming-call notification. Split out of [postIncomingCall] on 13 Dec 2026 so the
     *  ring-scoped foreground service can own the same notification object instead of posting a second
     *  one beside it. Returns null when the app cannot post notifications at all. */
    internal fun buildIncomingCall(context: Context, style: ChatyNotificationStyle, callerName: String, isVideo: Boolean, declineNonce: String?, tag: String? = null, quiet: Boolean = false, acceptNonce: String? = null, silentChannel: Boolean = false): Notification? {
        if (!canPost(context)) return null
        ensureChannels(context)
        val open = openApp(context, ChatyNotificationPolicy.INCOMING_CALL_ID)
        val b = NotificationCompat.Builder(context, ChatyNotificationPolicy.CH_INCOMING_CALL)
            .setSmallIcon(smallIcon(style, call = true)).setColor(style.accentArgb)
            .setContentTitle(callerName)
            .setContentText(if (isVideo) "Incoming video call" else "Incoming voice call")
            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_HIGH)
            // Previous implementation retained: .setOngoing(true).setOnlyAlertOnce(true).setTimeoutAfter(60_000)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setTimeoutAfter(com.example.chat.data.services.CallRingPolicy.TIMEOUT_MILLIS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            // quiet is the call quiet-hours window (no alert at all); silentChannel is a caller that plays
            // its own ringtone (the ring service, 14 Dec 2026) and needs the channel's one-shot sound off.
            .setSilent(quiet || silentChannel)
            // 14 Dec 2026: a call notification must never wait behind Android 12's ten second
            // foreground-service deferral. CATEGORY_CALL already exempts it, and this states the intent
            // explicitly for the first post, which carries no action buttons until the offer arrives.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        // The live Coordinator path must opt in too; legacy ChatyNotifications
        // is not this poster. Keep its existing normal launch/auth/lock route.
        if (!quiet && open != null && (Build.VERSION.SDK_INT < 34 ||
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent())) {
            b.setFullScreenIntent(open, true)
        }
        // Prior source:         if (open != null) b.addAction(R.drawable.ic_notif_call, "Open to answer", open)
        val accept = acceptNonce?.let { nonce ->
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                action = ChatyNotificationPolicy.ACTION_ACCEPT
                data = android.net.Uri.Builder().scheme("chaty").authority("notification-accept").appendPath(nonce).build()
                putExtra(ChatyNotificationPolicy.EXTRA_NONCE, nonce)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }?.let { intent -> PendingIntent.getActivity(context, nonce.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        }
        // 14 Dec 2026: a Decline that cannot decline is worse than no Decline, and two Answers on one
        // notification is worse than one.
        //  - The call style used to be handed the app-open intent as its decline action whenever the offer
        //    had not arrived yet, so on Android 12+ the system's Decline button opened the app and the phone
        //    kept ringing for the rest of the window. It now needs a real decline nonce.
        //  - The call style supplies its own Answer and Decline actions, and the builder then added both
        //    again, so the notification carried four. The explicit actions are now only for the case where
        //    the style is not applied.
        val declineAction = declineNonce?.let { broadcast(context, ChatyNotificationPolicy.ACTION_DECLINE, it) }
        // 13 Dec 2026: on API 31+ render this as a platform call (CallStyle), so the system treats the
        // ring as a call - lock-screen call UI, the standard answer/decline presentation, and call
        // audio focus - instead of a chat alert. Below 31 the plain CATEGORY_CALL notification stands.
        var callStyleApplied = false
        if (Build.VERSION.SDK_INT >= 31 && declineAction != null) {
            val answer = accept ?: open
            if (answer != null) {
                runCatching {
                    val person = androidx.core.app.Person.Builder().setName(callerName).setImportant(true).build()
                    b.setStyle(NotificationCompat.CallStyle.forIncomingCall(person, declineAction, answer))
                    callStyleApplied = true
                }
            }
        }
        if (!callStyleApplied) {
            // No call style: either an older release, or the offer has not arrived yet so there is no
            // nonce to decline with. One honest action that opens the app, where the call UI answers.
            if (open != null) b.addAction(R.drawable.ic_notif_call, "Open to answer", open)
        }
        return runCatching { b.build() }.getOrNull()
    }

    internal fun postIncomingCall(context: Context, style: ChatyNotificationStyle, callerName: String, isVideo: Boolean, declineNonce: String?, tag: String? = null, quiet: Boolean = false, acceptNonce: String? = null) {
        val notification = buildIncomingCall(context, style, callerName, isVideo, declineNonce, tag, quiet, acceptNonce) ?: return
        try { NotificationManagerCompat.from(context).notify(tag, ChatyNotificationPolicy.INCOMING_CALL_ID, notification) } catch (_: SecurityException) {}
    }

    /**
     * Missed call. 14 Dec 2026 (owner's decision): name the caller and offer a Call back action.
     * The name stays off the lock screen because VISIBILITY_SECRET hides the whole content there; the
     * action only opens the app, where the lock, auth and permission gates run before anything dials.
     */
    internal fun postMissedCall(context: Context, style: ChatyNotificationStyle, tag: String, summaryTag: String, group: String, hideOnLockScreen: Boolean = true, callerName: String? = null) {
        if (!canPost(context)) return
        ensureChannels(context)
        val open = openApp(context, MISSED_ID)
        val name = callerName?.trim()?.takeIf { it.isNotEmpty() }
        fun builder() = NotificationCompat.Builder(context, CH_MISSED)
            .setSmallIcon(smallIcon(style, call = true)).setColor(style.accentArgb)
            .setContentTitle(if (name != null) "Missed call from $name" else "Missed Chaty call")
            .setContentText(if (name != null) "Tap to call back" else "Open Chaty to review your calls")
            // Previous implementation retained: .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setVisibility(if (hideOnLockScreen) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setContentIntent(open).setAutoCancel(true).setGroup(group).setOnlyAlertOnce(true)
        val manager = NotificationManagerCompat.from(context)
        val child = builder()
        // Call back is the same authenticated app-open the call notification uses; nothing dials here.
        if (name != null && open != null) child.addAction(R.drawable.ic_notif_call, "Call back", open)
        manager.notify(tag, MISSED_ID, child.build())
        manager.notify(summaryTag, MISSED_ID, builder().setContentTitle("Missed Chaty calls")
            .setGroupSummary(true).setSilent(true).build())
    }

    // 14 Dec 2026: the message group had children but no summary. Android requires one per group.
    private const val MESSAGE_GROUP = "chaty_messages"
    private const val MESSAGE_SUMMARY_TAG = "chaty_messages_summary"
    private const val MESSAGE_SUMMARY_ID = 7399
    private const val REMINDER_CHANNEL = "chaty_call_callback_reminders_v1"
    private const val REMINDER_ID = 7423
    internal fun postCallbackReminder(context: Context, style: ChatyNotificationStyle, tag: String) {
        if (!canPost(context)) return
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel(REMINDER_CHANNEL, "Call-back reminders", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET })
        }
        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL)
            .setSmallIcon(smallIcon(style, call = true)).setColor(style.accentArgb)
            .setContentTitle("Call-back reminder").setContentText("Open Chaty to review your declined calls.")
            .setContentIntent(openApp(context, REMINDER_ID)).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET).build()
        NotificationManagerCompat.from(context).notify(tag, REMINDER_ID, notification)
    }
    internal fun cancelCallbackReminder(context: Context, tag: String) {
        NotificationManagerCompat.from(context).cancel(tag, REMINDER_ID)
    }

    internal fun cancelMissedCall(context: Context, tag: String) {
        NotificationManagerCompat.from(context).cancel(tag, MISSED_ID)
    }

    internal fun cancelIncomingCall(context: Context, tag: String? = null) {
        NotificationManagerCompat.from(context).cancel(tag, ChatyNotificationPolicy.INCOMING_CALL_ID)
    }

    @androidx.annotation.RequiresApi(26)
    internal fun pipAction(context: Context, action: String, nonce: String, title: String, icon: Int): android.app.RemoteAction =
        android.app.RemoteAction(android.graphics.drawable.Icon.createWithResource(context, icon), title, title,
            broadcast(context, action, nonce))

    /** Mute/Unmute and Hang up on the quiet ongoing-call notification. Speaker/Earpiece toggles the route. */
    fun addOngoingCallActions(context: Context, builder: NotificationCompat.Builder, bridge: ChatyNotificationBridge?) {
        val mute = bridge?.registerCallAction(ChatyNotificationPolicy.ACTION_MUTE) ?: return
        val hang = bridge.registerCallAction(ChatyNotificationPolicy.ACTION_HANGUP) ?: return
        builder.addAction(
            if (mute.second.muted) R.drawable.ic_notif_mic_off else R.drawable.ic_notif_mic,
            if (mute.second.muted) "Unmute" else "Mute",
            broadcast(context, ChatyNotificationPolicy.ACTION_MUTE, mute.first),
        )
        val spk = bridge.registerCallAction(ChatyNotificationPolicy.ACTION_SPEAKER) ?: return
        builder.addAction(R.drawable.ic_notif_speaker, if (spk.second.onSpeaker) "Earpiece" else "Speaker", broadcast(context, ChatyNotificationPolicy.ACTION_SPEAKER, spk.first))
        builder.addAction(R.drawable.ic_notif_hangup, "Hang up", broadcast(context, ChatyNotificationPolicy.ACTION_HANGUP, hang.first))
        builder.setCategory(NotificationCompat.CATEGORY_CALL)
    }
}

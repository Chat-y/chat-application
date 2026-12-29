package com.example.chat.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.chat.R

/**
 * The ring of a group call (owner, 2026-12-29): the same incoming-call channel, sound and Answer/Decline layout as a
 * one-to-one call. Answer opens Chaty and joins; Decline quiets this phone (the call goes on for the others).
 */
object GroupCallRingNotifier {
    const val ACTION_JOIN = "com.example.chat.GROUP_CALL_JOIN"
    const val ACTION_DECLINE = "com.example.chat.GROUP_CALL_DECLINE"
    const val EXTRA_CALL_ID = "chaty.group_call.call_id"
    private const val TAG_PREFIX = "gc:"

    fun show(context: Context, callId: String, title: String, from: String, isVideo: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ChatyNotificationPoster.ensureChannels(context)
        val join = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            action = ACTION_JOIN
            putExtra(EXTRA_CALL_ID, callId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }?.let { PendingIntent.getActivity(context, ("join$callId").hashCode(), it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val open = ChatyNotificationPoster.openApp(context, ("open$callId").hashCode())
        val decline = PendingIntent.getBroadcast(context, ("decline$callId").hashCode(),
            Intent(context, GroupCallDeclineReceiver::class.java).setAction(ACTION_DECLINE).putExtra(EXTRA_CALL_ID, callId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val name = title.ifBlank { "Group call" }
        val text = buildString {
            append(if (isVideo) "Group video call" else "Group voice call")
            if (from.isNotBlank()) append(" · ").append(from)
        }
        val builder = NotificationCompat.Builder(context, ChatyNotificationPolicy.CH_INCOMING_CALL)
            .setSmallIcon(R.drawable.ic_notif_call)
            .setContentTitle(name)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setTimeoutAfter(com.example.chat.data.services.GroupCallPolicy.RING_MILLIS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open ?: join)
        val canFullScreen = Build.VERSION.SDK_INT < 34 ||
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()
        if (open != null && canFullScreen) builder.setFullScreenIntent(open, true)
        if (join != null) {
            val person = androidx.core.app.Person.Builder().setName(name).setImportant(true).build()
            builder.setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, join).setIsVideo(isVideo))
        }
        val built = builder.build()
        built.flags = built.flags or android.app.Notification.FLAG_INSISTENT
        try { NotificationManagerCompat.from(context).notify(TAG_PREFIX + callId, ChatyNotificationPolicy.INCOMING_CALL_ID, built) }
        catch (_: SecurityException) {}
    }

    fun cancel(context: Context, callId: String) {
        NotificationManagerCompat.from(context).cancel(TAG_PREFIX + callId, ChatyNotificationPolicy.INCOMING_CALL_ID)
    }
}

/** Decline on the group call ring: quiets this phone and tells the account's other phones to stop ringing. */
class GroupCallDeclineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != GroupCallRingNotifier.ACTION_DECLINE) return
        val callId = intent.getStringExtra(GroupCallRingNotifier.EXTRA_CALL_ID)?.takeIf { it.isNotBlank() } ?: return
        GroupCallRingNotifier.cancel(context, callId)
        val pending = goAsync()
        Thread({
            try {
                com.example.chat.ServiceLocator.ensurePushReady(context.applicationContext)
                kotlinx.coroutines.runBlocking { com.example.chat.ServiceLocator.groupCalls.decline(callId) }
            } catch (_: Exception) {
            } finally { pending.finish() }
        }, "chaty-group-decline").start()
    }
}

package com.example.chat.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.example.chat.MainActivity
import com.example.chat.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * System notifications for chat messages and calls, used when the app is in the background or
 * closed (FCM push) and when it is backgrounded but the WebSocket is still alive.
 *
 *  - Messages: one MessagingStyle notification per chat, tap opens the chat.
 *  - Incoming call: full-screen, ringing (insistent) call notification with Answer / Decline,
 *    shown over the lock screen. Cancelled when the call is answered, declined or ends.
 *  - Missed call: shown when an incoming call ends without being answered.
 */
object ChatyNotifications {
    const val CHANNEL_MESSAGES = "chaty_messages"
    const val CHANNEL_CALLS = "chaty_incoming_calls_v1"
    const val CHANNEL_MISSED = "chaty_missed_calls"

    const val ACTION_OPEN_CHAT = "com.example.chat.action.OPEN_CHAT"
    const val ACTION_INCOMING_CALL = "com.example.chat.action.INCOMING_CALL"
    const val ACTION_ANSWER_CALL = "com.example.chat.action.ANSWER_CALL"
    const val ACTION_DECLINE_CALL = "com.example.chat.action.DECLINE_CALL"
    const val ACTION_END_CALL = "com.example.chat.action.END_CALL"
    const val ACTION_SHOW_CALL = "com.example.chat.action.SHOW_CALL"

    const val EXTRA_ROOM_ID = "room_id"
    const val EXTRA_ROOM_NONCE = "room_nonce"
    const val EXTRA_CALL_ID = "call_id"
    const val EXTRA_CALLER_ID = "caller_id"
    const val EXTRA_CALLER_NAME = "caller_name"
    const val EXTRA_IS_VIDEO = "is_video"

    private const val CALL_NOTIFICATION_ID = 7410
    private const val MISSED_BASE_ID = 7500
    private const val MISSED_SUMMARY_ID = 7499
    private const val MISSED_GROUP = "chaty.missed_calls"
    private const val MISSED_TAG_PREFIX = "chaty.missed:"

    /** True while any app screen is visible (kept by ChatyApplication). */
    @Volatile var appInForeground: Boolean = false

    /** A room request belongs to the exact live session that posted its notification.
     * Unknown nonces (including process-death restores) only open the normal app shell. */
    class PendingRoomOpen(val roomId: String, val owner: com.example.chat.data.api.ApiAccountScope)
    private val roomActions = java.util.concurrent.ConcurrentHashMap<String, PendingRoomOpen>()
    private val _pendingRoomOpen = MutableStateFlow<PendingRoomOpen?>(null)
    val pendingRoomOpen: StateFlow<PendingRoomOpen?> = _pendingRoomOpen
    // Prior unscoped routing retained for review, not execution:
    // fun requestOpenRoom(roomId: String?) { if (!roomId.isNullOrBlank()) _pendingRoomId.value = roomId }
    // fun consumeOpenRoom() { _pendingRoomId.value = null }
    private val _pendingRoomId = MutableStateFlow<String?>(null)
    val pendingRoomId: StateFlow<String?> = _pendingRoomId
    fun requestOpenRoom(roomId: String?, nonce: String? = null, userId: String? = null, signature: String? = null) {
        // Owner, 2026-12-28: tapping a message notification opened Chaty but not the chat. The live notifications
        // carried no chat at all, and the older ones only worked while the exact session that posted them was still
        // in memory (a restart or a sign-in refresh lost them). A tap now carries the chat and the account it
        // belongs to, signed with a key that only this phone holds, so it opens the right chat whenever it is tapped.
        val current = ServiceLocator.apiBackend.authSnapshot()
        val request = nonce?.let { roomActions.remove(it) }?.takeIf { it.roomId == roomId && it.owner.userId == current.userId }
            ?: run {
                if (roomId.isNullOrBlank() || userId.isNullOrBlank() || signature.isNullOrBlank()) return
                if (!java.security.MessageDigest.isEqual(signature.toByteArray(), linkSignature(roomId, userId).toByteArray())) return
                if (current.userId != userId) return
                PendingRoomOpen(roomId, current)
            }
        _pendingRoomOpen.value = request
        _pendingRoomId.value = request.roomId
    }

    /** A tap on a push that the phone showed itself: opens [roomId] only within the account signed in now. */
    fun requestOpenTrayRoom(roomId: String) {
        if (roomId.isBlank() || roomId.length > 64 || !roomId.all { it.isLetterOrDigit() || it == '-' }) return
        val current = ServiceLocator.apiBackend.authSnapshot()
        if (current.userId.isNullOrBlank()) return
        _pendingRoomOpen.value = PendingRoomOpen(roomId, current)
        _pendingRoomId.value = roomId
    }

    /** Removes the content-free line the phone showed for [roomId] when Chaty could not start for its push. */
    fun cancelTrayLine(context: Context, roomId: String) {
        runCatching { androidx.core.app.NotificationManagerCompat.from(context).cancel("room_$roomId", 0) }
    }

    const val EXTRA_ROOM_USER = "room_user"
    const val EXTRA_ROOM_SIG = "room_sig"

    /** HMAC of the chat and account, with a random key kept in Chaty's private storage on this phone. */
    fun linkSignature(roomId: String, userId: String): String {
        val context = ServiceLocator.appContextOrNull() ?: return ""
        val prefs = context.getSharedPreferences("chaty_notification_links", Context.MODE_PRIVATE)
        val key = prefs.getString("k", null)?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
            ?: ByteArray(32).also { java.security.SecureRandom().nextBytes(it)
                prefs.edit().putString("k", android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP)).commit() }
        val mac = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256")) }
        return android.util.Base64.encodeToString(mac.doFinal("$userId|$roomId".toByteArray()), android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE)
    }

    /** The intent a tap on a message notification sends: opens [roomId] for [userId]. */
    fun openChatIntent(context: Context, roomId: String, userId: String): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CHAT
            putExtra(EXTRA_ROOM_ID, roomId)
            putExtra(EXTRA_ROOM_USER, userId)
            putExtra(EXTRA_ROOM_SIG, linkSignature(roomId, userId))
            data = android.net.Uri.Builder().scheme("chaty").authority("open-chat").appendPath(roomId).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    /**
     * Opens [roomId] for the account that is signed in now, the same way a tap on the message notification does.
     * Used by Chaty's own island messages. Returns false when nobody is signed in or Android refuses the start.
     */
    fun openRoom(context: Context, roomId: String): Boolean {
        val owner = ServiceLocator.apiBackend.authSnapshot()
        if (owner.userId.isNullOrBlank() || owner.token.isNullOrBlank() || roomId.isBlank()) return false
        val nonce = java.util.UUID.randomUUID().toString()
        if (roomActions.size >= 500) roomActions.clear()
        roomActions[nonce] = PendingRoomOpen(roomId, owner)
        val open = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CHAT
            putExtra(EXTRA_ROOM_NONCE, nonce)
            putExtra(EXTRA_ROOM_ID, roomId)
            data = android.net.Uri.Builder().scheme("chaty").authority("open-chat").appendPath(roomId).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return runCatching { context.startActivity(open); true }.getOrElse { roomActions.remove(nonce); false }
    }

    fun consumeOpenRoom(expected: PendingRoomOpen? = null) {
        if (expected != null && _pendingRoomOpen.value !== expected) return
        _pendingRoomOpen.value = null
        _pendingRoomId.value = null
    }

    /** Call the user acted on from the notification (consumed by MainActivity once the offer is in). */
    data class PendingCallAction(val callId: String, val answer: Boolean,
        val owner: com.example.chat.data.api.ApiAccountScope? = null)
    private val _pendingCallAction = MutableStateFlow<PendingCallAction?>(null)
    val pendingCallAction: StateFlow<PendingCallAction?> = _pendingCallAction
    fun requestCallAction(action: PendingCallAction) { _pendingCallAction.value = action }
    fun consumeCallAction() { _pendingCallAction.value = null }

    /**
     * Clear account-scoped notification state on sign-out. A pending room or
     * call action from one account must never be replayed after another user
     * signs in on the same device.
     */
    fun clearForSignOut(context: Context) {
        consumeOpenRoom()
        roomActions.clear()
        consumeCallAction()
        synchronized(linesByRoom) {
            linesByRoom.clear()
            shownMessageIds.clear()
        }
        synchronized(ringInfo) { ringInfo.clear() }
        incomingActions.clear()
        ringingCallId = null
        NotificationManagerCompat.from(context).cancelAll()
    }

    // ── channels ───────────────────────────────────────────────────────

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "New chat messages"
                enableVibration(true)
                setShowBadge(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CALLS, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Rings for incoming voice and video calls"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 800, 1000, 800)
                // Previous: lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MISSED, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Calls you did not answer"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
    }

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun flags() = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    // ── messages ───────────────────────────────────────────────────────

    private data class Line(val messageId: String, val sender: String, val text: String, val time: Long)
    private val linesByRoom = HashMap<String, MutableList<Line>>()
    private val shownMessageIds = LinkedHashSet<String>()

    fun showMessage(
        context: Context,
        roomId: String,
        messageId: String,
        senderName: String,
        text: String,
        roomTitle: String? = null,
        isGroup: Boolean = false,
    ) {
        val owner = ServiceLocator.apiBackend.authSnapshot()
        if (owner.userId.isNullOrBlank() || owner.token.isNullOrBlank()) return
        if (roomId.isBlank() || !canPost(context)) return
        ensureChannels(context)
        val lines = synchronized(linesByRoom) {
            if (messageId.isNotEmpty()) {
                if (!shownMessageIds.add(messageId)) return // already shown (push + socket)
                if (shownMessageIds.size > 500) shownMessageIds.remove(shownMessageIds.first())
            }
            val list = linesByRoom.getOrPut(roomId) { mutableListOf() }
            list.add(Line(messageId, senderName.ifBlank { "New message" }, text, System.currentTimeMillis()))
            while (list.size > 7) list.removeAt(0)
            list.toList()
        }
        // Mirror a privacy-safe event in the in-app activity feed. Do not copy
        // message text into this feed; message content stays in the chat itself.
        runCatching {
            ServiceLocator.notifications.triggerEventNotification(
                title = senderName.ifBlank { "New message" },
                body = if (isGroup) "New message in ${roomTitle ?: "group"}" else "You received a new message",
                roomId = roomId,
            )
        }
        val me = Person.Builder().setName("You").build()
        val style = NotificationCompat.MessagingStyle(me)
        if (isGroup) {
            style.setConversationTitle(roomTitle ?: "Group")
            style.setGroupConversation(true)
        }
        for (l in lines) style.addMessage(l.text, l.time, Person.Builder().setName(l.sender).build())

        if (ServiceLocator.apiBackend.authSnapshot() !== owner) return
        val nonce = java.util.UUID.randomUUID().toString()
        // Bounded ephemeral routing registry, never persisted or restored into another session.
        if (roomActions.size >= 500) roomActions.clear()
        roomActions[nonce] = PendingRoomOpen(roomId, owner)
        val open = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CHAT
            putExtra(EXTRA_ROOM_NONCE, nonce)
            putExtra(EXTRA_ROOM_ID, roomId)
            data = android.net.Uri.Builder().scheme("chaty").authority("open-chat").appendPath(roomId).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context))
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setNumber(lines.size)
            .setContentIntent(PendingIntent.getActivity(context, roomId.hashCode(), open, flags()))
            .build()
        try { NotificationManagerCompat.from(context).notify(roomId, roomId.hashCode(), notification) } catch (_: SecurityException) {}
    }

    // Inactive alerts contain no peer, room, message text or call action.
    const val ACTION_OPEN_ACCOUNTS = "com.example.chat.action.OPEN_ACCOUNTS"
    val pendingAccountAlert = MutableStateFlow<String?>(null)
    /** Only account-routed alerts are retired; never erase the other account's notifications. */
    fun cancelRemovedAccountAlerts(context: Context, accountHash: String) {
        require(accountHash.matches(Regex("[a-f0-9]{64}")))
        cancelInactiveAccountMessage(context, accountHash)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.activeNotifications?.forEach { notice ->
            if (notice.tag?.startsWith("account-call:$accountHash:") == true) {
                manager.cancel(notice.tag, notice.id)
            }
        }
        if (pendingAccountAlert.value == accountHash) pendingAccountAlert.value = null
        if (pendingAccountCall.value?.accountHash == accountHash) pendingAccountCall.value = null
    }
    fun cancelInactiveAccountMessage(context: Context, accountHash: String) {
        NotificationManagerCompat.from(context).cancel("inactive:$accountHash", 1)
    }
    data class AccountCallRoute(val accountHash: String, val callId: String)
    val pendingAccountCall = MutableStateFlow<AccountCallRoute?>(null)
    const val ACTION_OPEN_ACCOUNT_CALL = "com.example.chat.action.OPEN_ACCOUNT_CALL"
    fun cancelAccountIncomingCall(context: Context, accountHash: String, callId: String) {
        NotificationManagerCompat.from(context).cancel("account-call:$accountHash:$callId", 1)
    }
    fun showAccountIncomingCall(context: Context, accountHash: String, callId: String, expiresInMs: Long = 60_000): Boolean {
        if (expiresInMs <= 0 || !canPost(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        ChatyNotificationPoster.ensureChannels(context)
        val open = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_ACCOUNT_CALL
            putExtra("account_hash", accountHash); putExtra(EXTRA_CALL_ID, callId)
            // Security review 2026-12-28 (A13): signed like chat taps, so another app can't send this route.
            putExtra(EXTRA_ROOM_SIG, linkSignature("call:$callId", "account:$accountHash"))
            data = android.net.Uri.Builder().scheme("chaty").authority("account-call").appendPath(accountHash).appendPath(callId).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val notice = NotificationCompat.Builder(context, ChatyNotificationPolicy.CH_INCOMING_CALL)
            .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context)).setContentTitle("Incoming call")
            .setContentText("Open the app to answer in this account").setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true).setTimeoutAfter(expiresInMs.coerceAtMost(60_000)).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 31 * accountHash.hashCode() + callId.hashCode(), open, flags())).build()
        return try { NotificationManagerCompat.from(context).notify("account-call:$accountHash:$callId", 1, notice); true } catch (_: SecurityException) { false }
    }
    fun showInactiveAccountMessage(context: Context, accountHash: String, label: String): Boolean {
        if (!canPost(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        ChatyNotificationPoster.ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = context.getSystemService(NotificationManager::class.java)
                ?.getNotificationChannel(ChatyNotificationPolicy.CH_MESSAGES) ?: return false
            if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        val open = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_ACCOUNTS
            putExtra("account_hash", accountHash)
            data = android.net.Uri.Builder().scheme("chaty").authority("accounts").appendPath(accountHash).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val public = NotificationCompat.Builder(context, ChatyNotificationPolicy.CH_MESSAGES)
            .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context)).setContentTitle("New message")
            .setContentText("You received a new message").build()
        val notification = NotificationCompat.Builder(context, ChatyNotificationPolicy.CH_MESSAGES)
            .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context)).setContentTitle("New message")
            .setContentText("You received a new message").setSubText(label)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(context, accountHash.hashCode(), open, flags())).build()
        return try {
            NotificationManagerCompat.from(context).notify("inactive:$accountHash", 1, notification)
            true
        } catch (_: SecurityException) { false }
    }

    /** The chat was opened / read on this device: drop its notification. */
    fun cancelMessages(context: Context, roomId: String) {
        synchronized(linesByRoom) { linesByRoom.remove(roomId) }
        try { NotificationManagerCompat.from(context).cancel(roomId, roomId.hashCode()) } catch (_: Exception) {}
    }

    // ── calls ──────────────────────────────────────────────────────────

    @Volatile private var ringingCallId: String? = null
    private data class RingInfo(val callerId: String, val callerName: String, val isVideo: Boolean)
    private val ringInfo = HashMap<String, RingInfo>()
    private val incomingActions = ChatyActionRegistry<com.example.chat.data.api.ApiAccountScope>()
    private const val EXTRA_INCOMING_NONCE = "incoming_action_nonce"

    /** Fail closed after process death, sign-out, token/routing change, or a stale PendingIntent. */
    fun incomingActionOwner(intent: Intent): com.example.chat.data.api.ApiAccountScope? {
        val entry = incomingActions.resolve(intent.getStringExtra(EXTRA_INCOMING_NONCE)) ?: return null
        val current = ServiceLocator.apiBackend.authSnapshot()
        return entry.scope.takeIf { it === current && !it.token.isNullOrBlank() &&
            entry.action == intent.action && entry.callId == intent.getStringExtra(EXTRA_CALL_ID) }
    }

    val currentlyRingingCallId: String? get() = ringingCallId

    fun showIncomingCall(context: Context, callId: String, callerId: String, callerName: String, isVideo: Boolean) {
        if (callId.isBlank() || !canPost(context)) return
        if (ringingCallId == callId) return
        val owner = ServiceLocator.apiBackend.authSnapshot()
        if (owner.token.isNullOrBlank()) return
        ensureChannels(context)
        synchronized(ringInfo) { ringInfo[callId] = RingInfo(callerId, callerName, isVideo) }
        ringingCallId = callId
        runCatching {
            ServiceLocator.notifications.triggerEventNotification(
                title = "Incoming ${if (isVideo) "video" else "voice"} call",
                body = callerName.ifBlank { "Unknown caller" },
            )
        }

        fun activityIntent(action: String) = Intent(context, MainActivity::class.java).apply {
            this.action = action
            putExtra(EXTRA_INCOMING_NONCE, incomingActions.register(owner, action, callId = callId))
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_ID, callerId)
            putExtra(EXTRA_CALLER_NAME, callerName)
            putExtra(EXTRA_IS_VIDEO, isVideo)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        fun requestCode(action: String): Int = 31 * callId.hashCode() + action.hashCode()
        val fullScreenIntent = activityIntent(ACTION_INCOMING_CALL).apply {
            data = android.net.Uri.Builder().scheme("chaty").authority("incoming-call")
                .appendPath(callId).appendPath("full-screen").build()
        }
        val answerIntent = activityIntent(ACTION_ANSWER_CALL).apply {
            data = android.net.Uri.Builder().scheme("chaty").authority("incoming-call")
                .appendPath(callId).appendPath("answer").build()
        }
        val fullScreen = PendingIntent.getActivity(context, requestCode(ACTION_INCOMING_CALL), fullScreenIntent, flags())
        val answer = PendingIntent.getActivity(context, requestCode(ACTION_ANSWER_CALL), answerIntent, flags())
        val declineIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_INCOMING_NONCE, incomingActions.register(owner, ACTION_DECLINE_CALL, callId = callId))
            data = android.net.Uri.Builder().scheme("chaty").authority("incoming-call")
                .appendPath(callId).appendPath("decline").build()
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_ID, callerId)
        }
        val decline = PendingIntent.getBroadcast(
            context, requestCode(ACTION_DECLINE_CALL), declineIntent, flags(),
        )
        val caller = Person.Builder().setName(callerName.ifBlank { "Unknown" }).setImportant(true).build()
        val notification = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context))
            .setContentTitle(callerName.ifBlank { "Incoming call" })
            .setContentText(if (isVideo) "Incoming video call" else "Incoming voice call")
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(caller, decline, answer).setIsVideo(isVideo))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_CALLS)
                    .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context))
                    .setContentTitle("Incoming Chaty call")
                    .setContentText("Unlock to view caller")
                    .setCategory(NotificationCompat.CATEGORY_CALL)
                    .build(),
            )
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(45_000)
            .setContentIntent(fullScreen)
            .apply {
                // Android 14+ lets the user revoke USE_FULL_SCREEN_INTENT
                // (Settings > Apps > Special access). When denied, posting a
                // full-screen intent is ignored and the incoming call would
                // degrade to a silent shade entry; the fallback keeps the call
                // arriving as a ringing high-priority heads-up notification
                // (Play audit P-08).
                if (canUseFullScreenIntent(context)) setFullScreenIntent(fullScreen, true)
            }
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
            .build()
        notification.flags = notification.flags or Notification.FLAG_INSISTENT // keep ringing
        try { NotificationManagerCompat.from(context).notify(CALL_NOTIFICATION_ID, notification) } catch (_: SecurityException) {}
    }

    /** Below API 34 full-screen intent needs no runtime grant; on 34+ the user
     *  can revoke it, so check the live state on every incoming call. */
    private fun canUseFullScreenIntent(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .canUseFullScreenIntent()

    /** Stops the ringing notification (answered, declined, cancelled). */
    fun cancelIncomingCall(context: Context, callId: String? = null) {
        if (callId != null && ringingCallId != null && ringingCallId != callId) return
        ringingCallId = null
        try { NotificationManagerCompat.from(context).cancel(CALL_NOTIFICATION_ID) } catch (_: Exception) {}
    }

    /** The caller hung up / nobody answered: replace the ringing notification with "Missed call". */
    fun showMissedCall(context: Context, callId: String, callerName: String? = null, isVideo: Boolean? = null) {
        val info = synchronized(ringInfo) { ringInfo.remove(callId) }
        cancelIncomingCall(context, callId)
        if (!canPost(context)) return
        ensureChannels(context)
        val name = callerName?.takeIf { it.isNotBlank() } ?: info?.callerName ?: "Unknown"
        val video = isVideo ?: info?.isVideo ?: false
        runCatching {
            ServiceLocator.notifications.triggerEventNotification(
                title = "Missed ${if (video) "video" else "voice"} call",
                body = name,
            )
        }
        val open = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_MISSED)
            .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context))
            .setContentTitle("Missed ${if (video) "video" else "voice"} call")
            .setContentText(name)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_MISSED)
                    .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context))
                    .setContentTitle("Missed Chaty call")
                    .setContentText("Unlock to view caller")
                    .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
                    .build(),
            )
            .setGroup(MISSED_GROUP)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 4, open, flags()))
            .build()
        try {
// Previous: NotificationManagerCompat.from(context).notify(MISSED_BASE_ID + (callId.hashCode() and 0xFFF), notification)
            val manager = NotificationManagerCompat.from(context)
            // The full call ID is a tag: distinct calls must not collide in a 12-bit hash bucket.
            manager.notify(MISSED_TAG_PREFIX + callId, MISSED_BASE_ID, notification)
            val summary = NotificationCompat.Builder(context, CHANNEL_MISSED)
                .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.statusIcon(context))
                .setContentTitle("Missed Chaty calls")
                .setContentText("Open Chaty to review missed calls")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
                .setGroup(MISSED_GROUP)
                .setGroupSummary(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, 4, open, flags()))
                .build()
            manager.notify(MISSED_SUMMARY_ID, summary)
        } catch (_: SecurityException) {}
    }

    /** Used when the Calls log is actually opened. Message/incoming notifications are untouched. */
    fun clearMissedCallNotifications(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.activeNotifications.filter { it.tag?.startsWith(MISSED_TAG_PREFIX) == true }
                .forEach { manager.cancel(it.tag, it.id) }
            manager.cancel(MISSED_SUMMARY_ID)
        } catch (_: SecurityException) { /* Notification permission can change while the log opens. */ }
    }

    fun forgetCall(callId: String) {
        incomingActions.clearCall(callId)
        synchronized(ringInfo) { ringInfo.remove(callId) }
    }

    // ── in-app ringing (app open: the call screen shows, this plays the ringtone) ──

    private var ringtone: android.media.Ringtone? = null
    private var vibrator: android.os.Vibrator? = null

    @Synchronized
    fun startRinging(context: Context) {
        if (ringtone?.isPlaying == true) return
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            if (am.ringerMode == android.media.AudioManager.RINGER_MODE_NORMAL) {
                ringtone = RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                    play()
                }
            }
            if (am.ringerMode != android.media.AudioManager.RINGER_MODE_SILENT) {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                val pattern = longArrayOf(0, 1000, 800)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(android.os.VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION") v?.vibrate(pattern, 0)
                }
                vibrator = v
            }
        } catch (e: Exception) {
            android.util.Log.w("ChatyNotifications", "ringtone failed: $e")
        }
    }

    @Synchronized
    fun stopRinging() {
        try { ringtone?.stop() } catch (_: Exception) {}
        try { vibrator?.cancel() } catch (_: Exception) {}
        ringtone = null
        vibrator = null
    }
}


package com.example.chat.data.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * Android foreground-execution wrapper for an already-authorized WebRTC call.
 * Port of lib/data/services/call_foreground_service.dart.
 *
 * Started only after local media has been opened: outgoing calls reach
 * `ringing` after capture succeeds; incoming calls reach `connecting` after
 * the user accepts and capture succeeds. That ordering is required by
 * Android 14+ while-in-use camera/microphone rules. Removing the task does
 * not end an already authorized live call; explicit hangup/terminal state does.
 *
 * Manifest (integration owner):
 *   <service android:name=".data.services.CallForegroundService"
 *       android:foregroundServiceType="microphone|camera|mediaProjection" android:stopWithTask="false"/>
 */
// Current media flow additionally requests a provisional ready lease before opening local capture.
// The retained lifecycle-only ordering described above is superseded for the WebRTC media lane.
class CallForegroundService : Service() {

    // Dart ForegroundTaskOptions allowWakeLock/allowWifiLock = true: held only while the service
    // (i.e. an active call per CallForegroundPolicy) runs, released in onDestroy.
    private var wakeLock: android.os.PowerManager.WakeLock? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    @Volatile private var foregroundStarted = false
    @Volatile private var startedTypes = 0
    private val liveMediaLeases = java.util.Collections.synchronizedSet(
        mutableSetOf<CallMediaForegroundLease>())

// Previous implementation retained:     private var provisionalMediaToken: String? = null
    private val provisionalMediaPolicy = CallForegroundLeasePolicy()
    private val serviceHandler = android.os.Handler(android.os.Looper.getMainLooper())


    private fun acquireLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "chaty:call").apply {
                    setReferenceCounted(false); acquire()
                }
            }
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
                @Suppress("DEPRECATION")
                wifiLock = wm.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "chaty:call").apply {
                    setReferenceCounted(false); acquire()
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("CallForegroundService", "call lock acquire failed: $e")
        }
    }

    private fun releaseLocks() {
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        try { wifiLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        wakeLock = null
        wifiLock = null
    }

    override fun onCreate() { super.onCreate(); running = this }

    /** True while a call's media still holds this service. */
    internal fun holdsCallMedia(): Boolean = synchronized(liveMediaLeases) { liveMediaLeases.isNotEmpty() }

    /** Redraws the call notification in place (Mute/Speaker labels, timer) without starting the service again. */
    internal fun refreshNotification(title: String, text: String, callId: String): Boolean {
        if (!foregroundStarted) return false
        return runCatching {
            ensureChannel()
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(SERVICE_ID, buildNotification(title, text, callId))
        }.isSuccess
    }

    override fun onDestroy() {
        if (running === this) running = null
        foregroundStarted = false
        val lost = synchronized(liveMediaLeases) { liveMediaLeases.toList().also { liveMediaLeases.clear() } }
        // No native owner may rely on an FGS lease after its actual Service instance dies.
        for (lease in lost) try { lease.signalLoss() } catch (_: Exception) { /* Notify every owner. */ }
        releaseLocks()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Direct proof/test starts and lifecycle-owned starts both carry an
        // owner-qualified token. Keep the owner prefix so a stale test or
        // coordinator stop cannot stop a service owned by another caller.
        intent?.getStringExtra(EXTRA_OWNER)?.substringBefore(':')?.takeIf { it.isNotBlank() }?.let { owner ->
            synchronized(ownerLock) { activeOwnerToken = owner }
        }
        val mediaToken = intent?.getStringExtra(EXTRA_MEDIA_READY_TOKEN)
// Previous implementation retained:         val pendingMedia = mediaToken?.let { mediaReadyRequests[it] }
// Previous implementation retained:         if (mediaToken != null && pendingMedia == null) {
        val pendingRequest = mediaToken?.let { mediaReadyRequests[it] }
        val pendingMedia = pendingRequest?.ready
        if (mediaToken != null && (pendingMedia == null || pendingRequest?.stillExpected?.invoke() != true)) {
            // Timed out/cancelled before Android delivered the start. Do not disturb a live service.
            pendingMedia?.complete(null)
            if (!foregroundStarted) stopSelf(startId)
            return START_NOT_STICKY
        }
        // An ordinary lifecycle sync takes over provisional foreground ownership.
// Previous implementation retained:         provisionalMediaToken = mediaToken
        provisionalMediaPolicy.begin(mediaToken)
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Chaty call"
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: ""
        val isVideo = intent?.getBooleanExtra(EXTRA_IS_VIDEO, false) == true
        val isScreenProjection = intent?.getBooleanExtra(EXTRA_SCREEN_PROJECTION, false) == true
        val callId = intent?.getStringExtra(EXTRA_CALL_ID).orEmpty()
        // Channel/notification construction can fail too; always settle the waiting lease.
        // Prior order: acquireLocks(); ensureChannel(); val notification = buildNotification(...); try { ... }
        try {
            acquireLocks()
            ensureChannel()
            val notification = buildNotification(title, text, callId)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var types = if (isVideo) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                if (isScreenProjection) {
                    types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                }
                // Owner, 2026-12-25: calls showed "Android stopped the call in the background". Android 14 refuses a
                // repeated startForeground with microphone or camera while Chaty is in the background, and the call
                // updates its notification on every state change. When the service already runs with these types,
                // only the notification is updated now.
                val alreadyCovered = foregroundStarted && (startedTypes and types) == types
                if (alreadyCovered) {
                    (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(SERVICE_ID, notification)
                } else {
                    startForeground(SERVICE_ID, notification, types)
                    startedTypes = types
                }
            } else {
                startForeground(SERVICE_ID, notification)
            }
            foregroundStarted = true
// Previous implementation retained:             pendingMedia?.complete(CallMediaForegroundLease {
            if (pendingMedia != null) {
                lateinit var lease: CallMediaForegroundLease
                lease = CallMediaForegroundLease {
                serviceHandler.post {
                    liveMediaLeases.remove(lease)
// Previous implementation retained:                     if (provisionalMediaToken == mediaToken) {
// Previous implementation retained:                         provisionalMediaToken = null
                    if (mediaToken != null && provisionalMediaPolicy.releaseIfCurrent(mediaToken)) {
                        stopSelf(startId)
                    }
                }
// Previous implementation retained:             })
                }
                liveMediaLeases.add(lease)
                if (!pendingMedia.complete(lease)) lease.close()
            }
            if (isScreenProjection) projectionForegroundReady?.complete(true)
        } catch (error: Exception) {
            lastStartProblem = error.javaClass.simpleName + ": " + (error.message ?: "")
            pendingMedia?.complete(null)
            if (isScreenProjection) projectionForegroundReady?.complete(false)
            android.util.Log.e("CallForegroundService", "Unable to enter requested foreground-service mode", error)
            // Preserve an already-running voice/video call if only the optional
            // screen-projection upgrade was rejected by Android.
            if (!foregroundStarted) stopSelf(startId)
        }
        // Dart allowAutoRestart=false: never recreated by the system without a live call.
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Group calls (owner, 2026-12-29): a group call keeps running when Chaty is swiped away, like a one-to-one call.
        if (GroupCallMesh.holdsMedia) { super.onTaskRemoved(rootIntent); return }
        // Swiping away the UI must not remove foreground execution from a live call.
        // Never recreate a lost call: a missing/terminal in-memory session stops us.
        val session = runCatching { com.example.chat.ServiceLocator.callSignaling.currentSession }.getOrNull()
        if (!CallForegroundPolicy.shouldRunFor(session)) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // High importance so the call sits with other calls, on the lock screen and above ordinary
            // notifications, never in the silent group. It makes no sound itself: the call has its own.
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active calls",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description =
                    "Shows a Chaty voice or video call while it is going on, including on the lock screen."
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
            runCatching { manager.deleteNotificationChannel("chaty_active_call") } // the old low-importance channel
        }
    }

    private fun buildNotification(title: String, text: String, callId: String): Notification {
        val bridge = com.example.chat.notifications.ChatyNotificationBridgeHolder.bridge
        val style = bridge?.currentStyle() ?: com.example.chat.notifications.ChatyNotificationStyle()
        val builder = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setColor(com.example.chat.notifications.ChatyNotificationPoster.accent(style))
        // Dart notificationInitialRoute '/': tapping the notification brings the app to its launch screen.
        // Ongoing calls route to the opaque call-only task. Message/incoming-call
        // intents keep their existing MainActivity auth/lock/answer routes.
        val launch = com.example.chat.CallPipActivity.intentFor(this, openApp = true)
        if (launch != null) {
            builder.setContentIntent(
                android.app.PendingIntent.getActivity(
                    this, SERVICE_ID, launch,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        builder
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.smallIcon(this, style, call = true))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_CALL)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC)
            .setColorized(true)
        if (bridge != null) {
            com.example.chat.notifications.ChatyNotificationPoster.addOngoingCallActions(this, builder, bridge,
                callerName = runCatching { com.example.chat.ServiceLocator.callSignaling.currentSession?.remoteDisplayName }.getOrNull())
        } else if (callId.isNotBlank()) {
            val hangUp = Intent(this, com.example.chat.notifications.CallActionReceiver::class.java).apply {
                action = com.example.chat.notifications.ChatyNotifications.ACTION_END_CALL
                data = android.net.Uri.Builder().scheme("chaty-call").authority("hangup").appendPath(callId).build()
                putExtra(EXTRA_CALL_ID, callId)
            }
            val hangUpPendingIntent = android.app.PendingIntent.getBroadcast(
                this,
                callId.hashCode(),
                hangUp,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(com.example.chat.R.drawable.ic_notif_hangup, "Hang up", hangUpPendingIntent)
        }
        return builder.build()
    }

    /** Group calls (owner, 2026-12-29): the call notification of a group call, without one-to-one controls. */
    private fun refreshGroupNotification(title: String, text: String): Boolean {
        if (!foregroundStarted) return false
        return runCatching {
            ensureChannel()
            val style = com.example.chat.notifications.ChatyNotificationBridgeHolder.bridge?.currentStyle()
                ?: com.example.chat.notifications.ChatyNotificationStyle()
            val notification = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
                .setColor(style.accentArgb).setContentTitle(title).setContentText(text)
                .setSmallIcon(com.example.chat.notifications.ChatyNotificationPoster.smallIcon(style, call = true))
                .setContentIntent(com.example.chat.notifications.ChatyNotificationPoster.openApp(this, SERVICE_ID))
                .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
                .setCategory(androidx.core.app.NotificationCompat.CATEGORY_CALL)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC).build()
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(SERVICE_ID, notification)
        }.isSuccess
    }

    internal fun coversTypes(isVideo: Boolean, sharing: Boolean): Boolean {
        if (!foregroundStarted) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        var types = if (isVideo) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            else ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (sharing) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        return (startedTypes and types) == types
    }

    companion object {
        @Volatile private var running: CallForegroundService? = null

        // A new id: Android keeps an existing channel's importance, and the old one was created low.
        const val CHANNEL_ID = "chaty_active_call_v2"
        const val SERVICE_ID = 7401
        const val EXTRA_TITLE = "chaty.call.title"
        const val EXTRA_TEXT = "chaty.call.text"
        const val EXTRA_IS_VIDEO = "chaty.call.is_video"
        const val EXTRA_SCREEN_PROJECTION = "chaty.call.screen_projection"
        const val EXTRA_CALL_ID = "chaty.call.call_id"
        const val EXTRA_OWNER = "chaty.call.owner"
        private const val EXTRA_MEDIA_READY_TOKEN = "chaty.call.media_ready_token"
// Previous implementation retained:         private val mediaReadyRequests = java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<CallMediaForegroundLease?>>()
        private data class MediaReadyRequest(
            val ready: CompletableDeferred<CallMediaForegroundLease?>, val stillExpected: () -> Boolean,
        )
        private val mediaReadyRequests = java.util.concurrent.ConcurrentHashMap<String, MediaReadyRequest>()

        /** Why Android last refused the call service, for the call screen's message. Null when it did not. */
        @Volatile var lastStartProblem: String? = null

        /** Plain words for [lastStartProblem]. */
        fun lastStartProblemText(): String? {
            val p = lastStartProblem ?: return null
            return when {
                p == "timeout" -> "Your phone took too long to start the call. Try again."
                p.contains("ForegroundServiceStartNotAllowed") || p.contains("background", true) ->
                    "Android does not let a call start while Chaty is in the background. Open Chaty and call again."
                p.contains("SecurityException") && p.contains("CAMERA", true) -> "Chaty needs camera access for a video call."
                p.contains("SecurityException") -> "Chaty needs microphone access to call. Check app permissions."
                else -> null
            }
        }

        // Previous ordering retained: readiness was initially placed after local media construction.
        /** Called after the user's permission gate, before any local camera/microphone capture. */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
// Previous implementation retained:         suspend fun ensureCallMediaForeground(context: Context, isVideo: Boolean): CallMediaForegroundLease? {
        suspend fun ensureCallMediaForeground(
            context: Context, isVideo: Boolean, stillExpected: () -> Boolean,
        ): CallMediaForegroundLease? {
            val token = java.util.UUID.randomUUID().toString()
            val ready = CompletableDeferred<CallMediaForegroundLease?>()
// Previous implementation retained:             mediaReadyRequests[token] = ready
            if (!stillExpected()) return null
            val requestState = MediaReadyRequest(ready, stillExpected)
            mediaReadyRequests[token] = requestState
            var accepted = false
            try {
                val request = Intent(context, CallForegroundService::class.java).apply {
                    putExtra(EXTRA_MEDIA_READY_TOKEN, token)
                    putExtra(EXTRA_TITLE, if (isVideo) "Chaty video call" else "Chaty voice call")
                    putExtra(EXTRA_TEXT, "Preparing call audio")
                    putExtra(EXTRA_IS_VIDEO, isVideo)
                }
                lastStartProblem = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(request)
                else context.startService(request)
                // Previous wait: 5 s. A busy phone (a debug build especially) can take longer to start the service.
                val lease = withTimeout(12_000L) { ready.await() }
                accepted = lease != null
                return lease
            } catch (_: TimeoutCancellationException) {
                lastStartProblem = "timeout"
                return null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastStartProblem = error.javaClass.simpleName + ": " + (error.message ?: "")
                return null
            } finally {
// Previous implementation retained:                 mediaReadyRequests.remove(token, ready)
                mediaReadyRequests.remove(token, requestState)
                // A cancelled waiter must release a service that completed at the same instant.
                if (!accepted) ready.invokeOnCompletion {
                    if (!ready.isCancelled) runCatching { ready.getCompleted()?.close() }
                }
            }
        }


        private fun activeCallId(context: Context): String? =
            runCatching { com.example.chat.ServiceLocator.callSignaling.currentSession?.callId }.getOrNull()

        private val projectionReadyLock = Any()
        private val ownerLock = Any()
        @Volatile private var activeOwnerToken: String? = null
        @Volatile private var projectionForegroundReady: CompletableDeferred<Boolean>? = null

        /**
         * Wait until Android confirms the running call service has entered the
         * mediaProjection foreground-service type. The Activity obtains
         * consent first; this handshake prevents ScreenCapturerAndroid from
         * creating a MediaProjection too early.
         */
        suspend fun ensureScreenProjectionForeground(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
            val ready = synchronized(projectionReadyLock) {
                projectionForegroundReady?.takeIf { !it.isCompleted }
                    ?: CompletableDeferred<Boolean>().also { projectionForegroundReady = it }
            }
            val intent = Intent(context, CallForegroundService::class.java).apply {
                putExtra(EXTRA_TITLE, "Chaty screen sharing")
                putExtra(EXTRA_TEXT, "Sharing your screen in an active video call")
                putExtra(EXTRA_IS_VIDEO, true)
                putExtra(EXTRA_SCREEN_PROJECTION, true)
                putExtra(EXTRA_CALL_ID, activeCallId(context).orEmpty())
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                withTimeout(5_000L) { ready.await() }
            } catch (timeout: TimeoutCancellationException) {
                android.util.Log.e("CallForegroundService", "Timed out waiting for mediaProjection foreground mode", timeout)
                false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("CallForegroundService", "Screen-share foreground setup failed", error)
                false
            } finally {
                synchronized(projectionReadyLock) {
                    if (projectionForegroundReady === ready) projectionForegroundReady = null
                }
            }
        }

        /** Group calls: redraws the running call notification with the group's name. */
        fun showGroupCall(title: String, text: String): Boolean = running?.refreshGroupNotification(title, text) == true

        /** Sync entry point consumed by CallLifecycleCoordinator's
         *  foregroundSync seam. */
        fun sync(context: Context, session: ChatyCallSession?) {
            if (!CallForegroundPolicy.shouldRunFor(session)) {
                if (session?.state == CallSessionState.initiating || mediaReadyRequests.isNotEmpty()) {
                    return
                }
                // Owner, 2026-12-28: answered calls failed with "The call could not keep running". Root cause: while an
                // incoming call is being answered, its state stays "incoming" until the media is ready, and any state
                // update in that window (camera side, headset route) reached here and stopped this service, which
                // the call's media reads as Android taking the call away. A service that still holds the call's media
                // is now left running until the call itself ends.
                if (session != null && !session.state.isTerminal && running?.holdsCallMedia() == true) {
                    return
                }
                // Group calls (owner, 2026-12-29): one-to-one bookkeeping must not stop a running group call.
                if (GroupCallMesh.holdsMedia && running?.holdsCallMedia() == true) return
                stop(context)
                return
            }
            val active = session!!
            // Owner, 2026-12-25: Mute and Speaker on the call notification and the island seemed to do nothing. The
            // tap worked, but redrawing the notification started the service again, which Android refuses while
            // Chaty is in the background, so the buttons kept their old labels. A running service now redraws its
            // notification directly; the service is started only when its type changes (video, screen sharing).
            val live = running
            if (live != null && live.coversTypes(active.isVideo, active.isSharingScreen) && live.refreshNotification(
                    CallForegroundPolicy.notificationTitle(active), CallForegroundPolicy.notificationText(active), active.callId)) return
            val intent = Intent(context, CallForegroundService::class.java).apply {
                putExtra(EXTRA_TITLE, CallForegroundPolicy.notificationTitle(active))
                putExtra(EXTRA_TEXT, CallForegroundPolicy.notificationText(active))
                putExtra(EXTRA_IS_VIDEO, active.isVideo)
                putExtra(EXTRA_SCREEN_PROJECTION, active.isSharingScreen)
                putExtra(EXTRA_CALL_ID, active.callId)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // WebRTC remains the media source of truth; a foreground-service
                // failure must never present as a successful background-call
                // guarantee.
            }
        }

        /** Owner-aware entry point used by CallLifecycleCoordinator. */
        fun sync(context: Context, session: ChatyCallSession?, ownerToken: String) {
            synchronized(ownerLock) { activeOwnerToken = ownerToken }
            sync(context, session)
        }

        /** A stale coordinator may stop only the service instance it owns. */
        fun stop(context: Context, ownerToken: String, nextOwnerToken: String?) {
            synchronized(ownerLock) {
                if (!ownerStopMayProceed(activeOwnerToken, ownerToken)) return
                activeOwnerToken = nextOwnerToken
            }
            stop(context)
        }

        /** Pure owner-stop decision consulted by [stop]: a stop proceeds only
         *  when the caller's token matches the serving owner token (an
         *  untokened caller proceeds only when nothing is serving).
         *  JVM-testable seam; no behavior change. */
        fun ownerStopMayProceed(activeOwnerToken: String?, stopOwnerToken: String?): Boolean =
            activeOwnerToken == stopOwnerToken

        fun stop(context: Context) {
            synchronized(ownerLock) { activeOwnerToken = null }
            try {
                context.stopService(Intent(context, CallForegroundService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}

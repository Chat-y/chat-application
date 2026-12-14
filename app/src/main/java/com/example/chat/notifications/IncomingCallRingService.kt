package com.example.chat.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import com.example.chat.ServiceLocator
import com.example.chat.core.audio.CallRingtonePlayer
import com.example.chat.core.audio.ChatyRingtoneCatalog
import com.example.chat.data.services.CallRingPolicy
import com.example.chat.data.services.CallSessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Ring-scoped foreground service (13 Dec 2026).
 *
 * The app stays asleep. A high-priority FCM data message wakes it for an incoming call, and this
 * service exists only for the length of that ring: it holds the process up long enough to fetch the
 * queued offer, ring, and accept or decline, then stops and takes its notification with it.
 *
 * It is also the recovery path for a push that never arrived: every tick reconnects the call-signal
 * socket and drains the durable call inbox, so an offer the server queued in `call_signals` still
 * reaches this device. Nothing here is permanent - the service is bounded by the ring timeout and
 * exits as soon as the call leaves the ringing state.
 *
 * Android 14+ bounds this with the shortService type (three minutes, longer than the ring timeout);
 * older releases run it as an untyped foreground service. No always-on notification, no boot start.
 */
class IncomingCallRingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    @Volatile private var announcedCaller: String? = null
    @Volatile private var activeCallId: String? = null
    @Volatile private var sawRinging = false
    @Volatile private var announcedActions = false

    /**
     * 14 Dec 2026: the ring is played here, by the same engine the in-app ring uses.
     *
     * Before this the background ring was one notification chime. The call channel's sound played once
     * when the notification was posted and the phone was silent for the rest of the 45 second window:
     * no looping tone, no vibration pattern, and the call quiet-hours window was never consulted because
     * only the in-app engine knew about it. The call notification is now silent and this player owns the
     * ring, so a call sounds the same whether the app is open or closed.
     */
    private val ringer by lazy {
        CallRingtonePlayer(
            this,
            toneId = { ChatyRingtoneCatalog.DEFAULT_ID },
            quietHoursActive = {
                runCatching { ServiceLocator.callPresentationPrefs.value.quietHours.activeNow() }.getOrDefault(false)
            },
        )
    }

    /**
     * 14 Dec 2026: the ring ends when the call does, not only when this service's own timer expires.
     * Before this, a caller cancel or a decline left the phone ringing for the whole window because
     * only the poll loop could stop it. The listener is ignored until the call has actually been seen
     * ringing here, so a stray state change during a cold start cannot cancel the ring.
     */
    private val callStateListener: () -> Unit = {
        val id = activeCallId
        if (id != null && sawRinging) {
            val session = runCatching { ServiceLocator.callSignaling.currentSession }.getOrNull()
            val stillRinging = session != null && session.callId == id && session.state == CallSessionState.incoming
            if (!stillRinging) stopSelf()
        }
    }

    /**
     * 14 Dec 2026: now that the tone is owned here, the in-app ring and this one would both play the moment
     * the app comes to the front. The app's own ringer owns the call while it is visible, so the tone pauses
     * on ON_START and resumes on ON_STOP; the notification, the process and the answer path stay up
     * throughout, which is what the background ring needs if the user leaves again without answering.
     */
    private val foregroundObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
        when (event) {
            androidx.lifecycle.Lifecycle.Event.ON_START -> runCatching { ringer.stop() }
            androidx.lifecycle.Lifecycle.Event.ON_STOP -> runCatching { ringer.start() }
            else -> Unit
        }
    }

    private fun observeAppForeground() {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching { androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(foregroundObserver) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A null intent is a restart with nothing to serve: there is no call id to ring for.
        val startIntent = intent ?: run {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val callId = startIntent.getStringExtra(EXTRA_CALL_ID).orEmpty()
        if (callId.isBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        // A cold process reaches here before any UI: wire the locator and holders first.
        runCatching { ServiceLocator.ensurePushReady(applicationContext) }
        // With the app already in front the in-app ring owns the call; a second foreground service
        // here would put a duplicate call notification beside it.
        if (isForeground()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startForegroundWithRing(startIntent, callId)
        // Ring only once the call notification exists: a slow tone load must never delay the alert or the
        // full-screen intent, and a tone that cannot start must never make the call unanswerable.
        runCatching { ringer.start() }
        observeAppForeground()
        // 14 Dec 2026: a ring whose offer expires cannot be recovered when the server has no live-call
        // view, so put that fact in the same log a support read of a missed call would look at.
        runCatching { ServiceLocator.apiBackend.callResumeGap }.getOrNull()?.let {
            android.util.Log.w("ChatyCall", "Ring started with the live-call resume net unavailable: $it")
        }
        activeCallId = callId
        running = true
        runCatching { ServiceLocator.callSignaling.addStateListener(callStateListener) }
        if (loop?.isActive != true) loop = scope.launch { ringLoop(callId) }
        return START_NOT_STICKY
    }

    /** API 34+ calls this when the shortService budget runs out. Stop cleanly rather than be killed. */
    override fun onTimeout(startId: Int) {
        stopSelf(startId)
    }

    private fun startForegroundWithRing(intent: Intent, callId: String) {
        val callerName = intent.getStringExtra(EXTRA_CALLER_NAME).orEmpty().ifBlank { "Incoming call" }
        val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
        val declineNonce = intent.getStringExtra(EXTRA_DECLINE_NONCE)
        val acceptNonce = intent.getStringExtra(EXTRA_ACCEPT_NONCE)
        val notification = ChatyNotificationPoster.buildIncomingCall(
            context = this,
            style = ChatyNotificationStyle(),
            callerName = callerName,
            isVideo = isVideo,
            declineNonce = declineNonce,
            tag = null,
            quiet = false,
            acceptNonce = acceptNonce,
            // This service plays the ring itself; the notification must not chime on top of it.
            silentChannel = true,
        ) ?: minimalRingNotification(callerName)
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    /** Fallback when notifications are blocked: the service still needs a foreground notification. */
    private fun minimalRingNotification(callerName: String) = androidx.core.app.NotificationCompat
        .Builder(this, ChatyNotificationPolicy.CH_INCOMING_CALL)
        .setSmallIcon(com.example.chat.R.drawable.ic_notif_call)
        .setContentTitle(callerName)
        .setContentText("Incoming call")
        .setCategory(androidx.core.app.NotificationCompat.CATEGORY_CALL)
        .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
        .setOngoing(true)
        .setSilent(true)
        .build()

    private fun isForeground(): Boolean = runCatching {
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState
            .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    }.getOrDefault(false)

    private suspend fun ringLoop(callId: String) {
        val deadline = SystemClock.elapsedRealtime() + CallRingPolicy.TIMEOUT_MILLIS + RING_GRACE_MS
        while (scope.isActive && SystemClock.elapsedRealtime() < deadline) {
            val api = ServiceLocator.apiBackend
            val meta = runCatching { api.multiAccount.activeAccountMeta() }.getOrNull() ?: break
            if (meta.sessionExpired) break
            // Recovery for a missed push: socket first, then the durable inbox.
            runCatching { api.ensureRealtimeConnected() }
            runCatching { ServiceLocator.replayAccountCallInbox(meta.accountHash) }
            val session = runCatching { ServiceLocator.callSignaling.currentSession }.getOrNull()
            if (session != null && session.callId == callId && session.state != CallSessionState.incoming) break
            // The push payload carries no caller identity; once the offer is in hand, redraw the same
            // notification with the real name instead of leaving a generic "Incoming call" on screen.
            if (session != null && session.callId == callId && session.state == CallSessionState.incoming) {
                sawRinging = true
                val name = session.remoteDisplayName?.trim()?.takeIf { it.isNotEmpty() }
                // 14 Dec 2026: with the offer in hand the account scope exists, so ask the coordinator for
                // the two action nonces. Before this both buttons were built with null nonces and fell
                // back to the same "open the app" intent, so Decline could not decline.
                val nonces = runCatching {
                    ServiceLocator.notificationCoordinator.incomingCallActionNonces(
                        ServiceLocator.apiBackend.authSnapshot(), callId,
                    )
                }.getOrNull() ?: (null to null)
                val nameChanged = name != null && name != announcedCaller
                val actionsChanged = nonces.first != null && !announcedActions
                if (nameChanged || actionsChanged) {
                    if (name != null) announcedCaller = name
                    if (nonces.first != null) announcedActions = true
                    runCatching {
                        ChatyNotificationPoster.buildIncomingCall(
                            context = this,
                            style = ChatyNotificationStyle(),
                            callerName = name ?: announcedCaller ?: "Incoming call",
                            isVideo = session.isVideo,
                            declineNonce = nonces.first,
                            tag = null,
                            quiet = false,
                            acceptNonce = nonces.second,
                            silentChannel = true,
                        )?.let { notification ->
                            if (Build.VERSION.SDK_INT >= 34) {
                                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
                            } else {
                                startForeground(NOTIFICATION_ID, notification)
                            }
                        }
                    }
                }
            }
            delay(DRAIN_INTERVAL_MS)
        }
        stopSelf()
    }

    override fun onDestroy() {
        loop = null
        running = false
        // The ring belongs to this service: answer, decline, caller cancel, timeout and a stopped
        // service all end here, so the tone can never outlive the call it announced.
        runCatching { ringer.stop() }
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching { androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.removeObserver(foregroundObserver) }
        }
        runCatching { ServiceLocator.callSignaling.removeStateListener(callStateListener) }
        scope.cancel()
        // 14 Dec 2026: the call notification goes with the ring. It is posted untagged, so an untagged
        // cancel is the only one that matches.
        runCatching { ChatyNotificationPoster.cancelIncomingCall(this) }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = ChatyNotificationPolicy.INCOMING_CALL_ID
        private const val DRAIN_INTERVAL_MS = 5_000L
        private const val RING_GRACE_MS = 5_000L

        /** True while a ring is being held up by this service. The coordinator checks it so a second
         *  call notification is never posted beside this one. */
        @Volatile var running: Boolean = false
            private set

        const val EXTRA_CALL_ID = "call_id"
        const val EXTRA_CALLER_NAME = "caller_name"
        const val EXTRA_IS_VIDEO = "is_video"
        const val EXTRA_DECLINE_NONCE = "decline_nonce"
        const val EXTRA_ACCEPT_NONCE = "accept_nonce"

        fun start(context: Context, callId: String, callerName: String?, isVideo: Boolean, declineNonce: String? = null, acceptNonce: String? = null) {
            if (callId.isBlank()) return
            val intent = Intent(context, IncomingCallRingService::class.java).apply {
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_CALLER_NAME, callerName.orEmpty())
                putExtra(EXTRA_IS_VIDEO, isVideo)
                putExtra(EXTRA_DECLINE_NONCE, declineNonce)
                putExtra(EXTRA_ACCEPT_NONCE, acceptNonce)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, IncomingCallRingService::class.java)) }
        }
    }
}

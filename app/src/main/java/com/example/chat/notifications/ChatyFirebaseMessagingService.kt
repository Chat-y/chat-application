package com.example.chat.notifications

import com.example.chat.ServiceLocator
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Framework-created FCM entry point.
 *
 *  Two events only:
 *   - onNewToken: forward to the registrar (dual-backend registration,
 *     exactly the ported Dart lifecycle).
 *   - onMessageReceived: our nudges are data-only messages ({type: "sync"} or
 *     {type: "incoming_call"}), so this callback now runs in the background too.
 *     The payload is classified by [PushEnvelope] and handed to the push-agnostic
 *     wake handler. Nothing is ever rendered from push-provided content: the
 *     sender and the message text come from app data after the wake.
 *
 *  FCM phase two (13 Dec 2026): the previous build accepted a payload that also
 *  carried a `notification` block, which made Android display it itself and skip
 *  this callback entirely in the background. The server no longer sends one.
 */
class ChatyFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        ServiceLocator.ensurePushReady(applicationContext)
        val registrar = FcmRegistrarHolder.registrar
        if (registrar == null) {
            // 14 Dec 2026: the registrar is wired by ServiceLocator's init. If that had not landed yet
            // (or threw), the safe call below dropped the token with nothing to retry it, and this
            // device received no pushes until the app was next opened and refetched the token itself.
            // The recovery worker fetches the current token, registers every retained account, and
            // backs off, so the token is owed rather than lost.
            PushRegistrationRecoveryWorker.enqueue(applicationContext)
            return
        }
        try {
            registrar.onTokenReceived(token)
        } catch (_: Exception) {
            // Registration already swallows its own per-backend failures; anything that escapes still
            // leaves the token owed.
            PushRegistrationRecoveryWorker.enqueue(applicationContext)
        }
    }

    override fun onDeletedMessages() {
        ServiceLocator.ensurePushReady(applicationContext)
        ServiceLocator.recoverDeletedPushes(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val route = PushEnvelope.route(message.data)
        val urgent = message.priority == RemoteMessage.PRIORITY_HIGH
        // 14 Dec 2026: the moment this push arrived. Both the inline sync below and the durable
        // continuation carry it, so only one of them does the work.
        val receivedAt = System.currentTimeMillis()
        // 14 Dec 2026: one deadline for the WHOLE callback. The platform allows about 20 s before it
        // stops caring whether this returned, and the durable enqueue below blocks too, so a fixed
        // 12 s sync budget on top of it could run past the window and be killed mid-sync - the exact
        // outcome the continuation exists to prevent. The sync now takes what is left of the budget.
        val deadline = android.os.SystemClock.elapsedRealtime() + CALLBACK_BUDGET_MS
        fun remainingMs(): Long = (deadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(1L)

        // Persist continuation before any network work; OS may kill this process after the callback.
        when (route) {
            is PushEnvelope.Route.Sync ->
                AccountPushRecoveryWorker.enqueue(applicationContext, route.binding, null, urgent, receivedAt)
            is PushEnvelope.Route.IncomingCall ->
                AccountPushRecoveryWorker.enqueue(applicationContext, route.binding, route.callId, urgent, receivedAt)
            PushEnvelope.Route.Ignore -> return
        }

        ServiceLocator.ensurePushReady(applicationContext)
        val handler = PushWakeHolder.handler ?: return
        when (route) {
            is PushEnvelope.Route.Sync -> runBlocking {
                withTimeoutOrNull(minOf(SYNC_BUDGET_MS, remainingMs())) {
                    runCatching { withContext(kotlinx.coroutines.Dispatchers.IO) { ServiceLocator.apiBackend.initialize() } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    handler.onAccountSyncNudgeAndWait(route.binding, receivedAt)
                }
            }
            is PushEnvelope.Route.IncomingCall -> {
                // 13 Dec 2026: hold the process for the length of the ring before doing any network
                // work. onMessageReceived returns in a few seconds and the OS may then kill this
                // process; without a foreground service the ring, the answer and the decline all race
                // that kill. The service owns the incoming-call notification from here on.
                // 14 Dec 2026: Android 12+ only allows a foreground-service start from the background
                // for a high-priority message, and a normal-priority push is not delivered promptly
                // either. Refuse and say why, instead of failing silently.
                if (!urgent) {
                    android.util.Log.w(
                        "ChatyPush",
                        "incoming-call push was not high priority (priority=${message.priority}); " +
                            "not starting the ring service for call ${route.callId}",
                    )
                } else {
                    IncomingCallRingService.start(
                        applicationContext,
                        callId = route.callId,
                        callerName = null,
                        isVideo = route.isVideo,
                    )
                }
                runBlocking {
                    withTimeoutOrNull(minOf(SYNC_BUDGET_MS, remainingMs())) {
                        // Same cold-process ensure-init as the sync branch; without it
                        // an incoming-call push is dropped on an uninitialized backend.
                        runCatching { withContext(kotlinx.coroutines.Dispatchers.IO) { ServiceLocator.apiBackend.initialize() } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                        handler.onAccountIncomingCallNudgeAndWait(route.binding, route.callId)
                    }
                    val session = ServiceLocator.callSignaling.currentSession
                    val alreadyHandledInSession = session?.callId == route.callId
                    val inForeground = runCatching {
                        withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState
                                .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                        }
                    }.getOrDefault(false)
                    if (!alreadyHandledInSession && !inForeground) {
                        // The payload no longer carries a caller name or a message; take both from app data.
                        val caller = session?.remoteDisplayName?.trim()?.takeIf { it.isNotEmpty() } ?: FALLBACK_CALLER
                        val isVideo = session?.isVideo ?: route.isVideo
                        // 13 Dec 2026: the ring service owns the incoming-call notification (it started
                        // above and keeps it alive for the length of the ring). Posting here as well put a
                        // second, untracked call notification beside it, so this post is retired.
                        // ChatyNotificationPoster.postIncomingCall(
                        //     applicationContext,
                        //     ChatyNotificationStyle(),
                        //     callerName = caller,
                        //     isVideo = isVideo,
                        //     declineNonce = null,
                        //     tag = "c:fcm:${route.callId}"
                        // )
                        android.util.Log.i("ChatyPush", "incoming call ring owned by service; caller=${if (caller == FALLBACK_CALLER) "unknown" else "known"} video=$isVideo")
                    }
                }
            }
            PushEnvelope.Route.Ignore -> Unit
        }
    }

    private companion object {
        /** The most this callback may spend in total, comfortably inside the platform's ~20 s. */
        const val CALLBACK_BUDGET_MS = 18_000L
        /** The most the network wake may take out of that budget. */
        const val SYNC_BUDGET_MS = 12_000L
        const val FALLBACK_CALLER = "Chaty contact"
    }
}

// Replaced source retained for review (inactive; do not restore without its surrounding implementation).
// Prior source:     override fun onMessageReceived(message: RemoteMessage) {
// Prior source:         val handler = PushWakeHolder.handler ?: return
// Prior source:         when (message.data["type"]) {
// Prior source:             "sync" -> runBlocking {
// Prior source:                 withTimeoutOrNull(PUSH_WAKE_TIMEOUT_MS) {
// Prior source:                     // Cold process: restore the backend session before the handler
// Prior source:                     // reads apiBackend state, else the sync nudge is dropped. Off-main
// Prior source:                     // (Dispatchers.IO); @Synchronized no-op if the bootstrap landed.
// Prior source:                     runCatching { withContext(Dispatchers.IO) { ServiceLocator.apiBackend.initialize() } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
// Prior source:                     handler.onAccountSyncNudgeAndWait(binding)
// Prior source:                 }
// Prior source:             }
// Prior source: (phase two) the pre-13-Dec body read message.data["account_binding"] and
// Prior source: message.data["type"] inline, enqueued AccountPushRecoveryWorker only when a binding was
// Prior source: present, aborted on a missing binding, and took the incoming-call caller name from
// Prior source: message.data["caller_name"] ?: message.notification?.title. Both are replaced above:
// Prior source: the payload rules live in PushEnvelope (JVM-tested) and the caller name comes from the
// Prior source: call session.

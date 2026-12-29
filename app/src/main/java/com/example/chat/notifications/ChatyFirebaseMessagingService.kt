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
 *   - onMessageReceived: our nudges are content-free data messages
 *     ({type: "sync"}); hand them to the push-agnostic wake handler. Any
 *     message carrying a notification block or unexpected data is ignored -
 *     we never render push-provided content.
 */
class ChatyFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        ServiceLocator.ensurePushReady(applicationContext)
        FcmRegistrarHolder.registrar?.onTokenReceived(token)
    }

    override fun onDeletedMessages() {
        ServiceLocator.ensurePushReady(applicationContext)
        ServiceLocator.recoverDeletedPushes(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        // Owner, 2026-12-28: kept for the delivery check in Notifications settings: when this phone last got a push.
        // Owner, 2026-12-29 (push rate): also how long Google took to hand it over, and how many high-priority pushes
        // arrived lowered to normal (Google does that when an app's pushes often end without a notification).
        runCatching {
            val diag = getSharedPreferences("chaty_push_diag", MODE_PRIVATE)
            val now = System.currentTimeMillis()
            diag.edit().putLong("last_at", now)
                .putLong("last_latency_ms", if (message.sentTime > 0) now - message.sentTime else -1L)
                .putInt("received", diag.getInt("received", 0) + 1)
                .putInt("lowered", diag.getInt("lowered", 0) +
                    if (message.originalPriority == RemoteMessage.PRIORITY_HIGH && message.priority != RemoteMessage.PRIORITY_HIGH) 1 else 0)
                .apply()
        }
        val binding = message.data["account_binding"]?.takeIf { it.isNotBlank() }
        val type = message.data["type"]
        val callId = if (type == "incoming_call") message.data["call_id"]?.takeIf { it.isNotBlank() } else null

        // Persist continuation before any network work; OS may kill this process after the callback.
        if (binding != null && (type == "sync" || type == "incoming_call")) {
            AccountPushRecoveryWorker.enqueue(applicationContext, binding, callId,
                urgent = message.priority == RemoteMessage.PRIORITY_HIGH)
        }

        // Do not abort if message.notification is present: background data sync
        // and full-screen incoming call alerts must still be handled.
        if (binding == null) return
        // Group calls (owner, 2026-12-29): a data-only ring for a call in one of this account's groups. The call is
        // read back from the server, so a stale or foreign push rings nothing.
        if (type == "incoming_group_call") {
            val groupCallId = message.data["call_id"]?.takeIf { it.isNotBlank() } ?: return
            ServiceLocator.ensurePushReady(applicationContext)
            runBlocking {
                withTimeoutOrNull(PUSH_WAKE_TIMEOUT_MS) {
                    runCatching { withContext(kotlinx.coroutines.Dispatchers.IO) { ServiceLocator.apiBackend.initialize() } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    ServiceLocator.groupCalls.onPush(groupCallId)
                }
            }
            return
        }
        if (type != "sync" && type != "incoming_call") return

        ServiceLocator.ensurePushReady(applicationContext)
        val handler = PushWakeHolder.handler ?: return
        when (type) {
            "sync" -> runBlocking {
                withTimeoutOrNull(PUSH_WAKE_TIMEOUT_MS) {
                    runCatching { withContext(kotlinx.coroutines.Dispatchers.IO) { ServiceLocator.apiBackend.initialize() } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    // Owner, 2026-12-29: a push with an encrypted preview is shown first, with no network, the way
                    // WhatsApp does; the delivered tick and the sync follow. A preview that cannot be shown falls
                    // through to the sync, which draws the notification as before.
                    if (message.data["enc"] != null) {
                        runCatching { withContext(kotlinx.coroutines.Dispatchers.IO) { handler.onMessagePreview(message.data) } }
                            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    }
                    handler.onAccountSyncNudgeAndWait(binding, message.data["room_id"]?.takeIf { it.isNotBlank() })
                }
            }
            "incoming_call" -> callId?.let { _ ->
                runBlocking {
                    withTimeoutOrNull(PUSH_WAKE_TIMEOUT_MS) {
                        // Same cold-process ensure-init as the sync branch; without it
                        // an incoming-call push is dropped on an uninitialized backend.
                        runCatching { withContext(kotlinx.coroutines.Dispatchers.IO) { ServiceLocator.apiBackend.initialize() } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                        handler.onAccountIncomingCallNudgeAndWait(binding, callId)
                    }
                    val alreadyHandledInSession = ServiceLocator.callSignaling.currentSession?.callId == callId
                    val inForeground = runCatching {
                        withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState
                                .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                        }
                    }.getOrDefault(false)
                    // Owner, 2026-12-25: during a call, a call to another of your accounts must not ring over it.
                    val busyElsewhere = ServiceLocator.callSignaling.currentSession?.let { it.callId != callId && !it.state.isTerminal } == true
                    if (!alreadyHandledInSession && !inForeground && !busyElsewhere) {
                        val caller = message.data["caller_name"] ?: message.notification?.title ?: "Incoming Call"
                        val isVideo = message.data["is_video"] == "true"
                        ChatyNotificationPoster.postIncomingCall(
                            applicationContext,
                            ChatyNotificationStyle(),
                            callerName = caller,
                            isVideo = isVideo,
                            declineNonce = null,
                            tag = "c:fcm:$callId"
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val PUSH_WAKE_TIMEOUT_MS = 12_000L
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
// Prior source:                     runCatching { withContext(kotlinx.coroutines.Dispatchers.IO) { ServiceLocator.apiBackend.initialize() } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
// Prior source:                     handler.onAccountSyncNudgeAndWait(binding)
// Prior source:                 }
// Prior source:             }

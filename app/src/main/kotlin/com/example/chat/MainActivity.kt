package com.example.chat

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.chat.data.auth.SupabaseAuthClient
import com.example.chat.notifications.AccountPushRecoveryWorker
import com.example.chat.notifications.PushEnvelope
import com.example.chat.notifications.PushRegistrationNetworkMonitor
import com.example.chat.notifications.PushRegistrationRecoveryWorker
import com.example.chat.ui.AppRoot


private const val TAG = "ChatyMain"

/**
 * Native Kotlin entry point for the Chaty port.
 *
 * Parity target: the Flutter app's lib/main.dart on the api branch
 * (commit 3bee780d). AppRoot wraps itself in ChatyTheme driven by the ported
 * ThemeController; see docs/kotlin-parity.md for the tracking matrix.
 */
class MainActivity : FragmentActivity() {
    override fun onUserLeaveHint() {
        val presentation = ServiceLocator.callPresentationController
        if (presentation.isFullScreen && ServiceLocator.callSignaling.currentSession?.isActive == true) {
            CallPipActivity.launch(this)
        }
        super.onUserLeaveHint()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // BiometricPrompt host for the app-lock adapter (FragmentActivity extends ComponentActivity).
        com.example.chat.platform.LockPromptHost.attach(this)
        // registerForActivityResult must run before STARTED (launcher-icon pickers).
        ServiceLocator.appIconBridge.register(this)
        com.example.chat.ui.profile.ProfileCameraResultBridge.register(this)
        // Cold start from a launcher shortcut: hand the action to AppRoot, which only
        // consumes it after the normal auth/app-lock gate (see LauncherShortcutRouter).
        run {
            // Immutable ApiAccountScope identity: generation moves on every auth transition.
            val scope = ServiceLocator.apiBackend.authSnapshot()
            LauncherShortcutRouter.onShortcutAction(
                intent.getStringExtra(LauncherShortcutRouter.EXTRA_SHORTCUT_ACTION),
                scope.userId,
                scope.generation,
            )
        }
        setContent {
            AppRoot()
        }
        handleNotificationIntent(intent)
        handleDeepLink(intent)
        // 14 Dec 2026: a call launched from its notification, or from the full-screen intent, opens over the
        // lock screen the way the legacy ACTION_INCOMING_CALL route already did. Without this the call UI was
        // drawn behind the keyguard until the user unlocked by hand.
        maybeShowLiveCallOverLockScreen()
        // Registered once per process (FCM token audit, 14 Dec 2026): a push registration that is still
        // owed gets another attempt as soon as the device has a network again.
        PushRegistrationNetworkMonitor.start(applicationContext)
    }

    override fun onResume() {
        super.onResume()
        // A registration that ran out of retries while the app was closed gets a fresh window on resume
        // (14 Dec 2026). It only enqueues while a registration is actually still owed.
        PushRegistrationRecoveryWorker.enqueuePendingAsync(this)
    }

    // launchMode=singleTop: a shortcut tap or notification action while the task is running arrives here, not onCreate.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val scope = ServiceLocator.apiBackend.authSnapshot()
        LauncherShortcutRouter.onShortcutAction(
            intent.getStringExtra(LauncherShortcutRouter.EXTRA_SHORTCUT_ACTION),
            scope.userId,
            scope.generation,
        )
        handleNotificationIntent(intent)
        handleDeepLink(intent)
        maybeShowLiveCallOverLockScreen()
    }

    /** Taps on chat / call notifications (see notifications/ChatyNotifications). */
    private fun handleNotificationIntent(intent: android.content.Intent?) {
        val N = com.example.chat.notifications.ChatyNotifications
        when (intent?.action) {
            com.example.chat.notifications.ChatyNotificationPolicy.ACTION_ACCEPT -> {
                // Normal Activity startup keeps auth/app-lock/permission UI in control.
                val accepted = ServiceLocator.notificationCoordinator.requestNotificationAccept(
                    intent.getStringExtra(com.example.chat.notifications.ChatyNotificationPolicy.EXTRA_NONCE))
                // 14 Dec 2026: with the app lock on, the accept is refused on purpose - and the tap then did
                // nothing at all, so the phone kept ringing behind whatever screen the app opened on. Bring the
                // incoming-call UI up instead, so Answer is one tap away and the ring has a way out.
                if (!accepted && ServiceLocator.callSignaling.currentSession?.state ==
                    com.example.chat.data.services.CallSessionState.incoming
                ) {
                    showOverLockScreen()
                }
            }
            N.ACTION_OPEN_ACCOUNT_CALL -> {
                val hash = intent.getStringExtra("account_hash") ?: return
                val call = intent.getStringExtra(N.EXTRA_CALL_ID) ?: return
                // Hints only. AppRoot validates the encrypted pending offer before any switch/answer.
                N.pendingAccountCall.value = com.example.chat.notifications.ChatyNotifications.AccountCallRoute(hash, call)
            }
            N.ACTION_OPEN_ACCOUNTS -> {
                val hash = intent.getStringExtra("account_hash")
                if (ServiceLocator.apiBackend.multiAccount.accounts().any { it.accountHash == hash }) {
                    N.pendingAccountAlert.value = hash
                }
            }
            N.ACTION_OPEN_CHAT -> N.requestOpenRoom(intent.getStringExtra(N.EXTRA_ROOM_ID), intent.getStringExtra(N.EXTRA_ROOM_NONCE))
            N.ACTION_SHOW_CALL -> {
                // Ongoing-call notification tap: return to the full call UI. Only for a
                // live session, so an ended call is never resurrected on screen.
                if (ServiceLocator.callSignaling.hasActiveSession) {
                    ServiceLocator.callPresentationController.showFullScreen()
                }
            }
            N.ACTION_INCOMING_CALL, N.ACTION_ANSWER_CALL -> {
                val owner = N.incomingActionOwner(intent) ?: return
                showOverLockScreen()
                val callId = intent.getStringExtra(N.EXTRA_CALL_ID).orEmpty()
                if (callId.isEmpty()) return
                // The app is open now: the in-app incoming-call screen (and ringer) takes over.
                N.cancelIncomingCall(this, callId)
                ServiceLocator.apiBackend.onPushMessage(null) // make sure the socket is up for the offer
                if (intent.action == N.ACTION_ANSWER_CALL) {
                    N.requestCallAction(com.example.chat.notifications.ChatyNotifications.PendingCallAction(callId, answer = true, owner = owner))
                }
            }
            else -> {
                // FCM token audit (14 Dec 2026): a launch intent can carry the push payload's own data keys
                // (the system, or a notification built from the data map, starts the app this way) and those
                // never reached the routing above. Route them through the same PushEnvelope rules the
                // messaging service uses, so a push-woken start catches up instead of dropping the nudge.
                if (routePushDataExtras(intent)) return
                intent?.getStringExtra(N.EXTRA_ROOM_ID)?.let { N.requestOpenRoom(it, intent.getStringExtra(N.EXTRA_ROOM_NONCE)) }
            }
        }
    }

    /** Routes the FCM data keys carried on a launch intent (see PushEnvelope). Hints only: the recovery
     *  workers re-validate the binding against the owning account's own token before anything happens.
     *
     *  TRANSITIONAL (14 Dec 2026): this only fires while the server still attaches a `notification` block
     *  to a push, because that is what makes Android start the activity from the tray with these extras.
     *  A data-only push never reaches here. Delete this function and its call in handleNotificationIntent's
     *  else branch together with the server's notification block, not before. */
    private fun routePushDataExtras(intent: android.content.Intent?): Boolean {
        if (intent == null || !intent.hasExtra(PushEnvelope.KEY_BINDING)) return false
        val data = mutableMapOf<String, String>()
        listOf(PushEnvelope.KEY_TYPE, PushEnvelope.KEY_BINDING, PushEnvelope.KEY_CALL_ID, PushEnvelope.KEY_IS_VIDEO)
            .forEach { key -> intent.getStringExtra(key)?.let { data[key] = it } }
        return when (val route = PushEnvelope.route(data)) {
            is PushEnvelope.Route.Sync -> {
                enqueuePushRecovery(route.binding, null)
                true
            }
            is PushEnvelope.Route.IncomingCall -> {
                // Never resurrect a call screen from an unverified extra: the durable worker re-validates
                // the binding, and only a live session brings the call UI forward.
                enqueuePushRecovery(route.binding, route.callId)
                if (ServiceLocator.callSignaling.hasActiveSession) ServiceLocator.callPresentationController.showFullScreen()
                true
            }
            PushEnvelope.Route.Ignore -> false
        }
    }

    /** WorkManager's enqueue blocks, so the durable push continuation is queued off the main thread. */
    private fun enqueuePushRecovery(binding: String, callId: String?) {
        val app = applicationContext
        Thread(
            { runCatching { AccountPushRecoveryWorker.enqueue(app, binding, callId, urgent = false) } },
            "push-launch-route",
        ).start()
    }

    private var lockScreenListener: (() -> Unit)? = null

    /** Lets the incoming-call screen appear over the lock screen and wake the display. Undone as
     *  soon as the call is over, so chats are never shown over the lock screen. */
    /**
     * Handles chaty:// deep links from email magic-link / password-reset callbacks.
     * The state nonce issued by SupabaseAuthClient.registerPendingState() must be present
     * and unexpired, otherwise the deep link is ignored (open-redirect / callback-abuse guard).
     */
    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme?.lowercase() != "chaty") return
        if (data.host == "settings") {
            val scope = ServiceLocator.apiBackend.authSnapshot()
            LauncherShortcutRouter.receiveCallsSettingsLink(data.toString(), scope.userId, scope.generation)
            return
        }
        if (com.example.chat.ui.auth.v2.AuthV2LinkRouter.receive(data)) return
        when (val host = data.host?.lowercase()) {
            "login-callback", "reset-password" -> {
                val state = data.getQueryParameter("state")
                if (state.isNullOrEmpty() || !SupabaseAuthClient.consumePendingState(state)) {
                    Log.w(TAG, "Rejected $host deep link: missing or invalid state nonce")
                    return
                }
                SupabaseAuthClient.pendingDeepLinkData = data
            }
            else -> Unit
        }
    }

    private fun showOverLockScreen() {
        if (lockScreenListener == null) {
            val calls = ServiceLocator.callSignaling
            var sawSession = false
            val l: () -> Unit = {
                runOnUiThread {
                    if (calls.hasActiveSession) sawSession = true
                    else if (sawSession) clearOverLockScreen()
                }
            }
            lockScreenListener = l
            calls.addStateListener(l)
            // Safety net: if the offer never arrives, stop showing over the lock screen.
            window.decorView.postDelayed({ if (!calls.hasActiveSession) clearOverLockScreen() }, 60_000)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    /**
     * 14 Dec 2026: keeps a live incoming call in front of the keyguard.
     *
     * The ring-scoped notification's content intent is the ordinary launch intent, so a tap on a locked
     * device reached MainActivity without the showWhenLocked flag the legacy ACTION_INCOMING_CALL route
     * always set, and the call screen sat behind the lock screen. Only a ringing or live incoming call
     * sets the flag; showOverLockScreen's own listener clears it again when the call is gone.
     */
    private fun maybeShowLiveCallOverLockScreen() {
        val ringing = com.example.chat.notifications.IncomingCallRingService.running ||
            runCatching { ServiceLocator.callSignaling.currentSession?.state }.getOrNull() ==
            com.example.chat.data.services.CallSessionState.incoming
        if (ringing) showOverLockScreen()
    }

    override fun onDestroy() {
        lockScreenListener?.let { ServiceLocator.callSignaling.removeStateListener(it) }
        lockScreenListener = null
        com.example.chat.platform.LockPromptHost.detach(this)
        // Finishing the UI is not a hangup. The foreground service owns any live
        // authorized media session; only clean up detached idle/terminal state.
        val liveCall = runCatching { ServiceLocator.callSignaling.currentSession?.state?.isTerminal == false }.getOrDefault(false)
        if (isFinishing && !isChangingConfigurations && !liveCall) {
            try { ServiceLocator.callLifecycle.onAppDetached() } catch (e: Exception) { android.util.Log.w("MainActivity", "call detach cleanup failed: $e") }
        }
        super.onDestroy()
    }

    private fun clearOverLockScreen() {
        lockScreenListener?.let { ServiceLocator.callSignaling.removeStateListener(it) }
        lockScreenListener = null
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(false)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.clearFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }
    // Dart native_call_pip_service modeChanges: forward the system PiP state.
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        ServiceLocator.nativeCallPip.onPipModeChanged(isInPictureInPictureMode)
    }
}


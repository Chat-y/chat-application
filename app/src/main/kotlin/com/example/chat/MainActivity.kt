package com.example.chat

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.chat.data.auth.SupabaseAuthClient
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
            // The call screen itself shrinks into the floating window, in one movement, and opening the window
            // brings back the same screen. Before, a second call-only window was started after the app had
            // already left, which made the float jump from one corner to another and show a different screen.
            // Android 12 and later enter on their own (auto-enter is set below); older versions are asked here.
            if (ServiceLocator.callSignaling.currentSession?.isVideo != true) {
                presentation.minimizeToPipOrIsland()
            } else if (android.os.Build.VERSION.SDK_INT < 31 || !callAutoPipSet) {
                if (!enterCallPip()) CallPipActivity.launch(this)
            }
        }
        super.onUserLeaveHint()
    }

    private var callAutoPipSet = false
    private val callPipHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val callPipChanged: () -> Unit = { callPipHandler.post { if (!isDestroyed) { updateCallAutoPip(); syncIslandCall() } }; Unit }

    /** While Chaty is in the background, its own call shows in the island with Hang up, Mute and Speaker. */
    private fun syncIslandCall() {
        val session = ServiceLocator.callSignaling.currentSession
        val background = !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) ||
            (android.os.Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode)
        runCatching {
            if (session != null && !session.state.isTerminal && !session.isDemo && background &&
                session.state != com.example.chat.data.services.CallSessionState.incoming) {
                val intents = com.example.chat.notifications.ChatyNotificationPoster.islandCallIntents
                com.example.chat.island.engine.IslandController.setCall(session.remoteDisplayName, incoming = false,
                    answer = null, decline = intents?.first, key = "chaty",
                    connectedSince = session.connectedAt?.toEpochMilli(), mute = intents?.second, speaker = intents?.third)
            } else com.example.chat.island.engine.IslandController.clearCall("chaty")
        }
    }

    override fun onStart() { super.onStart(); applyRecentsPreview(); syncIslandCall(); com.example.chat.ui.kit.greetFestivalInIsland(this) }

    override fun onPause() { applyRecentsPreview(); super.onPause() }

    /** Security review 2026-12-28 (A10): with the app lock on, the recent-apps card shows no chat (Android 13+).
     *  Screenshots inside the app are unaffected; the separate "protect screen" switch still controls those. */
    private fun applyRecentsPreview() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        val lockOn = runCatching { ServiceLocator.preferencesController.security.isAppLockEnabled }.getOrDefault(false)
        runCatching { setRecentsScreenshotEnabled(!lockOn) }
    }
    override fun onStop() { super.onStop(); callPipHandler.post { if (!isDestroyed) syncIslandCall() } }

    private fun callPipEligible(): Boolean {
        val session = ServiceLocator.callSignaling.currentSession
        // Owner, 2026-12-25: after leaving a voice call, opening Chaty showed only the call. A voice call no longer
        // shrinks the whole app into the floating window; it folds into the in-app call bar (and the island
        // outside), so Chaty opens normally with a bar on top to return to the call, like WhatsApp. Video keeps
        // the floating window.
        return ServiceLocator.callPresentationController.isFullScreen && session?.isActive == true && session.isVideo &&
            ServiceLocator.callPresentationPrefs.value.pictureInPictureEnabled && ServiceLocator.nativeCallPip.isSupported(this)
    }

    private fun callPipParams(auto: Boolean): android.app.PictureInPictureParams? {
        if (android.os.Build.VERSION.SDK_INT < 26) return null
        val video = ServiceLocator.callSignaling.currentSession?.isVideo == true
        val builder = android.app.PictureInPictureParams.Builder()
            .setAspectRatio(android.util.Rational(if (video) 9 else 1, if (video) 16 else 1))
            .setActions(callPipActions())
        if (android.os.Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(auto).setSeamlessResizeEnabled(true)
        return builder.build()
    }

    private fun callPipActions(): List<android.app.RemoteAction> {
        if (android.os.Build.VERSION.SDK_INT < 26) return emptyList()
        val session = ServiceLocator.callSignaling.currentSession ?: return emptyList()
        return runCatching { ServiceLocator.notificationCoordinator.pipActions(ServiceLocator.apiBackend.authSnapshot(), session.callId) }
            .getOrDefault(emptyList())
    }

    private fun updateCallAutoPip() {
        if (android.os.Build.VERSION.SDK_INT < 31) return
        val eligible = callPipEligible()
        if (!eligible && !callAutoPipSet) return
        runCatching { callPipParams(eligible)?.let { setPictureInPictureParams(it) } }
        callAutoPipSet = eligible
        // A call that ended while floating must not leave the app's own screens in the small window.
        if (isInPictureInPictureMode && ServiceLocator.callSignaling.currentSession?.isActive != true) moveTaskToBack(true)
    }

    internal fun enterCallPip(): Boolean {
        if (!callPipEligible() || android.os.Build.VERSION.SDK_INT < 26) return false
        return runCatching { callPipParams(false)?.let { enterPictureInPictureMode(it) } ?: false }.getOrDefault(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The launcher theme only covers the first frame. The window behaves as before from here on.
        setTheme(R.style.Theme_Chaty)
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
            // One Liquid Glass token set and the person's accessibility settings for the whole app.
            com.example.chat.ui.kit.liquidglass.LiquidGlassProvider { AppRoot() }
        }
        ServiceLocator.callSignaling.addStateListener(callPipChanged)
        ServiceLocator.callPresentationController.addListener(callPipChanged)
        ServiceLocator.callPresentationPrefs.addListener(callPipChanged)
        handleNotificationIntent(intent)
        handleDeepLink(intent)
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
    }

    /** Taps on chat / call notifications (see notifications/ChatyNotifications). */
    private fun handleNotificationIntent(intent: android.content.Intent?) {
        val N = com.example.chat.notifications.ChatyNotifications
        when (intent?.action) {
            com.example.chat.notifications.ChatyNotificationPolicy.ACTION_ACCEPT -> {
                // Normal Activity startup keeps auth/app-lock/permission UI in control.
                ServiceLocator.notificationCoordinator.requestNotificationAccept(
                    intent.getStringExtra(com.example.chat.notifications.ChatyNotificationPolicy.EXTRA_NONCE))
            }
            N.ACTION_OPEN_ACCOUNT_CALL -> {
                val hash = intent.getStringExtra("account_hash") ?: return
                val call = intent.getStringExtra(N.EXTRA_CALL_ID) ?: return
                val sig = intent.getStringExtra(N.EXTRA_ROOM_SIG) ?: return
                val expected = N.linkSignature("call:$call", "account:$hash")
                if (expected.isEmpty() || !java.security.MessageDigest.isEqual(expected.toByteArray(), sig.toByteArray())) return
                // Hints only. AppRoot validates the encrypted pending offer before any switch/answer.
                N.pendingAccountCall.value = com.example.chat.notifications.ChatyNotifications.AccountCallRoute(hash, call)
            }
            N.ACTION_OPEN_ACCOUNTS -> {
                val hash = intent.getStringExtra("account_hash")
                if (ServiceLocator.apiBackend.multiAccount.accounts().any { it.accountHash == hash }) {
                    N.pendingAccountAlert.value = hash
                }
            }
            N.ACTION_OPEN_CHAT -> N.requestOpenRoom(intent.getStringExtra(N.EXTRA_ROOM_ID), intent.getStringExtra(N.EXTRA_ROOM_NONCE),
                intent.getStringExtra(N.EXTRA_ROOM_USER), intent.getStringExtra(N.EXTRA_ROOM_SIG))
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
            else -> intent?.getStringExtra(N.EXTRA_ROOM_ID)?.let { roomId ->
                // Owner, 2026-12-28: when Chaty could not start for a push, the phone shows the push itself, and a
                // tap opens Chaty with the push's own fields. That tap now opens the chat for the signed-in account
                // (a chat the account does not have simply does not open) and fetches what arrived.
                if (intent.getStringExtra("google.message_id") != null && intent.getStringExtra("type") == "sync") {
                    // Security review 2026-12-28 (A2): these fields carry no signature, so another app could send them.
                    // On Android 14+ the tap must come from Chaty's own or Google Play services' notification. Locked
                    // chats still ask for their unlock (A1), and only a chat of the signed-in account opens.
                    if (android.os.Build.VERSION.SDK_INT >= 34) {
                        val from = runCatching { launchedFromPackage }.getOrNull()
                        if (from != packageName && from != "com.google.android.gms") return
                    }
                    N.requestOpenTrayRoom(roomId)
                    runCatching { ServiceLocator.apiBackend.onPushMessage(null) }
                } else N.requestOpenRoom(roomId, intent.getStringExtra(N.EXTRA_ROOM_NONCE))
            }
        }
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

    override fun onDestroy() {
        ServiceLocator.callSignaling.removeStateListener(callPipChanged)
        ServiceLocator.callPresentationController.removeListener(callPipChanged)
        ServiceLocator.callPresentationPrefs.removeListener(callPipChanged)
        callPipHandler.removeCallbacksAndMessages(null)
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


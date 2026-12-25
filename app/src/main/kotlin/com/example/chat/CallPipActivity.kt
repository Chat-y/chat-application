package com.example.chat

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.services.AudioRouteType
import com.example.chat.data.services.CallVideoSurfaceProvider
import com.example.chat.ui.core.components.calls.CallOnlySurface
import kotlinx.coroutines.launch

/** A distinct opaque task. MainActivity and its entire navigation composition stay untouched.
 * This Activity neither creates media nor owns/duplicates the process call foreground service.
 */
class CallPipActivity : ComponentActivity() {
    private var owner: ApiAccountScope? = null
    private var callId: String? = null
    private var revision by mutableIntStateOf(0)
    private var compact by mutableStateOf(false)
    private var pipUnavailable by mutableStateOf<String?>(null)
    private var enterWhenReady = false
    private var surfaceReady = false
    private var preparingPip = false
    private var internalNavigation = false
    private var pipActionMuteState: Boolean? = null
    private var pipActionVideoState: Boolean? = null
    private var autoPipReady = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val changed: () -> Unit = { handler.post { revision++; if (!valid()) { disableAutoPip(); finishAndRemoveTask() } else { configureAutoPip(); refreshPipActions() } }; Unit }
    private val authChanged: (ApiAccountScope) -> Unit = { changed() }
    private val preferencesChanged: () -> Unit = { handler.post { if (!isDestroyed) { revision++; configureAutoPip() } }; Unit }


    private fun valid(): Boolean = com.example.chat.ui.calls.CallPipSessionPolicy.allows(
        owner, ServiceLocator.apiBackend.authSnapshot(), callId, ServiceLocator.callSignaling.currentSession) &&
        ServiceLocator.callSignaling.hasLocalMedia

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Intent identifiers route only. Only the current in-process authorized session supplies identity/media.
        val live = ServiceLocator.callSignaling.currentSession
        val captured = ServiceLocator.apiBackend.authSnapshot()
        val requestedId = savedInstanceState?.getString(STATE_CALL) ?: intent.getStringExtra(EXTRA_CALL)
        val requestedGeneration = savedInstanceState?.getLong(STATE_GENERATION) ?: intent.getLongExtra(EXTRA_GENERATION, -1L)
        if (!com.example.chat.ui.calls.CallPipSessionPolicy.allows(captured, captured, requestedId, live) ||
            !ServiceLocator.callSignaling.hasLocalMedia || captured.generation != requestedGeneration) {
            finishAndRemoveTask(); return
        }
        owner = captured; callId = live?.callId
        // Opened from the call notification: show the app's own call screen, the same one as before.
        if (intent.getBooleanExtra(EXTRA_OPEN_APP, false)) { returnToApp(); return }
        compact = ServiceLocator.nativeCallPip.isActive(this)
        enterWhenReady = !compact && intent.getBooleanExtra(EXTRA_ENTER, false)
        ServiceLocator.callSignaling.addStateListener(changed)
        ServiceLocator.apiBackend.addAuthScopeListener(authChanged)
// Previous implementation retained:         if (ServiceLocator.preferencesController.security.protectFromScreenshots)
// Previous implementation retained:             window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        ServiceLocator.preferencesController.addListener(preferencesChanged)
        ServiceLocator.callPresentationPrefs.addListener(preferencesChanged)

        setContent {
            @Suppress("UNUSED_EXPRESSION") revision
            // Same opt-in and reference-counted lease as the main app, live while PiP remains open.
            com.example.chat.ui.kit.ProtectSensitiveWindow(
                ServiceLocator.preferencesController.security.protectFromScreenshots,
            )
            val session = ServiceLocator.callSignaling.currentSession?.takeIf { valid() }
            com.example.chat.ui.calls.KeepCallKeyboardClosed(enabled = !compact && session != null)
            val scope = rememberCoroutineScope()
            fun action(block: suspend () -> Unit) {
                scope.launch {
                    if (!valid()) return@launch
                    try { block() } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch (_: Exception) {
                        android.widget.Toast.makeText(this@CallPipActivity, "Unable to change the call. Return to app to check permissions.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            BackHandler { requestPip() }
            com.example.chat.ui.theme.ChatyTheme(ServiceLocator.themeController.globalTheme) {
                com.example.chat.ui.icons.ProvideChatyIconTheme(ServiceLocator.preferencesController) {
                CallOnlySurface(session, ServiceLocator.callSignaling.callDurationSeconds,
                    if (session != null) ServiceLocator.callSignaling.activeMedia as? CallVideoSurfaceProvider else null,
                    compact, pipUnavailable, ::requestPip, ::openPipSettings, ::returnToApp,
                    onMute = { action { ServiceLocator.callSignaling.toggleMute() } },
                    onSpeaker = { action {
                        val current = ServiceLocator.callSignaling.currentSession ?: return@action
                        ServiceLocator.callSignaling.setAudioRoute(if (current.audioRoute == AudioRouteType.speaker) AudioRouteType.earpiece else AudioRouteType.speaker)
                    } }, onHangup = { action { ServiceLocator.callSignaling.endCall() } },
// Previous implementation retained:                     onReady = { surfaceReady = true; if (enterWhenReady) requestPip() })
                    // Previous: onReady = { surfaceReady = true; if (enterWhenReady) requestPip() },
                    onReady = { surfaceReady = true; configureAutoPip(); if (enterWhenReady) requestPip() },
                    microphoneCapture = ServiceLocator.callSignaling.activeMedia as? com.example.chat.data.services.CallMicrophoneCaptureProvider)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // An old task cannot adopt a different account or call through a later Intent.
        if (!valid() || intent.getStringExtra(EXTRA_CALL) != callId || intent.getLongExtra(EXTRA_GENERATION, -1L) != owner?.generation) {
            finishAndRemoveTask(); return
        }
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_ENTER, false)) requestPip()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_CALL, callId); owner?.let { outState.putLong(STATE_GENERATION, it.generation) }
        super.onSaveInstanceState(outState)
    }

    private fun requestPip() {
        enterWhenReady = false
        if (!valid()) { finishAndRemoveTask(); return }
        if (ServiceLocator.nativeCallPip.isActive(this)) return
        if (!surfaceReady) { enterWhenReady = true; return }
        if (!ServiceLocator.callPresentationPrefs.value.pictureInPictureEnabled) {
            pipUnavailable = "Picture-in-picture is disabled in Call settings. The call continues."
            return
        }
        if (preparingPip) return
        preparingPip = true
        compact = true
        // Remove expanded controls and wait for the call-only compact frame before OS capture.
        window.decorView.postOnAnimation {
            window.decorView.postOnAnimation {
                preparingPip = false
                if (isFinishing || isDestroyed || internalNavigation || !valid() ||
                    !ServiceLocator.callPresentationPrefs.value.pictureInPictureEnabled) {
                    compact = ServiceLocator.nativeCallPip.isActive(this)
                    return@postOnAnimation
                }
                val video = ServiceLocator.callSignaling.currentSession?.isVideo == true
                if (!ServiceLocator.nativeCallPip.enter(this, if (video) 9 else 1, if (video) 16 else 1, currentPipActions())) {
                    compact = false
                    pipUnavailable = "Floating call is unavailable. If picture-in-picture is blocked, allow it in Android settings. The call continues."
                    if (intent.getBooleanExtra(EXTRA_ENTER, false)) {
                        android.widget.Toast.makeText(this, "Call continues in the background. Open the call notification to allow picture-in-picture.", android.widget.Toast.LENGTH_LONG).show()
                        moveTaskToBack(true)
                    }
                } else {
                    pipUnavailable = null
                    pipActionMuteState = ServiceLocator.callSignaling.currentSession?.isMuted
                    pipActionVideoState = video
                }
            }
        }
    }

    /** API31 auto-entry applies only to this ready, call-only task, never the main navigation task. */
    private fun configureAutoPip() {
        if (Build.VERSION.SDK_INT < 31) return
        if (isFinishing || isDestroyed || !surfaceReady || !valid() || internalNavigation ||
            !ServiceLocator.callPresentationPrefs.value.pictureInPictureEnabled) { disableAutoPip(); return }
        val video = ServiceLocator.callSignaling.currentSession?.isVideo == true
        try {
            setPictureInPictureParams(android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(if (video) 9 else 1, if (video) 16 else 1))
                .setActions(currentPipActions()).setAutoEnterEnabled(true).build())
            autoPipReady = true
        } catch (_: Exception) { disableAutoPip() }
    }

    private fun disableAutoPip() {
        autoPipReady = false
        if (Build.VERSION.SDK_INT >= 31) runCatching {
            setPictureInPictureParams(android.app.PictureInPictureParams.Builder().setAutoEnterEnabled(false).build())
        }
    }

    private fun currentPipActions(): List<android.app.RemoteAction> {
        if (Build.VERSION.SDK_INT < 26 || !valid()) return emptyList()
        val expected = owner ?: return emptyList()
        val id = callId ?: return emptyList()
        return ServiceLocator.notificationCoordinator.pipActions(expected, id)
    }

    private fun refreshPipActions() {
        if (Build.VERSION.SDK_INT < 26 || !valid() || !ServiceLocator.nativeCallPip.isActive(this)) return
        val session = ServiceLocator.callSignaling.currentSession ?: return
        if (pipActionMuteState == session.isMuted && pipActionVideoState == session.isVideo) return
        val updated = if (Build.VERSION.SDK_INT >= 31) {
            configureAutoPip()
            autoPipReady
        } else ServiceLocator.nativeCallPip.updateActions(this, if (session.isVideo) 9 else 1,
                if (session.isVideo) 16 else 1, currentPipActions())
        if (updated) {
            pipActionMuteState = session.isMuted
            pipActionVideoState = session.isVideo
        }
    }

    private fun openPipSettings() {
        disableAutoPip()
        if (Build.VERSION.SDK_INT < 26) return
        try { internalNavigation = true; startActivity(Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", Uri.parse("package:$packageName"))) }
        catch (_: Exception) { pipUnavailable = "Picture-in-picture settings are unavailable on this device. The call continues." }
    }

    private fun returnToApp() {
        disableAutoPip()
        if (valid()) ServiceLocator.callPresentationController.showFullScreen()
        internalNavigation = true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        finishAndRemoveTask()
    }

    override fun onUserLeaveHint() { if (!internalNavigation && valid() && !autoPipReady) requestPip(); super.onUserLeaveHint() }
    override fun onResume() { super.onResume(); internalNavigation = false; configureAutoPip() }
    override fun onPictureInPictureModeChanged(active: Boolean, config: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(active, config)
        compact = active
        if (active) refreshPipActions() // Restore actions after Activity recreation while already in PiP.
        // Expanding the floating window opens the app's own call screen, so the call looks the same as before it
        // floated. A window that was swiped away is already stopped and is left alone.
        if (!active && !isFinishing && valid() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            returnToApp()
        }
        // Do not publish this separate task's PiP mode into MainActivity's navigation presentation.
    }
    override fun onDestroy() {
        disableAutoPip()
        ServiceLocator.callPresentationPrefs.removeListener(preferencesChanged)
        ServiceLocator.callSignaling.removeStateListener(changed)
        ServiceLocator.preferencesController.removeListener(preferencesChanged)
        ServiceLocator.apiBackend.removeAuthScopeListener(authChanged)
        handler.removeCallbacksAndMessages(null)
        // UI destruction is never hangup. Foreground service retains the accepted media session.
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_CALL = "chaty.pip.call"
        private const val EXTRA_GENERATION = "chaty.pip.generation"
        private const val EXTRA_ENTER = "chaty.pip.enter"
        private const val EXTRA_OPEN_APP = "chaty.pip.open_app"
        private const val STATE_CALL = "call"
        private const val STATE_GENERATION = "generation"
        fun intentFor(context: Context, enter: Boolean = false, openApp: Boolean = false): Intent? {
            val api = ServiceLocator.apiBackend
            val captured = api.authSnapshot()
            var target: Intent? = null
            api.withAuthScope(captured) {
                val session = ServiceLocator.callSignaling.currentSession?.takeIf {
                    com.example.chat.ui.calls.CallPipSessionPolicy.allows(captured, captured, it.callId, it) && ServiceLocator.callSignaling.hasLocalMedia
                }
                if (session != null) target = Intent(context, CallPipActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(EXTRA_CALL, session.callId).putExtra(EXTRA_GENERATION, captured.generation).putExtra(EXTRA_ENTER, enter)
                    .putExtra(EXTRA_OPEN_APP, openApp)
            }
            return target
        }
        fun launch(context: Context): Boolean {
            if (!ServiceLocator.callPresentationPrefs.value.pictureInPictureEnabled || !ServiceLocator.nativeCallPip.isSupported(context)) return false
            val intent = intentFor(context, enter = true) ?: return false
            return try { context.startActivity(intent); true } catch (_: Exception) { false }
        }
    }
}

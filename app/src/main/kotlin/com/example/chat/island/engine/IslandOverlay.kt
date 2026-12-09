package com.example.chat.island.engine

import android.app.KeyguardManager
import android.app.NotificationManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.Trigger
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class IslandOverlay(private val host: Context, private val windowType: Int) {
    private val windows = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var session: WindowSession? = null
    val shown: Boolean get() = session != null

    private inner class WindowSession {
        val lifetime = MainScope()
        val tree = WindowTree()
        val content = ComposeView(host)
        val signals = SystemSignals(host) { position() }
        // Omni parity (batch 19, 2026-12-09): screen-recording detection
        // (API 35+, reflective; see ScreenRecordingDetector).
        val screenRecording = ScreenRecordingDetector(host) { active ->
            if (active) {
                IslandController.flash(IslandMode.Device(IslandController.SCREEN_RECORDING_LABEL, false),
                    durationMs = 8 * 60 * 60 * 1000L, level = IslandLevel.Compact)
            } else {
                IslandController.endScreenRecording()
            }
        }
        val layout = WindowManager.LayoutParams().apply {
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            type = windowType
            format = PixelFormat.TRANSLUCENT
            // Batch 27 (2026-12-09): centre horizontally through the window manager
            // instead of an absolute x. Absolute x came from the measured content
            // width, so a stale or oversized measurement parked the capsule flush
            // left over the status-bar clock (Bandi's recording, 2026-12-09 14:38).
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            // Ordinary status must not block screenshots of the entire display.
            // Private modes still suppress content immediately and retain protection.
            flags = (if (IslandController.privacySuppressed.value) WindowManager.LayoutParams.FLAG_SECURE else 0) or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            if (Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        fun install() {
            tree.start()
            content.setViewTreeLifecycleOwner(tree)
            content.setViewTreeSavedStateRegistryOwner(tree)
            content.setViewTreeViewModelStoreOwner(tree)
            content.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            content.setContent { com.example.chat.island.ui.theme.IslandLocale { OverlayContent() } }
            content.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) IslandController.cancelReply()
                false
            }
            content.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                position()
                // Batch 27 (2026-12-09): the first layout callback can arrive before
                // the capsule has its settled size; re-position once it has.
                content.post { position() }
            }
            signals.start()
            // Omni parity (batch 19): screen-recording detection starts here.
            screenRecording.start()
            // Omni parity (batch 12, 2026-12-09): the overlay owns the Context,
            // so it installs the per-event sound player on the controller.
            val soundPlayer = IslandSoundPlayer(host)
            IslandController.soundSink = { event -> soundPlayer.play(event) }
            windows.addView(content, layout)
            lifetime.launch {
                combine(IslandSettings.offsetX, IslandSettings.offsetY, IslandSettings.thumbMode) { x, y, _ -> x to y }.collect { position() }
            }
            lifetime.launch {
                IslandController.privacySuppressed.collect { privateContent ->
                    val secure = WindowManager.LayoutParams.FLAG_SECURE
                    val nextFlags = if (privateContent) layout.flags or secure else layout.flags and secure.inv()
                    if (layout.flags != nextFlags) { layout.flags = nextFlags; update() }
                }
            }
            lifetime.launch { IslandSettings.triggers.collect { signals.refreshSubscriptions() } }
            lifetime.launch {
                IslandController.replying.collect { typing ->
                    val focus = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    val outside = WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                    val nextFlags = if (typing) (layout.flags and focus.inv()) or outside
                        else (layout.flags or focus) and outside.inv()
                    if (layout.flags != nextFlags) { layout.flags = nextFlags; update() }
                }
            }
        }

        fun position() {
            if (content.width == 0) return
            val pixels = host.resources.displayMetrics.density
            @Suppress("DEPRECATION")
            val screenWidth = if (Build.VERSION.SDK_INT >= 30) windows.currentWindowMetrics.bounds.width()
                else host.resources.displayMetrics.widthPixels
            // Batch 4 (2026-12-09): camera-cutout-aware anchoring for the overlay island
            // (audit gap: CutoutAnchorResolver existed only in the in-app stack). The
            // pure resolver is reused with dp inputs; the island vertically centres on
            // the punch-hole/notch and, on corner-cutout hardware, hugs the cutout side.
            // Without a cutout the legacy behaviour (user offsetY from the top) is kept.
            var left = (screenWidth - content.width) / 2 + (IslandSettings.offsetX.value * pixels).toInt()
            var top = (IslandSettings.offsetY.value * pixels).toInt()
            val insets = content.rootWindowInsets
            val cutout = if (Build.VERSION.SDK_INT >= 28) insets?.displayCutout else null
            if (cutout != null && cutout.boundingRects.isNotEmpty()) {
                val statusTopPx = if (Build.VERSION.SDK_INT >= 30)
                    insets?.getInsets(android.view.WindowInsets.Type.statusBars())?.top ?: 0
                    else cutout.safeInsetTop
                val rectsDp = cutout.boundingRects.map {
                    doubleArrayOf(it.left / pixels.toDouble(), it.top / pixels.toDouble(),
                        it.right / pixels.toDouble(), it.bottom / pixels.toDouble())
                }
                val anchor = com.example.chat.ui.island.CutoutAnchorResolver.resolve(
                    com.example.chat.ui.island.CutoutAnchorInput(
                        viewPaddingTop = statusTopPx / pixels.toDouble(),
                        paddingTop = statusTopPx / pixels.toDouble(),
                        screenWidth = screenWidth / pixels.toDouble(),
                        cutoutBounds = rectsDp,
                    ),
                )
                if (anchor.hasCutout) {
                    // Default offsetY (10dp) lands exactly on the resolver anchor; user
                    // tuning shifts from there, preserving the existing tuning range.
                    top = ((anchor.topOffset + IslandSettings.offsetY.value - 10f) * pixels).toInt()
                    if (anchor.alignment != com.example.chat.ui.island.CutoutAlignment.topCenter) {
                        val rect = cutout.boundingRects.first()
                        val centerX = (rect.left + rect.right) / 2
                        left = centerX - content.width / 2 + (IslandSettings.offsetX.value * pixels).toInt()
                    }
                }
            }
            // Omni parity (batch 14, 2026-12-09): thumb mode parks the island
            // near the bottom edge for one-handed reach (offsetY becomes the
            // bottom margin). Cutout anchoring is skipped in this mode.
            if (IslandSettings.thumbMode.value) {
                @Suppress("DEPRECATION")
                val screenHeight = if (Build.VERSION.SDK_INT >= 30) windows.currentWindowMetrics.bounds.height()
                    else host.resources.displayMetrics.heightPixels
                top = (screenHeight - content.height - (IslandSettings.offsetY.value * pixels).toInt()).coerceAtLeast(0)
            }
            // Batch 27 (2026-12-09): with CENTER_HORIZONTAL gravity x is an offset
            // from the centred position, so a width change re-centres by itself and
            // the island can no longer jump to the left edge over the status clock.
            val relativeX = left - (screenWidth - content.width) / 2
            if (layout.x == relativeX && layout.y == top) return
            layout.x = relativeX
            layout.y = top
            update()
        }

        private fun update() {
            if (content.isAttachedToWindow) try { windows.updateViewLayout(content, layout) } catch (_: Exception) {}
        }

        fun close() {
            lifetime.cancel()
            signals.close()
            screenRecording.stop()
            if (IslandController.soundSink != null) IslandController.soundSink = null
            try { if (content.isAttachedToWindow) windows.removeViewImmediate(content) } catch (_: Exception) {}
            content.disposeComposition()
            tree.close()
        }
    }

    fun show() {
        if (session != null) return
        val next = WindowSession()
        session = next
        try { next.install() } catch (_: Exception) {
            session = null
            next.close()
        }
    }

    fun hide() {
        val previous = session ?: return
        session = null
        previous.close()
    }
}

@Composable
private fun OverlayContent() {
    val privateScreen by IslandController.privacySuppressed.collectAsState()
    val enabled by IslandSettings.enabled.collectAsState()
    val mode by IslandController.mode.collectAsState()
    val idle by IslandSettings.idlePill.collectAsState()
    // Privacy removes the content immediately; it is never left in an exit animation.
    // Previous implementation retained:
    // if (privateScreen || !enabled || (mode == IslandMode.Idle && !idle)) return
    if (privateScreen || !enabled) return
    // Idle dismissal now fades the island out as its last live payload instead of
    // vanishing mid-frame (Bandi 2026-11-14: "the island glitching").
    val islandVisible = mode != IslandMode.Idle || idle
    val lastLive = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(mode) }
    androidx.compose.runtime.SideEffect { if (mode != IslandMode.Idle) lastLive.value = mode }
    // Reduce-motion is honored here as well: no fade, no scale, instant swap.
    val reduceMotionIsland = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val notificationFrame by IslandController.displayedNotificationFrame.collectAsState()
    val view = LocalView.current
    val acknowledged = androidx.compose.runtime.remember(view) { arrayOfNulls<IslandController.NotificationFrame>(1) }
    val pending = androidx.compose.runtime.remember(view) { arrayOfNulls<IslandController.NotificationFrame>(1) }
    val level by IslandController.level.collectAsState()
    val scale by IslandSettings.scale.collectAsState()
    val width by IslandSettings.widthScale.collectAsState()
    // Omni parity (batch 8, 2026-12-09): notification swell multiplies the
    // compact capsule width (NotificationSwell core, IslandController.swellFactor).
    val swell by IslandController.swellFactor.collectAsState()
    // Smooth the swell change (Omni "swells a bit"): a light spring, instant
    // under reduced motion.
    val swellAnim by androidx.compose.animation.core.animateFloatAsState(
        targetValue = swell,
        animationSpec = if (reduceMotionIsland) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 300f),
        label = "islandSwell",
    )
    // Omni parity (batch 15, 2026-12-09): eating animation - a quick gulp
    // (scale overshoot and settle) when the island eats a notification.
    val eatPulse by IslandController.eatPulse.collectAsState()
    val eatScale = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(eatPulse) {
        if (eatPulse <= 0L || reduceMotionIsland) return@LaunchedEffect
        eatScale.snapTo(1f)
        eatScale.animateTo(1.12f, androidx.compose.animation.core.tween(110))
        eatScale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 300f))
    }
    // Omni parity (batch 8, 2026-12-09): sleep timer fades media volume to zero
    // and restores the original volume afterwards (Omni: "volume returns to
    // normal"). The pause on expiry happens in IslandController's watch.
    val sleepEndsAt by IslandController.sleepEndsAt.collectAsState()
    androidx.compose.runtime.LaunchedEffect(sleepEndsAt) {
        if (sleepEndsAt <= 0L) return@LaunchedEffect
        val am = view.context.getSystemService(AudioManager::class.java) ?: return@LaunchedEffect
        val original = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        try {
            while (true) {
                val factor = IslandController.sleepVolumeFactor()
                am.setStreamVolume(AudioManager.STREAM_MUSIC, (original * factor).toInt(), 0)
                if (factor <= 0f) break
                kotlinx.coroutines.delay(500)
            }
        } finally {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, original, 0)
        }
    }
    val height by IslandSettings.heightScale.collectAsState()
    val corner by IslandSettings.corner.collectAsState()
    val speed by IslandSettings.animSpeed.collectAsState()
    val glow by IslandSettings.glow.collectAsState()
    val haptics by IslandSettings.haptics.collectAsState()
    val appAccent by IslandSettings.islandAppAccent.collectAsState()
    val seed by IslandSettings.accentSeed.collectAsState()
    val editor by IslandController.replying.collectAsState()
    val waiting by IslandController.queued.collectAsState()
    val music by IslandController.secondary.collectAsState()
    // Omni parity (batch 18, 2026-12-09): fan menu state.
    val fanOpen by IslandController.fanOpen.collectAsState()
    Box {
    androidx.compose.animation.AnimatedVisibility(
        visible = islandVisible,
        enter = if (reduceMotionIsland) androidx.compose.animation.EnterTransition.None
            else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(140)) +
            androidx.compose.animation.scaleIn(initialScale = .8f, animationSpec = androidx.compose.animation.core.tween(140)),
        exit = if (reduceMotionIsland) androidx.compose.animation.ExitTransition.None
            else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)) +
            androidx.compose.animation.scaleOut(targetScale = .8f, animationSpec = androidx.compose.animation.core.tween(160)),
    ) {
    DynamicIslandUi(modifier = Modifier.graphicsLayer {
        scaleX = eatScale.value
        scaleY = eatScale.value
    }.drawWithContent {
        drawContent()
        // Posting runs after this draw pass. Revalidate at callback time: a
        // privacy/settings/call transition may have replaced the payload.
        val frame = notificationFrame
        if (frame != null && frame != acknowledged[0] && frame != pending[0] && size.width > 0 && size.height > 0) {
            pending[0] = frame
            view.post {
                if (pending[0] == frame) pending[0] = null
                if (view.isAttachedToWindow && view.isShown && view.windowVisibility == android.view.View.VISIBLE &&
                    IslandController.displayedNotificationFrame.value == frame && !IslandController.privacySuppressed.value) {
                    acknowledged[0] = frame
                    IslandController.acknowledgeNotificationDrawn(frame)
                }
            }
        }
    // Previous implementation retained:
    // }, mode = mode, level = level, scale = scale, widthScale = width, heightScale = height,
    }, mode = if (islandVisible) mode else lastLive.value, level = level, scale = scale, widthScale = width * swellAnim, heightScale = height,
        cornerFactor = corner, animSpeed = speed, glow = glow, haptics = haptics,
        onClick = { IslandController.toggle() }, onLongPress = { IslandController.longPress() },
        // Omni parity (batch 16, 2026-12-09): tugging morphs the island open.
        onTug = { IslandController.large() },
        onDismiss = { IslandController.dismiss() }, onOpenNotification = { IslandController.openNotification() }, onPrev = { IslandController.prev() },
        onNext = { IslandController.next() }, onPlayPause = { IslandController.playPause() },
        onSeek = { IslandController.seekTo(it) }, onAnswer = { IslandController.answerCall() },
        onDecline = { IslandController.declineCall() },
        onCallMute = { IslandController.toggleCallMute() }, onCallSpeaker = { IslandController.toggleCallSpeaker() }, onMarkRead = { IslandController.markRead() },
        onReply = { IslandController.startReply() }, onSendReply = { IslandController.sendReply(it) },
        onCancelReply = { IslandController.cancelReply() }, replying = editor,
        secondary = music, queued = waiting, onOpenMedia = { IslandController.openMedia() },
        onSwipe = { IslandController.swipe(it) }, appAccent = if (appAccent) Color(seed) else null)
    }
    // Omni parity (batch 18, 2026-12-09): the fan menu hangs under the capsule.
    if (fanOpen) {
        IslandFanMenu(
            onExpand = { IslandController.closeFan(); IslandController.large() },
            onPlayPause = { IslandController.closeFan(); IslandController.playPause() },
            onNext = { IslandController.closeFan(); IslandController.next() },
            onDismiss = { IslandController.closeFan(); IslandController.dismiss() },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 52.dp),
        )
    }
    }
}

private class WindowTree : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val events = LifecycleRegistry(this)
    private val state = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = events
    override val savedStateRegistry get() = state.savedStateRegistry
    override val viewModelStore = ViewModelStore()
    fun start() {
        state.performAttach()
        state.performRestore(null)
        events.currentState = Lifecycle.State.RESUMED
    }
    fun close() {
        events.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

/** Captures only device-state signals. No accessibility content or screen pixels are read. */
private class SystemSignals(private val context: Context, private val configurationChanged: () -> Unit) {
    private var registered = false
    private var torchRegistered = false
    private var initialBattery = true
    private var lowBand = 100
    private var ringer = -1
    private var interruption = -1
    private val lamps = mutableMapOf<String, Boolean>()
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { receive(intent) }
    }
    private val torch = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            val before = lamps.put(cameraId, enabled)
            if (before != null && before != enabled) emit(Trigger.Toggles, IslandMode.Toggle(ToggleKind.Flashlight, enabled), 2000)
        }
    }

    private fun <T> service(type: Class<T>): T? = context.getSystemService(type)
    private fun privacy() {
        val awake = service(PowerManager::class.java)?.isInteractive == true
        val locked = service(KeyguardManager::class.java)?.isKeyguardLocked != false
        IslandController.setPrivacySuppressed(!awake || locked)
        refreshSubscriptions()
    }

    fun refreshSubscriptions() {
        val needed = registered && IslandSettings.enabled.value && IslandSettings.isOn(Trigger.Toggles) &&
            !IslandController.privacySuppressed.value
        if (needed == torchRegistered) return
        try {
            val manager = service(CameraManager::class.java) ?: return
            if (needed) manager.registerTorchCallback(torch, Handler(Looper.getMainLooper()))
            else manager.unregisterTorchCallback(torch)
            torchRegistered = needed
            lamps.clear()
        } catch (_: Exception) {}
    }
    private fun emit(trigger: Trigger, mode: IslandMode, duration: Long = 3500) {
        if (IslandSettings.enabled.value && !IslandController.privacySuppressed.value && IslandSettings.isOn(trigger)) {
            IslandController.flash(mode, durationMs = duration)
        }
    }

    fun start() {
        privacy()
        ringer = service(AudioManager::class.java)?.ringerMode ?: -1
        interruption = service(NotificationManager::class.java)?.currentInterruptionFilter ?: -1
        val filter = IntentFilter()
        arrayOf(Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_BATTERY_CHANGED,
            Intent.ACTION_HEADSET_PLUG, BluetoothDevice.ACTION_ACL_CONNECTED, AudioManager.RINGER_MODE_CHANGED_ACTION,
            NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED, Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF,
            Intent.ACTION_USER_PRESENT, Intent.ACTION_CONFIGURATION_CHANGED).forEach { filter.addAction(it) }
        // Bluetooth broadcasts come from a privileged system process, not necessarily the system UID.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        registered = true
        refreshSubscriptions()
    }

    fun close() {
        if (registered) {
            registered = false
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
        }
        if (torchRegistered) {
            torchRegistered = false
            try { service(CameraManager::class.java)?.unregisterTorchCallback(torch) } catch (_: Exception) {}
        }
    }

    private fun receive(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT -> privacy()
            Intent.ACTION_CONFIGURATION_CHANGED -> configurationChanged()
            Intent.ACTION_BATTERY_CHANGED -> battery(intent)
            Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED -> {
                val percentage = service(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                if (percentage >= 0) emit(Trigger.Charging, IslandMode.Charging(percentage, intent.action == Intent.ACTION_POWER_CONNECTED))
            }
            Intent.ACTION_HEADSET_PLUG -> if (intent.getIntExtra("state", 0) == 1 && !intent.getBooleanExtra("initial", false)) {
                // Batch 17 (2026-12-09): wired flag feeds the HeadphoneIcon
                // automatic rule (Omni: wired -> headband).
                emit(Trigger.Devices, IslandMode.Device(intent.getStringExtra("name") ?: "Wired headphones", true, wired = true), 3000)
            }
            BluetoothDevice.ACTION_ACL_CONNECTED -> if (IslandSettings.isOn(Trigger.Devices) && !IslandController.privacySuppressed.value) bluetooth(intent)
            AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                val value = service(AudioManager::class.java)?.ringerMode ?: return
                if (value == ringer) return
                ringer = value
                val kind = if (value == AudioManager.RINGER_MODE_VIBRATE) ToggleKind.Vibrate else ToggleKind.Silent
                emit(Trigger.Toggles, IslandMode.Toggle(kind, value != AudioManager.RINGER_MODE_NORMAL), 2500)
            }
            NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                val value = service(NotificationManager::class.java)?.currentInterruptionFilter ?: return
                if (value == interruption || value == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return
                interruption = value
                emit(Trigger.Toggles, IslandMode.Toggle(ToggleKind.Dnd, value != NotificationManager.INTERRUPTION_FILTER_ALL), 2500)
            }
        }
    }

    private fun battery(intent: Intent) {
        val capacity = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        if (capacity <= 0 || level < 0) return
        val percentage = level * 100 / capacity
        val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val band = if (charging || percentage > 20) 100 else if (percentage > 10) 20 else 10
        val changed = !initialBattery && band < lowBand
        initialBattery = false
        lowBand = band
        if (changed) emit(Trigger.Battery, IslandMode.LowBattery(percentage), 5000)
    }

    @Suppress("DEPRECATION", "MissingPermission")
    private fun bluetooth(intent: Intent) {
        val device = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            else intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
        val name = try { device?.name } catch (_: SecurityException) { null }
        val headphones = try { device?.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
            catch (_: SecurityException) { false }
        emit(Trigger.Devices, IslandMode.Device(name ?: "Bluetooth device", headphones))
    }
}

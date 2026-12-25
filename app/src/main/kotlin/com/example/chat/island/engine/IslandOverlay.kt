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
import android.graphics.Region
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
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
import com.example.chat.ui.icons.ProvideChatyIconTheme
import com.example.chat.ui.theme.ChatyTheme
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The window above other apps. It holds one ComposeView for as long as the island is on. The view is
 * never recreated and never measures the window: it reports the area it is about to need, and
 * [islandWindowSize] turns that into a window or a touch region before and after a movement.
 */
class IslandOverlay(private val host: Context, private val windowType: Int) {
    private val windows = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mode = islandWindowMode(windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, Build.VERSION.SDK_INT)
    private var session: WindowSession? = null
    val shown: Boolean get() = session != null

    private inner class WindowSession {
        val lifetime = MainScope()
        val tree = WindowTree()
        val content = ComposeView(host)
        val signals = SystemSignals(host) { refresh() }
        /** Panic shake: a hard shake hides the island for a minute. */
        private val shake = object : android.hardware.SensorEventListener {
            private var last = 0L
            private val sensors = host.getSystemService(android.hardware.SensorManager::class.java)
            fun start() { sensors?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, android.hardware.SensorManager.SENSOR_DELAY_UI) } }
            fun stop() { sensors?.unregisterListener(this) }
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val g = kotlin.math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) / android.hardware.SensorManager.GRAVITY_EARTH
                val now = android.os.SystemClock.elapsedRealtime()
                if (g > 2.7f && now - last > 1500L) {
                    last = now
                    content.animate().alpha(0f).setDuration(120).start()
                    content.postDelayed({ content.animate().alpha(1f).setDuration(240).start() }, 60_000L)
                }
            }
            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        private var bounds: IslandBounds? = null
        private var typing = false
        private var expanded = false
        val layout = WindowManager.LayoutParams().apply {
            width = 1
            height = 1
            type = windowType
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            flags = BASE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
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
            content.setContent {
                com.example.chat.island.ui.theme.IslandLocale { OverlayContent { bounds = it; refresh() } }
            }
            content.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) IslandController.close()
                false
            }
            signals.start()
            com.example.chat.ui.island.ChatyIslandFeed.start(host)
            windows.addView(content, layout)
            lifetime.launch { combine(IslandSettings.offsetX, IslandSettings.offsetY) { x, y -> x to y }.collect { refresh() } }
            lifetime.launch { IslandSettings.triggers.collect { signals.refreshSubscriptions() } }
            lifetime.launch { IslandSettings.hideInRecordings.collect { refresh() } }
            lifetime.launch { IslandSettings.panicShake.collect { on -> if (on) shake.start() else shake.stop() } }
            com.example.chat.ui.island.ChatyIslandTransfers.follow(lifetime) { com.example.chat.island.core.AppLanguage.wrap(host).getString(it) }
            lifetime.launch { IslandController.replying.collect { typing = it; refresh() } }
            lifetime.launch { IslandController.state.collect { expanded = it.phase == IslandPhase.Expanded; refresh() } }
        }

        /** Works out the window from what is known now, and touches it only when something differs. */
        fun refresh() {
            val density = host.resources.displayMetrics.density
            @Suppress("DEPRECATION")
            val screen = if (Build.VERSION.SDK_INT >= 30) windows.currentWindowMetrics.bounds.width()
                else host.resources.displayMetrics.widthPixels
            val margin = TOUCH_MARGIN_DP * density
            val area = bounds
            val size = islandWindowSize(mode, area, margin, screen, (ROOM_DP * density).toInt())
            var flags = BASE_FLAGS
            // Kept out of screenshots and screen recordings when chosen (owner's island spec, 2026-12-25).
            if (IslandSettings.hideInRecordings.value) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
            if (!size.touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if (!typing) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            // A touch anywhere else puts an open card away. Not while typing: the keyboard is "anywhere else".
            if (expanded && !typing) flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            val x = (IslandSettings.offsetX.value * density).toInt()
            val y = (IslandSettings.offsetY.value * density).toInt()
            if (layout.width != size.width || layout.height != size.height || layout.flags != flags || layout.x != x || layout.y != y) {
                layout.width = size.width
                layout.height = size.height
                layout.flags = flags
                layout.x = x
                layout.y = y
                if (content.isAttachedToWindow) try { windows.updateViewLayout(content, layout) } catch (_: Exception) {}
            }
            if (mode == IslandWindowMode.TouchRegion && Build.VERSION.SDK_INT >= 33 && area != null) {
                val centre = size.width / 2f
                content.rootSurfaceControl?.setTouchableRegion(Region(
                    (centre - area.left - margin).toInt(), 0, (centre + area.right + margin).toInt(), (area.height + margin).toInt()))
            }
        }

        fun close() {
            lifetime.cancel()
            signals.close()
            shake.stop()
            if (hosts == 0) com.example.chat.ui.island.ChatyIslandFeed.stop()
            try { if (content.isAttachedToWindow) windows.removeViewImmediate(content) } catch (_: Exception) {}
            content.disposeComposition()
            tree.close()
        }
    }

    fun show() {
        if (session != null) return
        val next = WindowSession()
        session = next
        try {
            next.install()
            hosts++
            hosting.value = true
        } catch (_: Exception) {
            session = null
            next.close()
        }
    }

    fun hide() {
        val previous = session ?: return
        session = null
        hosts--
        hosting.value = hosts > 0
        previous.close()
    }

    companion object {
        /** True while a window above other apps draws the island. Chaty's own screen then leaves it alone. */
        val hosting = MutableStateFlow(false)
        /** Two for a moment, while the accessibility window takes over from the ordinary one. */
        private var hosts = 0
        /** Makes a 36 dp pill a 48 dp target, and gives springs room to overshoot. */
        private const val TOUCH_MARGIN_DP = 12f
        private const val ROOM_DP = 460f
        private const val BASE_FLAGS = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
    }
}

@Composable
private fun OverlayContent(onBounds: (IslandBounds?) -> Unit) {
    val controller = com.example.chat.ServiceLocator.themeController
    var theme by remember { mutableStateOf(controller.globalTheme) }
    DisposableEffect(controller) {
        val listener: () -> Unit = { theme = controller.globalTheme }
        controller.addListener(listener)
        listener()
        onDispose { controller.removeListener(listener) }
    }
    val offset by IslandSettings.offsetY.collectAsState()
    val density = LocalDensity.current
    val view = LocalView.current
    ChatyTheme(theme) {
        ProvideChatyIconTheme(com.example.chat.ServiceLocator.preferencesController) {
            LiveIsland(cameraDepth = { cameraBottom(view) - with(density) { offset.dp.toPx() } }, onBounds = onBounds)
        }
    }
}

/** Lowest edge of the camera hole at the top of the screen, in pixels. Zero without one. */
private fun cameraBottom(view: android.view.View): Float =
    if (Build.VERSION.SDK_INT < 28) 0f
    else view.rootWindowInsets?.displayCutout?.boundingRectTop()?.bottom?.toFloat() ?: 0f

private fun android.view.DisplayCutout.boundingRectTop(): android.graphics.Rect? =
    if (Build.VERSION.SDK_INT >= 29) getBoundingRectTop().takeUnless { it.isEmpty }
    else if (Build.VERSION.SDK_INT >= 28) boundingRects.firstOrNull { it.top == 0 } else null

/** The one island, for whichever window hosts it. On a locked or dark screen it is not composed at all. */
@Composable
internal fun LiveIsland(modifier: Modifier = Modifier, cameraDepth: () -> Float, onBounds: ((IslandBounds?) -> Unit)? = null) {
    val state by IslandController.state.collectAsState()
    val replying by IslandController.replying.collectAsState()
    IslandSurface(
        state = state, look = rememberIslandLook(), handlers = LiveIslandHandlers,
        availableWidth = LocalConfiguration.current.screenWidthDp.dp, modifier = modifier, replying = replying,
        cameraDepth = if (state.phase == IslandPhase.Hidden) 0f else cameraDepth(), onBounds = onBounds,
    )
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
                emit(Trigger.Devices, IslandMode.Device(intent.getStringExtra("name") ?: "Wired headphones", true), 3000)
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

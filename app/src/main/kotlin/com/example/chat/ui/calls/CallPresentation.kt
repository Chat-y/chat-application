package com.example.chat.ui.calls

import com.example.chat.data.services.CallSignalingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Authoritative modes for rendering active call state in Chaty.
 *  Exact port of call_presentation_controller.dart CallPresentationMode. */
enum class CallPresentationMode {
    /** No call presentation active or call is ended. */
    none,

    /** Full-screen OngoingCallScreen is active; in-app floating PiP and Call Island are strictly hidden. */
    fullScreen,

    /** Compact iOS-Dynamic-Island-inspired call indicator at top-center. */
    inAppIsland,

    /** In-app floating draggable video PiP window. */
    inAppVideoPip,

    /** Android OS native Picture-in-Picture window owns the presentation. */
    systemPip,

    /** Minimized to Android OS foreground service call notification. */
    backgroundNotification,
}

/** Chaty-designed call screen layouts for incoming and ongoing calls.
 *  Exact port of call_screen_template.dart. [wireName] is the Dart enum
 *  .name persisted in preferences. */
enum class CallScreenTemplate(val wireName: String, val displayName: String, val description: String) {
    chatyClassic("chatyClassic", "Chaty Classic", "Centered avatar with floating action buttons"),
    sheet("sheet", "Sheet", "Rounded bottom sheet carrying the call actions"),
    card("card", "Card", "A single elevated card with all call controls"),
    edge("edge", "Edge", "Minimal chrome, controls pinned to the screen edges");

    companion object {
        val all: List<CallScreenTemplate> = entries

        fun fromName(name: String?): CallScreenTemplate =
            entries.firstOrNull { it.wireName == name } ?: chatyClassic
    }
}

/** Applied only when a new media session starts. Existing active calls are not reconfigured. */
data class CallCapturePreferences(
    val videoQuality: CallVideoQuality = CallVideoQuality.AUTO,
    val frontCamera: Boolean = true,
    val mirrorFrontPreview: Boolean = true,
    val noiseSuppression: Boolean = true,
    val echoCancellation: Boolean = true,
)
enum class CallVideoQuality(val label: String, private val maxWidth: Int, private val maxHeight: Int) {
    AUTO("Auto", 1280, 720), SD_480("480p maximum", 854, 480), HD_720("720p maximum", 1280, 720);
    /** Preserve aspect ratio and even capture dimensions. Never upscale a network-selected profile. */
    fun limit(width: Int, height: Int): Pair<Int, Int> {
        val safeWidth = width.coerceAtLeast(2)
        val safeHeight = height.coerceAtLeast(2)
        val scale = minOf(1.0, maxWidth.toDouble() / safeWidth, maxHeight.toDouble() / safeHeight)
        return ((safeWidth * scale).toInt() / 2 * 2).coerceAtLeast(2) to
            ((safeHeight * scale).toInt() / 2 * 2).coerceAtLeast(2)
    }
    companion object {
        const val STORAGE_KEY = "chaty.calls.capture.video_quality.v1"
        fun parse(value: String?): CallVideoQuality = entries.firstOrNull { it.name == value } ?: AUTO
    }
}

enum class CallCaptureOption(val storageKey: String) {
    FRONT_CAMERA("chaty.calls.capture.front_camera.v1"),
    MIRROR_PREVIEW("chaty.calls.capture.mirror_front_preview.v1"),
    NOISE_SUPPRESSION("chaty.calls.capture.noise_suppression.v1"),
    ECHO_CANCELLATION("chaty.calls.capture.echo_cancellation.v1");
    fun selected(value: CallCapturePreferences): Boolean = when (this) {
        FRONT_CAMERA -> value.frontCamera
        MIRROR_PREVIEW -> value.mirrorFrontPreview
        NOISE_SUPPRESSION -> value.noiseSuppression
        ECHO_CANCELLATION -> value.echoCancellation
    }
    fun update(value: CallCapturePreferences, enabled: Boolean): CallCapturePreferences = when (this) {
        FRONT_CAMERA -> value.copy(frontCamera = enabled)
        MIRROR_PREVIEW -> value.copy(mirrorFrontPreview = enabled)
        NOISE_SUPPRESSION -> value.copy(noiseSuppression = enabled)
        ECHO_CANCELLATION -> value.copy(echoCancellation = enabled)
    }
}

/** Device-local new-call alert schedule. Equal endpoints are rejected, never interpreted as all day. */
data class CallQuietHours(val enabled: Boolean = false, val startMinute: Int = 22 * 60, val endMinute: Int = 7 * 60) {
    fun contains(localMinute: Int): Boolean = enabled && localMinute in 0..1439 &&
        startMinute in 0..1439 && endMinute in 0..1439 && startMinute != endMinute &&
        if (startMinute < endMinute) localMinute >= startMinute && localMinute < endMinute
        else localMinute >= startMinute || localMinute < endMinute
    fun encode(): String = "$enabled,$startMinute,$endMinute"
    fun activeNow(): Boolean {
        val time = java.time.LocalTime.now()
        return contains(time.hour * 60 + time.minute)
    }
    companion object {
        const val STORAGE_KEY = "chaty.calls.quiet_hours.v1"
        fun parse(raw: String?): CallQuietHours {
            val fields = raw?.split(',') ?: return CallQuietHours()
            if (fields.size != 3 || fields[0] !in listOf("true", "false")) return CallQuietHours()
            val start = fields[1].toIntOrNull() ?: return CallQuietHours()
            val end = fields[2].toIntOrNull() ?: return CallQuietHours()
            if (start !in 0..1439 || end !in 0..1439 || start == end) return CallQuietHours()
            return CallQuietHours(fields[0] == "true", start, end)
        }
    }
}

/** Device-local call presentation preferences. Exact port of
 *  call_presentation_preferences.dart CallPresentationPreferences. */
data class CallPresentationPreferences(
    val hideCallHistoryOnLockScreen: Boolean = false,
    val quietHours: CallQuietHours = CallQuietHours(),
    val capture: CallCapturePreferences = CallCapturePreferences(),
    val dynamicIslandEnabled: Boolean = true,
    val pictureInPictureEnabled: Boolean = true,
    val lowDataUsageEnabled: Boolean = false,
    /** Persisted CallScreenTemplate name for the incoming call screen. */
    val incomingCallTemplate: String = "chatyClassic",
    /** Persisted CallScreenTemplate name for the ongoing call screen. */
    val ongoingCallTemplate: String = "chatyClassic",
    /** Persisted Call Experience Bundle identifier (atomic complete bundle). */
    val callExperienceBundleId: String = "liquid_glass",
    /** Empty means preserve existing message design until explicitly selected. */
    val messageExperienceBundleId: String = "",
) {
    companion object {
        /** Single source of truth for defaults (CS1-59): CallSettingsScreen's
         *  CallPresentationState references this instead of duplicating literals. */
        val defaults: CallPresentationPreferences = CallPresentationPreferences()
    }
}

/** Persistence seam so the store stays JVM-testable; the Android adapter
 *  (SharedPreferences) lives in CallPresentationAndroid.kt. */
interface CallPresentationPrefsStorage {
    suspend fun getBool(key: String): Boolean?
    suspend fun getString(key: String): String?
    suspend fun putBool(key: String, value: Boolean): Boolean
    suspend fun putString(key: String, value: String): Boolean
    /** Unsupported adapters fail closed rather than emulate an atomic reset with separate writes. */
    suspend fun putCallSettingsSnapshot(value: CallPresentationPreferences): Boolean = false
}

/**
 * Device-local call presentation preferences. Exact port of
 * CallPresentationPreferencesStore: same keys, same defaults, serialized
 * write queue, publish only after storage succeeds.
 *
 * These settings intentionally live outside the account privacy model: they
 * describe capabilities and presentation choices for this physical device.
 */
class CallPresentationPreferencesStore(
    private val storage: CallPresentationPrefsStorage,
    private val scope: CoroutineScope,
) {
    companion object {
        const val HIDE_HISTORY_LOCKSCREEN_KEY = "chaty.calls.hide_history_lockscreen.v1"
        const val DYNAMIC_ISLAND_KEY = "chaty.calls.dynamic_island_enabled.v1"
        const val PICTURE_IN_PICTURE_KEY = "chaty.calls.picture_in_picture_enabled.v1"
        const val LOW_DATA_USAGE_KEY = "chaty.calls.low_data_usage_enabled.v1"
        const val INCOMING_TEMPLATE_KEY = "chaty.calls.incoming_template.v1"
        const val ONGOING_TEMPLATE_KEY = "chaty.calls.ongoing_template.v1"
        const val BUNDLE_SCOPES_KEY = "chaty.presentation.bundle_scopes.v1"
        const val CALL_EXPERIENCE_BUNDLE_KEY = "chaty.calls.experience_bundle.v1"
    }

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
    private fun notifyListeners() { for (l in listeners) l() }

    @Volatile
    var value: CallPresentationPreferences = CallPresentationPreferences()
        private set

    @Volatile
    var isInitialized: Boolean = false
        private set

    private val writeMutex = Mutex()
    private var initializeStarted = false
    private val initializationComplete = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** Dart initialize(): one-time guarded load. */
    @Synchronized
    fun initialize() {
        if (initializeStarted) return
        initializeStarted = true
        scope.launch {
            try {
            val pair = storage.getString(BUNDLE_SCOPES_KEY)?.split('|')?.takeIf { it.size == 2 }
            value = CallPresentationPreferences(
                hideCallHistoryOnLockScreen = storage.getBool(HIDE_HISTORY_LOCKSCREEN_KEY) ?: false,
                quietHours = CallQuietHours.parse(storage.getString(CallQuietHours.STORAGE_KEY)),
                capture = CallCapturePreferences(
                    videoQuality = CallVideoQuality.parse(storage.getString(CallVideoQuality.STORAGE_KEY)),
                    frontCamera = storage.getBool(CallCaptureOption.FRONT_CAMERA.storageKey) ?: true,
                    mirrorFrontPreview = storage.getBool(CallCaptureOption.MIRROR_PREVIEW.storageKey) ?: true,
                    noiseSuppression = storage.getBool(CallCaptureOption.NOISE_SUPPRESSION.storageKey) ?: true,
                    echoCancellation = storage.getBool(CallCaptureOption.ECHO_CANCELLATION.storageKey) ?: true,
                ),
                dynamicIslandEnabled = storage.getBool(DYNAMIC_ISLAND_KEY) ?: true,
                pictureInPictureEnabled = storage.getBool(PICTURE_IN_PICTURE_KEY) ?: true,
                lowDataUsageEnabled = storage.getBool(LOW_DATA_USAGE_KEY) ?: false,
                incomingCallTemplate = storage.getString(INCOMING_TEMPLATE_KEY) ?: "chatyClassic",
                ongoingCallTemplate = storage.getString(ONGOING_TEMPLATE_KEY) ?: "chatyClassic",
                callExperienceBundleId = pair?.get(0) ?: storage.getString(CALL_EXPERIENCE_BUNDLE_KEY) ?: "liquid_glass",
                messageExperienceBundleId = pair?.get(1) ?: "",
            )
            isInitialized = true
            initializationComplete.complete(Unit)
            notifyListeners()
            } catch (failure: Throwable) {
                initializationComplete.completeExceptionally(failure)
                throw failure
            }
        }
    }

    fun setDynamicIslandEnabled(enabled: Boolean) = setBool(
        key = DYNAMIC_ISLAND_KEY,
        enabled = enabled,
        read = { it.dynamicIslandEnabled },
        update = { it.copy(dynamicIslandEnabled = enabled) },
    )

    fun setPictureInPictureEnabled(enabled: Boolean) = setBool(
        key = PICTURE_IN_PICTURE_KEY,
        enabled = enabled,
        read = { it.pictureInPictureEnabled },
        update = { it.copy(pictureInPictureEnabled = enabled) },
    )

    fun setLowDataUsageEnabled(enabled: Boolean) = setBool(
        key = LOW_DATA_USAGE_KEY,
        enabled = enabled,
        read = { it.lowDataUsageEnabled },
        update = { it.copy(lowDataUsageEnabled = enabled) },
    )

    fun setIncomingCallTemplate(template: String) = setString(
        key = INCOMING_TEMPLATE_KEY,
        template = template,
        read = { it.incomingCallTemplate },
        update = { it.copy(incomingCallTemplate = template) },
    )

    /** Dart name kept for parity: persists the ONGOING call template. */
    fun setOutgoingCallTemplate(template: String) = setString(
        key = ONGOING_TEMPLATE_KEY,
        template = template,
        read = { it.ongoingCallTemplate },
        update = { it.copy(ongoingCallTemplate = template) },
    )

    // Previous: Single storage commit and publication for Both. Cancellation writes nothing.
    /** Waiting is cancellable; an already-started commit and its publication finish together. */
    suspend fun applyExperienceBundle(bundleId: String, target: BundleApplyTarget) {
        require(bundleId in setOf("chaty_default", "apple_ios", "samsung_one_ui", "google_phone_latest", "google_phone_classic", "vivo_iqoo", "azure_ring_vertical", "mono_chevron_dark", "nextcloud_talk", "liquid_glass"))
        // There is no message layout under this name, so it may only be chosen for calls.
        require(bundleId != "liquid_glass" || target == BundleApplyTarget.CALLS)
        initialize(); initializationComplete.await()
        writeMutex.withLock {
            val next = value.copy(
                callExperienceBundleId = if (target != BundleApplyTarget.MESSAGES) bundleId else value.callExperienceBundleId,
                messageExperienceBundleId = if (target != BundleApplyTarget.CALLS) bundleId else value.messageExperienceBundleId,
            )
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            // Keep the storage receipt and in-memory publication indivisible on cancellation.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                if (!storage.putString(BUNDLE_SCOPES_KEY, next.callExperienceBundleId + "|" + next.messageExperienceBundleId))
                    throw IllegalStateException("Unable to save bundle selection. Nothing was applied.")
                value = next; notifyListeners()
            }
        }
    }
    fun setCallExperienceBundle(bundleId: String) { scope.launch { applyExperienceBundle(bundleId, BundleApplyTarget.CALLS) } }

    /** Alert admission must await restore rather than ring using pre-load defaults. */
    suspend fun awaitInitialized() {
        initialize()
        initializationComplete.await()
    }

    /** Device privacy choice; appearance reset deliberately preserves it. */
    suspend fun saveHideCallHistoryOnLockScreen(enabled: Boolean) = saveBool(
        HIDE_HISTORY_LOCKSCREEN_KEY, enabled, { it.hideCallHistoryOnLockScreen },
        { it.copy(hideCallHistoryOnLockScreen = enabled) },
    )

    suspend fun saveQuietHours(schedule: CallQuietHours) {
        require(schedule.startMinute in 0..1439 && schedule.endMinute in 0..1439 && schedule.startMinute != schedule.endMinute)
        initialize()
        initializationComplete.await()
        writeMutex.withLock {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                check(storage.putString(CallQuietHours.STORAGE_KEY, schedule.encode())) { "Quiet hours could not be saved." }
                value = value.copy(quietHours = schedule)
                notifyListeners()
            }
        }
    }

    suspend fun saveVideoQuality(quality: CallVideoQuality) {
        initialize()
        initializationComplete.await()
        writeMutex.withLock {
            if (value.capture.videoQuality == quality) return@withLock
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                check(storage.putString(CallVideoQuality.STORAGE_KEY, quality.name)) { "Video quality could not be saved." }
                value = value.copy(capture = value.capture.copy(videoQuality = quality))
                notifyListeners()
            }
            // Prior unpaired write: check(storage.putString(CallVideoQuality.STORAGE_KEY, quality.name)); value = value.copy(capture = value.capture.copy(videoQuality = quality)); notifyListeners()
        }
    }

    suspend fun saveCaptureOption(option: CallCaptureOption, enabled: Boolean) = saveBool(
        option.storageKey, enabled, { option.selected(it.capture) },
        { it.copy(capture = option.update(it.capture, enabled)) },
    )

    /** One serialized storage transaction; templates and message bundle scope are preserved. */
    suspend fun resetPresentationDefaults() {
        initialize()
        initializationComplete.await()
        writeMutex.withLock {
            val defaults = CallPresentationPreferences.defaults
            val next = value.copy(
                capture = defaults.capture,
                dynamicIslandEnabled = defaults.dynamicIslandEnabled,
                pictureInPictureEnabled = defaults.pictureInPictureEnabled,
                lowDataUsageEnabled = defaults.lowDataUsageEnabled,
                callExperienceBundleId = defaults.callExperienceBundleId,
            )
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            // Like other confirmed saves, finish publication with the storage receipt on cancellation.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                check(storage.putCallSettingsSnapshot(next)) { "Call settings reset could not be saved." }
                value = next
                notifyListeners()
            }
            // Previous unpaired reset: check(storage.putCallSettingsSnapshot(next)); value = next; notifyListeners()
        }
    }

    /** Await persistence so settings can report the actual result, not coroutine launch. */
    suspend fun saveDynamicIslandEnabled(enabled: Boolean) = saveBool(
        DYNAMIC_ISLAND_KEY, enabled, { it.dynamicIslandEnabled }, { it.copy(dynamicIslandEnabled = enabled) },
    )

    suspend fun savePictureInPictureEnabled(enabled: Boolean) = saveBool(
        PICTURE_IN_PICTURE_KEY, enabled, { it.pictureInPictureEnabled }, { it.copy(pictureInPictureEnabled = enabled) },
    )

    suspend fun saveLowDataUsageEnabled(enabled: Boolean) = saveBool(
        LOW_DATA_USAGE_KEY, enabled, { it.lowDataUsageEnabled }, { it.copy(lowDataUsageEnabled = enabled) },
    )

    private suspend fun saveBool(
        key: String, enabled: Boolean,
        read: (CallPresentationPreferences) -> Boolean,
        update: (CallPresentationPreferences) -> CallPresentationPreferences,
    ) {
        initialize()
        initializationComplete.await()
        writeMutex.withLock {
            if (read(value) == enabled) return@withLock
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            // Keep the storage receipt and in-memory publication indivisible on cancellation.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                if (!storage.putBool(key, enabled))
                    throw IllegalStateException("Unable to save this call presentation preference.")
                value = update(value)
                notifyListeners()
            }
        }
    }

    private fun setString(
        key: String,
        template: String,
        read: (CallPresentationPreferences) -> String,
        update: (CallPresentationPreferences) -> CallPresentationPreferences,
    ) {
        initialize()
        scope.launch {
            // A selection made during cold restore must not be overwritten by
            // a late initial storage read. Writes start only after restore.
            initializationComplete.await()
            writeMutex.withLock {
                if (read(value) == template) return@withLock
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                // Keep the storage receipt and in-memory publication indivisible on cancellation.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    val saved = storage.putString(key, template)
                    if (!saved) {
                        throw IllegalStateException("Unable to save this call screen template.")
                    }
                    value = update(value)
                    notifyListeners()
                }
            }
        }
    }

    private fun setBool(
        key: String,
        enabled: Boolean,
        read: (CallPresentationPreferences) -> Boolean,
        update: (CallPresentationPreferences) -> CallPresentationPreferences,
    ) {
        initialize()
        scope.launch {
            // A selection made during cold restore must not be overwritten by
            // a late initial storage read. Writes start only after restore.
            initializationComplete.await()
            writeMutex.withLock {
                if (read(value) == enabled) return@withLock
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                // Keep the storage receipt and in-memory publication indivisible on cancellation.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    val saved = storage.putBool(key, enabled)
                    if (!saved) {
                        throw IllegalStateException("Unable to save this call presentation preference.")
                    }
                    // Publish only after storage succeeds. Build from the latest
                    // state so simultaneous changes to different preferences
                    // cannot clobber each other.
                    value = update(value)
                    notifyListeners()
                }
            }
        }
    }
}

/**
 * Single authoritative manager for the active call UI presentation state
 * machine. Exact port of CallPresentationController. App lifecycle and the
 * native PiP report are injected methods (onAppLifecycleChanged /
 * reportNativePipMode) so the policy is JVM-testable; the Android wiring
 * (ProcessLifecycleOwner, MainActivity PiP callback) belongs to the
 * integration owner.
 */
class CallPresentationController(
    private val callService: CallSignalingService,
    private val preferences: CallPresentationPreferencesStore,
) {
    enum class AppLifecycle { resumed, backgrounded, detached }

    var mode: CallPresentationMode = CallPresentationMode.none
        private set

    private var fullScreenPresentations = 0
    private var isBackgrounded = false

    /** Call id the user intentionally minimized (island/PiP). A process restart has no
     *  minimize record, so an active call then restores the full call UI - hangup and
     *  controls must always be reachable. An explicit minimize is preserved. */
    private var minimizedCallId: String? = null

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }

    private fun notifyListeners() { for (l in listeners) l() }

    /** Dart constructor body: subscribe to call + preference changes. */
    fun start() {
        callService.addStateListener(::handleCallStateChanged)
        preferences.addListener(::reconcilePresentationMode)
        preferences.initialize()
        handleCallStateChanged()
    }

    val isFullScreen: Boolean get() = mode == CallPresentationMode.fullScreen
    val isInAppVideoPip: Boolean get() = mode == CallPresentationMode.inAppVideoPip
    val isInAppIsland: Boolean get() = mode == CallPresentationMode.inAppIsland
    val isSystemPip: Boolean get() = mode == CallPresentationMode.systemPip
    val isBackgroundNotification: Boolean get() = mode == CallPresentationMode.backgroundNotification
    val isNone: Boolean get() = mode == CallPresentationMode.none

    /** Invoked when OngoingCallScreen is mounted or pushed to full-screen. */
    fun showFullScreen() {
        fullScreenPresentations = 1
        minimizedCallId = null
        mode = CallPresentationMode.fullScreen
        publishMode()
        notifyListeners()
    }

    /** Invoked when OngoingCallScreen is unmounted or the user navigates back into Chaty. */
    fun minimizeToPipOrIsland() {
        fullScreenPresentations = 0
        val session = callService.currentSession
        if (session != null && session.isActive) minimizedCallId = session.callId
        mode = if (session == null || !session.isActive) {
            CallPresentationMode.none
        } else if (session.isVideo && preferences.value.pictureInPictureEnabled) {
            CallPresentationMode.inAppVideoPip
        } else if (preferences.value.dynamicIslandEnabled) {
            CallPresentationMode.inAppIsland
        } else {
            CallPresentationMode.none
        }
        publishAndNotify()
    }

    /** Transition from Video PiP to Call Island. */
    fun collapseToIsland() {
        if (mode == CallPresentationMode.inAppVideoPip) {
            callService.currentSession?.let { if (it.isActive) minimizedCallId = it.callId }
            mode = if (preferences.value.dynamicIslandEnabled) {
                CallPresentationMode.inAppIsland
            } else {
                CallPresentationMode.none
            }
            publishAndNotify()
        }
    }

    /** Transition from Call Island back to Floating PiP (if video call) or full screen. */
    fun expandFromIsland() {
        val session = callService.currentSession
        mode = if (session == null || !session.isActive) {
            CallPresentationMode.none
        } else if (session.isVideo) {
            CallPresentationMode.inAppVideoPip
        } else {
            CallPresentationMode.fullScreen
        }
        publishAndNotify()
    }

    /** Expand floating Video PiP to full screen. */
    fun expandToFullScreen() {
        val session = callService.currentSession
        if (session == null || !session.isActive || isBackgrounded) return
        mode = CallPresentationMode.fullScreen
        fullScreenPresentations = 1
        publishAndNotify()
    }

    /** Force a specific presentation mode if allowable. */
    fun setMode(nextMode: CallPresentationMode) {
        val session = callService.currentSession
        if (nextMode != CallPresentationMode.none &&
            (session == null || !session.isActive)
        ) {
            return
        }
        if (nextMode == CallPresentationMode.inAppVideoPip && session?.isVideo != true) {
            return
        }
        if (nextMode == CallPresentationMode.systemPip) {
            // Native PiP must be confirmed through reportNativePipMode().
            return
        }
        if (mode == nextMode) return
        mode = nextMode
        publishAndNotify()
    }

    /** Synchronizes presentation with the native Android PiP callback. */
    fun reportNativePipMode(active: Boolean) {
        val session = callService.currentSession
        if (active) {
            if (!preferences.value.pictureInPictureEnabled) return
            if (session == null || !session.isActive || !session.isVideo) return
            mode = CallPresentationMode.systemPip
            publishAndNotify()
            return
        }
        if (mode != CallPresentationMode.systemPip) return
        mode = if (isBackgrounded) {
            CallPresentationMode.backgroundNotification
        } else {
            CallPresentationMode.none
        }
        reconcilePresentationMode()
    }

    /** Dart didChangeAppLifecycleState. */
    fun onAppLifecycleChanged(state: AppLifecycle) {
        isBackgrounded = state == AppLifecycle.backgrounded || state == AppLifecycle.detached
        reconcilePresentationMode()
    }

    private fun handleCallStateChanged() {
        reconcilePresentationMode()
    }

    private fun reconcilePresentationMode() {
        val session = callService.currentSession
        val isActive = session != null && session.isActive

        if (!isActive) {
            minimizedCallId = null
            if (mode != CallPresentationMode.none) {
                mode = CallPresentationMode.none
                fullScreenPresentations = 0
                publishAndNotify()
            }
            return
        }

        if (isBackgrounded) {
            // Until native PiP is confirmed, the foreground notification is the
            // truthful system-level presentation for both audio and video.
            val targetBg = if (mode == CallPresentationMode.systemPip) {
                CallPresentationMode.systemPip
            } else {
                CallPresentationMode.backgroundNotification
            }
            if (mode != targetBg) {
                mode = targetBg
                publishAndNotify()
            }
            return
        }

        if (fullScreenPresentations > 0) {
            if (mode != CallPresentationMode.fullScreen) {
                mode = CallPresentationMode.fullScreen
                publishAndNotify()
            }
            return
        }

        // Fresh controller (process restart) with a live call and no minimize record:
        // restore the full call UI so hangup/controls are always reachable. Only when
        // the session is active - an ended call takes the !isActive branch above and
        // is never resurrected.
        if (mode == CallPresentationMode.none &&
            (minimizedCallId == null || minimizedCallId != session!!.callId)
        ) {
            mode = CallPresentationMode.fullScreen
            fullScreenPresentations = 1
            publishAndNotify()
            return
        }

        // Call is active in foreground:
        if (mode == CallPresentationMode.inAppIsland &&
            preferences.value.dynamicIslandEnabled
        ) {
            return // Preserve user's minimized choice
        }

        val targetMode =
            if (session!!.isVideo && preferences.value.pictureInPictureEnabled) {
                CallPresentationMode.inAppVideoPip
            } else if (preferences.value.dynamicIslandEnabled) {
                CallPresentationMode.inAppIsland
            } else {
                CallPresentationMode.none
            }

        if (mode != targetMode) {
            mode = targetMode
            publishAndNotify()
        }
    }

    fun dispose() {
        callService.removeStateListener(::handleCallStateChanged)
        preferences.removeListener(::reconcilePresentationMode)
        if (presentationModeSignal == mode) {
            presentationModeSignal = CallPresentationMode.none
        }
    }

    private fun publishMode() {
        if (presentationModeSignal != mode) {
            presentationModeSignal = mode
        }
    }

    private fun publishAndNotify() {
        publishMode()
        notifyListeners()
    }

    companion object {
        /** Process-wide presentation signal used by globally hosted call
         *  surfaces (Dart ValueNotifier<CallPresentationMode>). */
        @Volatile
        var presentationModeSignal: CallPresentationMode = CallPresentationMode.none
            private set
    }
}

enum class BundleApplyTarget { CALLS, MESSAGES, BOTH }

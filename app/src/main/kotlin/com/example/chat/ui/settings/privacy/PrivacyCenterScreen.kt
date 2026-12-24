package com.example.chat.ui.settings.privacy

import com.example.chat.ui.settings.state.settingsSnapshotFlow
import com.example.chat.ui.settings.state.collectSettingsState

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.rounded.Block
import com.example.chat.ui.kit.ChatyConfirmationDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.CircularProgressIndicator
import com.example.chat.R
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.domain.models.PrivacyPreferences
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ReleaseFeatures
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.ChatyTileValue
import com.example.chat.ui.settings.developer.DeveloperMode
import androidx.compose.foundation.layout.navigationBarsPadding
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.outlined.Share
import androidx.compose.foundation.layout.imePadding

private val AudienceOptions = listOf("Everyone", "My Contacts", "My Contacts Except\u2026", "Nobody")

/** Port of showWhoCanCallMeDialog (privacy_center_screen.dart), reused by the chats home menu. */
@Composable
fun WhoCanCallMeDialog(
    preferences: ChatyPreferencesController,
    onDismiss: () -> Unit,
    loadCallPolicy: (suspend () -> com.example.chat.data.api.ApiContactsClient.CallPolicy)? = null,
    saveCallPolicy: (suspend (String, List<String>?) -> com.example.chat.data.api.ApiContactsClient.CallPolicy)? = null,
) {
//     val colors = LocalAppColors.current
//     val prefs = preferences.privacy
//     if (loadCallPolicy != null && saveCallPolicy != null) {
//         // Route the shared dialog through the same server plane as the privacy center.
//         var policy by remember { mutableStateOf<com.example.chat.data.api.ApiContactsClient.CallPolicy?>(null) }
//         var busy by remember { mutableStateOf(false) }
//         val scope = rememberCoroutineScope()
//         LaunchedEffect(loadCallPolicy) { policy = runCatching { loadCallPolicy() }.getOrNull() }
//         val current = policy
//         if (current != null) {
//             ServerWhoCanCallMeDialog(
//                 current = current,
//                 busy = busy,
//                 onPick = { label ->
//                     val picked = PrivacyOptionsLogic.audiencePolicy(label) ?: return@ServerWhoCanCallMeDialog
//                     if (busy) return@ServerWhoCanCallMeDialog
//                     busy = true
//                     scope.launch {
//                         try {
//                             val saved = saveCallPolicy(picked, null)
//                             if (saved.policy == picked) {
//                                 policy = saved
//                                 PrivacyOptionsLogic.audiencePreferenceValue(saved.policy)?.let {
//                                     preferences.updatePrivacy(preferences.privacy.copy(whoCanCallMe = it), logTitle = "Who can call me")
//                                 }
//                                 onDismiss()
//                             }
//                         } catch (cancelled: CancellationException) { throw cancelled }
//                         catch (_: Exception) { }
//                         finally { busy = false }
//                     }
//                 },
//                 onDismiss = onDismiss,
//             )
//         }
//         return
//     }
    val colors = LocalAppColors.current
    var sharedGeneration by remember(preferences) { mutableStateOf(preferences.scopeGeneration) }
    DisposableEffect(preferences) {
        // Previous callback wrote Compose state on the notifying thread with no retirement guard.
        // val listener: () -> Unit = { sharedGeneration = preferences.scopeGeneration }
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val active = java.util.concurrent.atomic.AtomicBoolean(true)
        val listener: () -> Unit = { handler.post {
            if (active.get()) sharedGeneration = preferences.scopeGeneration
        }; Unit }
        preferences.addListener(listener)
        // Previous: onDispose { preferences.removeListener(listener) }
        onDispose { active.set(false); preferences.removeListener(listener) }
    }
    val originGeneration = sharedGeneration // Immutable token for every callback from this composition.
    val prefs = preferences.privacy
    if (loadCallPolicy != null && saveCallPolicy != null) {
        var policy by remember(preferences, sharedGeneration) { mutableStateOf<com.example.chat.data.api.ApiContactsClient.CallPolicy?>(null) }
        var busy by remember(preferences, sharedGeneration) { mutableStateOf(false) }
        var error by remember(preferences, sharedGeneration) { mutableStateOf<String?>(null) }
        var retry by remember(preferences, sharedGeneration) { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(preferences, sharedGeneration, loadCallPolicy, retry) {
            try {
                if (preferences.scopeGeneration != originGeneration) return@LaunchedEffect
                val loaded = loadCallPolicy()
                if (preferences.scopeGeneration == originGeneration) { policy = loaded; error = null }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (preferences.scopeGeneration == originGeneration) error = "Could not load call privacy. Retry or close this dialog."
            }
        }
        val current = policy
        if (current != null && error == null) {
            ServerWhoCanCallMeDialog(current = current, busy = busy,
                onPick = { label ->
                    val picked = PrivacyOptionsLogic.audiencePolicy(label) ?: return@ServerWhoCanCallMeDialog
                    if (busy || preferences.scopeGeneration != originGeneration) return@ServerWhoCanCallMeDialog
                    busy = true
                    scope.launch {
                        try {
                            if (preferences.scopeGeneration != originGeneration) return@launch
                            val saved = saveCallPolicy(picked, null)
                            if (preferences.scopeGeneration != originGeneration) return@launch
                            if (saved.policy != picked) {
                                error = "The saved policy differs. Reload before trying again."
                                return@launch
                            }
                            val value = PrivacyOptionsLogic.audiencePreferenceValue(saved.policy)
                                ?: throw IllegalStateException("Unsupported call policy")
                            policy = saved
                            preferences.updatePrivacy(preferences.privacy.copy(whoCanCallMe = value), logTitle = "Who can call me")
                            onDismiss()
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) {
                            if (preferences.scopeGeneration == originGeneration) error = "Could not save call privacy. Retry or close this dialog."
                        } finally { busy = false }
                    }
                }, onDismiss = onDismiss)
        } else {
            AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
                onDismissRequest = onDismiss,
                title = { Text("Who can call me?") },
                text = { Text(error ?: "Loading call privacy...") },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
                confirmButton = { if (error != null) TextButton(onClick = { error = null; policy = null; retry++ }) { Text("Retry") } },
            )
        }
        return
    }
    AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
        modifier = Modifier.widthIn(280.dp, 560.dp),
        onDismissRequest = onDismiss,
        title = { Text("Who can call me?") },
        text = {
            Column(Modifier.selectableGroup()) {
                Text("The contacts-except option needs an existing exception list.")
                AudienceOptions.forEach { opt ->
                    Row(
                        // Prior sizing: Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                        Modifier.fillMaxWidth().minimumInteractiveComponentSize().heightIn(min = 48.dp).selectable(
                            // selected = opt == prefs.whoCanCallMe,
                            selected = PrivacyOptionsLogic.audiencePolicy(opt) == PrivacyOptionsLogic.audiencePolicy(prefs.whoCanCallMe),
                            enabled = opt != "My Contacts Except…" || prefs.whoCanCallMeExceptions.isNotEmpty(),
                            role = Role.RadioButton,
                            // onClick = { preferences.updatePrivacy(preferences.privacy.copy(whoCanCallMe = opt), logTitle = "Who can call me"); onDismiss() },
                            onClick = {
                                if (preferences.scopeGeneration != originGeneration) return@selectable
                                val value = PrivacyOptionsLogic.audiencePreferenceValue(PrivacyOptionsLogic.audiencePolicy(opt)) ?: return@selectable
                                preferences.updatePrivacy(preferences.privacy.copy(whoCanCallMe = value), logTitle = "Who can call me")
                                onDismiss()
                            },
                        ).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            // selected = opt == prefs.whoCanCallMe,
                            selected = PrivacyOptionsLogic.audiencePolicy(opt) == PrivacyOptionsLogic.audiencePolicy(prefs.whoCanCallMe),
                            onClick = null,
                            enabled = opt != "My Contacts Except…" || prefs.whoCanCallMeExceptions.isNotEmpty(),
                            colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                        )
                        Text(opt, Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {},
    )
}

private enum class KeptCopies { Messages, Updates }

private sealed interface PrivacyModal {
    object WhoCanCall : PrivacyModal
    object LastSeen : PrivacyModal
    object Blocked : PrivacyModal
    object Reset : PrivacyModal
    object History : PrivacyModal
    object DebugState : PrivacyModal
}

/** Last-good server privacy planes per account generation (stale-while-revalidate). */
// private object PrivacyPlaneCache {
//     var generation: Long = -1L
//     var presence: com.example.chat.data.api.ApiPresenceClient.PresencePrivacy? = null
//     var presenceLoaded: Boolean = false
//     var callPolicy: com.example.chat.data.api.ApiContactsClient.CallPolicy? = null
//     var blocked: List<com.example.chat.data.api.ApiContactsClient.BlockedEntry>? = null
//     var blockedLoaded: Boolean = false
//     var syncedAtMs: Long? = null
// }
private class PrivacyPlaneSnapshot {
    var presence: com.example.chat.data.api.ApiPresenceClient.PresencePrivacy? = null
    var presenceLoaded: Boolean = false
    var callPolicy: com.example.chat.data.api.ApiContactsClient.CallPolicy? = null
    var blocked: List<com.example.chat.data.api.ApiContactsClient.BlockedEntry>? = null
    var blockedLoaded: Boolean = false
    var syncedAtMs: Long? = null
    var presenceRevision = 0L
    var callRevision = 0L
    var blockedRevision = 0L
    // Write-in-flight markers: a GET begun during a pending write must not publish old data.
    var presenceWriteInFlight = false
    var callWriteInFlight = false
    var blockedWriteInFlight = false
}

@Composable
private fun PrivacySwitchRow(icon: ChatyIconId, title: String, subtitle: String, value: Boolean, onChanged: (Boolean) -> Unit) = GbSettingRow(
    title = title, subtitle = subtitle, switchValue = value, onSwitchChanged = onChanged,
    iconContent = { ChatyIcon(icon, size = 20.dp, color = LocalAppColors.current.primary) },
)

/** A row that opens something, with its current value when there is one. */
@Composable
private fun PrivacyOpenRow(icon: ChatyIconId, title: String, subtitle: String, value: String? = null, tint: Color? = null, onTap: () -> Unit) {
    val color = tint ?: LocalAppColors.current.primary
    val trailing: (@Composable () -> Unit)? = if (value == null) null else { { ChatyTileValue(value) } }
    GbSettingRow(
        title = title, subtitle = subtitle, onTap = onTap, hasSubScreen = value == null, iconColor = color,
        trailing = trailing,
        iconContent = { ChatyIcon(icon, size = 20.dp, color = color) },
    )
}

private data class PrivacyScreenSnapshot(
    val generation: Long,
    val privacy: com.example.chat.domain.models.PrivacyPreferences,
    val security: com.example.chat.domain.models.SecurityPreferences,
    val ready: Boolean,
    val history: List<com.example.chat.core.preferences.PreferenceHistoryEntry>,
)

@Composable
fun PrivacyCenterScreen(
    preferences: ChatyPreferencesController,
    onBack: () -> Unit,
    // Server privacy planes (research 5.2/5.3). Null = wire legacy local
    // behaviour (pre-plane server); the server-backed rows then keep the
    // old local-preference presentation.
    loadPresencePrivacy: (suspend () -> com.example.chat.data.api.ApiPresenceClient.PresencePrivacy?)? = null,
    savePresencePrivacy: (suspend (String?, String?, List<String>?) -> com.example.chat.data.api.ApiPresenceClient.PresencePrivacy?)? = null,
    loadCallPolicy: (suspend () -> com.example.chat.data.api.ApiContactsClient.CallPolicy)? = null,
    saveCallPolicy: (suspend (String, List<String>?) -> com.example.chat.data.api.ApiContactsClient.CallPolicy)? = null,
    loadBlocked: (suspend () -> List<com.example.chat.data.api.ApiContactsClient.BlockedEntry>)? = null,
    unblockUser: (suspend (String) -> Unit)? = null,
    onOpenDeveloperOptions: () -> Unit = {},
) {
    val appColors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    // val reduceMotion = remember { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
//     val window = remember(context) {
//         var c: android.content.Context? = context
//         while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
//         (c as? android.app.Activity)?.window
//     }
//     var version by remember { mutableIntStateOf(0) }
//     DisposableEffect(preferences) {
//         val l: () -> Unit = { version += 1 }
//         preferences.addListener(l)
//         onDispose { preferences.removeListener(l) }
//     var version by remember { mutableIntStateOf(0) }
//     DisposableEffect(preferences) {
//         val l: () -> Unit = { version += 1 }
//         preferences.addListener(l)
//         onDispose { preferences.removeListener(l) }
//     }
//     val accountGeneration = preferences.scopeGeneration
    val selectedFlow = remember(preferences, scope) {
        settingsSnapshotFlow(scope,
            snapshot = { PrivacyScreenSnapshot(preferences.scopeGeneration, preferences.privacy,
                preferences.security, preferences.preferencesReady,
                // preferences.history().filter { it.key == "privacy" }.takeLast(50).reversed()) },
                privacyRecentHistory(preferences.history())) },
            addListener = preferences::addListener, removeListener = preferences::removeListener)
    }
//     val accountGeneration = preferences.scopeGeneration
    val selected by selectedFlow.collectSettingsState()
    val accountGeneration = selected.generation
    // No cross-owner singleton: every account generation gets all-empty plane slots together.
    val planeCache = remember(preferences, accountGeneration) { PrivacyPlaneSnapshot() }
    var modal by remember(preferences, accountGeneration) { mutableStateOf<PrivacyModal?>(null) }
    var confirmKeep by remember(preferences, accountGeneration) { mutableStateOf<KeptCopies?>(null) }
    var offline by remember { mutableStateOf(false) }
    var syncedAtMs by remember(preferences, accountGeneration) { mutableStateOf<Long?>(planeCache.syncedAtMs) }
//     DisposableEffect(context) {
//         val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
//         val cb = object : android.net.ConnectivityManager.NetworkCallback() {
//             override fun onAvailable(network: android.net.Network) { offline = false }
//             override fun onLost(network: android.net.Network) { offline = true }
//         }
//         cm?.registerDefaultNetworkCallback(cb)
//         onDispose { cm?.unregisterNetworkCallback(cb) }
//     }
    DisposableEffect(context) {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        var watching = true
        fun updateConnectivity() {
            scope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
                if (watching) offline = runCatching {
                    val active = cm?.activeNetwork
                    val capabilities = active?.let { cm?.getNetworkCapabilities(it) }
                    // capabilities?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) != true
                    // An unvalidated network (captive portal, no reachability) now also reads as offline.
                    capabilities == null ||
                        !capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                        !capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                }.getOrDefault(false)
            }
        }
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) = updateConnectivity()
            override fun onLost(network: android.net.Network) = updateConnectivity()
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) = updateConnectivity()
        }
        val registered = runCatching { cm?.registerDefaultNetworkCallback(cb); cm != null }.getOrDefault(false)
        updateConnectivity()
        onDispose {
            watching = false
            if (registered) runCatching { cm?.unregisterNetworkCallback(cb) }
        }
    }
    // val secureScreen = preferences.security.protectFromScreenshots || modal is PrivacyModal.Blocked
    // DisposableEffect(window, secureScreen) {
    //     if (secureScreen) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    //     onDispose { if (secureScreen) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    // }
    // Share the app-wide lease: disposing this page must not clear another owner's secure flag.
    val secureScreen = selected.security.protectFromScreenshots || modal is PrivacyModal.Blocked
    com.example.chat.ui.kit.ProtectSensitiveWindow(active = secureScreen)

    // Server privacy planes (research 5.2/5.3). null after load = plane
    // unavailable; rows then fail closed to the legacy local behaviour.
    var presencePrivacy by remember(preferences, accountGeneration) { mutableStateOf<com.example.chat.data.api.ApiPresenceClient.PresencePrivacy?>(planeCache.presence) }
    var presenceLoaded by remember(preferences, accountGeneration) { mutableStateOf(planeCache.presenceLoaded) }
    var serverCallPolicy by remember(preferences, accountGeneration) { mutableStateOf<com.example.chat.data.api.ApiContactsClient.CallPolicy?>(planeCache.callPolicy) }
    var blockedUsers by remember(preferences, accountGeneration) { mutableStateOf<List<com.example.chat.data.api.ApiContactsClient.BlockedEntry>?>(planeCache.blocked) }
    var callBusy by remember(preferences, accountGeneration) { mutableStateOf(false) }
    var presenceBusy by remember(preferences, accountGeneration) { mutableStateOf(false) }
    var unblockBusy by remember(preferences, accountGeneration) { mutableStateOf(false) }
    var presenceError by remember(preferences, accountGeneration) { mutableStateOf<String?>(null) }
    var callError by remember(preferences, accountGeneration) { mutableStateOf<String?>(null) }
    var blockedError by remember(preferences, accountGeneration) { mutableStateOf<String?>(null) }
    val currentPresenceLoader by rememberUpdatedState(loadPresencePrivacy)
    val currentCallLoader by rememberUpdatedState(loadCallPolicy)
    val currentBlockedLoader by rememberUpdatedState(loadBlocked)
    suspend fun reloadPrivacyPlanes() = coroutineScope {
        currentPresenceLoader?.let { loader -> launch {
            // Do not start a stale GET mid-write that could complete after the busy flag clears.
            if (planeCache.presenceWriteInFlight) return@launch
            val requestRevision = ++planeCache.presenceRevision
            try {
                val loaded = loader()
                // if (preferences.scopeGeneration == accountGeneration && planeCache.presenceRevision == requestRevision) {
                if (preferences.scopeGeneration == accountGeneration && planeCache.presenceRevision == requestRevision && !planeCache.presenceWriteInFlight) {
                    presencePrivacy = loaded; presenceError = null; presenceLoaded = true
                    val nowMs = System.currentTimeMillis(); syncedAtMs = nowMs
                    planeCache.presence = loaded
                    planeCache.presenceLoaded = true; planeCache.syncedAtMs = nowMs
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (preferences.scopeGeneration == accountGeneration && planeCache.presenceRevision == requestRevision) { presenceError = "Could not load. Tap to retry."; presenceLoaded = true }
            }
        } }
        currentCallLoader?.let { loader -> launch {
            // Do not start a stale GET mid-write that could complete after the busy flag clears.
            if (planeCache.callWriteInFlight) return@launch
            val requestRevision = ++planeCache.callRevision
            try {
                val loaded = loader()
                // if (preferences.scopeGeneration == accountGeneration && planeCache.callRevision == requestRevision) {
                if (preferences.scopeGeneration == accountGeneration && planeCache.callRevision == requestRevision && !planeCache.callWriteInFlight) {
                    serverCallPolicy = loaded; callError = null
                    val nowMs = System.currentTimeMillis(); syncedAtMs = nowMs
                    planeCache.callPolicy = loaded
                    planeCache.syncedAtMs = nowMs
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: com.example.chat.data.api.ApiContactsClient.PlaneUnavailable) {
                if (preferences.scopeGeneration == accountGeneration && planeCache.callRevision == requestRevision) callError = "Unavailable on this server. Tap to retry."
            } catch (_: Exception) {
                if (preferences.scopeGeneration == accountGeneration && planeCache.callRevision == requestRevision) callError = "Could not load. Tap to retry."
            }
        } }
        currentBlockedLoader?.let { loader -> launch {
            // Do not start a stale GET mid-write that could complete after the busy flag clears.
            if (planeCache.blockedWriteInFlight) return@launch
            val requestRevision = ++planeCache.blockedRevision
            try {
                val loaded = loader()
                // if (preferences.scopeGeneration == accountGeneration && planeCache.blockedRevision == requestRevision) {
                if (preferences.scopeGeneration == accountGeneration && planeCache.blockedRevision == requestRevision && !planeCache.blockedWriteInFlight) {
                    blockedUsers = loaded; blockedError = null
                    val nowMs = System.currentTimeMillis(); syncedAtMs = nowMs
                    planeCache.blocked = loaded
                    planeCache.blockedLoaded = true; planeCache.syncedAtMs = nowMs
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: com.example.chat.data.api.ApiContactsClient.PlaneUnavailable) {
                if (preferences.scopeGeneration == accountGeneration && planeCache.blockedRevision == requestRevision) blockedError = "Unavailable on this server. Tap to retry."
            } catch (_: Exception) {
                if (preferences.scopeGeneration == accountGeneration && planeCache.blockedRevision == requestRevision) blockedError = "Could not load. Tap to retry."
            }
        } }
    }
//     LaunchedEffect(preferences, accountGeneration, preferences.preferencesReady) {
    LaunchedEffect(preferences, accountGeneration, selected.ready) {
        if (preferences.preferencesReady) reloadPrivacyPlanes()
    }

    fun snack(msg: String, long: Boolean = false) { scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(msg, duration = if (long) androidx.compose.material3.SnackbarDuration.Long else androidx.compose.material3.SnackbarDuration.Short) } }
    fun export() {
        runCatching {
            val json = org.json.JSONObject()
            preferences.privacy.toMap().forEach { (k, v) -> json.put(k, v) }
            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
            send.type = "application/json"
            send.putExtra(android.content.Intent.EXTRA_TEXT, json.toString(2))
            send.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(android.content.Intent.createChooser(send, "Export privacy settings"))
        }.onFailure { snack("Couldn't export right now.", long = true) }
    }

//     @Suppress("UNUSED_EXPRESSION") version
//     val p = preferences.privacy
    // Version counter replaced by selected lifecycle state.
    val p = selected.privacy

    // Drops a tap that lands after the account changed.
    fun save(title: String, change: (PrivacyPreferences) -> PrivacyPreferences) {
        if (preferences.scopeGeneration == accountGeneration) preferences.updatePrivacy(change(preferences.privacy), logTitle = title)
    }
    fun retry() { scope.launch { reloadPrivacyPlanes() } }

    Box(Modifier.fillMaxSize()) {
        ChatySettingsPage("Privacy", "What other people can see about you", onBack = onBack) {
            if (offline) Text(
                "You are offline. These are the last values this phone received.",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                color = appColors.foregroundSecondary, fontSize = 13.sp,
            )
            val advanced = buildList {
                if (p.freezeLastSeen) add("Freeze last seen")
                if (p.antiViewOnce) add("Keep view-once media")
                if (p.disableForwardedLabel) add("Hide the Forwarded tag")
            }
            if (advanced.isNotEmpty()) ConnectedGroup {
                val names = advanced.joinToString()
                if (DeveloperMode.enabled) PrivacyOpenRow(ChatyIconId.info, "Advanced choices are on", "$names. Change them in Developer options.") { onOpenDeveloperOptions() }
                else Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Advanced choices are on", color = appColors.foreground, fontSize = 16.sp, fontWeight = FontWeight.W600)
                    Text("$names. To change them, turn on Developer options in About.", Modifier.padding(top = 3.dp), color = appColors.foregroundSecondary, fontSize = 13.sp, lineHeight = 17.sp)
                }
            }

            ConnectedGroupHeading("Who can reach and see you")
            ConnectedGroup {
                if (loadPresencePrivacy != null) PrivacyOpenRow(
                    ChatyIconId.eye, "Last seen and online",
                    presenceError ?: if (presenceLoaded && presencePrivacy == null) "This server does not offer this choice" else "Who can see when you were last here",
                    value = when {
                        presenceError != null -> "Retry"
                        presencePrivacy != null -> PrivacyOptionsLogic.audienceLabel(presencePrivacy?.lastSeenPolicy) ?: "Custom"
                        presenceLoaded -> "Not available"
                        else -> "Loading\u2026"
                    },
                ) {
                    if (presenceError != null) retry()
                    else if (presencePrivacy != null) modal = PrivacyModal.LastSeen
                    else if (presenceLoaded) snack("This server does not offer this choice.", long = true)
                }
                PrivacyOpenRow(
                    ChatyIconId.phone, "Calls", callError ?: "Who can call you",
                    value = if (callError != null) "Retry" else serverCallPolicy?.let { policy ->
                        val label = PrivacyOptionsLogic.audienceLabel(policy.policy) ?: "Custom"
                        if (policy.policy == "contacts_except") "$label (${policy.exceptions.size})" else label
                    } ?: if (loadCallPolicy != null) "Loading\u2026" else p.whoCanCallMe,
                ) { if (loadCallPolicy != null && (callError != null || serverCallPolicy == null)) retry() else modal = PrivacyModal.WhoCanCall }
                if (loadBlocked != null) PrivacyOpenRow(
                    ChatyIconId.block, "Blocked people", blockedError ?: "They cannot message or call you",
                    value = if (blockedError != null) "Retry" else blockedUsers?.let { if (it.isEmpty()) "None" else "${it.size}" } ?: "Loading\u2026",
                ) { if (blockedError != null || blockedUsers == null) retry() else modal = PrivacyModal.Blocked }
            }

            ConnectedGroupHeading("While you chat")
            ConnectedGroup {
                PrivacySwitchRow(ChatyIconId.checkDouble, "Read receipts", "Let people know you read their message. When off, you do not see theirs either.", p.readReceipts) { on -> save("Read receipts") { it.copy(readReceipts = on) } }
                PrivacySwitchRow(ChatyIconId.replyAll, "Blue ticks only after I reply", "People see that you read a message once you answer", p.showBlueTicksAfterReply) { on -> save("Show blue ticks after reply") { it.copy(showBlueTicksAfterReply = on) } }
                PrivacySwitchRow(ChatyIconId.keyboard, "Typing", "Show others when you are typing", p.typingIndicators) { on -> save("Typing indicators") { it.copy(typingIndicators = on) } }
                PrivacySwitchRow(ChatyIconId.microphone, "Recording", "Show others when you are recording a voice message", p.recordingIndicators) { on -> save("Recording indicators") { it.copy(recordingIndicators = on) } }
            }

            ConnectedGroupHeading("Kept on this phone")
            ConnectedGroup {
                PrivacySwitchRow(ChatyIconId.archive, "Keep deleted messages", "When a sender deletes a message, your copy stays. The sender is not told.", p.antiDeleteMessages) { on ->
                    if (on) confirmKeep = KeptCopies.Messages else save("Anti-delete messages") { it.copy(antiDeleteMessages = false) }
                }
                if (ReleaseFeatures.STATUS_UPDATES) PrivacySwitchRow(ChatyIconId.updates, "Keep deleted updates", "Deleted stories stay visible to you until they would have expired", p.antiDeleteStatus) { on ->
                    if (on) confirmKeep = KeptCopies.Updates else save("Anti-delete status") { it.copy(antiDeleteStatus = false) }
                }
            }
            if (ReleaseFeatures.STATUS_UPDATES) {
                ConnectedGroupHeading("Updates")
                ConnectedGroup {
                    PrivacySwitchRow(ChatyIconId.eyeOff, "View updates privately", "People are not told you saw their update", p.hideViewStatus) { on -> save("Hide view status") { it.copy(hideViewStatus = on) } }
                }
            }

            ConnectedGroupHeading("Manage")
            ConnectedGroup {
                PrivacyOpenRow(ChatyIconId.history, "Recent changes", "Privacy choices changed on this phone") { modal = PrivacyModal.History }
                PrivacyOpenRow(ChatyIconId.share, "Export privacy settings", "Share a file listing this phone's choices") { export() }
                if (com.example.chat.BuildConfig.DEBUG && DeveloperMode.enabled) PrivacyOpenRow(ChatyIconId.tune, stringResource(R.string.privacy_debug_state_title), stringResource(R.string.privacy_debug_state_description)) { modal = PrivacyModal.DebugState }
                PrivacyOpenRow(ChatyIconId.reset, "Reset privacy", "Go back to the original choices on this phone", tint = appColors.error) { modal = PrivacyModal.Reset }
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding())
    }

    confirmKeep?.let { kind ->
        AlertDialog(
            onDismissRequest = { confirmKeep = null },
            title = { Text(if (kind == KeptCopies.Messages) "Keep deleted messages?" else "Keep deleted updates?") },
            text = { Text("The sender chose to remove this. Keeping a copy affects them too, so ask first. Not everything can be kept, and the sender's own copy does not change.") },
            dismissButton = { ChatyTextButton(onClick = { confirmKeep = null }, label = "Cancel") },
            confirmButton = {
                ChatyTextButton(label = "Keep copies", onClick = {
                    confirmKeep = null
                    if (kind == KeptCopies.Messages) save("Anti-delete messages") { it.copy(antiDeleteMessages = true) }
                    else save("Anti-delete status") { it.copy(antiDeleteStatus = true) }
                })
            },
        )
    }

    when (modal) {
        PrivacyModal.WhoCanCall -> if (loadCallPolicy != null && saveCallPolicy != null && serverCallPolicy != null) {
            ServerWhoCanCallMeDialog(
                current = serverCallPolicy!!,
                busy = callBusy,
                onPick = { label ->
                    val policy = PrivacyOptionsLogic.audiencePolicy(label) ?: return@ServerWhoCanCallMeDialog
                    if (callBusy) return@ServerWhoCanCallMeDialog
                    callBusy = true
                    planeCache.callWriteInFlight = true
                    ++planeCache.callRevision // Invalidate GETs started before this write.
                    scope.launch {
                        try {
                            if (preferences.scopeGeneration != accountGeneration) return@launch
                            // exceptions omitted: the server keeps the existing list.
                            val saved = saveCallPolicy(policy, null)
                            if (preferences.scopeGeneration != accountGeneration) return@launch
                            if (saved.policy != policy) {
                                callError = "The server returned a different policy. Reloading."
                                planeCache.callWriteInFlight = false // This write is over; let the reload publish.
                                reloadPrivacyPlanes()
                                return@launch
                            }
                            ++planeCache.callRevision // Also reject GETs started during the save.
                            planeCache.callPolicy = saved
                            planeCache.syncedAtMs = System.currentTimeMillis()
                            syncedAtMs = planeCache.syncedAtMs
                            serverCallPolicy = saved
                            val serverLabel = PrivacyOptionsLogic.audiencePreferenceValue(saved.policy)
                                ?: throw IllegalStateException("Unsupported call policy")
// preferences.updatePrivacy(preferences.privacy.copy(whoCanCallMe = serverLabel), logTitle = "Who can call me")
                            if (preferences.scopeGeneration == accountGeneration) preferences.updatePrivacy(preferences.privacy.copy(whoCanCallMe = serverLabel), logTitle = "Who can call me")
                            modal = null
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) {
                            // snack("Couldn't save the call policy. Check your connection and retry.", long = true)
                            if (preferences.scopeGeneration == accountGeneration) snack("Couldn't save the call policy. Check your connection and retry.", long = true)
                        } finally {
                            callBusy = false
                            planeCache.callWriteInFlight = false
                        }
                    }
                },
                onDismiss = { modal = null },
            )
        } else {
            WhoCanCallMeDialog(preferences, onDismiss = { modal = null })
        }
        PrivacyModal.LastSeen -> presencePrivacy?.let { pp ->
            LastSeenOnlineDialog(
                current = pp,
                busy = presenceBusy,
                onSave = { lastSeenLabel, onlineLabel ->
                    val lsPolicy = PrivacyOptionsLogic.audiencePolicy(lastSeenLabel) ?: return@LastSeenOnlineDialog
                    val olPolicy = PrivacyOptionsLogic.onlinePolicy(onlineLabel) ?: return@LastSeenOnlineDialog
                    if (presenceBusy || savePresencePrivacy == null) return@LastSeenOnlineDialog
                    presenceBusy = true
                    planeCache.presenceWriteInFlight = true
                    ++planeCache.presenceRevision // Invalidate GETs started before this write.
                    scope.launch {
                        try {
                            if (preferences.scopeGeneration != accountGeneration) return@launch
                            // exceptions omitted: the server keeps the existing list.
                            val saved = savePresencePrivacy(lsPolicy, olPolicy, null)
                                ?: throw IllegalStateException("Presence policy was not saved")
                            if (preferences.scopeGeneration != accountGeneration) return@launch
                            if (saved.lastSeenPolicy != lsPolicy || saved.onlinePolicy != olPolicy) {
                                presenceError = "The server returned a different policy. Reloading."
                                planeCache.presenceWriteInFlight = false // This write is over; let the reload publish.
                                reloadPrivacyPlanes()
                                return@launch
                            }
                            val savedLastSeen = PrivacyOptionsLogic.audiencePreferenceValue(saved.lastSeenPolicy)
                                ?: throw IllegalStateException("Unsupported last-seen policy")
                            val savedOnline = PrivacyOptionsLogic.onlinePreferenceValue(saved.onlinePolicy)
                                ?: throw IllegalStateException("Unsupported online policy")
                            ++planeCache.presenceRevision
                            planeCache.presence = saved; planeCache.presenceLoaded = true
                            planeCache.syncedAtMs = System.currentTimeMillis()
                            syncedAtMs = planeCache.syncedAtMs
                            presencePrivacy = saved
                            preferences.updatePrivacy(
                                preferences.privacy.copy(hideLastSeenAudience = savedLastSeen, hideOnlineAudience = savedOnline),
                                logTitle = "Last seen & online",
                            )
                            modal = null
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) {
                            // snack("Couldn't save presence privacy. Check your connection and retry.", long = true)
                            if (preferences.scopeGeneration == accountGeneration) snack("Couldn't save presence privacy. Check your connection and retry.", long = true)
                        } finally {
                            presenceBusy = false
                            planeCache.presenceWriteInFlight = false
                        }
                    }
                },
                onDismiss = { modal = null },
            )
        }
        PrivacyModal.Blocked -> blockedUsers?.let { list ->
            BlockedContactsDialog(
                blocked = list,
                busy = unblockBusy,
                onUnblock = { entry ->
                    if (unblockBusy || unblockUser == null) return@BlockedContactsDialog
                    unblockBusy = true
                    planeCache.blockedWriteInFlight = true
                    ++planeCache.blockedRevision // Invalidate GETs started before this write.
                    scope.launch {
                        try {
                            if (preferences.scopeGeneration != accountGeneration) return@launch
                            unblockUser(entry.userId)
                            if (preferences.scopeGeneration != accountGeneration) return@launch
                            ++planeCache.blockedRevision
                            blockedUsers = blockedUsers.orEmpty().filterNot { it.userId == entry.userId }
                            planeCache.blocked = blockedUsers; planeCache.blockedLoaded = true
                            planeCache.syncedAtMs = System.currentTimeMillis()
                            syncedAtMs = planeCache.syncedAtMs
                            snack("${entry.displayName} unblocked")
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) {
                            // snack("Couldn't unblock. Check your connection and retry.", long = true)
                            if (preferences.scopeGeneration == accountGeneration) snack("Couldn't unblock. Check your connection and retry.", long = true)
                        } finally {
                            unblockBusy = false
                            planeCache.blockedWriteInFlight = false
                        }
                    }
                },
                onDismiss = { modal = null },
            )
        }
        PrivacyModal.Reset -> AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
            modifier = Modifier.widthIn(280.dp, 560.dp),
            onDismissRequest = { modal = null },
            title = { Text("Reset privacy?") },
            text = { Text("The switches on this phone go back to how they started, including the privacy ones in Developer options. Who can see your last seen and who can call you do not change.") },
            // dismissButton = { TextButton(onClick = { modal = null }) { Text("Cancel") } },
            dismissButton = {
                val cancelFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(cancelFocus) {
                    androidx.compose.runtime.withFrameNanos { }
                    cancelFocus.requestFocus()
                }
                TextButton(modifier = Modifier.focusRequester(cancelFocus),
                    onClick = { modal = null }) { Text("Cancel") }
            },
            confirmButton = {
                // Button(onClick = {
                Button(colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ), onClick = {
                    if (preferences.scopeGeneration != accountGeneration) return@Button
                    val previous = preferences.privacy
                    preferences.updatePrivacy(PrivacyPreferences(), logTitle = "Reset Privacy")
                    modal = null
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar(
                            "Privacy switches on this phone were reset.",
                            actionLabel = "Undo",
                            duration = androidx.compose.material3.SnackbarDuration.Long,
                        )
// Superseded source retained below per additive-only review rule.
//                         if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed &&
                            preferences.scopeGeneration == accountGeneration && preferences.privacy == PrivacyPreferences()) {
                            preferences.updatePrivacy(previous, logTitle = "Reset Privacy (undo)")
                        }
                    }
                }) { Text("Reset privacy") }
            },
        )
        PrivacyModal.DebugState -> if (com.example.chat.BuildConfig.DEBUG) {
            val rows = privacyDebugRows(p, serverCallPolicy?.policy, presencePrivacy?.lastSeenPolicy, presencePrivacy?.onlinePolicy)
            AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
                properties = androidx.compose.ui.window.DialogProperties(
                    securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
                onDismissRequest = { modal = null },
                title = { Text(stringResource(R.string.privacy_debug_state_title)) },
                text = {
                    // Bound the diagnostic body independently of its fixed close action.
                    Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.privacy_debug_state_description), fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Text("Local", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            Text("Cached server", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        }
                        rows.forEach { row ->
                            Text(row.key, fontWeight = FontWeight.W600)
                            Row(Modifier.fillMaxWidth()) {
                                Text(row.local, Modifier.weight(1f))
                                Text(row.cachedServer, Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { modal = null }) { Text("Done") } },
            )
        }
        PrivacyModal.History -> {
//             val entries = remember(version) { preferences.history().filter { it.key == "privacy" }.takeLast(50).reversed() }
            val entries = selected.history
            AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
                modifier = Modifier.widthIn(280.dp, 560.dp),
                onDismissRequest = { modal = null },
                title = { Text("Recent changes") },
                text = {
                    if (entries.isEmpty()) {
                        Text("No privacy changes recorded on this device.")
                    } else {
                        Column(
                            // Scroll removed (was Modifier.verticalScroll(rememberScrollState())):
                            // ChatyConfirmationDialog's body already scrolls; an inner unbounded scrollable
                            // is measured with infinite max height and throws at first composition.
                        ) {
                            Text("Newest first. Values stay on this device.", color = appColors.foregroundSecondary, fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                            entries.forEach { e ->
                                Text(e.title, fontWeight = FontWeight.W600)
                                Text(java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(e.timestampEpochMs)), color = appColors.foregroundSecondary, fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { modal = null }) { Text("Done") } },
            )
        }
        null -> {}
    }
}

/** Server-backed Who Can Call Me (research 5.3): same four WhatsApp options
 *  as the legacy dialog, saved to the contacts plane so calls are actually
 *  enforced server-side. Choosing "My Contacts Except…" keeps the existing
 *  exception list (exception editing comes with the contacts UI). */
@Composable
private fun ServerWhoCanCallMeDialog(
    current: com.example.chat.data.api.ApiContactsClient.CallPolicy,
    busy: Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val selected = PrivacyOptionsLogic.audienceLabel(current.policy)
    AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
        modifier = Modifier.widthIn(280.dp, 560.dp),
        onDismissRequest = onDismiss,
        title = { Text("Who can call me?") },
        text = {
            Column(Modifier.selectableGroup()) {
//                 if (busy) Text("Saving call policy...", Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
                if (busy) PrivacySavingProgress(stringResource(R.string.privacy_saving_call_policy))
                if (current.exceptions.isEmpty()) Text("Contact exceptions need an existing list. An exceptions editor is not available here.", color = colors.foregroundSecondary)
                PrivacyOptionsLogic.audienceLabels.forEach { opt ->
                    Row(
                        // Prior sizing: Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = opt == selected,
                        Modifier.fillMaxWidth().minimumInteractiveComponentSize().heightIn(min = 48.dp).selectable(selected = opt == selected,
                            enabled = !busy && (opt != "My Contacts Except…" || current.exceptions.isNotEmpty()),
                            role = Role.RadioButton, onClick = { onPick(opt) }).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = opt == selected,
                            onClick = null,
                            enabled = !busy && (opt != "My Contacts Except…" || current.exceptions.isNotEmpty()),
                            colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                        )
                        Text(opt, Modifier.padding(start = 8.dp))
                    }
                }
                if (selected == "My Contacts Except…") {
                    Text(
                        "Your existing exceptions stay in place.",
                        Modifier.padding(start = 16.dp, top = 6.dp),
                        color = colors.foregroundSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {},
    )
}

/** Server-backed Last seen & online (research 5.2): WhatsApp's exact shape -
 *  four audiences for last seen, two for online. */
@Composable
private fun LastSeenOnlineDialog(
    current: com.example.chat.data.api.ApiPresenceClient.PresencePrivacy,
    busy: Boolean,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    var lastSeen by rememberSaveable { mutableStateOf(PrivacyOptionsLogic.audienceLabel(current.lastSeenPolicy) ?: "My Contacts") }
    var online by rememberSaveable { mutableStateOf(PrivacyOptionsLogic.onlineLabel(current.onlinePolicy) ?: "Same as last seen") }
    AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
        modifier = Modifier.widthIn(280.dp, 560.dp),
        onDismissRequest = onDismiss,
        title = { Text("Last seen & online") },
        text = {
            Column(
                // Scroll removed (was Modifier.verticalScroll(...)); ChatyConfirmationDialog body already
                // scrolls - an inner unbounded scrollable is measured with infinite max height (crash).
                Modifier.selectableGroup()) {
                if (current.lastSeenExceptions.isEmpty()) Text("Contact exceptions need an existing list. An exceptions editor is not available here.", color = colors.foregroundSecondary)
//                 if (busy) Text("Saving privacy policy...", Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
                if (busy) PrivacySavingProgress(stringResource(R.string.privacy_saving_presence_policy))
                Text("Who can see my last seen", color = colors.foregroundSecondary, fontSize = 12.sp, fontWeight = FontWeight.W600)
                PrivacyOptionsLogic.audienceLabels.forEach { opt ->
                    Row(
                        // Prior sizing: Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = opt == lastSeen,
                        Modifier.fillMaxWidth().minimumInteractiveComponentSize().heightIn(min = 48.dp).selectable(selected = opt == lastSeen,
                            enabled = !busy && (opt != "My Contacts Except…" || current.lastSeenExceptions.isNotEmpty()),
                            role = Role.RadioButton, onClick = { lastSeen = opt }).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = opt == lastSeen,
                            onClick = null,
                            enabled = !busy && (opt != "My Contacts Except…" || current.lastSeenExceptions.isNotEmpty()),
                            colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                        )
                        Text(opt, Modifier.padding(start = 8.dp))
                    }
                }
                if (lastSeen == "My Contacts Except…") {
                    Text(
                        "Your existing exceptions stay in place.",
                        Modifier.padding(start = 16.dp, top = 2.dp),
                        color = colors.foregroundSecondary,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Who can see when I'm online", color = colors.foregroundSecondary, fontSize = 12.sp, fontWeight = FontWeight.W600)
                PrivacyOptionsLogic.onlineLabels.forEach { opt ->
                    Row(
                        // Prior sizing: Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = opt == online, enabled = !busy,
                        Modifier.fillMaxWidth().minimumInteractiveComponentSize().heightIn(min = 48.dp).selectable(selected = opt == online, enabled = !busy,
                            role = Role.RadioButton, onClick = { online = opt }).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = opt == online,
                            onClick = null, enabled = !busy,
                            colors = RadioButtonDefaults.colors(selectedColor = colors.primary),
                        )
                        Text(opt, Modifier.padding(start = 8.dp))
                    }
                }
                if (lastSeen == "Nobody") {
                    Text(
                        "You won't see other people's last seen either.",
                        Modifier.padding(start = 16.dp, top = 6.dp),
                        color = colors.foregroundSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { TextButton(enabled = !busy, onClick = { if (!busy) onSave(lastSeen, online) }) { Text(if (busy) "Saving..." else "Save") } },
    )
}

/** Server-backed blocked list (research 5.3): silent unblock, no leaks. */
@Composable
// private fun BlockedContactsDialog(
internal fun BlockedContactsDialog(
    blocked: List<com.example.chat.data.api.ApiContactsClient.BlockedEntry>,
    busy: Boolean,
    onUnblock: (com.example.chat.data.api.ApiContactsClient.BlockedEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    var confirmEntry by remember { mutableStateOf<com.example.chat.data.api.ApiContactsClient.BlockedEntry?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    confirmEntry?.let { entry ->
        AlertDialog(
            shape = com.example.chat.ui.kit.ChatyModalShape,
            properties = androidx.compose.ui.window.DialogProperties(
                securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
            modifier = Modifier.widthIn(280.dp, 560.dp),
            onDismissRequest = { confirmEntry = null },
            title = { Text("Unblock ${entry.displayName}?") },
            text = { Text("This person may be able to contact you again, subject to your call and messaging settings.") },
            dismissButton = { TextButton(onClick = { confirmEntry = null }) { Text("Cancel") } },
            confirmButton = { TextButton(enabled = !busy, onClick = { confirmEntry = null; onUnblock(entry) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Unblock") } },
        )
    }
    AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
        properties = androidx.compose.ui.window.DialogProperties(
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
        modifier = Modifier.widthIn(280.dp, 560.dp),
        onDismissRequest = onDismiss,
        title = { Text("Blocked contacts") },
        text = {
            if (blocked.isEmpty()) {
                // Text("No blocked contacts.", color = colors.foregroundSecondary)
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {

//Icon(Icons.Rounded.Block, contentDescription = null,
//                        tint = colors.foregroundSecondary,
//                        modifier = Modifier.size(48.dp).testTag("blocked-contacts-empty-illustration"))
                    com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.block, Icons.Rounded.Block, contentDescription = null,
                        tint = colors.foregroundSecondary,
                        modifier = Modifier.size(48.dp).testTag("blocked-contacts-empty-illustration"))
                    Spacer(Modifier.height(12.dp))
                    Text("No blocked contacts.", color = colors.foregroundSecondary)
                }
            } else {
                Column(
                    // Scroll bounded (was an unbounded Modifier.verticalScroll(rememberScrollState())):
                    // an unbounded scrollable inside a dialog text slot is measured with
                    // infinite max height and throws at first composition (11-14/11-16 crashes).
                    Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                ) {
                    if (busy) PrivacySavingProgress(stringResource(R.string.privacy_unblocking_contact))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search blocked contacts") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    val shown = blocked.filter { query.isBlank() || it.displayName.contains(query, ignoreCase = true) || it.username.contains(query, ignoreCase = true) }
                    if (shown.isEmpty()) {
                        Text("No matches.", color = colors.foregroundSecondary)
                    }
                    shown.forEach { entry ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.displayName, fontWeight = FontWeight.W600)
                                Text(if (entry.username.isBlank()) "Account identifier unavailable" else "@${entry.username}", color = colors.foregroundSecondary, fontSize = 14.sp)
                            }
                            // TextButton(enabled = !busy, onClick = { if (!busy) confirmEntry = entry }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Unblock ${entry.displayName}") }
                            TextButton(enabled = !busy, onClick = { if (!busy) confirmEntry = entry }, modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 48.dp)) { Text("Unblock ${entry.displayName}") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}


/** One polite status announcement and a visible progress indicator for pending server writes. */
@Composable
private fun PrivacySavingProgress(label: String) {
    Row(Modifier.semantics(mergeDescendants = true) { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp).clearAndSetSemantics { }, strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

// b115 superseded active lines retained for source review (not executable):
//         var policy by remember { mutableStateOf<com.example.chat.data.api.ApiContactsClient.CallPolicy?>(null) }
//         var busy by remember { mutableStateOf(false) }
//         LaunchedEffect(loadCallPolicy) { policy = runCatching { loadCallPolicy() }.getOrNull() }
//         if (current != null) {
//             ServerWhoCanCallMeDialog(
//                 current = current,
//                 busy = busy,
//                     if (busy) return@ServerWhoCanCallMeDialog
//                             if (saved.policy == picked) {
//                                 policy = saved
//                                 PrivacyOptionsLogic.audiencePreferenceValue(saved.policy)?.let {
//                                     preferences.updatePrivacy(preferences.privacy.copy(whoCanCallMe = it), logTitle = "Who can call me")
//                                 }
//                                 onDismiss()
//                         catch (_: Exception) { }
//                         finally { busy = false }
//                     }
//                 },
//                 onDismiss = onDismiss,
// private object PrivacyPlaneCache {
//     var generation: Long = -1L
//     var syncedAtMs by remember(preferences, accountGeneration) { mutableStateOf<Long?>(if (PrivacyPlaneCache.generation == accountGeneration) PrivacyPlaneCache.syncedAtMs else null) }
//             override fun onAvailable(network: android.net.Network) { offline = false }
//             override fun onLost(network: android.net.Network) { offline = true }
//         cm?.registerDefaultNetworkCallback(cb)
//         onDispose { cm?.unregisterNetworkCallback(cb) }
//     var presencePrivacy by remember(preferences, accountGeneration) { mutableStateOf<com.example.chat.data.api.ApiPresenceClient.PresencePrivacy?>(if (PrivacyPlaneCache.generation == accountGeneration) PrivacyPlaneCache.presence else null) }
//     var presenceLoaded by remember(preferences, accountGeneration) { mutableStateOf(PrivacyPlaneCache.generation == accountGeneration && PrivacyPlaneCache.presenceLoaded) }
//     var serverCallPolicy by remember(preferences, accountGeneration) { mutableStateOf<com.example.chat.data.api.ApiContactsClient.CallPolicy?>(if (PrivacyPlaneCache.generation == accountGeneration) PrivacyPlaneCache.callPolicy else null) }
//     var blockedUsers by remember(preferences, accountGeneration) { mutableStateOf<List<com.example.chat.data.api.ApiContactsClient.BlockedEntry>?>(if (PrivacyPlaneCache.generation == accountGeneration) PrivacyPlaneCache.blocked else null) }
//                 if (preferences.scopeGeneration == accountGeneration) {
//                     PrivacyPlaneCache.generation = accountGeneration; PrivacyPlaneCache.presence = loaded
//                     PrivacyPlaneCache.presenceLoaded = true; PrivacyPlaneCache.syncedAtMs = nowMs
//                 if (preferences.scopeGeneration == accountGeneration) { presenceError = "Could not load. Tap to retry."; presenceLoaded = true }
//                 if (preferences.scopeGeneration == accountGeneration) {
//                     PrivacyPlaneCache.generation = accountGeneration; PrivacyPlaneCache.callPolicy = loaded
//                     PrivacyPlaneCache.syncedAtMs = nowMs
//                 if (preferences.scopeGeneration == accountGeneration) callError = "Unavailable on this server. Tap to retry."
//                 if (preferences.scopeGeneration == accountGeneration) callError = "Could not load. Tap to retry."
//                 if (preferences.scopeGeneration == accountGeneration) {
//                     PrivacyPlaneCache.generation = accountGeneration; PrivacyPlaneCache.blocked = loaded
//                     PrivacyPlaneCache.blockedLoaded = true; PrivacyPlaneCache.syncedAtMs = nowMs
//                 if (preferences.scopeGeneration == accountGeneration) blockedError = "Unavailable on this server. Tap to retry."
//                 if (preferences.scopeGeneration == accountGeneration) blockedError = "Could not load. Tap to retry."
//         prefs?.let { storage ->
//             val previous = local
//                 storage.edit().putBoolean("crash_reports_opt_in", enabled)
//                     .putLong("crash_reports_consent_at", System.currentTimeMillis())
//                     .putInt("crash_reports_consent_version", OPTIONAL_CRASH_CONSENT_VERSION).apply()
//                 local = enabled
//                 storageFailure = false
//                 reviewDismissed = true
//             } catch (_: Exception) {
//                 local = previous
//                 storageFailure = true
//             }
//             dismissButton = { TextButton(onClick = { saveChoice(false) }) { Text(stringResource(R.string.privacy_crash_keep_off)) } },
//             confirmButton = { TextButton(onClick = { saveChoice(true) }) { Text(stringResource(R.string.privacy_crash_allow_choice)) } },
//         allowed, reduceMotion, enabled = stored != null && prefs != null && !needsReview) { enabled ->

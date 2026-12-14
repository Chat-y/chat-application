package com.example.chat.ui

import kotlinx.coroutines.ensureActive

import com.example.chat.ui.split.forAccount

import com.example.chat.ReleaseFeatures

import com.example.chat.ui.core.system.ChatySystemBarScrims
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.chat.ServiceLocator
import com.example.chat.core.theme.ThemeController
import com.example.chat.ui.auth.AuthBackButton
import com.example.chat.ui.auth.LoginScreen
import com.example.chat.ui.auth.SplashScreen
import com.example.chat.ui.auth.WelcomeScreen
import com.example.chat.ui.theme.ChatyTheme
import com.example.chat.ui.theme.LocalThemeConfig
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Animation

/** App shell with the auth navigation graph (splash -> welcome -> login).
 *  Chats home, conversation, register, forgot-password and organization
 *  registration destinations land in their own parity slices; the register /
 *  forgot-password / org buttons route to honest WIP stubs until then. */
private enum class AuthRoute { Splash, Welcome, Login, Register, ForgotPassword, RegisterOrganization, OtpVerification, CreateNewPassword, Home, ChatDetail, Security, LockedChats, HiddenVault, MessageManagement, LinkedDevices, Starred, NewChat, GlobalSearch, Notifications }

private class AuthNavigationState {
    private var current by mutableStateOf(AuthRoute.Splash)
    private val history = mutableListOf<AuthRoute>()
    operator fun getValue(owner: Any?, property: kotlin.reflect.KProperty<*>): AuthRoute = current
    operator fun setValue(owner: Any?, property: kotlin.reflect.KProperty<*>, next: AuthRoute) {
        if (next == current) return
        if (next == AuthRoute.Welcome || (next == AuthRoute.Home && current in listOf(AuthRoute.Splash, AuthRoute.Login, AuthRoute.Register))) {
            history.clear()
        } else if (current != AuthRoute.Splash) {
            history.add(current)
        }
        current = next
    }
    fun goBack() {
        current = if (history.isNotEmpty()) history.removeAt(history.lastIndex)
        else if (ServiceLocator.apiBackend.isAuthenticated) AuthRoute.Home else AuthRoute.Welcome
    }
}

// TAS-ENTRY-1 (Bandi 2026-11-17): process-lifetime marker for the create-sheet
// entry guard below. rememberSaveable cannot tell a configuration change from a
// process death - both restore from a Bundle - so the cold-start sanitize uses a
// plain process-scoped var: false only until the first AppRoot composition of a
// process. Rotation/branch swaps keep the flag and skip the sanitize.
private var tasksCreateRestoreSanitized = false

@Composable
fun AppRoot() {
    // Device-local recovery is available before login and after remote deletion.
    var savedDeletionOperations by remember { mutableStateOf<List<String>>(emptyList()) }
    var deletionRecoveryNotice by remember { mutableStateOf<String?>(null) }
    var deletionReceiptBusy by remember { mutableStateOf(false) }
    val deletionRecoveryScope = androidx.compose.runtime.rememberCoroutineScope()
    val deletionRecoveryWarning by ServiceLocator.deletionRecoveryState.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(deletionRecoveryWarning) {
        deletionRecoveryWarning?.let { deletionRecoveryNotice = it }
    }
    androidx.compose.runtime.LaunchedEffect(ServiceLocator.apiBackend.isAuthenticated) {
        savedDeletionOperations = runCatching { ServiceLocator.savedDeletionRecoveryNamespaces() }.getOrDefault(emptyList())
    }
    if (savedDeletionOperations.isNotEmpty() || deletionRecoveryNotice != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!deletionReceiptBusy) { savedDeletionOperations = emptyList(); deletionRecoveryNotice = null } },
            title = { androidx.compose.material3.Text("Saved account deletion recovery") },
            text = { androidx.compose.foundation.layout.Column {
                androidx.compose.material3.Text(deletionRecoveryNotice ?: "A deletion outcome needs verification on this device. No sign-in is needed. Local data is kept unless deletion is confirmed.")
                savedDeletionOperations.forEachIndexed { index, namespace ->
                    androidx.compose.material3.TextButton(enabled = !deletionReceiptBusy, onClick = {
                        savedDeletionOperations = listOf(namespace) + savedDeletionOperations.filterNot { it == namespace }
                        deletionRecoveryNotice = "Saved operation ${index + 1} selected. Tap Check saved receipt."
                    }) { androidx.compose.material3.Text("Select saved operation ${index + 1}") }
                }
            } },
            confirmButton = { androidx.compose.material3.TextButton(enabled = !deletionReceiptBusy && savedDeletionOperations.isNotEmpty(), onClick = {
                val namespace = savedDeletionOperations.first()
                deletionReceiptBusy = true
                deletionRecoveryScope.launch {
                    try {
                        deletionRecoveryNotice = ServiceLocator.recoverAccountDeletionByNamespace(namespace)
                        savedDeletionOperations = ServiceLocator.savedDeletionRecoveryNamespaces()
                    }
                    catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (_: Exception) { deletionRecoveryNotice = "Outcome indeterminate. Local data is retained. Retry recovery later." }
                    finally { deletionReceiptBusy = false }
                }
            }) { androidx.compose.material3.Text(if (deletionReceiptBusy) "Checking..." else "Check saved receipt") } },
            dismissButton = { androidx.compose.material3.TextButton(enabled = !deletionReceiptBusy, onClick = { savedDeletionOperations = emptyList(); deletionRecoveryNotice = null }) { androidx.compose.material3.Text("Later") } })
    }
    val themeController = remember { ServiceLocator.themeController }
    var rootAccountRevision by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val delivery = RootMainDelivery()
        val listener: (com.example.chat.data.api.ApiAccountScope) -> Unit = {
            delivery.dispatch { rootAccountRevision++ }
        }
        ServiceLocator.apiBackend.addAuthScopeListener(listener)
        onDispose { delivery.close(); ServiceLocator.apiBackend.removeAuthScopeListener(listener) }
    }
    val rootAccount = rootAccountRevision.let { ServiceLocator.apiBackend.authSnapshot() }
    var themeRevision by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(themeController) {
        // val listener: () -> Unit = { themeRevision++ }
        val delivery = RootMainDelivery()
        val listener: () -> Unit = { delivery.dispatch { themeRevision++ } }
        themeController.addListener(listener)
        onDispose { delivery.close(); themeController.removeListener(listener) }
    }
    // themeRevision re-reads the controller's current theme on every mutation.
    androidx.compose.runtime.DisposableEffect(Unit) {
        // val prefsListener: () -> Unit = { themeRevision++ }
        val delivery = RootMainDelivery()
        val prefsListener: () -> Unit = { delivery.dispatch { themeRevision++ } }
        ServiceLocator.preferencesController.addListener(prefsListener)
        onDispose { delivery.close(); ServiceLocator.preferencesController.removeListener(prefsListener) }
    }
    @Suppress("UNUSED_EXPRESSION") themeRevision
    // Follow-system must be LIVE, not birth-only: SyncChatySystemTheme was dead code
    // (never composed), so an OS night-mode change after controller creation never
    // re-resolved the default theme. Mounted at the real root it covers every screen
    // including the unauthenticated auth flow; explicitly chosen/custom themes stay
    // protected by the controller's followSystem guard.
    com.example.chat.ui.theme.SyncChatySystemTheme(themeController, themeRevision)
    // Security Center's "Protect Screen & App Previews" switch had no consumer:
    // apply it app-wide through the same reference-counted FLAG_SECURE lease
    // locked chats and the vault use, so it composes with per-window
    // protection instead of fighting it. The themeRevision subscription above
    // re-reads the pref on every preferences mutation.
    com.example.chat.ui.kit.ProtectSensitiveWindow(
        ServiceLocator.preferencesController.security.protectFromScreenshots,
    )
    // Dart main.dart:725 GbThemeOverrides.resolve(themeController.globalTheme, prefs).
    val resolvedTheme = com.example.chat.ui.theme.GbThemeOverrides.resolve(
        themeController.globalTheme, ServiceLocator.preferencesController,
    )
    ChatyTheme(config = resolvedTheme) {
    com.example.chat.ui.icons.ProvideChatyIconTheme(ServiceLocator.preferencesController) {
    val rootMode = com.example.chat.ui.navigation.HomePresetNormalizer.presentationNavigationMode(
        ServiceLocator.preferencesController.home.homeStyle,
    ) ?: themeController.navigationMode
    androidx.compose.runtime.CompositionLocalProvider(
        com.example.chat.ui.kit.LocalReferenceLayoutPresentation provides
            com.example.chat.ui.kit.ReferenceLayoutPresentation(
                com.example.chat.ui.kit.referenceLayoutStyleFor(rootMode),
                com.example.chat.ui.kit.rememberChatyReduceMotion(),
            ),
    ) {
    GlobalTypographyScale {
        com.example.chat.ui.core.system.ChatySystemBarsEffect(ServiceLocator.preferencesController, resolvedTheme.surfaceColor)
        com.example.chat.ui.core.system.ChatyPresenceEffect(
            preferences = ServiceLocator.preferencesController,
            authenticated = { ServiceLocator.apiBackend.currentUser != null },
            publish = { online ->
                ServiceLocator.appScope.launch {
                    runCatching {
                        ServiceLocator.presenceService.setPresence(
                            if (online) com.example.chat.domain.models.PresenceState.online
                            else com.example.chat.domain.models.PresenceState.offline,
                        )
                    }
                }
            },
        )
        val homeStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val navigation = remember { AuthNavigationState() }
        var route by navigation
        // Dart pre-auth Navigator stack: Register is pushed from Welcome or Login, RegisterOrganization from
        // Login or Register; pop returns to whichever pushed it.
        var registerOrigin by remember { mutableStateOf(AuthRoute.Welcome) }
        var orgOrigin by remember { mutableStateOf(AuthRoute.Login) }
        // Email-OTP flow state (auth research flow): the OTP screen serves both
        // registration verification and password reset; the reset code is
        // carried to the new-password screen because the server only validates
        // it at auth/reset-password.
        var otpEmail by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
        var otpDeliveryMessage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
        // A successful password reset requests an explicit login, not session adoption.
        var passwordResetNeedsLogin by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        var otpPurposeVerify by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
        var otpOrigin by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(AuthRoute.ForgotPassword) }
        // Only nonsecret routing context is saved. A reset code is always requested again after death.
        var otpResumePending by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        var otpResumeTenant by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
        var otpResumeBase by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
        var otpResumeUser by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
        fun rememberOtpRoute() {
            otpResumePending = otpEmail.isNotBlank()
            otpResumeTenant = ServiceLocator.apiBackend.config.tenantId
            otpResumeBase = ServiceLocator.apiBackend.config.restApiBaseUrl
            otpResumeUser = if (otpPurposeVerify) ServiceLocator.apiBackend.currentUser?.id.orEmpty() else ""
        }
        // Reset OTP is memory-only. Never write it into Android saved-instance state.
        var resetCode by remember { mutableStateOf("") }
        var pendingRegisterEmail by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
        var emailCodeRoutePending by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf(false)}
        var selectedConversation by remember { mutableStateOf<com.example.chat.domain.models.Conversation?>(null) }
        var selectedInitialMessageId by remember { mutableStateOf<String?>(null) }
        var reauthRoute by remember {mutableStateOf<AuthRoute?>(null)}
        var reauthRoom by remember {mutableStateOf<String?>(null)}
        var reauthNotice by remember {mutableStateOf(false)}
        fun afterAuthentication() {
            // Covers password, email-code and V2 completion routes alike.
            passwordResetNeedsLogin = false
            val api=ServiceLocator.apiBackend
            val origin=api.reauthenticationOrigin
            val sameOwner=com.example.chat.ui.auth.AuthNavigationPolicy.mayResume(origin?.userId,origin?.tenantId,origin?.baseUrl,api.currentUser?.id,api.config.tenantId,api.config.restApiBaseUrl)
            val destination=reauthRoute.takeIf {sameOwner}
            route=destination?.takeUnless {it==AuthRoute.ChatDetail} ?: AuthRoute.Home
            val room=reauthRoom.takeIf {sameOwner && destination==AuthRoute.ChatDetail}
            reauthRoute=null;reauthRoom=null;api.clearReauthenticationOrigin()
            if(room!=null) ServiceLocator.appScope.launch {
                val owner=api.authSnapshot()
                try {api.loadConversations()} catch(_:Exception) {}
                if(api.authSnapshot()===owner) api.conversations.firstOrNull {it.id==room}?.let {
                    selectedConversation=it;api.setActiveConversation(it.id);route=AuthRoute.ChatDetail
                }
            }
        }
        if(reauthNotice) androidx.compose.material3.AlertDialog(onDismissRequest={reauthNotice=false},
            title={androidx.compose.material3.Text("Sign in again")},
            text={androidx.compose.material3.Text(com.example.chat.data.auth.v2.AuthPendingContracts.revokedSessionNotice)},
            confirmButton={androidx.compose.material3.TextButton(onClick={reauthNotice=false;route=AuthRoute.Login}) {androidx.compose.material3.Text("Sign in")}})
        var pendingSettingsDestination by androidx.compose.runtime.saveable.rememberSaveable {
            mutableStateOf<com.example.chat.ui.settings.SettingsDestination?>(null)
        }
        val lockRequired by ServiceLocator.appLock.lockRequired.collectAsStateWithLifecycle()
        com.example.chat.ui.profile.BannerPlaybackRecovery()
        androidx.compose.runtime.LaunchedEffect(route, passwordResetNeedsLogin) {
            val api=ServiceLocator.apiBackend
            if(!passwordResetNeedsLogin && route in listOf(AuthRoute.Login,AuthRoute.Register,AuthRoute.Welcome) &&
                com.example.chat.ui.auth.AuthNavigationPolicy.shouldLeaveAuth(api.isAuthenticated,
                    pendingRegisterEmail.isNotBlank() && route==AuthRoute.Register, api.reauthenticationOrigin!=null)) route=AuthRoute.Home
        }
        val preferencesReady = ServiceLocator.preferencesController.preferencesReady
        val lockEnabled = ServiceLocator.preferencesController.security.isAppLockEnabled
        val lockMethod = ServiceLocator.preferencesController.security.lockMethod
        val protectedRoute = route in setOf(AuthRoute.Home, AuthRoute.ChatDetail, AuthRoute.Security,
            AuthRoute.LockedChats, AuthRoute.HiddenVault, AuthRoute.MessageManagement, AuthRoute.LinkedDevices,
            AuthRoute.Starred, AuthRoute.NewChat, AuthRoute.GlobalSearch, AuthRoute.Notifications)
        var initialLockChecked by remember(rootAccount, preferencesReady, lockEnabled, lockMethod) { mutableStateOf(false) }
        var initialLockCheckFailed by remember(rootAccount, preferencesReady, lockEnabled, lockMethod) { mutableStateOf(false) }
        var initialLockRetry by remember { mutableIntStateOf(0) }
        androidx.compose.runtime.LaunchedEffect(route, rootAccount, preferencesReady, lockEnabled, lockMethod, initialLockRetry) {
            if (!preferencesReady || !protectedRoute || !ServiceLocator.apiBackend.isAuthenticated) return@LaunchedEffect
            initialLockCheckFailed = false
            try {
                val access = ServiceLocator.appLock.checkInitialRouteAccess()
                if (ServiceLocator.apiBackend.authSnapshot() === rootAccount) {
                    initialLockChecked = access != com.example.chat.data.services.AppLockCoordinator.InitialRouteAccess.Unavailable
                    initialLockCheckFailed = !initialLockChecked
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (ServiceLocator.apiBackend.authSnapshot() === rootAccount) initialLockCheckFailed = true
            }
        }
        // No protected subtree is mounted before the restored-session lock check,
        // or while locked. Keep the destination in navigation rather than replace it.
        val initialAccessPending = !preferencesReady ||
            (ServiceLocator.apiBackend.isAuthenticated && lockEnabled && !initialLockChecked)
        val concealProtectedRoute = protectedRoute && ServiceLocator.apiBackend.isAuthenticated &&
            (initialAccessPending || (lockEnabled && lockRequired))
    val heldSendRevision by ServiceLocator.heldSendRevision.collectAsStateWithLifecycle()
    var heldSendIds by remember(rootAccount) { mutableStateOf<List<String>>(emptyList()) }
    var heldSendBusy by remember(rootAccount) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(heldSendRevision, rootAccount, initialAccessPending, lockRequired, protectedRoute) {
        if (!protectedRoute || initialAccessPending || lockRequired || !ServiceLocator.apiBackend.isAuthenticated) {
            heldSendIds = emptyList(); return@LaunchedEffect
        }
        val loaded = runCatching { ServiceLocator.heldSecureSendIds() }.getOrDefault(emptyList())
        if (ServiceLocator.apiBackend.authSnapshot() === rootAccount) heldSendIds = loaded
    }
    if (protectedRoute && !initialAccessPending && !lockRequired && ServiceLocator.apiBackend.isAuthenticated && heldSendIds.isNotEmpty()) {
        androidx.compose.material3.AlertDialog(onDismissRequest = { heldSendIds = emptyList() },
            title = { androidx.compose.material3.Text("Encrypted send needs review") },
            text = { androidx.compose.material3.Text("Membership changed before this queued send was confirmed. It has not been resent. Discard removes this local queued operation so later messages can continue; it does not delete any message already accepted by the server. You can write a fresh message afterward.") },
            confirmButton = { androidx.compose.material3.TextButton(enabled = !heldSendBusy, onClick = {
                val client = heldSendIds.first(); heldSendBusy = true
                deletionRecoveryScope.launch {
                    try { ServiceLocator.discardHeldSecureSend(client, rootAccount); heldSendIds = ServiceLocator.heldSecureSendIds() }
                    catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (_: Exception) { deletionRecoveryNotice = "Queued operation could not be discarded. It remains held; reopen the original account and retry." }
                    finally { heldSendBusy = false }
                }
            }) { androidx.compose.material3.Text("Discard queued operation") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { heldSendIds = emptyList() }) { androidx.compose.material3.Text("Keep for later") } })
    }

        // Previous: androidx.compose.runtime.LaunchedEffect(
        // Previous: route,
        // Previous: ServiceLocator.apiBackend.isAuthenticated,
        // Previous: ServiceLocator.preferencesController.security.isAppLockEnabled,
        // Previous: ServiceLocator.preferencesController.security.lockMethod,
        // Previous: ) {
        // Previous: // Re-run when restored authentication or persisted lock preferences become available.
        // Previous: // A route-only effect could run before either value was restored and never show the lock.
        // Previous: if (route == AuthRoute.Home) ServiceLocator.appLock.scheduleInitialIfNeeded()
        // Previous: }
        // Call media permissions (Dart: flutter_webrtc getUserMedia prompts RECORD_AUDIO/CAMERA itself).
        run {
            val pendingCall = androidx.compose.runtime.remember {
                arrayOfNulls<kotlinx.coroutines.CompletableDeferred<Map<String, Boolean>>>(1)
            }
            val callPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
            ) { result ->
                pendingCall[0]?.complete(result)
                pendingCall[0] = null
            }
            androidx.compose.runtime.DisposableEffect(callPermLauncher) {
                val callPermissionAttached = java.util.concurrent.atomic.AtomicBoolean(true)
                com.example.chat.data.services.CallPermissionGate.requester = { perms ->
                    // val d = kotlinx.coroutines.CompletableDeferred<Map<String, Boolean>>()
                    // pendingCall[0] = d
                    // callPermLauncher.launch(perms.toTypedArray())
                    // d.await()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        if (!callPermissionAttached.get() || pendingCall[0] != null) emptyMap()
                        else {
                            val d = kotlinx.coroutines.CompletableDeferred<Map<String, Boolean>>()
                            pendingCall[0] = d
                            try {
                                callPermLauncher.launch(perms.toTypedArray())
                                // Keep the slot occupied if this caller cancels: an old
                                // native result must never fulfill a later request.
                                d.await()
                            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                            catch (_: Exception) {
                                if (pendingCall[0] === d) pendingCall[0] = null
                                d.complete(emptyMap())
                                emptyMap()
                            }
                        }
                    }
                }
                onDispose {
                    callPermissionAttached.set(false)
                    com.example.chat.data.services.CallPermissionGate.requester = null
                    pendingCall[0]?.complete(emptyMap())
                    pendingCall[0] = null
                }
            }
        }
        androidx.compose.runtime.LaunchedEffect(Unit) { try { ServiceLocator.startBadgeSync() } catch (_: Exception) {} }
        // Message notification tapped: open that chat once signed in and unlocked.
        // Prior room-id-only state did not carry the originating account.
        val notificationRoomOpen by com.example.chat.notifications.ChatyNotifications.pendingRoomOpen.collectAsStateWithLifecycle()
        // androidx.compose.runtime.LaunchedEffect(notificationRoomId, ServiceLocator.apiBackend.isAuthenticated, lockRequired) {
        //     val roomId = notificationRoomId ?: return@LaunchedEffect
        //     val api = ServiceLocator.apiBackend
        //     if (!api.isAuthenticated || lockRequired) return@LaunchedEffect
        //     var conversation = api.conversations.firstOrNull { it.id == roomId }
        //     if (conversation == null) {
        //         try { api.loadConversations() } catch (_: Exception) {}
        //         conversation = api.conversations.firstOrNull { it.id == roomId }
        //     }
        //     com.example.chat.notifications.ChatyNotifications.consumeOpenRoom()
        //     if (conversation != null) {
        //         api.setActiveConversation(conversation.id)
        //         selectedInitialMessageId = null
        //         selectedConversation = conversation
        //         route = AuthRoute.ChatDetail
        //     }
        // }
        //
        androidx.compose.runtime.LaunchedEffect(notificationRoomOpen, rootAccount, initialAccessPending, lockRequired, route) {
            val request = notificationRoomOpen ?: return@LaunchedEffect
            val roomId = request.roomId
            val api = ServiceLocator.apiBackend
            val owner = request.owner
            if (api.authSnapshot() !== owner) {
                com.example.chat.notifications.ChatyNotifications.consumeOpenRoom(request)
                return@LaunchedEffect
            }
            val routeAtStart = route
            fun mayOpen() = api.authSnapshot() === owner && api.isAuthenticated &&
                !initialAccessPending && ServiceLocator.preferencesController.preferencesReady &&
                !ServiceLocator.appLock.lockRequired.value && route == routeAtStart &&
                route in listOf(AuthRoute.Home, AuthRoute.ChatDetail) &&
                com.example.chat.notifications.ChatyNotifications.pendingRoomOpen.value === request
            if (!mayOpen()) return@LaunchedEffect
            var conversation = api.conversations.firstOrNull { it.id == roomId }
            if (conversation == null) {
                try { api.loadConversations() }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { return@LaunchedEffect }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (!mayOpen()) return@LaunchedEffect
                conversation = api.conversations.firstOrNull { it.id == roomId }
            }
            if (!mayOpen()) return@LaunchedEffect
            val target = conversation
            // setActiveConversation starts asynchronous work and has no expected-scope
            // overload. Do not call it under the short synchronous auth-scope lock.
            // This is a pre/post-suspend gate, not atomic scoped activation.
            if (mayOpen()) {
                if (mayOpen()) {
                    com.example.chat.notifications.ChatyNotifications.consumeOpenRoom(request)
                    if (target != null) {
                        api.setActiveConversation(target.id)
                        selectedInitialMessageId = null
                        selectedConversation = target
                        route = AuthRoute.ChatDetail
                    }
                }
            }
        }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            // Dart _AppState.initState: locator<MessageAutomationService>() (30s account sync, gated on a session).
            ServiceLocator.messageAutomation
        }
        // Launcher shortcut tap (static res/xml/shortcuts.xml via MainActivity). Consumed
        // only once the authenticated shell is visible and the app lock is satisfied; the
        // session/TTL/lock matrix lives in LauncherShortcutPolicy (JVM-tested).
        val pendingShortcut by com.example.chat.LauncherShortcutRouter.pending.collectAsStateWithLifecycle()
        androidx.compose.runtime.LaunchedEffect(pendingShortcut, rootAccount, initialAccessPending, lockRequired, route) {
            val p = pendingShortcut ?: return@LaunchedEffect
            if (initialAccessPending) return@LaunchedEffect
            val api = ServiceLocator.apiBackend
            val scope = api.authSnapshot()
            val shellVisible = api.isAuthenticated && when (route) {
                AuthRoute.Home, AuthRoute.ChatDetail, AuthRoute.NewChat,
                AuthRoute.GlobalSearch, AuthRoute.Notifications, AuthRoute.Security,
                AuthRoute.LockedChats, AuthRoute.HiddenVault, AuthRoute.MessageManagement,
                AuthRoute.LinkedDevices, AuthRoute.Starred -> true
                else -> false
            }
            when (com.example.chat.LauncherShortcutPolicy.decide(
                pendingAction = p.action,
                fresh = com.example.chat.LauncherShortcutRouter.isFresh(),
                scopeAllowed = com.example.chat.LauncherShortcutRouter.scopeAllows(scope.userId, scope.generation),
                authenticatedShellVisible = shellVisible,
                lockRequired = lockRequired,
            )) {
                com.example.chat.LauncherShortcutPolicy.Decision.OpenNewChat -> {
                    com.example.chat.LauncherShortcutRouter.consume()
                    route = AuthRoute.NewChat
                }
                com.example.chat.LauncherShortcutPolicy.Decision.OpenCallSettings -> {
                    com.example.chat.LauncherShortcutRouter.consume()
                    pendingSettingsDestination = com.example.chat.ui.settings.SettingsDestination.Calls
                    route = AuthRoute.Home
                }
                com.example.chat.LauncherShortcutPolicy.Decision.Drop ->
                    com.example.chat.LauncherShortcutRouter.consume()
                com.example.chat.LauncherShortcutPolicy.Decision.Wait -> Unit
            }
        }
        var previousLockRequired by remember { mutableStateOf(lockRequired) }
        androidx.compose.runtime.LaunchedEffect(lockRequired) {
            // local_auth stopAuthentication(): a pending prompt never resumes once the lock requirement drops (unlocked
            // another way, or lock disabled). Route changes do not stop it: Security/LockedChats/HiddenVault start
            // their own prompts. Sign-out stops it in the signed-out listener; activity detach in LockPromptHost.
            if (com.example.chat.platform.LockBiometricPolicy.stopOnLockTransition(previousLockRequired, lockRequired)) {
                ServiceLocator.lockBiometrics.stopAuthentication()
            }
            previousLockRequired = lockRequired
        }
        var promptPending by remember { mutableStateOf(false) }
        val gate = remember { GatePrompts() }
        var newChatGroup by remember { mutableStateOf(false) }
        // 0 = QR only (Dart _openQrScreen initialIndex 1, qrOnly), 1 = devices only.
        var linkedDevicesOnly by remember { mutableStateOf(false) }
        var newChatBroadcast by remember { mutableStateOf(false) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
        // Dart AuthChangeEvent.signedOut: reset lock/prompt state and replace the stack
        // with WelcomeScreen (pushAndRemoveUntil).
        androidx.compose.runtime.DisposableEffect(Unit) {
            var wasAuthenticated = ServiceLocator.apiBackend.isAuthenticated
            // val signOutListener: () -> Unit = {
            //     val authenticated = ServiceLocator.apiBackend.isAuthenticated
            //     if (wasAuthenticated && !authenticated) {
            //         pendingSettingsDestination = null
            //         ServiceLocator.notifications.clearAll()
            //         com.example.chat.notifications.ChatyNotifications.clearForSignOut(appContext)
            //     }
            //     wasAuthenticated = authenticated
            //     if (!authenticated &&
            //         (route == AuthRoute.Home || route == AuthRoute.ChatDetail || route == AuthRoute.Security ||
            //             route == AuthRoute.LockedChats ||
            //             route == AuthRoute.HiddenVault || route == AuthRoute.MessageManagement || route == AuthRoute.LinkedDevices ||
            //             route == AuthRoute.NewChat || route == AuthRoute.GlobalSearch || route == AuthRoute.Notifications)
            //     ) {
            //         ServiceLocator.appLock.onSignedOut()
            //         ServiceLocator.lockBiometrics.stopAuthentication()
            //         promptPending = false
            //         if(ServiceLocator.apiBackend.reauthenticationOrigin!=null) {
            //             reauthRoute=route;reauthRoom=selectedConversation?.id;reauthNotice=true
            //         } else {reauthRoute=null;reauthRoom=null}
            //         selectedConversation = null
            //         route = if(reauthNotice) AuthRoute.Login else AuthRoute.Welcome
            //     }
            // }
            //
            val signOutDelivery = RootMainDelivery()
            val signOutListener: () -> Unit = { signOutDelivery.dispatch {
                val authenticated = ServiceLocator.apiBackend.isAuthenticated
                if (wasAuthenticated && !authenticated) {
                    pendingSettingsDestination = null
                    ServiceLocator.notifications.clearAll()
                    com.example.chat.notifications.ChatyNotifications.clearForSignOut(appContext)
                }
                wasAuthenticated = authenticated
                if (!authenticated &&
                    (route == AuthRoute.Home || route == AuthRoute.ChatDetail || route == AuthRoute.Security ||
                        route == AuthRoute.LockedChats ||
                        route == AuthRoute.HiddenVault || route == AuthRoute.MessageManagement || route == AuthRoute.LinkedDevices ||
                        route == AuthRoute.NewChat || route == AuthRoute.GlobalSearch || route == AuthRoute.Notifications)
                ) {
                    ServiceLocator.appLock.onSignedOut()
                    ServiceLocator.lockBiometrics.stopAuthentication()
                    promptPending = false
                    if(ServiceLocator.apiBackend.reauthenticationOrigin!=null) {
                        reauthRoute=route;reauthRoom=selectedConversation?.id;reauthNotice=true
                    } else {reauthRoute=null;reauthRoom=null}
                    selectedConversation = null
                    route = if(reauthNotice) AuthRoute.Login else AuthRoute.Welcome
                }
            } }
            ServiceLocator.apiBackend.addListener(signOutListener)
            onDispose { signOutDelivery.close(); ServiceLocator.apiBackend.removeListener(signOutListener) }
        }
        // Dart _handleSecurityPreferenceChanged: disabling app lock clears pending lock state.
        androidx.compose.runtime.DisposableEffect(Unit) {
            // val prefListener: () -> Unit = {
            //     if (!ServiceLocator.preferencesController.security.isAppLockEnabled) {
            //         ServiceLocator.appLock.onLockDisabled()
            //     }
            // }
            //
            val prefDelivery = RootMainDelivery()
            val prefListener: () -> Unit = { prefDelivery.dispatch {
                if (!ServiceLocator.preferencesController.security.isAppLockEnabled) {
                    ServiceLocator.appLock.onLockDisabled()
                }
            } }
            ServiceLocator.preferencesController.addListener(prefListener)
            onDispose { prefDelivery.close(); ServiceLocator.preferencesController.removeListener(prefListener) }
        }
        // Setup remains available in Settings; never solicit App Lock on signed-in startup.
        androidx.compose.runtime.LaunchedEffect(route, promptPending) {
            if (promptPending && route == AuthRoute.Home) promptPending = false
        }
        Box(Modifier.fillMaxSize()) {
        // Own top/cutout safety once for every route. windowInsetsPadding consumes
        // these insets, so a child safeDrawing app bar does not add them twice.
        // Bottom/IME ownership stays with each route and the navigation shell.
        // R1: measure the window once at the root; screens read
        // LocalChatyWindowMetrics and re-measure on rotate/split/fold.
        com.example.chat.ui.kit.ChatyWindowMetricsProvider {
        androidx.compose.runtime.CompositionLocalProvider(
            com.example.chat.ui.kit.LocalChatFontScale provides com.example.chat.ServiceLocator.chatFontScale.value,
        ) {
        com.example.chat.ui.kit.ChatyPredictiveBackSurface(
            resetKey = rootAccount to route, rootBackdrop = true,
        ) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )) {
        // Dart Navigator.pop for the pre-auth stack (Welcome > Login/Register > Forgot/RegisterOrganization);
        // system Back must follow the same targets as each screen's on-screen back arrow.
        // Previous registration retained inactive: androidx.activity.compose.BackHandler
        com.example.chat.ui.kit.ChatyPredictiveBackHandler(
            enabled = route == AuthRoute.Login || route == AuthRoute.Register ||
                route == AuthRoute.ForgotPassword || route == AuthRoute.RegisterOrganization ||
                route == AuthRoute.OtpVerification || route == AuthRoute.CreateNewPassword,
        ) {
            if (route == AuthRoute.OtpVerification) { otpResumePending = false; resetCode = "" }
            if (route == AuthRoute.CreateNewPassword) resetCode = ""
            route = when (route) {
                AuthRoute.ForgotPassword -> AuthRoute.Login
                AuthRoute.RegisterOrganization -> orgOrigin
                AuthRoute.Register -> registerOrigin
                AuthRoute.OtpVerification -> otpOrigin
                AuthRoute.CreateNewPassword -> AuthRoute.OtpVerification
                else -> AuthRoute.Welcome
            }
        }
        // A page without its own BackHandler still returns to the route that opened
        // it. Nested handlers (sheets, info, settings) below take precedence.
        // Previous registration retained inactive: androidx.activity.compose.BackHandler
        com.example.chat.ui.kit.ChatyPredictiveBackHandler(
            enabled = route !in listOf(AuthRoute.Home, AuthRoute.Splash, AuthRoute.Welcome,
                AuthRoute.Login, AuthRoute.Register, AuthRoute.ForgotPassword, AuthRoute.RegisterOrganization,
                AuthRoute.OtpVerification, AuthRoute.CreateNewPassword),
        ) {
            if (route == AuthRoute.ChatDetail) {
                ServiceLocator.apiBackend.setActiveConversation(null)
                selectedConversation = null
                selectedInitialMessageId = null
            }
            navigation.goBack()
        }
        var v2Workspace by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf(ServiceLocator.apiBackend.config.tenantId)}
        val v2Owner=ServiceLocator.apiBackend.authSnapshot()
        var useLegacyAuth by remember(v2Workspace) { mutableStateOf(false) }
        val v2Flow = remember(v2Owner,v2Workspace,useLegacyAuth) { if(com.example.chat.ReleaseFeatures.AUTH_V2_CONTRACTS && !useLegacyAuth) ServiceLocator.apiBackend.authV2Flow(v2Owner,v2Workspace) else null }
        val authV2Link by com.example.chat.ui.auth.v2.AuthV2LinkRouter.links.collectAsStateWithLifecycle()
        var authLinkNotice by remember { mutableStateOf<String?>(null) }
        androidx.compose.runtime.LaunchedEffect(authV2Link, v2Flow, initialAccessPending, lockRequired) {
            val link = authV2Link ?: return@LaunchedEffect
            if (v2Flow == null || initialAccessPending || lockRequired) return@LaunchedEffect
            try {
                if(link.invite) {
                    com.example.chat.ui.auth.v2.AuthV2LinkRouter.clearVerified()
                    // The token must never go through the unrelated verification-link endpoint.
                    when(val result=v2Flow.verifyInvitation(link.token.orEmpty(),link.workspace)) {
                        is com.example.chat.data.auth.v2.InvitationVerification.Valid->{
                            com.example.chat.ui.auth.v2.AuthV2LinkRouter.acceptVerified(link.token.orEmpty(),result)
                            v2Workspace=result.workspace;route=AuthRoute.Register
                            authLinkNotice="Invitation checked. Complete registration to join the workspace."
                        }
                        com.example.chat.data.auth.v2.InvitationVerification.Expired->authLinkNotice="This invitation has expired. Ask for a new one."
                        com.example.chat.data.auth.v2.InvitationVerification.Redeemed->authLinkNotice="This invitation was already used. Ask for a new one."
                        else->authLinkNotice="This invitation could not be verified. No account settings were changed."
                    }
                } else if (link.token != null) {
                    authLinkNotice = if (v2Flow.confirmVerificationLink(link.token)) "Email verified." else "The link could not be verified."
                } else if(link.workspace != null) {
                    // Read-only server validation before any prefill; no credentials or account switch from a link.
                    val validated = v2Flow.onboarding(link.workspace)
                    v2Workspace=validated.tenantId
                    authLinkNotice = "Workspace: ${validated.workspaceName}."
                    route = AuthRoute.Login
                }
            } catch (cancelled:kotlinx.coroutines.CancellationException) {throw cancelled}
            catch(_:Exception) {authLinkNotice="This link is unavailable or has expired."}
            finally {com.example.chat.ui.auth.v2.AuthV2LinkRouter.consume(link)}
        }
        authLinkNotice?.let { message ->
            androidx.compose.material3.AlertDialog(onDismissRequest={authLinkNotice=null},
                title={androidx.compose.material3.Text("Chaty")},text={androidx.compose.material3.Text(message)},
                confirmButton={androidx.compose.material3.TextButton(onClick={authLinkNotice=null}) {androidx.compose.material3.Text("OK")}})
        }
        val loginScreen: @Composable () -> Unit = {
            // Offline demo entry: debug builds only. A release build ships no path to a
            // synthetic local session (audit: debug tooling in a release build). The
            // release-build emulator smoke test that logs in through this needs a
            // different route once a release build exists.
            val demoLoginEntry: (suspend () -> String)? = if (com.example.chat.BuildConfig.DEBUG) {
                { ServiceLocator.apiBackend.loginDemo().id }
            } else {
                null
            }
            if (v2Flow != null) com.example.chat.ui.auth.v2.AuthV2Host(v2Flow,false,v2Workspace,
                onBack={route=AuthRoute.Welcome},onSignedIn={ServiceLocator.appLock.onSignedIn();afterAuthentication()},onWorkspace={v2Workspace=it},active=route==AuthRoute.Login,onUseExistingForms={useLegacyAuth=true})
            else LoginScreen(
                active = route == AuthRoute.Login,
                checkWorkspace = { workspace ->
                    val data = ServiceLocator.apiBackend.checkOrganization(workspace)
                    com.example.chat.data.api.ApiAuthClient.orgCheckToBanner(data, workspace).first
                },
                onBack = { emailCodeRoutePending=false;route = AuthRoute.Welcome },
                onLoggedIn = { userId ->
                    passwordResetNeedsLogin = false
                    ServiceLocator.appLock.onSignedIn()
                    promptPending = true
                    // Mirrors login_screen.dart: setStoredUserId, then
                    // pushAndRemoveUntil(MainNavigationShell). The chats-home
                    // slice replaces the Home stub destination.
                    ServiceLocator.appScope.launch {
                        ServiceLocator.preferencesStorage.setStoredUserId(userId)
                    }
                    emailCodeRoutePending=false;afterAuthentication()
                },
                onForgotPassword = { route = AuthRoute.ForgotPassword },
                onRegister = { registerOrigin = AuthRoute.Login; route = AuthRoute.Register },
                onRegisterOrganization = { orgOrigin = AuthRoute.Login; route = AuthRoute.RegisterOrganization },
                loadSavedTenant = {
                    ServiceLocator.apiBackend.config.getSavedTenantId() to
                        ServiceLocator.apiBackend.config.isUsingDefaultTenant
                },
                requestEmailCode = { email, tenant, isDefaultTenant ->
                    com.example.chat.ServiceLocator.apiBackend.requestEmailLoginCode(email, tenant, isDefaultTenant)
                },
                onCodeResumeState={emailCodeRoutePending=it},
                saveEmailAttempt={ServiceLocator.apiBackend.emailCodeResume(it)},
                restoreEmailAttempt={ServiceLocator.apiBackend.restoreEmailCode(it)},
                verifyEmailCode = { attempt, code ->
                    com.example.chat.ServiceLocator.apiBackend.verifyEmailLoginCode(attempt, code).id
                },
                login = { identifier, password, tenant, isDefaultTenant ->
                    val user = ServiceLocator.apiBackend.login(identifier, password, tenant, isDefaultTenant)
                    user.id
                },
                // Wired only in debug builds; loginDemo owns all fail-closed
                // real-credential guards, and this keeps it unreachable in release.
                demoLogin = demoLoginEntry,
            )
        }
        val registerScreen: @Composable () -> Unit = {
            if (v2Flow != null) com.example.chat.ui.auth.v2.AuthV2Host(v2Flow,true,v2Workspace,
                onBack={route=registerOrigin},onSignedIn={ServiceLocator.appLock.onSignedIn();afterAuthentication()},onWorkspace={v2Workspace=it},active=route==AuthRoute.Register,onUseExistingForms={useLegacyAuth=true})
            else com.example.chat.ui.auth.RegisterScreen(
                active = route == AuthRoute.Register,
                onBack = { route = registerOrigin },
                onRegistered = { userId, _ ->
                    ServiceLocator.appLock.onSignedIn()
                    promptPending = true
                    ServiceLocator.appScope.launch {
                        ServiceLocator.preferencesStorage.setStoredUserId(userId)
                    }
                    // The registration already sent a verification code: land
                    // on the OTP screen (skippable — verification is a nudge,
                    // not a gate, per the locked OTP defaults).
                    otpDeliveryMessage = ServiceLocator.apiBackend.registrationVerificationMessage
                    otpEmail = pendingRegisterEmail
                    otpPurposeVerify = true
                    otpOrigin = AuthRoute.Register
                    rememberOtpRoute()
                    route = if (pendingRegisterEmail.isBlank()) AuthRoute.Home else AuthRoute.OtpVerification
                },
                onRegisterOrganization = { orgOrigin = AuthRoute.Register; route = AuthRoute.RegisterOrganization },
                loadSavedTenant = {
                    ServiceLocator.apiBackend.config.getSavedTenantId() to
                        ServiceLocator.apiBackend.config.isUsingDefaultTenant
                },
                register = { email, username, password, phoneNumber, tenant, isDefaultTenant ->
                    // Dart _handleRegister: apply the tenant selection, then
                    // ApiBackendService.register sends required contact phone too;
                    // the display name arrives in the server response.
                    if (isDefaultTenant) {
                        ServiceLocator.apiBackend.config.setTenantId(null, useDefault = true)
                    } else if (!tenant.isNullOrBlank()) {
                        ServiceLocator.apiBackend.config.setTenantId(tenant, useDefault = false)
                    }
                    pendingRegisterEmail = email.trim()
                    val user = ServiceLocator.apiBackend.register(email, username, password, phoneNumber)
                    user.id to user.displayName
                },
                registerWithPhone = { email, username, password, phoneNumber, tenant, isDefaultTenant, proof ->
                    if (isDefaultTenant) ServiceLocator.apiBackend.config.setTenantId(null, useDefault = true)
                    else if (!tenant.isNullOrBlank()) ServiceLocator.apiBackend.config.setTenantId(tenant, useDefault = false)
                    pendingRegisterEmail = email.trim()
                    val user = ServiceLocator.apiBackend.register(email, username, password, phoneNumber, phoneProof = proof)
                    user.id to user.displayName
                },
                checkUsernameAvailability = { username, tenant, isDefaultTenant ->
                    val result = ServiceLocator.apiBackend.registrationUsernameAvailability(username, tenant, isDefaultTenant)
                    check(result.valid) { result.reason ?: "Invalid username." }
                    if (result.available) com.example.chat.ui.auth.UsernameAvailabilityLogic.Probe.Available
                    else com.example.chat.ui.auth.UsernameAvailabilityLogic.Probe.Taken
                },
                checkOrganization = { workspace ->
                    val data = ServiceLocator.apiBackend.checkOrganization(workspace)
                    val (name, allow) = com.example.chat.data.api.ApiAuthClient.orgCheckToBanner(data, workspace)
                    com.example.chat.ui.auth.OrgCheckResult(name, allow)
                },
            )
        }
        val forgotScreen: @Composable () -> Unit = {
            com.example.chat.ui.auth.ForgotPasswordScreen(
                onBack = { route = AuthRoute.Login },
                // Dart prefers ApiBackendService.forgotPassword when registered
                // (it is, in locator) over the Supabase path.
                sendRecovery = { email -> ServiceLocator.apiBackend.forgotPassword(email) },
                onSent = { email ->
                    otpDeliveryMessage = null
                    otpEmail = email
                    otpPurposeVerify = false
                    otpOrigin = AuthRoute.ForgotPassword
                    rememberOtpRoute()
                    route = AuthRoute.OtpVerification
                },
            )
        }
        val otpScreen: @Composable () -> Unit = {
            com.example.chat.ui.auth.OtpVerificationScreen(
                email = otpEmail,
                deliveryMessage = otpDeliveryMessage,
                purpose = if (otpPurposeVerify) com.example.chat.ui.auth.OtpPurpose.VerifyEmail
                    else com.example.chat.ui.auth.OtpPurpose.ResetPassword,
                onBack = { otpResumePending = false; resetCode = ""; route = otpOrigin },
                verify = { code ->
                    // VerifyEmail only: confirm marks the address verified
                    // server-side; mirror the flag locally so the home banner
                    // disappears without a fresh login.
                    ServiceLocator.apiBackend.confirmEmailVerification(otpEmail, code)
                    ServiceLocator.apiBackend.markEmailVerified()
                },
                resend = {
                    if (otpPurposeVerify) ServiceLocator.apiBackend.sendEmailVerification(otpEmail)
                    else ServiceLocator.apiBackend.forgotPassword(otpEmail)
                },
                onVerified = { code ->
                    if (otpPurposeVerify) {
                        otpResumePending = false
                        route = AuthRoute.Home
                    } else {
                        resetCode = code
                        route = AuthRoute.CreateNewPassword
                    }
                },
                onSkip = if (otpPurposeVerify) ({ pendingRegisterEmail="";otpResumePending = false; route = AuthRoute.Home }) else null,
            )
        }
        val createNewScreen: @Composable () -> Unit = {
            val resetCtx = androidx.compose.ui.platform.LocalContext.current
            com.example.chat.ui.auth.CreateNewPasswordScreen(
                email = otpEmail,
                onBack = { resetCode = ""; route = AuthRoute.OtpVerification },
                submitNewPassword = { newPassword ->
                    ServiceLocator.apiBackend.resetPasswordWithCode(otpEmail, resetCode, newPassword)
                    // Reset is complete. Never reuse the new password for an implicit login,
                    // switch workspace, or remove an unrelated saved account here.
                    passwordResetNeedsLogin = true
                    // Previous: // Research 4a.6: sign straight back in with the new password
                    // Previous: // instead of dropping the user on the login form. The reset
                    // Previous: // revoked every session, so this fresh login is also what
                    // Previous: // restores the app to a working authenticated state.
                    // Previous: // (null, false): keep the tenant the user already signed in
                    // Previous: // with — the reset must not clobber a custom workspace.
                    // Previous: val user = ServiceLocator.apiBackend.login(otpEmail, newPassword, null, false)
                    // Previous: ServiceLocator.appLock.onSignedIn()
                    // Previous: promptPending = true
                    // Previous: ServiceLocator.appScope.launch {
                    // Previous: ServiceLocator.preferencesStorage.setStoredUserId(user.id)
                    // Previous: }
                },
                showSuccess = { msg ->
                    android.widget.Toast.makeText(resetCtx, msg, android.widget.Toast.LENGTH_SHORT).show()
                },
                // Previous completion destination: AuthRoute.Home (after automatic login).
                onPasswordUpdated = {
                    resetCode = ""; otpResumePending = false; pendingRegisterEmail = ""
                    emailCodeRoutePending = false; passwordResetNeedsLogin = true; route = AuthRoute.Login
                },
            )
        }
        val orgScreen: @Composable () -> Unit = {
            com.example.chat.ui.auth.RegisterOrganizationScreen(
                active=route==AuthRoute.RegisterOrganization,
                onBack = { route = orgOrigin },
                onRegistered = { userId, regOrgId, regOrgName ->
                    // Subscription step hidden until an order backend exists:
                    // a new workspace goes straight to Home.
                    ServiceLocator.appLock.onSignedIn()
                    promptPending = true
                    ServiceLocator.appScope.launch {
                        ServiceLocator.preferencesStorage.setStoredUserId(userId)
                    }
                    route = AuthRoute.Home
                },
                registerOrganization = { tenantId, orgName, adminUser, adminEmail, adminPass, adminFull, allowReg ->
                    val (user, orgId, orgNameResolved) = ServiceLocator.apiBackend.registerOrganization(
                        tenantId = tenantId,
                        organizationName = orgName,
                        adminUsername = adminUser,
                        adminEmail = adminEmail,
                        adminPassword = adminPass,
                        adminFullName = adminFull,
                        allowUserRegistration = allowReg,
                    )
                    Triple(user.id, orgId, orgNameResolved)
                },
            )
        }
        // Tasks editor/detail/draft state is hoisted to AppRoot level, NOT kept in the tasks
        // destination: the navigation shell swaps composable branches on rotation (width-driven
        // rail), which disposes the destination subtree and re-enters it at a new composition
        // position, and position-scoped rememberSaveable state is then lost (editor sheet and
        // typed draft vanished on rotation; capture 40760917570). At this position the maps
        // survive shell branch swaps as intended. Editor/detail state survives configuration
        // changes (font scale, rotation) via saveable task IDs, quarantined PER ACCOUNT: an
        // entry written under account A is never read, rendered, resolved, or cleared under
        // account B. ChatTask is not saveable, so IDs resolve against the controller's
        // current-account snapshot.
        var detailTaskIds by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Map<String, String>>(emptyMap()) }
        var editorOpenByAccount by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
        var editorTaskIds by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Map<String, String>>(emptyMap()) }
        // Draft safety cache (this activity only): once an edit target has resolved, keep its
        // last object per account so a mid-edit server-side delete can never silently drop
        // the sheet or its unsaved draft.
        var lastResolvedEditorByAccount by remember { mutableStateOf<Map<String, com.example.chat.domain.models.ChatTask>>(emptyMap()) }
        // Typed unsaved drafts, quarantined per account+task: returning to account A restores
        // A's in-progress text, B never sees it. Bundle-safe string maps only. Keyed "<account>|<taskId|new>".
        var editorDrafts by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Map<String, Map<String, String>>>(emptyMap()) }
        // TAS-ENTRY-1 (Bandi 2026-11-17): the Create Task sheet opens only from an
        // explicit add action; entry always shows the list. editorOpenByAccount is
        // rememberSaveable, so a create-open flag (open, no task id) survived process
        // death and re-opened the blank sheet on the next cold start. Once per
        // process, drop restored CREATE-open flags for every account; typed drafts
        // stay in editorDrafts and are still offered on the next explicit add.
        // Edit sessions (task id present) and all in-process restores (rotation,
        // rail branch swaps - capture 40760917570) are untouched.
        // Prior behavior, retained for reference: a create-open flag restored from
        // a dead process re-opened the blank Create Task sheet on entry.
        remember {
            if (!tasksCreateRestoreSanitized) {
                tasksCreateRestoreSanitized = true
                editorOpenByAccount.keys
                    .filter { key -> editorOpenByAccount[key] == true && editorTaskIds[key] == null }
                    .forEach { key -> editorOpenByAccount = editorOpenByAccount - key }
            }
            true
        }
        GlobalRouteLayers {
        // Keep the Starred concealment decision across route exits for this exact auth owner.
        // No token is copied or credential/session state mutated here.
        val starredSessionOwner = ServiceLocator.apiBackend.authSnapshot()
        var starAuthenticationRequired by remember(starredSessionOwner) { mutableStateOf(false) }
        if (concealProtectedRoute) {
            Box(Modifier.fillMaxSize().background(Color(resolvedTheme.backgroundColor)), contentAlignment = Alignment.Center) {
                if (initialLockCheckFailed) androidx.compose.material3.TextButton(onClick = { initialLockRetry++ }) {
                    Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.startup_retry))
                }
            }
        } else when (route) {
            AuthRoute.Splash -> SplashScreen(
                routeToHome = {
                    // Mirrors splash_screen.dart: backend.initialize() best-effort,
                    // then route on authentication state.
                    // Cold-start fix: initialize()/restore() do blocking Keystore and
                    // encrypted-preferences I/O (session + multi-account registry).
                    // That work must never run on the main thread: a slow or stuck
                    // Keystore there froze every updated install on the splash, and
                    // the 20 s splash timeout could not fire because the timeout
                    // itself needs the main thread. Dispatchers.IO keeps the first
                    // frame responsive and lets the timeout genuinely bound the wait.
                    try {
                        // Detached probe: awaiting it is cancellable even if a
                        // Keystore call blocks. A timeout must reach the Retry UI.
                        // withContext(IO) would still wait for blocked work to exit.
                        ServiceLocator.appScope.async(kotlinx.coroutines.Dispatchers.IO) {
                            ServiceLocator.apiBackend.initialize()
                            // If the cold-start bootstrap's initialize() failed,
                            // its post-init tail never ran; run it after this
                            // successful retry (idempotent - runs once overall).
                            ServiceLocator.runApiBackendPostInitTail()
                            ServiceLocator.sessionManager.restore()
                        }.await()
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        // Previously ignored: keep Splash visible with Retry instead
                        // of treating an unreadable secure session as signed out.
                        // Authentication remains the source of truth.
                        throw com.example.chat.data.api.ApiSessionStorageException(
                            com.example.chat.data.api.ApiSessionStorageFailure.SECURE_STORAGE_UNAVAILABLE,
                            failure,
                        )
                    }
                    // Facade precedence (backend_service.dart): a live REST
                    // (ApiBackendService) session also counts as authenticated.
                    ServiceLocator.sessionManager.currentUserId() != null ||
                        ServiceLocator.apiBackend.isAuthenticated
                },
                onRoute = { isAuthed ->
                    // Dart pushes MainNavigationShell when authenticated; the
                    // chats-home slice replaces the Home stub destination.
                    val api = ServiceLocator.apiBackend
                    val resumeOtp = com.example.chat.ui.auth.AuthFormPolicy.canResumeOtp(
                        otpResumePending, otpEmail, otpResumeTenant, api.config.tenantId,
                        otpResumeBase, api.config.restApiBaseUrl, otpPurposeVerify, isAuthed,
                        otpResumeUser, api.currentUser?.id)
                    // Always return to empty-code OTP, never directly to a reset form with a saved code.
                    route = if (passwordResetNeedsLogin) AuthRoute.Login else if (resumeOtp) AuthRoute.OtpVerification else if (isAuthed) AuthRoute.Home else if(emailCodeRoutePending) AuthRoute.Login else AuthRoute.Welcome
                    if (!resumeOtp) otpResumePending = false
                },
            )
            AuthRoute.Welcome -> WelcomeScreen(
                onLogin = { route = AuthRoute.Login },
                onRegister = { registerOrigin = AuthRoute.Welcome; route = AuthRoute.Register },
            )
            AuthRoute.OtpVerification -> otpScreen()
            AuthRoute.CreateNewPassword -> createNewScreen()
            AuthRoute.Login, AuthRoute.Register, AuthRoute.ForgotPassword, AuthRoute.RegisterOrganization -> {
                // Dart keeps each pushed-under screen (and its form state) alive: Login under Register/Forgot/
                // RegisterOrganization, Register under RegisterOrganization. State is in-memory only (no saved
                // instance state), so passwords are never persisted.
                val showLogin = route == AuthRoute.Login || route == AuthRoute.ForgotPassword ||
                    (route == AuthRoute.Register && registerOrigin == AuthRoute.Login) ||
                    (route == AuthRoute.RegisterOrganization &&
                        (orgOrigin == AuthRoute.Login || (orgOrigin == AuthRoute.Register && registerOrigin == AuthRoute.Login)))
                val showRegister = route == AuthRoute.Register ||
                    (route == AuthRoute.RegisterOrganization && orgOrigin == AuthRoute.Register)
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    if (showLogin) PreAuthLayer(route == AuthRoute.Login, loginScreen)
                    if (showRegister) PreAuthLayer(route == AuthRoute.Register, registerScreen)
                    if (route == AuthRoute.ForgotPassword) PreAuthLayer(true, forgotScreen)
                    if (route == AuthRoute.RegisterOrganization) PreAuthLayer(true, orgScreen)
                }
            }
            AuthRoute.Home -> homeStateHolder.SaveableStateProvider("home") { run {
                if (!lockRequired) ServiceLocator.apiBackend.currentUser?.let { user ->
                    com.example.chat.ui.core.components.auth.AuthWelcomeTour(
                        ServiceLocator.apiBackend.config.tenantId + ":" + user.id, user.displayName)
                }
                // R7 (responsive plan): at expanded width Home is list pane + open
                // chat pane; a row tap keeps the app on Home and fills the pane.
                val windowMetrics = com.example.chat.ui.kit.LocalChatyWindowMetrics.current
                val expandedListDetail = com.example.chat.ui.kit.ChatyAdaptiveLogic.isListDetail(windowMetrics.widthDp)
                // Shrinking below expanded while a pane chat is open hands the chat
                // to the full-screen ChatDetail route so it is not silently lost.
                androidx.compose.runtime.LaunchedEffect(expandedListDetail) {
                    if (!expandedListDetail && selectedConversation != null) {
                        route = AuthRoute.ChatDetail
                    }
                }
                // Observe ApiBackendService chat state (listener -> recompose).
                var chatRevision by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                androidx.compose.runtime.DisposableEffect(Unit) {
                    // val listener: () -> Unit = { chatRevision++ }
                    val delivery = RootMainDelivery()
                    val listener: () -> Unit = { delivery.dispatch { chatRevision++ } }
                    ServiceLocator.apiBackend.addListener(listener)
                    onDispose { delivery.close(); ServiceLocator.apiBackend.removeListener(listener) }
                }
                // Capture in the listener-invalidated scope. Nested destination lambdas must
                // capture this model instead of re-reading a non-observable service getter.
                val homeProfile = chatRevision.let { ServiceLocator.apiBackend.currentUser?.let(::toDomainUser) }
                // Previous invalidation-only read: @Suppress("UNUSED_EXPRESSION") chatRevision
                // Auth invalidation: recompose Home synchronously on ANY account
                // transition (listener fires under the transition lock), so the
                // per-account quarantine keys re-read immediately instead of
                // depending on chat-plane load timing.
                var authRevision by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                androidx.compose.runtime.DisposableEffect(Unit) {
                    // val authListener: (com.example.chat.data.api.ApiAccountScope) -> Unit = { authRevision++ }
                    val delivery = RootMainDelivery()
                    val authListener: (com.example.chat.data.api.ApiAccountScope) -> Unit = { delivery.dispatch { authRevision++ } }
                    ServiceLocator.apiBackend.addAuthScopeListener(authListener)
                    onDispose { delivery.close(); ServiceLocator.apiBackend.removeAuthScopeListener(authListener) }
                }
                @Suppress("UNUSED_EXPRESSION") authRevision
                // chats destination content
                // (ChatsHomeScreen below)
                val shellColors = remember(resolvedTheme) {
                    com.example.chat.ui.core.theme.ChatyColors(resolvedTheme)
                }
                var settingsNotice by remember { mutableStateOf<String?>(null) }
                var showCallPicker by remember { mutableStateOf(false) }
                var storyCapture by remember {
                    mutableStateOf<kotlinx.coroutines.CompletableDeferred<com.example.chat.ui.updates.CapturedStoryMedia?>?>(null)
                }
                var showCenterEffects by remember { mutableStateOf(false) }
                var createTaskTick by remember { mutableIntStateOf(0) }
                // TAS-SEARCH-1: top-bar search on the Tasks destination focuses the in-page task
                // search instead of opening global chat search (Bandi 2026-11-17).
                var taskSearchTick by remember { mutableIntStateOf(0) }
                // Last FAB tick already consumed; stops a stale tick reopening the modal when Tasks is re-entered.
                var handledCreateTaskTick by remember { mutableIntStateOf(0) }
                var shellRev by remember { mutableIntStateOf(0) }
                val shellCtx = androidx.compose.ui.platform.LocalContext.current
                androidx.compose.runtime.DisposableEffect(Unit) {
                    // val l: () -> Unit = { shellRev++ }
                    val delivery = RootMainDelivery()
                    val l: () -> Unit = { delivery.dispatch { shellRev++ } }
                    ServiceLocator.preferencesController.addListener(l)
                    ServiceLocator.templateController.addListener(l)
                    ServiceLocator.appearanceVariantController.addListener(l)
                    onDispose { delivery.close();
                        ServiceLocator.preferencesController.removeListener(l)
                        ServiceLocator.templateController.removeListener(l)
                        ServiceLocator.appearanceVariantController.removeListener(l)
                    }
                }
                @Suppress("UNUSED_EXPRESSION") shellRev
                val shellToast: (String) -> Unit = {
                    android.widget.Toast.makeText(shellCtx, it, android.widget.Toast.LENGTH_SHORT).show()
                }
                // ChatyCameraCaptureScreen.open(story): a suspend seam completed by the camera dialog below.
                val captureStory: suspend () -> com.example.chat.ui.updates.CapturedStoryMedia? = {
                    val d = kotlinx.coroutines.CompletableDeferred<com.example.chat.ui.updates.CapturedStoryMedia?>()
                    storyCapture = d
                    d.await()
                }
                val publishStory: suspend (com.example.chat.ui.updates.CapturedStoryMedia) -> Unit = { m ->
                    ServiceLocator.statusService.publishMediaBytes(
                        bytes = m.bytes, displayName = "chaty_story.jpg", mediaType = "image",
                        text = m.caption, mimeType = "image/jpeg",
                    )
                }
                var settingsSub by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<com.example.chat.ui.settings.SettingsDestination?>(null) }
                var pushedSettings by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedProfile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                val rootPhoto = rememberRootProfilePhoto()
                var pushedEditProfile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedMessageManagement by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedScheduled by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedAutoReply by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedAccount by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedUniversalAppearance by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedComponentStyles by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedThemeStudio by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedTasks by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedUpdates by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedAppIcon by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedSettingsSearch by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedNetworkUsage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var pushedDataUsage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var accountSwitcherOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                var accountRecentsOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                val inactiveAccountAlert by com.example.chat.notifications.ChatyNotifications.pendingAccountAlert.collectAsStateWithLifecycle()
                androidx.compose.runtime.LaunchedEffect(inactiveAccountAlert, lockRequired) {
                    val hash = inactiveAccountAlert ?: return@LaunchedEffect
                    if (lockRequired) return@LaunchedEffect
                    if (ServiceLocator.apiBackend.multiAccount.accounts().any { it.accountHash == hash }) {
                        // Existing account picker only. User chooses whether to switch.
                        accountSwitcherOpen = true
                    }
                    com.example.chat.notifications.ChatyNotifications.pendingAccountAlert.value = null
                }
                val accountCallRoute by com.example.chat.notifications.ChatyNotifications.pendingAccountCall.collectAsStateWithLifecycle()
                var waitingCallChoice by remember { mutableStateOf<com.example.chat.notifications.ChatyNotifications.AccountCallRoute?>(null) }
                var accountCallBusy by remember { mutableStateOf(false) }
                suspend fun answerAccountCall(route: com.example.chat.notifications.ChatyNotifications.AccountCallRoute, endCurrent: Boolean) {
                    if (accountCallBusy || lockRequired) return
                    accountCallBusy = true
                    try {
                        if (!ServiceLocator.hasPendingAccountCall(route.accountHash, route.callId)) {
                            settingsNotice = "That waiting call has ended or expired."
                            return
                        }
                        val api = ServiceLocator.apiBackend
                        val currentCall = ServiceLocator.callSignaling.currentSession
                        if (currentCall != null && !currentCall.state.isTerminal && currentCall.callId != route.callId) {
                            if (!endCurrent) { waitingCallChoice = route; return }
                            ServiceLocator.callSignaling.endCall("user_end_and_answer")
                            val ended = kotlinx.coroutines.withTimeoutOrNull(2_000) {
                                while (ServiceLocator.callSignaling.currentSession?.let { it.callId == currentCall.callId && !it.state.isTerminal } == true) kotlinx.coroutines.delay(20)
                                true
                            } ?: false
                            if (!ended) { settingsNotice = "The current call has not ended yet. The waiting call was not answered."; return }
                        }
                        val target = api.multiAccount.accounts().firstOrNull { it.accountHash == route.accountHash && !it.sessionExpired }
                            ?: run { settingsNotice = "Sign in to that account again before answering its call."; return }
                        when (api.switchToAccount(target.accountKey)) {
                            is com.example.chat.data.api.ApiBackendService.AccountSwitchResult.Switched,
                            is com.example.chat.data.api.ApiBackendService.AccountSwitchResult.AlreadyActive -> {
                                settingsSub = null; pushedSettings = false; accountSwitcherOpen = false; accountRecentsOpen = false
                                val owner = api.authSnapshot()
                                ServiceLocator.replayAccountCallInbox(route.accountHash)
                                if (api.authSnapshot() === owner && ServiceLocator.callSignaling.currentSession?.callId == route.callId)
                                    com.example.chat.notifications.ChatyNotifications.requestCallAction(com.example.chat.notifications.ChatyNotifications.PendingCallAction(route.callId, true, owner))
                            }
                            else -> { settingsNotice = "Could not switch to the waiting call's account. The call was not answered." }
                        }
                    } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                    catch (_: Exception) { settingsNotice = "Could not answer the waiting call. Please try again if it is still ringing." }
                    finally { accountCallBusy = false }
                }
                androidx.compose.runtime.LaunchedEffect(accountCallRoute, lockRequired) {
                    val route = accountCallRoute ?: return@LaunchedEffect
                    if (lockRequired) return@LaunchedEffect
                    com.example.chat.notifications.ChatyNotifications.pendingAccountCall.value = null
                    answerAccountCall(route, false)
                }
                waitingCallChoice?.let { route ->
                    androidx.compose.material3.AlertDialog(onDismissRequest = { if (!accountCallBusy) waitingCallChoice = null },
                        title = { androidx.compose.material3.Text("Another call is waiting") },
                        text = { androidx.compose.material3.Text("Your current call stays connected until you choose. Hold and answer is not available until independent call connections are ready.") },
                        confirmButton = { androidx.compose.material3.TextButton(enabled = !accountCallBusy, onClick = {
                            scope.launch { waitingCallChoice = null; answerAccountCall(route, true) }
                        }) { androidx.compose.material3.Text("End current and answer") } },
                        dismissButton = { androidx.compose.material3.TextButton(enabled = !accountCallBusy, onClick = {
                            scope.launch {
                                accountCallBusy = true
                                try {
                                    if (ServiceLocator.declinePendingAccountCall(route.accountHash, route.callId)) waitingCallChoice = null
                                    else settingsNotice = "The waiting call could not be declined. It may have ended, or the connection is unavailable."
                                } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                                catch (_: Exception) { settingsNotice = "Could not decline the waiting call. Your current call is unchanged." }
                                finally { accountCallBusy = false }
                            }
                        }) { androidx.compose.material3.Text("Decline waiting call") } })
                }
                var splitChatState by androidx.compose.runtime.saveable.rememberSaveable(ServiceLocator.apiBackend.currentAccountKey(), stateSaver = com.example.chat.ui.split.SplitChatSessionState.Saver) {
                    mutableStateOf(com.example.chat.ui.split.SplitChatSessionState())
                }
                var homeToolRequest by remember(rootAccount) {
                    mutableStateOf<com.example.chat.ui.chats.home.HomeToolRequest?>(null)
                }
                var homeToolDestinationReady by remember(rootAccount) { mutableStateOf(false) }
                val availableHomeTools = buildSet {
                    add(com.example.chat.ui.settings.SettingsDestination.HomeViewOptions)
                    add(com.example.chat.ui.settings.SettingsDestination.HomeScratchpad)
                    add(com.example.chat.ui.settings.SettingsDestination.HomeSavedViews)
                    add(com.example.chat.ui.settings.SettingsDestination.HomeRecentViews)
                    add(com.example.chat.ui.settings.SettingsDestination.HomeKeyboardShortcuts)
                    add(com.example.chat.ui.settings.SettingsDestination.HomeAppearanceCheck)
                    add(com.example.chat.ui.settings.SettingsDestination.HomeCatchUpGuide)
                    val home = ServiceLocator.preferencesController.home
                    if (home.menuShowNewActions) add(com.example.chat.ui.settings.SettingsDestination.HomeNewGroup)
                    if (home.showCameraIcon) add(com.example.chat.ui.settings.SettingsDestination.HomeCameraEffects)
                    if (home.showDesktopIcon) add(com.example.chat.ui.settings.SettingsDestination.HomeQrScan)
                    if (home.showIconAddAccount) add(com.example.chat.ui.settings.SettingsDestination.HomeAccountSettings)
                    if (home.themesEnabled) add(com.example.chat.ui.settings.SettingsDestination.HomeToggleBrightness)
                }
                val openHomeTool: (String) -> Unit = { destination ->
                    if (ServiceLocator.apiBackend.authSnapshot() === rootAccount && availableHomeTools.any { it.name == destination }) {
                        homeToolDestinationReady = false
                        homeToolRequest = com.example.chat.ui.chats.home.HomeToolRequest(destination, rootAccount)
                        settingsSub = null
                        pushedSettings = false
                        pushedSettingsSearch = false
                        pushedProfile = false
                    }
                }
                val settingsNavigate: (com.example.chat.ui.settings.SettingsDestination) -> Unit = { dest ->
                    // Receiver is supplied by the paired Home-tool patch. These dispatch to
                    // existing Home actions, keeping their session/account owner intact.
                    if (dest in setOf(
                        com.example.chat.ui.settings.SettingsDestination.HomeViewOptions,
                        com.example.chat.ui.settings.SettingsDestination.HomeScratchpad,
                        com.example.chat.ui.settings.SettingsDestination.HomeSavedViews,
                        com.example.chat.ui.settings.SettingsDestination.HomeRecentViews,
                        com.example.chat.ui.settings.SettingsDestination.HomeKeyboardShortcuts,
                        com.example.chat.ui.settings.SettingsDestination.HomeAppearanceCheck,
                        com.example.chat.ui.settings.SettingsDestination.HomeCatchUpGuide,
                        com.example.chat.ui.settings.SettingsDestination.HomeNewGroup,
                        com.example.chat.ui.settings.SettingsDestination.HomeCameraEffects,
                        com.example.chat.ui.settings.SettingsDestination.HomeQrScan,
                        com.example.chat.ui.settings.SettingsDestination.HomeAccountSettings,
                        com.example.chat.ui.settings.SettingsDestination.HomeToggleBrightness,
                    )) {
                        openHomeTool(dest.name)
                    } else if (dest == com.example.chat.ui.settings.SettingsDestination.NetworkUsage) {
                        pushedNetworkUsage = true
                    } else if (dest == com.example.chat.ui.settings.SettingsDestination.DataUsage) {
                        pushedDataUsage = true
                    } else if (dest == com.example.chat.ui.settings.SettingsDestination.Security) {
                        route = AuthRoute.Security
                    } else if (dest == com.example.chat.ui.settings.SettingsDestination.SearchSettings) {
                        // Dart: showSearch(SettingsSearchDelegate(allSettings: _searchIndex())).
                        pushedSettingsSearch = true
                    } else if (dest == com.example.chat.ui.settings.SettingsDestination.Automation) {
                        // Dart settings_root_screen: 'Message Automation & Scheduler' -> MessageManagementPage.
                        pushedMessageManagement = true
                    } else if (dest == com.example.chat.ui.settings.SettingsDestination.EditProfile) {
                        // Dart: ProfileEditScreen.open(context, dataStore).
                        pushedEditProfile = true
                    } else if (dest == com.example.chat.ui.settings.SettingsDestination.LinkedDevices ||
                        dest == com.example.chat.ui.settings.SettingsDestination.QrCode) {
                        linkedDevicesOnly = dest == com.example.chat.ui.settings.SettingsDestination.LinkedDevices
                        route = AuthRoute.LinkedDevices
                    } else if (dest in com.example.chat.ui.settings.hostedSettingsDestinations) {
                        settingsSub = dest
                    } else {
                        settingsNotice = dest.name
                    }
                }
                androidx.compose.runtime.LaunchedEffect(pendingSettingsDestination) {
                    val pending = pendingSettingsDestination ?: return@LaunchedEffect
                    settingsSub = pending
                    pushedSettings = true
                    pendingSettingsDestination = null
                }
                val shellHome = ServiceLocator.preferencesController.home
                val shellPrefsCtl = ServiceLocator.preferencesController
                val shellPrivacy = shellPrefsCtl.privacy
                // User directive: Tasks/Updates hidden from the rail remain reachable
                // from the home header overflow menu as pushed full screens (no live
                // preview - the real destination content). The destination bodies are
                // shared between the pager branch and the pushed overlay.
                val tasksDestinationContent: @Composable () -> Unit = {
                val controller = ServiceLocator.tasksController
                var tasksRevision by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                // val tasksAccountKey = ServiceLocator.apiBackend.currentUser?.id ?: ""
                val tasksOwner = ServiceLocator.apiBackend.authSnapshot()
                // Stable nonsecret tuple; no session token in saved state.
                val tasksAccountKey = org.json.JSONArray(listOf(tasksOwner.baseUrl.trimEnd('/'), tasksOwner.tenantId, tasksOwner.userId.orEmpty())).toString()
                // fun editorDraftKey(taskId: String?) = tasksAccountKey + "|" + (taskId ?: "new")
                fun editorDraftKey(taskId: String?) = org.json.JSONArray(listOf(tasksAccountKey, taskId != null, taskId.orEmpty())).toString()
                fun storeEditorDraft(taskId: String?, d: com.example.chat.ui.tasks.TaskDraftValues) {
                    editorDrafts = editorDrafts + (editorDraftKey(taskId) to com.example.chat.ui.tasks.TaskDraftCodec.encode(d))
                }
                fun loadEditorDraft(taskId: String?): com.example.chat.ui.tasks.TaskDraftValues? =
                    editorDrafts[editorDraftKey(taskId)]?.let { e -> com.example.chat.ui.tasks.TaskDraftCodec.decode(e) }
                fun clearEditorDraft(taskId: String?) {
                    editorDrafts = editorDrafts - editorDraftKey(taskId)
                }
                val detailTaskId = detailTaskIds[tasksAccountKey]
                val editorOpen = editorOpenByAccount[tasksAccountKey] == true
                val editorTaskId = editorTaskIds[tasksAccountKey]
                fun setDetailTaskId(id: String?) {
                    detailTaskIds = if (id == null) detailTaskIds - tasksAccountKey else detailTaskIds + (tasksAccountKey to id)
                }
                fun setEditorState(open: Boolean, taskId: String?) {
                    editorOpenByAccount = if (open) editorOpenByAccount + (tasksAccountKey to true) else editorOpenByAccount - tasksAccountKey
                    editorTaskIds = if (taskId == null) editorTaskIds - tasksAccountKey else editorTaskIds + (tasksAccountKey to taskId)
                }
                // Snapshot counts only loads validated for the CURRENT account:
                // prior-account cache can neither resolve nor close restored state.
                val tasksLoaded = tasksRevision.let { controller.hasLoadedOnce }
                val tasksSnapshot = if (tasksLoaded) controller.tasks else emptyList()
                val detailTask = detailTaskId?.let { id -> tasksSnapshot.firstOrNull { it.id == id } }
                val editorResolved = editorTaskId?.let { id -> tasksSnapshot.firstOrNull { it.id == id } }
                if (editorResolved != null) lastResolvedEditorByAccount = lastResolvedEditorByAccount + (tasksAccountKey to editorResolved)
                // val editorTask = editorResolved ?: lastResolvedEditorByAccount[tasksAccountKey]
                val cachedEditor = lastResolvedEditorByAccount[tasksAccountKey]?.takeIf { editorTaskId != null && it.id == editorTaskId }
                val editorTask = editorResolved ?: cachedEditor
                // Non-destructive settle: a restore target confirmed gone AFTER a
                // current-account load (and never resolved here, so no draft exists)
                // closes with a notice instead of vanishing; never flashes create flow.
                androidx.compose.runtime.LaunchedEffect(tasksLoaded, editorTaskId, editorResolved == null && cachedEditor == null) {
                    if (tasksLoaded && editorTaskId != null && editorResolved == null && cachedEditor == null) {
                        setEditorState(false, null)
                        settingsNotice = "This task is no longer available."
                    }
                }
                androidx.compose.runtime.LaunchedEffect(tasksLoaded, detailTaskId, detailTask == null) {
                    if (tasksLoaded && detailTaskId != null && detailTask == null) setDetailTaskId(null)
                }
                // Contextual FAB 'Create task' (hoisted tick from the shell FAB).
                androidx.compose.runtime.LaunchedEffect(createTaskTick) {
                    if (createTaskTick > handledCreateTaskTick) {
                        handledCreateTaskTick = createTaskTick
                        setEditorState(true, null)
                    }
                }
                androidx.compose.runtime.DisposableEffect(controller) {
                    // val l: () -> Unit = { tasksRevision++ }
                    val delivery = RootMainDelivery()
                    val l: () -> Unit = { delivery.dispatch { tasksRevision++ } }
                    controller.addListener(l)
                    onDispose { delivery.close(); controller.removeListener(l) }
                }
                androidx.compose.runtime.LaunchedEffect(Unit) { controller.loadTasks() }
                val taskUser = ServiceLocator.apiBackend.currentUser?.let { toDomainUser(it) }
                val lookup: (String) -> com.example.chat.domain.models.UserProfile? =
                    { id -> ServiceLocator.apiBackend.users.firstOrNull { it.id == id } }
                val detail = detailTask
                // System Back from a task detail returns to the task list, not out of the Tasks tab.
                // Previous registration retained inactive: androidx.activity.compose.BackHandler
                com.example.chat.ui.kit.ChatyPredictiveBackHandler(enabled = detail != null && !editorOpen) { setDetailTaskId(null) }
                if (taskUser != null && detail != null) {
                    com.example.chat.ui.tasks.TaskDetailScreen(
                        task = detail,
                        controller = controller,
                        colors = com.example.chat.ui.tasks.TaskColors(resolvedTheme),
                        currentUser = taskUser,
                        getUser = lookup,
                        onBack = { setDetailTaskId(null) },
                        onEditTask = { setEditorState(true, it.id) },
                    )
                } else {
                    com.example.chat.ui.tasks.TasksScreen(
                        controller = controller,
                        tasksRevision = tasksRevision,
                        conversations = ServiceLocator.apiBackend.conversations,
                        getUser = lookup,
                        onOpenDetail = { setDetailTaskId(it.id) },
                        onEditTask = { setEditorState(true, it.id) },
                        onCreateTask = { setEditorState(true, null) },
                        searchTick = taskSearchTick,
                        onSearchTickConsumed = { taskSearchTick = 0 },
                    )
                }
                if (editorOpen && taskUser != null && (editorTaskId == null || editorTask != null)) {
                    com.example.chat.ui.tasks.TaskCreateEditModal(
                        controller = controller,
                        colors = com.example.chat.ui.tasks.TaskColors(resolvedTheme),
                        conversations = ServiceLocator.apiBackend.conversations,
                        currentUser = taskUser,
                        getUser = lookup,
                        sourceConversationId = "",
                        existingTask = editorTask,
                        initialDraft = loadEditorDraft(editorTaskId),
                        onDraftChange = { d -> storeEditorDraft(editorTaskId, d) },
                        onDismiss = { clearEditorDraft(editorTaskId); setEditorState(false, null) },
                        onSaved = { msg -> clearEditorDraft(editorTaskId); setEditorState(false, null); settingsNotice = msg },
                        onError = { msg -> settingsNotice = msg },
                    )
                }
                }
                val communityDestinationContent: @Composable () -> Unit = {
                    // Front-end only on the groups the app already has: a community is one of
                    // them, and no backend field is invented for it. New community opens the
                    // app's existing group creation.
                    com.example.chat.ui.communities.CommunitiesHost(
                        onOpenCommunity = { conversation ->
                            ServiceLocator.apiBackend.setActiveConversation(conversation.id)
                            selectedConversation = conversation
                            if (!expandedListDetail) route = AuthRoute.ChatDetail
                        },
                        // The same entry point the Groups destination uses for a new group.
                        onNewCommunity = {
                            newChatGroup = true
                            newChatBroadcast = false
                            route = AuthRoute.NewChat
                        },
                    )
                }
                val updatesDestinationContent: @Composable () -> Unit = {
                val updUser = ServiceLocator.apiBackend.currentUser?.let { toDomainUser(it) }
                if (updUser != null) {
                    val statusService = ServiceLocator.statusService
                    val statusFlow = remember(statusService) {
                        statusService.watchActiveStatuses(
                            keepDeleted = { ServiceLocator.preferencesController.privacy.antiDeleteStatus },
                        )
                    }
                    val toastContext = androidx.compose.ui.platform.LocalContext.current
                    com.example.chat.ui.updates.UpdatesScreen(
                        // Dart launchUrl(signedUrl, LaunchMode.externalApplication).
                        openUrl = { url ->
                            try {
                                toastContext.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            } catch (e: Exception) {
                                android.util.Log.w("AppRoot", "open status url failed: $e")
                            }
                        },
                        statusService = statusService,
                        colors = shellColors,
                        currentUser = updUser,
                        getUser = { id -> ServiceLocator.apiBackend.users.firstOrNull { it.id == id } },
                        statuses = statusFlow,
                        captureStory = captureStory,
                        pickStatusMedia = com.example.chat.ui.updates.rememberStatusMediaPicker(),
                        onNotify = { msg ->
                            android.widget.Toast.makeText(toastContext, msg, android.widget.Toast.LENGTH_SHORT).show()
                        },
                    )
                } else {
                    // No bound identity to read statuses for. A designed empty state that says
                    // what will appear here, rather than a blank page or the old pane that
                    // printed the exception.
                    com.example.chat.ui.kit.ChatyEmptyState(
                        icon = com.example.chat.ui.icons.ChatyIconId.updates,
                        title = "Updates",
                        body = "Status updates from your contacts will appear here.",
                    )
                }
                }
                val shellHeaderTemplates = com.example.chat.ui.chats.bundles.messageBundleHome(
                    com.example.chat.ui.chats.home.resolveHomeTemplates(ServiceLocator.templateController.config,
                        com.example.chat.core.preferences.HomePresentationPolicy.isDefault(shellHome.homeStyle),
                        ServiceLocator.templateController.chatList))
                val shellHeaderStyle = com.example.chat.ui.chats.home.effectiveHomeHeaderStyle(shellHome.homeStyle,
                    com.example.chat.core.preferences.HomePresentationPolicy.listStyle(shellHome.homeStyle), shellHeaderTemplates.headerStyle)
                val shellHeaderIdentity = com.example.chat.ui.chats.home.HomeIdentity(
                    homeProfile?.displayName.orEmpty(), homeProfile?.username.orEmpty(), homeProfile?.about.orEmpty(),
                    homeProfile?.avatarInitials ?: "C", homeProfile?.avatarColorHex, homeProfile?.avatarUrl)
                val shellHeaderModel = com.example.chat.ui.navigation.HomeHeaderModel(
                    com.example.chat.ui.chats.bundles.messageBundleTheme(resolvedTheme), shellHome, shellHeaderStyle,
                    com.example.chat.core.preferences.HomePresentationPolicy.listStyle(shellHome.homeStyle),
                    com.example.chat.ui.chats.home.compactBarTitle(
                        com.example.chat.core.preferences.HomePresentationPolicy.listStyle(shellHome.homeStyle), shellHeaderStyle,
                        null, shellHome.setMyName, shellHome.myNameOverride, shellHeaderIdentity.displayName,
                        shellHeaderIdentity.username, true), shellHeaderIdentity, false,
                    ServiceLocator.apiBackend.requiresSubscription, ServiceLocator.apiBackend.subscriptionErrorMessage,
                    emptySet(), 0, false, false, false,
                    shellHome.showSearchBar,
                    com.example.chat.ui.chats.home.resolveSearchPlacement(shellHome.searchPlacement, shellHome.disableSearchBar),
                    "Search chat names and latest messages…", false, false,
                    // Tasks is no longer a dock destination (the dock is Chats, Updates, Calls
                    // and Communities), so its overflow entry is always offered. The stored
                    // flag itself is untouched.
                    true,
                    shellPrefsCtl.gbBool("nav_hide_updates", false) && ReleaseFeatures.STATUS_UPDATES)
                val homeHeaderController = remember(rootAccount) {
                    com.example.chat.ui.navigation.HomeHeaderController().also { it.baseModel = shellHeaderModel }
                }
                androidx.compose.runtime.SideEffect { homeHeaderController.baseModel = shellHeaderModel }
                com.example.chat.ui.navigation.MainNavigationShell(
                    homeHeaderController = homeHeaderController,
                    accountSessionIdentity = rootAccount,
                    bannerPlaybackSelected = !pushedProfile && !pushedSettings && !pushedEditProfile &&
                    !lockRequired && settingsSub == null && !accountSwitcherOpen && !accountRecentsOpen &&
                    !pushedSettingsSearch && !pushedMessageManagement && !pushedScheduled && !pushedAutoReply &&
                    !pushedAccount && !pushedUniversalAppearance && !pushedComponentStyles && !pushedThemeStudio &&
                    !pushedAppIcon && !pushedNetworkUsage && !pushedDataUsage && !pushedTasks && !pushedUpdates &&
                    storyCapture == null && !showCenterEffects && !showCallPicker,
                    homeToolRequest = homeToolRequest,
                    onHomeToolDestinationCancelled = { request ->
                        if (homeToolRequest === request && request.owner === ServiceLocator.apiBackend.authSnapshot()) {
                            homeToolRequest = null
                            homeToolDestinationReady = false
                            android.widget.Toast.makeText(shellCtx, "Home tool navigation cancelled.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onHomeToolDestinationReady = { request ->
                        if (homeToolRequest === request && request.owner === ServiceLocator.apiBackend.authSnapshot()) homeToolDestinationReady = true
                    },
                    unreadCounts = ServiceLocator.apiBackend.conversations.filter { !it.isArchived }.let { conversations ->
                        mapOf("chats" to conversations.filter { !shellHome.separateChatsAndGroups || !it.isGroup }.sumOf { it.unreadCount },
                            "groups" to conversations.filter { it.isGroup }.sumOf { it.unreadCount })
                    },
                    // TAS-SEARCH-1: header actions receive the visible destination id.
                    // Prior: rootHeaderActions took no destination parameter.
                    rootHeaderActions = { headerDestinationId ->
                        com.example.chat.ui.navigation.ReferenceRootActions(
                            showOverflow = true,
                            colors = shellColors, user = ServiceLocator.apiBackend.currentUser?.let { u ->
                                com.example.chat.domain.models.UserProfile(
                                    id = u.id, displayName = u.displayName, username = u.username,
                                    avatarInitials = u.avatarInitials, avatarColorHex = u.avatarColorHex, avatarUrl = u.avatarUrl,
                                    about = u.about, lastSeenAt = java.time.Instant.now(),
                                )
                            },
                            onSearch = {
                            // Prior: onSearch = { route = AuthRoute.GlobalSearch },
                            if (headerDestinationId == "tasks") {
                                // A task detail covering the list returns to the list first; the
                                // create/edit sheet is a modal dialog and cannot be behind a tap.
                                val searchOwner = ServiceLocator.apiBackend.authSnapshot()
                                val searchAccountKey = org.json.JSONArray(listOf(searchOwner.baseUrl.trimEnd('/'), searchOwner.tenantId, searchOwner.userId.orEmpty())).toString()
                                if (detailTaskIds.containsKey(searchAccountKey)) detailTaskIds = detailTaskIds - searchAccountKey
                                taskSearchTick++
                            } else route = AuthRoute.GlobalSearch
                        },
                            onSettings = { pushedSettings = true },
                            onAccountSwitcher = { accountRecentsOpen = true },
                            searchLabel = if (headerDestinationId == "tasks") "Search tasks" else "Search chats and messages",
                        )
                    },
                    colors = shellColors,
                    template = ServiceLocator.templateController.navigation,
                    navigationMode = themeController.navigationMode,
                    layoutMode = themeController.layoutMode,
                    prefs = com.example.chat.ui.navigation.NavigationShellPrefs(
                        separateChatsAndGroups = shellHome.separateChatsAndGroups,
                        hasCustomNavigationDestinations = ServiceLocator.templateController.hasCustomNavigationDestinations,
                        hideTasks = shellPrefsCtl.gbBool("nav_hide_tasks"),
                        // Status/Updates tab is deferred to the next release (ReleaseFeatures).
                        hideUpdates = shellPrefsCtl.gbBool("nav_hide_updates") || !ReleaseFeatures.STATUS_UPDATES,
                        pagerTransition3d = shellHome.pagerTransition3d,
                        bottomBarStyle = ServiceLocator.appearanceVariantController.bottomBarStyle,
                        navigationStyleName = ServiceLocator.appearanceVariantController.navigationStyle,
                        homeStyle = shellHome.homeStyle,
                        oneUiRaisedCenterDock = com.example.chat.ui.navigation.HomePresetNormalizer.oneUiRaisedCenterDockEnabled(shellHome.homeStyle),
                        animationsDisabled = com.example.chat.ui.kit.rememberChatyReduceMotion(),
                    ),
                    myNameOverride = { shellHome.myNameOverride },
                    onNotify = shellToast,
                    onExitApp = { (shellCtx as? android.app.Activity)?.finish() },
                    onCenterAction = {
                        // Dart _handleNavigationCenterAction.
                        // The camera centre action posts a status; statuses are deferred (ReleaseFeatures).
                        if (ServiceLocator.templateController.navigation.centerActionId != "camera" || !ReleaseFeatures.STATUS_UPDATES) {
                            showCenterEffects = true
                        } else {
                            scope.launch {
                                val r = captureStory()
                                if (r != null) {
                                    try {
                                        publishStory(r)
                                        shellToast("Status posted.")
                                    } catch (e: Exception) {
                                        shellToast((e.message ?: e.toString()).replaceFirst("Exception: ", ""))
                                    }
                                }
                            }
                        }
                    },
                    fab = { activeId ->
                        com.example.chat.ui.navigation.ContextualNavigationFab(
                            activeDestinationId = activeId,
                            colors = shellColors,
                            prefs = com.example.chat.ui.navigation.NavigationFabPrefs(
                                hideFab = shellHome.hideFab,
                                showMetaAiIcon = shellHome.showMetaAiIcon,
                                fabNormalColor = shellHome.fabNormalColor,
                                fabPressedColor = shellHome.fabPressedColor,
                                fabIconsColor = shellHome.fabIconsColor,
                                hideNewMessageFab = shellHome.hideNewMessageFab,
                                hideLastSeenFab = shellHome.hideLastSeenFab,
                                hideCutEditFab = shellHome.hideCutEditFab,
                                hidePluginsList = shellHome.hidePluginsList,
                                hideGbwaSettingsFab = shellHome.hideGbwaSettingsFab,
                                freezeLastSeen = shellPrivacy.freezeLastSeen,
                            ),
                            actions = com.example.chat.ui.navigation.NavigationFabActions(
                                onNewChat = { g -> newChatGroup = g; newChatBroadcast = false; route = AuthRoute.NewChat },
                                onCreateTask = { createTaskTick++ },
                                onNewCall = { showCallPicker = true },
                                onScanQr = { linkedDevicesOnly = false; route = AuthRoute.LinkedDevices },
                                onOpenSettings = { pushedSettings = true },
                                onOpenThemeStudio = { pushedThemeStudio = true },
                                onOpenMessageScheduler = { pushedScheduled = true },
                                onOpenAutoReplyRules = { pushedAutoReply = true },
                                onToggleFreezeLastSeen = { frozen ->
                                    shellPrefsCtl.updatePrivacy(shellPrefsCtl.privacy.copy(freezeLastSeen = frozen))
                                },
                                onRestartApp = {
                                    val launch = shellCtx.packageManager.getLaunchIntentForPackage(shellCtx.packageName)
                                    if (launch != null) {
                                        launch.addFlags(
                                            android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK,
                                        )
                                        shellCtx.startActivity(launch)
                                        Runtime.getRuntime().exit(0)
                                    }
                                },
                                captureStory = captureStory,
                                publishStory = publishStory,
                                openDirectConversation = { target ->
                                    val api = ServiceLocator.apiBackend
                                    val number = target.trim()
                                    val existing = api.users.firstOrNull { it.phone.trim() == number || it.username.trim() == number }
                                    val digits = number.filter { it.isDigit() }
                                    val user = existing ?: com.example.chat.domain.models.UserProfile(
                                        id = if (digits.isNotEmpty()) "user_$digits" else number,
                                        displayName = number, username = number,
                                        avatarInitials = number.take(1).uppercase(), avatarColorHex = "#25D366",
                                        about = "Chaty User", lastSeenAt = java.time.Instant.now(), phone = number,
                                    )
                                    ServiceLocator.apiBackend.createOrGetDirectConversation(user.id).id
                                },
                                onOpenConversation = { id ->
                                    ServiceLocator.apiBackend.conversations.firstOrNull { it.id == id }?.let { c ->
                                        ServiceLocator.apiBackend.setActiveConversation(c.id)
                                        selectedConversation = c
                                        route = AuthRoute.ChatDetail
                                    }
                                },
                            ),
                            onNotify = shellToast,
                        )
                    },
                    // Previous non-observable read: currentUser = ServiceLocator.apiBackend.currentUser?.let { toDomainUser(it) },
                    currentUser = homeProfile,
                    screenContent = { destinationId ->
                        when (destinationId) {
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.settings -> {
                                // Previous read inside skippable content: val apiUser = ServiceLocator.apiBackend.currentUser
                                val destinationUser = homeProfile
                                if (destinationUser != null) {
                                    com.example.chat.ui.settings.SettingsRootScreen(
                                        availableHomeTools = availableHomeTools,
                                        preferences = ServiceLocator.preferencesController,
                                        themeController = themeController,
                                        // Previous conversion: user = toDomainUser(apiUser),
                                        user = destinationUser,
                                        canGoBack = false,
                                        onBack = { },
                                        onNavigate = settingsNavigate,
                                        onPickAvatar = { source -> rootPhoto.avatar(source) },
                                        onPickBanner = { source -> rootPhoto.banner(source) },
                                        // Dart logout: ApiBackendService.signOut; the signed-out
                                        // listener above routes to Welcome.
                                        onLogout = { ServiceLocator.apiBackend.signOut() },
                                    )
                                }
                            }
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.chats -> {
                com.example.chat.ui.ChatsHomeHost(
                    homeToolRequest = homeToolRequest.takeIf { homeToolDestinationReady },
                    onHomeToolConsumed = { request -> if (homeToolRequest === request) homeToolRequest = null },
                    forcedType = null, pageTitle = null, gate = gate,
                    onNewCall = { showCallPicker = true },
                    onOpenDestination = { id ->
                        when (id) {
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.tasks -> pushedTasks = true
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.updates -> pushedUpdates = true
                        }
                    },
                    onOpenConversation = { conversation ->
                        ServiceLocator.apiBackend.currentAccountKey()?.let {
                            ServiceLocator.apiBackend.multiAccount.setAccountNavigationState(it, selectedConversationId = conversation.id)
                        }
                        ServiceLocator.apiBackend.setActiveConversation(conversation.id)
                        selectedConversation = conversation
                        if (!expandedListDetail) route = AuthRoute.ChatDetail
                    },
                    expandedListDetail = expandedListDetail,
                    paneConversation = if (expandedListDetail) selectedConversation else null,
                    chatPane = { paneConv ->
                        ChatDetailHost(
                            conversation = paneConv,
                            initialMessageId = null,
                            onBack = {
                                ServiceLocator.apiBackend.setActiveConversation(null)
                                selectedConversation = null
                            },
                            onOpenConversation = { next ->
                                ServiceLocator.apiBackend.setActiveConversation(next.id)
                                selectedConversation = next
                            },
                        )
                    },
                    onOpenSecurity = { route = AuthRoute.Security },
                    onOpenLockedChats = { route = AuthRoute.HiddenVault },
                    onOpenSettings = { pushedSettings = true },
                    onOpenAccountSwitcher = { accountRecentsOpen = true },
                    onVerifyEmail = { address, message ->
                        otpEmail = address
                        otpDeliveryMessage = message
                        otpPurposeVerify = true
                        otpOrigin = AuthRoute.Home
                        route = AuthRoute.OtpVerification
                    },
                    onOpenSplitChat = { chats ->
                        val items = chats.take(4).map { c ->
                            com.example.chat.ui.split.SplitPaneItem(
                                conversationId = c.id,
                                title = c.title,
                                accountNamespace = ServiceLocator.apiBackend.currentAccountKey(),
                                isGroup = c.isGroup,
                            )
                        }
                        splitChatState = com.example.chat.ui.split.SplitChatSessionState(
                            paneItems = items,
                            focusedConversationId = items.firstOrNull()?.conversationId,
                        )
                    },
                    onOpenNotifications = { route = AuthRoute.Notifications },
                    onOpenNewChat = { g, b -> newChatGroup = g; newChatBroadcast = b; route = AuthRoute.NewChat },
                    onOpenGlobalSearch = { route = AuthRoute.GlobalSearch },
                    onOpenMessageManagement = { route = AuthRoute.MessageManagement },
                    onOpenStarredMessages = { route = AuthRoute.Starred },
                    // Dart chats_home banner: org uid ?: tenantId ?: config tenant; isNewRegistration=false.
                    onSelectPlan = {
                        // Plan flow hidden: no order backend yet.
                    },
                    onOpenProfile = { pushedProfile = true },
                    onOpenQr = { linkedDevicesOnly = false; route = AuthRoute.LinkedDevices },
                    onOpenLinkedDevices = { linkedDevicesOnly = true; route = AuthRoute.LinkedDevices },
                )
                            }
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.groups ->
                                com.example.chat.ui.ChatsHomeHost(
                                    forcedType = com.example.chat.domain.models.ConversationType.group,
                                    onNewCall = { showCallPicker = true },
                                    pageTitle = "Groups", gate = gate,
                                    onOpenConversation = { conversation ->
                                        ServiceLocator.apiBackend.setActiveConversation(conversation.id)
                                        selectedConversation = conversation
                                        if (!expandedListDetail) route = AuthRoute.ChatDetail
                                    },
                                    expandedListDetail = expandedListDetail,
                                    paneConversation = if (expandedListDetail) selectedConversation else null,
                                    chatPane = { paneConv ->
                                        ChatDetailHost(
                                            conversation = paneConv,
                                            initialMessageId = null,
                                            onBack = {
                                                ServiceLocator.apiBackend.setActiveConversation(null)
                                                selectedConversation = null
                                            },
                                            onOpenConversation = { next ->
                                                ServiceLocator.apiBackend.setActiveConversation(next.id)
                                                selectedConversation = next
                                            },
                                        )
                                    },
                                    onOpenSecurity = { route = AuthRoute.Security },
                                    onOpenLockedChats = { route = AuthRoute.HiddenVault },
                                    onOpenSettings = { pushedSettings = true },
                                    onOpenAccountSwitcher = { accountRecentsOpen = true },
                                    onVerifyEmail = { address, message ->
                                        otpEmail = address
                                        otpDeliveryMessage = message
                                        otpPurposeVerify = true
                                        otpOrigin = AuthRoute.Home
                                        route = AuthRoute.OtpVerification
                                    },
                                    onOpenSplitChat = { chats ->
                                        val items = chats.take(4).map { c ->
                                            com.example.chat.ui.split.SplitPaneItem(
                                                conversationId = c.id,
                                                title = c.title,
                                                accountNamespace = ServiceLocator.apiBackend.currentAccountKey(),
                                                isGroup = c.isGroup,
                                            )
                                        }
                                        splitChatState = com.example.chat.ui.split.SplitChatSessionState(
                                            paneItems = items,
                                            focusedConversationId = items.firstOrNull()?.conversationId,
                                        )
                                    },
                                    onOpenNotifications = { route = AuthRoute.Notifications },
                    onOpenNewChat = { g, b -> newChatGroup = g; newChatBroadcast = b; route = AuthRoute.NewChat },
                    onOpenGlobalSearch = { route = AuthRoute.GlobalSearch },
                    onOpenMessageManagement = { route = AuthRoute.MessageManagement },
                    onOpenStarredMessages = { route = AuthRoute.Starred },
                    // Dart chats_home banner: org uid ?: tenantId ?: config tenant; isNewRegistration=false.
                    onSelectPlan = {
                        // Plan flow hidden: no order backend yet.
                    },
                    onOpenProfile = { pushedProfile = true },
                    onOpenQr = { linkedDevicesOnly = false; route = AuthRoute.LinkedDevices },
                    onOpenLinkedDevices = { linkedDevicesOnly = true; route = AuthRoute.LinkedDevices },
                                )
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.calls -> {
                                // Call history plane (research 5.4): server-backed log.
                                val history = ServiceLocator.apiCallHistory
                                val callScope = androidx.compose.runtime.rememberCoroutineScope()
                                var callRev by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
                                // 14 Dec 2026 (call-history audit): the list used to load once per
                                // composition and never again. It now redraws from the history
                                // service's own change notifications (refresh, older page, local
                                // record, delete, clear).
                                androidx.compose.runtime.DisposableEffect(history) {
                                    val historyListener: () -> Unit = { callRev++ }
                                    history.addListener(historyListener)
                                    onDispose { history.removeListener(historyListener) }
                                }
                                androidx.compose.runtime.LaunchedEffect(ServiceLocator.apiBackend.authSnapshot()) {
                                    if (ReleaseFeatures.CALL_HISTORY) history.start()
                                }
                                // 14 Dec 2026: a call that just ended must appear without leaving
                                // the tab. This listener also fires every second while a call is live,
                                // so refresh only on the transition out of a live session.
                                androidx.compose.runtime.DisposableEffect(history) {
                                    var sawLiveCall = false
                                    val callStateListener: () -> Unit = {
                                        val session = ServiceLocator.callSignaling.currentSession
                                        val live = session != null && !session.state.isTerminal
                                        if (live) {
                                            sawLiveCall = true
                                        } else if (sawLiveCall) {
                                            sawLiveCall = false
                                            callScope.launch { history.refresh() }
                                        }
                                    }
                                    ServiceLocator.callSignaling.addStateListener(callStateListener)
                                    onDispose { ServiceLocator.callSignaling.removeStateListener(callStateListener) }
                                }
                                // 14 Dec 2026: page visibility. The shell publishes the destination it
                                // is presenting; when that becomes Calls again, reload. Nav modes that
                                // do not publish it fall back to the resume observer below.
                                val presentedDestination = com.example.chat.ui.navigation.LocalDestinationTitlePresentation.current
                                androidx.compose.runtime.LaunchedEffect(presentedDestination) {
                                    if (!ReleaseFeatures.CALL_HISTORY) return@LaunchedEffect
                                    if (presentedDestination == null ||
                                        presentedDestination == com.example.chat.core.templates.ChatyNavigationDestinationIds.calls
                                    ) history.refreshIfStale()
                                }
                                val callsLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
                                androidx.compose.runtime.DisposableEffect(callsLifecycle) {
                                    val callsObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                        if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                                            callScope.launch { if (ReleaseFeatures.CALL_HISTORY) history.refreshIfStale() }
                                        }
                                    }
                                    callsLifecycle.lifecycle.addObserver(callsObserver)
                                    onDispose { callsLifecycle.lifecycle.removeObserver(callsObserver) }
                                }
                                // 14 Dec 2026: CALLS-R1-27 - one id->contact map per contacts change
                                // instead of a full list copy plus linear scan for every row.
                                val callsContacts = androidx.compose.runtime.remember(chatRevision) {
                                    ServiceLocator.apiBackend.users.associateBy { it.id }
                                }
                                if (showCallPicker) {
                                    androidx.compose.ui.window.Dialog(
                                        onDismissRequest = { showCallPicker = false },
                                        properties = androidx.compose.ui.window.DialogProperties(
                                            usePlatformDefaultWidth = false,
                                            // Picker owns system-bar padding. Do not also fit its dialog decor:
                                            // the edge-to-edge window must deliver real bottom insets to Compose.
                                            // Previous: decorFitsSystemWindows = true,
                                            decorFitsSystemWindows = false,
                                        ),
                                    ) {
                                        val ctx = androidx.compose.ui.platform.LocalContext.current
                                        com.example.chat.ui.calls.CallContactPickerScreen(
                                            contacts = ServiceLocator.apiBackend.users,
                                            currentUserId = ServiceLocator.apiBackend.currentUser?.id ?: "",
                                            initialMode = com.example.chat.ui.calls.CallContactPickerMode.dialpad,
                                            onBack = { showCallPicker = false },
                                            onStartCall = { contact, isVideo ->
                                                val name = contact.displayName.trim()
                                                ServiceLocator.callPresentationController.showFullScreen()
// Previous implementation retained:                                                 callScope.launch {
                                                run {
                                                    try {
                                                        ServiceLocator.callSignaling.initiateCall(
                                                            contact.id,
                                                            if (name.isEmpty()) "Chaty contact" else name,
                                                            if (name.isEmpty()) "?" else name.substring(0, 1).uppercase(),
                                                            contact.avatarColorHex,
                                                            isVideo,
                                                        )
                                                        showCallPicker = false
                                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                                        throw cancelled
                                                    } catch (_: Exception) {
                                                        android.widget.Toast.makeText(ctx, "Couldn't start call. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            showToast = { m, _ -> android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_SHORT).show() },
                                        )
                                    }
                                }
                                // 14 Dec 2026: callRev is now read by the records argument below.
                                // Previous: @Suppress("UNUSED_EXPRESSION") callRev
                                com.example.chat.ui.calls.CallsScreen(
                                    // Read through callRev so any service change redraws the list.
                                    records = callRev.let { history.records },
                                    historyUnavailable = history.lastError != null,
                                    isLoading = history.isLoading,
                                    isLoadingMore = history.isLoadingMore,
                                    hasMore = history.hasMore,
                                    currentUserId = ServiceLocator.apiBackend.currentUser?.id ?: "",
                                    contactsById = callsContacts,
                                    // Previous: contactFor = { id -> ServiceLocator.apiBackend.users.firstOrNull { it.id == id } },
                                    onRefresh = { callScope.launch { history.refresh(); callRev++ } },
                                    // 14 Dec 2026: older pages now use the cursor the server returned.
                                    onLoadMore = { callScope.launch { history.loadMore() } },
                                    onDeleteEntry = { record ->
                                        callScope.launch {
                                            try {
                                                history.deleteEntry(record)
                                            } catch (_: Exception) {
                                                android.widget.Toast.makeText(shellCtx, "Couldn't remove the call. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                            callRev++
                                        }
                                    },
                                    onClearAll = {
                                        callScope.launch {
                                            try {
                                                history.clearAll()
                                            } catch (_: Exception) {
                                                android.widget.Toast.makeText(shellCtx, "Couldn't clear the call log. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                            callRev++
                                        }
                                    },
                                    // Dart calls_screen FAB: push CallContactPickerScreen(dialpad).
                                    onOpenAddCall = { showCallPicker = true },
                                    onRedial = { remoteUserId, displayName, initials, colorHex, isVideo ->
                                        ServiceLocator.callPresentationController.showFullScreen()
                                        callScope.launch {
                                            com.example.chat.ui.calls.runCallAction(onFailure = {
                                                android.widget.Toast.makeText(shellCtx, "Couldn't start call. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                                            }) {
                                                ServiceLocator.callSignaling.initiateCall(
                                                    remoteUserId, displayName, initials, colorHex, isVideo,
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.tasks -> tasksDestinationContent()
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.updates -> updatesDestinationContent()
                            com.example.chat.core.templates.ChatyNavigationDestinationIds.community -> communityDestinationContent()
                            else -> com.example.chat.ui.kit.ChatyEmptyState(
                                icon = com.example.chat.ui.icons.ChatyIconId.info,
                                title = com.example.chat.ui.navigation.UnavailableDestinations.titleFor(destinationId),
                                body = com.example.chat.ui.navigation.UnavailableDestinations.reasonFor(destinationId),
                            )
                        }
                    },
                )
                // Hidden Tasks/Updates pushed from the home header overflow menu.
                ChatyPushedPage(pushedTasks) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedTasks = false }
                    tasksDestinationContent()
                }
                ChatyPushedPage(pushedUpdates) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedUpdates = false }
                    updatesDestinationContent()
                }
                if (showCenterEffects) com.example.chat.ui.camera.EffectPickerHost(onDismiss = { showCenterEffects = false })
                storyCapture?.let { pending ->
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = { pending.complete(null); storyCapture = null },
                        properties = androidx.compose.ui.window.DialogProperties(
                            usePlatformDefaultWidth = false, decorFitsSystemWindows = true,
                        ),
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            com.example.chat.ui.camera.ChatyCameraCaptureScreen(
                                mode = com.example.chat.ui.camera.ChatyCaptureMode.story,
                                onResult = { r ->
                                    scope.launch {
                                        val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            java.io.File(r.path).readBytes()
                                        }
                                        pending.complete(com.example.chat.ui.updates.CapturedStoryMedia(bytes, r.caption))
                                        storyCapture = null
                                    }
                                },
                                onDismiss = { pending.complete(null); storyCapture = null },
                            )
                        }
                    }
                }
                ChatyPushedPage(pushedProfile, bannerPlaybackSelected = !pushedSettings && !pushedEditProfile && !lockRequired && settingsSub == null && !accountSwitcherOpen && !accountRecentsOpen &&
                    !pushedSettingsSearch && !pushedMessageManagement && !pushedScheduled && !pushedAutoReply &&
                    !pushedAccount && !pushedUniversalAppearance && !pushedComponentStyles && !pushedThemeStudio &&
                    !pushedAppIcon && !pushedNetworkUsage && !pushedDataUsage && !pushedTasks && !pushedUpdates &&
                    storyCapture == null && !showCenterEffects && !showCallPicker) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler(enabled = settingsSub == null && !pushedSettings) { pushedProfile = false }
                    // Previous non-observable read: val profUser = ServiceLocator.apiBackend.currentUser?.let { toDomainUser(it) }
                    val profUser = homeProfile
                    if (profUser != null) {
                        val convs = ServiceLocator.apiBackend.conversations
                        val profTemplate = ServiceLocator.templateController.profile
                        Box(Modifier.fillMaxSize()) {
                            com.example.chat.ui.profile.ProfileScreen(
                                user = profUser,
                                // Dart: dataStore.conversations.length / group count / contacts (users except me).
                                chatsCount = convs.size,
                                groupsCount = convs.count { it.type == com.example.chat.domain.models.ConversationType.group },
                                contactsCount = ServiceLocator.apiBackend.users.count { it.id != profUser.id },
                                displayNameOverride = ServiceLocator.preferencesController.home.myNameOverride,
                                headerStyle = when (profTemplate.headerStyle) {
                                    com.example.chat.core.templates.ProfileHeaderStyle.compactHeader -> com.example.chat.ui.profile.ProfileHeaderStyle.compactHeader
                                    com.example.chat.core.templates.ProfileHeaderStyle.centeredIdentity -> com.example.chat.ui.profile.ProfileHeaderStyle.centeredIdentity
                                    com.example.chat.core.templates.ProfileHeaderStyle.bannerWithAvatar -> com.example.chat.ui.profile.ProfileHeaderStyle.bannerWithAvatar
                                },
                                showStatsGrid = profTemplate.showStatsGrid,
                                avatarShape = profTemplate.avatarShape,
                                onEditProfile = { pushedEditProfile = true },
                                onOpenSettings = { pushedSettings = true },
                                onOpenPrivacyCenter = { settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Privacy) },
                                onOpenNotifications = { settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Notifications) },
                                onLogout = { ServiceLocator.apiBackend.signOut() },
                            )
                        }
                    } else {
                        com.example.chat.ui.profile.ProfileLoadingPlaceholder()
                    }
                }
                ChatyPushedPage(pushedSettings, bannerPlaybackSelected = !pushedEditProfile && !lockRequired && settingsSub == null && !accountSwitcherOpen && !accountRecentsOpen &&
                    !pushedSettingsSearch && !pushedMessageManagement && !pushedScheduled && !pushedAutoReply &&
                    !pushedAccount && !pushedUniversalAppearance && !pushedComponentStyles && !pushedThemeStudio &&
                    !pushedAppIcon && !pushedNetworkUsage && !pushedDataUsage && !pushedTasks && !pushedUpdates &&
                    storyCapture == null && !showCenterEffects && !showCallPicker) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler(enabled = settingsSub == null) { pushedSettings = false }
                    // Previous non-observable read: val pushedUser = ServiceLocator.apiBackend.currentUser?.let { toDomainUser(it) }
                    val pushedUser = homeProfile
                    if (pushedUser != null) {
                        Box(Modifier.fillMaxSize()) {
                            com.example.chat.ui.settings.SettingsRootScreen(
                                        availableHomeTools = availableHomeTools,
                                preferences = ServiceLocator.preferencesController,
                                themeController = themeController,
                                user = pushedUser,
                                canGoBack = true,
                                onBack = { pushedSettings = false },
                                onNavigate = settingsNavigate,
                                onPickAvatar = { source -> rootPhoto.avatar(source) },
                                onPickBanner = { source -> rootPhoto.banner(source) },
                                onLogout = { ServiceLocator.apiBackend.signOut() },
                            )
                        }
                    }
                }
                ChatyPushedPage(pushedSettingsSearch) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedSettingsSearch = false }
                    Box(Modifier.fillMaxSize()) {
                        com.example.chat.ui.settings.navigation.SettingsSearchScreen(
                            allSettings = com.example.chat.ui.settings.registry.SettingsRegistry.allSettings,
                            title = { it.title },
                            category = { it.category.title },
                            description = { it.description },
                            keywords = { it.searchKeywords },
                            // Dart: def.icon ?? def.category.icon (def.iconName resolved by SettingsIcons).
                            icon = { def ->
                                // SET-ICON-MAP: category fallback now resolves through the single SettingsIcons map (was an inlined duplicate).
                                // com.example.chat.ui.settings.navigation.SettingsIcons.resolve(def.iconName) ?: when (def.category) {
                                // com.example.chat.ui.settings.registry.SettingsCategory.account -> androidx.compose.material.icons.Icons.Outlined.Person
                                // com.example.chat.ui.settings.registry.SettingsCategory.privacy -> androidx.compose.material.icons.Icons.Outlined.VisibilityOff
                                // com.example.chat.ui.settings.registry.SettingsCategory.security -> androidx.compose.material.icons.Icons.Outlined.Lock
                                // com.example.chat.ui.settings.registry.SettingsCategory.chats -> androidx.compose.material.icons.Icons.Outlined.ChatBubbleOutline
                                // com.example.chat.ui.settings.registry.SettingsCategory.appearance -> androidx.compose.material.icons.Icons.Outlined.Palette
                                // com.example.chat.ui.settings.registry.SettingsCategory.homeAndNavigation -> androidx.compose.material.icons.Icons.Outlined.Home
                                // com.example.chat.ui.settings.registry.SettingsCategory.notifications -> androidx.compose.material.icons.Icons.Outlined.Notifications
                                // com.example.chat.ui.settings.registry.SettingsCategory.calls -> androidx.compose.material.icons.Icons.Outlined.Call
                                // com.example.chat.ui.settings.registry.SettingsCategory.storageAndMedia -> androidx.compose.material.icons.Icons.Rounded.Storage
                                // com.example.chat.ui.settings.registry.SettingsCategory.devices -> androidx.compose.material.icons.Icons.Rounded.Devices
                                // com.example.chat.ui.settings.registry.SettingsCategory.effects -> androidx.compose.material.icons.Icons.Rounded.Animation
                                // com.example.chat.ui.settings.registry.SettingsCategory.permissions -> androidx.compose.material.icons.Icons.Outlined.AdminPanelSettings
                                // com.example.chat.ui.settings.registry.SettingsCategory.about -> androidx.compose.material.icons.Icons.Outlined.Info
                                // }
                                com.example.chat.ui.settings.navigation.SettingsIcons.resolve(def.iconName)
                                    ?: com.example.chat.ui.settings.navigation.SettingsIcons.resolveOrDefault(def.category.iconName)
                            },
                            onSelect = { def ->
                                // Dart _destinationForRoute; closing the search precedes navigation.
                                pushedSettingsSearch = false
                                when (def.canonicalRoute) {
                                    "/settings/privacy" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Privacy)
                                    "/settings/security" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Security)
                                    "/settings/conversation" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Conversation)
                                    "/settings/message_management" -> pushedMessageManagement = true
                                    "/settings/themes" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.ThemeEngine)
                                    "/settings/templates" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.TemplateStudio)
                                    "/settings/notifications" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Notifications)
                                    "/settings/notifications/toasts" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.ToastNotifications)
                                    "/settings/calls" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Calls)
                                    "/settings/storage" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.StorageMedia)
                                    "/settings/effects" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Effects)
                                    "/settings/permissions" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.Permissions)
                                    "/settings/home" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.HomeScreen)
                                    "/settings/devices" -> settingsNavigate(com.example.chat.ui.settings.SettingsDestination.LinkedDevices)
                                    "/settings/account" -> pushedAccount = true
                                    "/settings/universal_appearance" -> pushedUniversalAppearance = true
                                    "/settings/customization" -> pushedComponentStyles = true
                                    "/settings/app_icon" -> pushedAppIcon = true

                                    else -> settingsNotice = def.canonicalRoute
                                }
                            },
                            onBack = { pushedSettingsSearch = false },
                        )
                    }
                }
                ChatyPushedPage(pushedScheduled) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedScheduled = false }
                    Box(Modifier.fillMaxSize()) {
                        com.example.chat.ui.automation.ScheduledMessagesScreen(
                            service = ServiceLocator.scheduledMessageService,
                            conversationsProvider = { ServiceLocator.apiBackend.conversations },
                            onBack = { pushedScheduled = false },
                        )
                    }
                }
                ChatyPushedPage(pushedAutoReply) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedAutoReply = false }
                    Box(Modifier.fillMaxSize()) {
                        com.example.chat.ui.automation.AutoReplyRulesScreen(
                            engine = ServiceLocator.autoReplyRuleEngine,
                            onBack = { pushedAutoReply = false },
                        )
                    }
                }
                ChatyPushedPage(pushedMessageManagement) {
                    // Originating settings route stays under this overlay (Dart Navigator.push).
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedMessageManagement = false }
                    Box(Modifier.fillMaxSize()) { MessageManagementHost(onBack = { pushedMessageManagement = false }) }
                }
                ChatyPushedPage(pushedAppIcon) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedAppIcon = false }
                    val iconController = ServiceLocator.appIconController
                    androidx.compose.runtime.LaunchedEffect(iconController) { iconController.initialize() }
                    Box(Modifier.fillMaxSize()) {
                        com.example.chat.ui.settings.appicon.AppIconSettingsScreen(
                            controller = iconController,
                            onBack = { pushedAppIcon = false },
                            showToast = { msg -> settingsNotice = msg },
                        )
                    }
                }
                ChatyPushedPage(pushedNetworkUsage) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedNetworkUsage = false }
                    com.example.chat.ui.settings.NetworkStatusScreen(
                        onBack = { pushedNetworkUsage = false },
                    )
                }
                ChatyPushedPage(pushedDataUsage) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedDataUsage = false }
                    com.example.chat.ui.settings.DataUsageScreen(
                        onBack = { pushedDataUsage = false },
                    )
                }
                ChatyPushedPage(pushedThemeStudio) {
                    // Dart main_navigation_shell Quick Actions "Theme Studio" -> ThemeStudioScreen(prefs, ThemeController).
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedThemeStudio = false }
                    val tsContext = androidx.compose.ui.platform.LocalContext.current
                    // var tsJsonWaiter by remember { mutableStateOf<kotlinx.coroutines.CompletableDeferred<String?>?>(null) }
                    // val tsJsonLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    //     androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    // ) { uri ->
                    //     val text = try {
                    //         uri?.let { tsContext.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() } }
                    //     } catch (_: Exception) { null }
                    //     tsJsonWaiter?.complete(text); tsJsonWaiter = null
                    // }
                    //
                    var tsJsonWaiter by remember { mutableStateOf<kotlinx.coroutines.CompletableDeferred<String?>?>(null) }
                    var tsJsonBusy by remember { mutableStateOf(false) }
                    val tsScope = androidx.compose.runtime.rememberCoroutineScope()
                    val tsAttached = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        tsAttached.set(true)
                        onDispose { tsAttached.set(false); tsJsonWaiter?.complete(null); tsJsonWaiter = null }
                    }
                    val tsJsonLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    ) { uri ->
                        val pending = tsJsonWaiter
                        tsScope.launch {
                            try {
                                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    uri?.let { selected -> tsContext.contentResolver.openInputStream(selected)?.use { input ->
                                        val output = java.io.ByteArrayOutputStream()
                                        val buffer = ByteArray(8192)
                                        var total = 0
                                        while (true) {
                                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                            val count = input.read(buffer)
                                            if (count < 0) break
                                            total += count
                                            require(total <= 1_048_576) { "Theme file is too large." }
                                            output.write(buffer, 0, count)
                                        }
                                        output.toString("UTF-8")
                                    } }
                                }
                                if (tsAttached.get()) pending?.complete(text)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) { pending?.complete(null); throw cancelled }
                            catch (_: Exception) { pending?.complete(null) }
                            finally {
                                if (tsJsonWaiter === pending) tsJsonWaiter = null
                                tsJsonBusy = false
                            }
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                        com.example.chat.ui.settings.studio.ThemeStudioScreen(
                            themeController = ServiceLocator.themeController,
                            preferencesController = ServiceLocator.preferencesController,
                            onBack = { pushedThemeStudio = false },
                            onOpenComponentStyles = { pushedThemeStudio = false; pushedComponentStyles = true },
                            pickThemeJson = {
                                // val d = kotlinx.coroutines.CompletableDeferred<String?>()
                                // tsJsonWaiter = d
                                // tsJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                // d.await()
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                                    if (!tsAttached.get() || tsJsonBusy) null
                                    else {
                                        val d = kotlinx.coroutines.CompletableDeferred<String?>()
                                        tsJsonBusy = true; tsJsonWaiter = d
                                        try {
                                            tsJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                            // Cancellation keeps the slot reserved until its native result.
                                            d.await()
                                        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                                        catch (_: Exception) { tsJsonBusy = false; tsJsonWaiter = null; d.complete(null); null }
                                    }
                                }
                            },
                            saveThemeJson = { json ->
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    val cfg = com.example.chat.core.theme.ChatyThemeManager.validateAndImportTheme(json)
                                    com.example.chat.core.theme.ChatyThemeManager.saveThemeToFile(
                                        tsContext.getExternalFilesDir(null) ?: tsContext.filesDir, cfg,
                                    ).name
                                }
                            },
                            templateController = ServiceLocator.templateController,
                            appearanceVariantController = ServiceLocator.appearanceVariantController,
                        )
                    }
                }
                ChatyPushedPage(pushedComponentStyles) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedComponentStyles = false }
                    val customization = com.example.chat.ui.core.customization.rememberLoadedCustomizationController()
                    val overlayController = com.example.chat.ui.core.components.overlays.rememberChatyOverlayController()
                    Box(Modifier.fillMaxSize()) {
                        com.example.chat.ui.settings.appearance.ComponentStylesScreen(
                            controller = customization,
                            overlayController = overlayController,
                            onBack = { pushedComponentStyles = false },
                        )
                    }
                }
                ChatyPushedPage(pushedUniversalAppearance) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedUniversalAppearance = false }
                    Box(Modifier.fillMaxSize()) {
                        com.example.chat.ui.settings.appearance.UniversalAppearanceScreen(
                            controller = ServiceLocator.appearanceVariantController,
                            onBack = { pushedUniversalAppearance = false },
                            onMessage = { msg -> settingsNotice = msg },
                        )
                    }
                }
                ChatyPushedPage(pushedAccount) {
                    val accountApi = ServiceLocator.apiBackend
                    val accountOwner = accountApi.authSnapshot()
                    val acct = accountApi.currentUser
                    fun requireAccountOwner() { check(accountApi.authSnapshot() === accountOwner) { "Account changed. Reopen account settings." } }
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { pushedAccount = false }
                    if (acct != null) androidx.compose.runtime.key(accountOwner) { Box(Modifier.fillMaxSize()) {
                        com.example.chat.ui.settings.account.AccountSettingsScreen(
                            user = com.example.chat.ui.settings.account.AccountUserInfo(
                                id = acct.id, displayName = acct.displayName, username = acct.username,
                                about = acct.about, avatarInitials = acct.avatarInitials, avatarUrl = acct.avatarUrl,
                            ),
                            // Dart: org?['uid'] ?: org?['tenantId'] ?: ApiBackendConfig.tenantId; name ?: tenantId.
                            organization = {
                                val org = ServiceLocator.apiBackend.currentOrganization
                                (org?.get("uid")?.toString() ?: org?.get("tenantId")?.toString() ?: ServiceLocator.apiBackend.config.tenantId) to
                                    (org?.get("name")?.toString() ?: ServiceLocator.apiBackend.config.tenantId)
                            },
                            onBack = { pushedAccount = false },
                            onOpenSubscription = { _, _ ->
                                // Plan flow hidden: no order backend yet.
                            },
                            checkOrganization = { ws -> ServiceLocator.apiBackend.checkOrganization(ws) },
                            updateRegistrationSupport = { id, allow -> ServiceLocator.apiBackend.updateOrganizationRegistrationSupport(id, allow) },
                            updateProfile = { name, about, username, avatarUrl ->
                                requireAccountOwner()
                                accountApi.updateProfile(displayName = name, about = about, username = username, avatarUrl = avatarUrl, expectedScope = accountOwner)
                                requireAccountOwner()
                            },
                            uploadProfilePhoto = { filename, bytes ->
                                requireAccountOwner()
                                val url = accountApi.uploadProfilePhoto(filename, bytes, expectedScope = accountOwner)
                                requireAccountOwner()
                                url
                            },
                            // Dart: api.deleteUser(id), then purgeLocalDataForDeletedAccount(id), then logout.
                            recoverAccountDeletion = { ServiceLocator.recoverAccountDeletionExplicitly(accountOwner) },
                            deleteAccountData = { id, password ->
                                requireAccountOwner()
                                check(id == accountOwner.userId) { "Account changed. Reopen account settings." }
                                var deletionNamespace: String? = null
                                check(accountApi.withAuthScope(accountOwner) { deletionNamespace = accountApi.currentAccountHash() }) {
                                    "Account changed before deletion namespace capture."
                                }
                                val capturedNamespace = checkNotNull(deletionNamespace)
                                ServiceLocator.deleteAccountWithReceipt(accountOwner, capturedNamespace, password)
                                requireAccountOwner()
                            },
                            logout = { requireAccountOwner();accountApi.signOut() },
                        )
                    } }
                }
                ChatyPushedPage(pushedEditProfile, bannerPlaybackSelected = !lockRequired && !accountSwitcherOpen && !accountRecentsOpen && storyCapture == null && !showCenterEffects && !showCallPicker) {
                    val editApi = ServiceLocator.apiBackend
                    val editOwner = editApi.authSnapshot()
                    fun editIsCurrent() = editApi.authSnapshot() === editOwner
                    fun requireEditOwner() { check(editIsCurrent()) { "Account changed. Reopen profile settings." } }
                    // Previous non-observable read: val editUser = editApi.currentUser?.let { toDomainUser(it) }
                    val editUser = homeProfile?.takeIf { it.id == editOwner.userId }
                    if (editUser != null) androidx.compose.runtime.key(editOwner) {
                        // Dedicated profile transport: shared chat-media URL fallback semantics stay intact.
                        val editProfileStorage = remember(editOwner) {
                            com.example.chat.data.api.ApiMediaStorageClient(
                                baseUrl = { requireEditOwner(); editOwner.baseUrl.trimEnd('/').replace(Regex("/api/v[0-9]+$"), "") },
                                tenantId = { requireEditOwner(); editOwner.tenantId },
                                token = { requireEditOwner(); editOwner.token },
                                strictProfileUrls = true,
                            )
                        }
                        // Dart ProfileMediaService._pickCompressUpload: bounded pick -> crop dialog -> compress -> upload.
                        val editFlow = com.example.chat.ui.profile.rememberProfileMediaFlow(
                            isCurrent = ::editIsCurrent,
                            service = {
                                requireEditOwner()
                                com.example.chat.data.services.ProfileMediaService(
                                    // Previous shared transport: storage = ServiceLocator.storageClient,
                                    storage = editProfileStorage,
                                    currentUserId = { requireEditOwner(); editOwner.userId },
                                    imageCompressor = { b, sq, q ->
                                        requireEditOwner()
                                        // Previous synchronous Main-thread compression:
                                        // com.example.chat.ui.profile.ProfileImageCompressor.compress(b, sq, q).also { requireEditOwner() }
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                            com.example.chat.ui.profile.ProfileImageCompressor.compress(b, sq, q)
                                        }.also { requireEditOwner() }
                                    },
                                )
                            },
                        )
                        Box(Modifier.fillMaxSize()) {
                            com.example.chat.ui.profile.ProfileEditScreen(
                                user = editUser,
                                onBack = { if (editIsCurrent()) pushedEditProfile = false },
                                isCurrentPreview = ::editIsCurrent,
                                // Dart ProfileMediaService.uploadAvatar/uploadBanner (Supabase storage 'profile-media').
                                onPickAvatar = { source ->
                                    try { requireEditOwner(); editFlow.avatar(com.example.chat.data.services.ProfileMediaSource.valueOf(source.name)).also { requireEditOwner() } }
                                    catch (_: com.example.chat.data.services.ProfileMediaCancelledException) { null }
                                },
                                onPickBanner = { source ->
                                    try { requireEditOwner(); editFlow.banner(com.example.chat.data.services.ProfileMediaSource.valueOf(source.name)).also { requireEditOwner() } }
                                    catch (_: com.example.chat.data.services.ProfileMediaCancelledException) { null }
                                },
                                onSave = { name, username, about, avatarUrl, bannerUrl ->
                                    // PUT /profile/me (research 5.1) so username changes persist;
                                    // the client falls back to the legacy route on servers that
                                    // predate the profile plane. banner_url rides the plane too
                                    // (backend gap pass 2026-11-08) - it was uploaded but never
                                    // sent before.
                                    requireEditOwner()
                                    editApi.updateProfile(
                                        displayName = name, about = about, username = username,
                                        avatarUrl = avatarUrl ?: editUser.avatarUrl,
                                        bannerUrl = bannerUrl ?: editUser.bannerUrl,
                                        expectedScope = editOwner,
                                    )
                                    requireEditOwner()
                                },
                                // Live username availability (research 5.1). Servers predating
                                // the profile plane answer "available" and the save surfaces any
                                // conflict as a 409 instead.
                                checkUsernameAvailable = { candidate ->
                                    try {
                                        requireEditOwner()
                                        val r = editApi.usernameAvailability(candidate)
                                        requireEditOwner()
                                        r.valid && r.available
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                                    catch (_: Exception) {
                                        requireEditOwner()
                                        true
                                    }
                                },
                            )
                        }
                    }
                }
                val sub = settingsSub
                if (sub != null) {
                    com.example.chat.ui.kit.ChatyPredictiveBackSurface(resetKey = sub) {
                    // Previous registration retained inactive: androidx.activity.compose.BackHandler
                    com.example.chat.ui.kit.ChatyPredictiveBackHandler { settingsSub = null }
                    Box(Modifier.fillMaxSize()) {
                        val prefsForSave = ServiceLocator.preferencesController
                        androidx.compose.runtime.CompositionLocalProvider(
                            com.example.chat.ui.settings.LocalSettingsSaveFailure provides
                                com.example.chat.ui.settings.SettingsSaveFailure(prefsForSave.saveState, prefsForSave::retrySave),
                        ) {
                            com.example.chat.ui.settings.SettingsSubHost(sub, onBack = { settingsSub = null }, onSwitch = { settingsSub = it })
                        }
                    }
                                    } // First-level Settings predictive presentation.
                }
                val notice = settingsNotice
                if (notice != null) {
                    com.example.chat.ui.kit.ChatyConfirmationDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
                        onDismissRequest = { settingsNotice = null },
                        title = { androidx.compose.material3.Text("Notice") },
                        // The body was a fixed "this settings page is not hosted" sentence whatever the
                        // notice said, so every call-related notice showed the wrong second line. The
                        // notice is the message; it belongs in the body, not the title.
                        text = { androidx.compose.material3.Text(notice) },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = { settingsNotice = null }) {
                                androidx.compose.material3.Text("OK")
                            }
                        },
                    )
                }
                com.example.chat.ui.accounts.AccountSwitcherHost(
                    open = accountSwitcherOpen || accountRecentsOpen,
                    startInManage = accountSwitcherOpen,
                    onDismiss = {
                        accountSwitcherOpen = false
                        accountRecentsOpen = false
                    },
                    theme = resolvedTheme,
                    gate = gate,
                    refreshRevision = chatRevision + authRevision,
                    onOpenSettings = {
                        accountSwitcherOpen = false
                        accountRecentsOpen = false
                        pushedSettings = true
                    },
                    onSwitchedAccount = {
                        settingsSub = null
                        pushedSettings = false
                        pushedProfile = false
                        pushedEditProfile = false
                        pushedMessageManagement = false
                        pushedScheduled = false
                        pushedAutoReply = false
                        pushedAccount = false
                        pushedUniversalAppearance = false
                        pushedComponentStyles = false
                        pushedThemeStudio = false
                        pushedTasks = false
                        pushedUpdates = false
                        pushedAppIcon = false
                        pushedSettingsSearch = false
                        pushedNetworkUsage = false
                        pushedDataUsage = false
                        selectedConversation = null
                        selectedInitialMessageId = null
                    },
                    onOpenConversation = { conv ->
                        ServiceLocator.apiBackend.setActiveConversation(conv.id)
                        selectedConversation = conv
                        if (!expandedListDetail) route = AuthRoute.ChatDetail
                    },
                    onToast = shellToast,
                )
                val splitAccount = ServiceLocator.apiBackend.currentAccountKey()
                val scopedSplitChatState = splitChatState.forAccount(splitAccount)
                androidx.compose.runtime.LaunchedEffect(splitAccount, splitChatState) {
                    if (splitChatState != scopedSplitChatState) splitChatState = scopedSplitChatState
                }
                com.example.chat.ui.split.SplitChatWorkspace(
                    sessionState = scopedSplitChatState,
                    onUpdateSessionState = { splitChatState = it.forAccount(ServiceLocator.apiBackend.currentAccountKey()) },
                    onClosePane = { id ->
                        val remaining = splitChatState.paneItems.filter { it.conversationId != id }
                        splitChatState = splitChatState.copy(
                            paneItems = remaining,
                            focusedConversationId = if (splitChatState.focusedConversationId == id) remaining.firstOrNull()?.conversationId else splitChatState.focusedConversationId,
                        )
                    },
                    onCloseWorkspace = {
                        splitChatState = com.example.chat.ui.split.SplitChatSessionState()
                    },
                    onOpenFullChat = { id ->
                        splitChatState = com.example.chat.ui.split.SplitChatSessionState()
                        ServiceLocator.apiBackend.conversations.firstOrNull { it.id == id }?.let { conv ->
                            ServiceLocator.apiBackend.setActiveConversation(conv.id)
                            selectedConversation = conv
                            if (!expandedListDetail) route = AuthRoute.ChatDetail
                        }
                    },
                    paneContent = { paneItem, paneModifier ->
                        val conv = ServiceLocator.apiBackend.conversations.firstOrNull { it.id == paneItem.conversationId }
                            ?: com.example.chat.domain.models.Conversation(
                                id = paneItem.conversationId,
                                title = paneItem.title,
                                participantIds = emptyList(),
                                lastMessageText = "",
                                lastMessageTime = java.time.Instant.EPOCH,
                                lastMessageSenderId = "",
                                type = if (paneItem.isGroup) com.example.chat.domain.models.ConversationType.group else com.example.chat.domain.models.ConversationType.direct,
                            )
                        Box(paneModifier) {
                            ChatDetailHost(
                                conversation = conv,
                                initialMessageId = null,
                                localOverrideAccountKey = paneItem.accountNamespace,
                                onBack = {
                                    val remaining = splitChatState.paneItems.filter { it.conversationId != paneItem.conversationId }
                                    splitChatState = splitChatState.copy(
                                        paneItems = remaining,
                                        focusedConversationId = remaining.firstOrNull()?.conversationId,
                                    )
                                },
                                onOpenConversation = { next ->
                                    val updated = splitChatState.paneItems.map {
                                        if (it.conversationId == paneItem.conversationId) it.copy(conversationId = next.id, title = next.title) else it
                                    }
                                    splitChatState = splitChatState.copy(paneItems = updated)
                                },
                            )
                        }
                    },
                )
            }
            } // Preserve Home's saved navigation state while a page is pushed.
            AuthRoute.Notifications -> com.example.chat.ui.notifications.NotificationsInboxScreen(
                service = ServiceLocator.notifications,
                onBack = { navigation.goBack() },
                onOpenSettings = {
                    pendingSettingsDestination = com.example.chat.ui.settings.SettingsDestination.Notifications
                    navigation.goBack()
                },
            )
            AuthRoute.Security -> com.example.chat.ui.settings.security.SecurityCenterScreen(
                preferences = ServiceLocator.preferencesController,
                lockService = ServiceLocator.localLockService,
                onBack = { navigation.goBack() },
                onOpenLockedChats = {
                    scope.launch {
                        val ok = com.example.chat.data.services.ProtectedResourceGate.authorizeGeneralAction(
                            lockMethod = ServiceLocator.preferencesController.security.lockMethod,
                            lockService = ServiceLocator.localLockService,
                            lockPrompt = gate.lockPrompt,
                            title = "Locked Chats", reason = "Authenticate to open Locked Chats",
                        )
                        if (ok) route = AuthRoute.LockedChats
                    }
                },
            )
            AuthRoute.NewChat -> {
                val lookupOwner = remember { ServiceLocator.apiBackend.authSnapshot() }
                val repoN = ServiceLocator.conversationsRepository
                com.example.chat.ui.chats.NewChatScreen(
                    contacts = ServiceLocator.apiBackend.users,
                    startInGroupMode = newChatGroup,
                    startInBroadcastMode = newChatBroadcast,
                    searchUsersRemote = { q -> ServiceLocator.apiBackend.findExactUsername(q, lookupOwner) },
                    openDirectConversation = { u -> ServiceLocator.apiBackend.createOrGetDirectConversation(u.id, expectedScope = lookupOwner) },
                    createGroup = { title, ids -> ServiceLocator.apiBackend.createGroupRoom(title, ids.distinct(), expectedScope = lookupOwner) },
                    deleteUser = { id -> ServiceLocator.apiBackend.deleteUser(id, expectedScope = lookupOwner) },
                    onOpenConversation = { conversation ->
                        ServiceLocator.apiBackend.setActiveConversation(conversation.id)
                        selectedConversation = conversation
                        route = AuthRoute.ChatDetail
                    },
                    onBack = { navigation.goBack() },
                    loadContactRelations = {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val plane = ServiceLocator.apiBackend.contactsPlane(lookupOwner)
                            plane.contacts() to plane.inbox()
                        }
                    },
                    loadOutgoingRequests = {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            ServiceLocator.apiBackend.contactsPlane(lookupOwner).outgoing()
                        }
                    },
                    validateRecipients = { ids ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val api = ServiceLocator.apiBackend
                            check(api.authSnapshot() === lookupOwner)
                            val blocked = api.contactsPlane(lookupOwner).blocks().map { it.userId }.toSet()
                            check(api.authSnapshot() === lookupOwner)
                            ids.isNotEmpty() && ids.all { it.isNotBlank() && it != lookupOwner.userId && it !in blocked }
                        }
                    },
                    sendContactRequest = { username ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            ServiceLocator.apiBackend.contactsPlane(lookupOwner).sendRequest(username)
                        }
                    },
                    respondContactRequest = { requestId, accept ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            ServiceLocator.apiBackend.contactsPlane(lookupOwner).respond(requestId, if (accept) "accept" else "decline")
                        }
                    },
                )
            }
            AuthRoute.GlobalSearch -> {
                val repoS = ServiceLocator.conversationsRepository
                val prefsS = ServiceLocator.preferencesController
                val searchApi = ServiceLocator.apiBackend
                val searchAccount = searchApi.authSnapshot()
                val searchVault = ServiceLocator.hiddenVaultController
                var searchPrivacyRevision by remember { mutableIntStateOf(0) }
                androidx.compose.runtime.DisposableEffect(prefsS, searchVault) {
                    val handler = android.os.Handler(android.os.Looper.getMainLooper())
                    var attached = true
                    val changed: () -> Unit = { handler.post { if (attached) searchPrivacyRevision++ }; Unit }
                    prefsS.addListener(changed)
                    searchVault.addListener(changed)
                    onDispose { attached=false;prefsS.removeListener(changed); searchVault.removeListener(changed) }
                }
                @Suppress("UNUSED_EXPRESSION") searchPrivacyRevision
                fun searchPolicyReady(): Boolean = searchApi.authSnapshot() === searchAccount &&
                    prefsS.preferencesReady && !searchVault.registryLoading &&
                    searchVault.registryError == null && !searchVault.isDecoyMode
                fun canOpenSearchConversation(id: String): Boolean = searchPolicyReady() &&
                    !prefsS.isConversationHidden(id) && !prefsS.isConversationProtected(id) &&
                    !searchVault.isConversationLocked(id)
                val searchSnackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
                val searchScope = androidx.compose.runtime.rememberCoroutineScope()
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                androidx.compose.runtime.key(searchAccount) {
                if (!searchPolicyReady()) {
                    com.example.chat.ui.search.SearchPolicyUnavailable(
                        onBack = { if (searchApi.authSnapshot() === searchAccount) navigation.goBack() },
                    )
                } else com.example.chat.ui.search.GlobalSearchScreen(
                    searchSessionIdentity = searchAccount,
                    isSearchSessionCurrent = { searchPolicyReady() },
                    isConversationProtected = { id -> prefsS.isConversationProtected(id) || searchVault.isConversationLocked(id) },
                    // Dart ScaffoldMessenger SnackBar for the search error strings (Material3 SnackbarHost below).
                    onNotify = { msg -> if (searchApi.authSnapshot() === searchAccount) searchScope.launch { searchSnackbar.showSnackbar(msg) } },
                    colors = com.example.chat.ui.core.theme.ChatyColors(resolvedTheme),
                    conversations = ServiceLocator.apiBackend.conversations,
                    searchUsers = { q ->
                        check(searchPolicyReady()) { "Search privacy settings are unavailable." }
                        val found = searchApi.searchUsers(q, expected = searchAccount)
                        check(searchPolicyReady()) { "Search privacy settings are unavailable." }
                        found
                    },
                    openDirectConversation = { u ->
                        check(searchPolicyReady()) { "Search privacy settings are unavailable." }
                        check(u.id.isNotBlank() && u.id != searchAccount.userId)
                        check(!com.example.chat.ui.search.SearchRecipientRules.hasProtectedDirect(u.id, searchApi.conversations) {
                            prefsS.isConversationHidden(it) || prefsS.isConversationProtected(it) || searchVault.isConversationLocked(it)
                        })
                        val found = searchApi.createOrGetDirectConversation(u.id, expectedScope = searchAccount)
                        check(com.example.chat.ui.search.SearchRecipientRules.validDirectRoom(found, searchAccount.userId, u.id))
                        check(canOpenSearchConversation(found.id)) { "Search privacy settings changed." }
                        found
                    },
                    verifySecretPhrase = { phrase -> ServiceLocator.localLockService.verifySecretPhrase(phrase) },
                    isConversationHidden = { id -> prefsS.isConversationHidden(id) },
                    onBack = { if (searchApi.authSnapshot() === searchAccount) navigation.goBack() },
                    onOpenLockedChats = { if (searchPolicyReady()) route = AuthRoute.HiddenVault },
                    onOpenConversation = { id ->
                        searchApi.conversations.firstOrNull { it.id == id && canOpenSearchConversation(it.id) }?.let { c ->
                            ServiceLocator.apiBackend.setActiveConversation(c.id)
                            selectedConversation = c
                            route = AuthRoute.ChatDetail
                        }
                    },
                    onOpenConversationReplace = { id ->
                        searchApi.conversations.firstOrNull { it.id == id && canOpenSearchConversation(it.id) }?.let { c ->
                            ServiceLocator.apiBackend.setActiveConversation(c.id)
                            selectedConversation = c
                            route = AuthRoute.ChatDetail
                        }
                    },
                )
                }
                androidx.compose.material3.SnackbarHost(searchSnackbar, Modifier.align(Alignment.BottomCenter))
                }
            }
            AuthRoute.LockedChats -> {
                val prefsL = ServiceLocator.preferencesController
                val lockSvc = ServiceLocator.localLockService
                var lockedRev by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                androidx.compose.runtime.DisposableEffect(prefsL) {
                    // val l: () -> Unit = { lockedRev++ }
                    val delivery = RootMainDelivery()
                    val l: () -> Unit = { delivery.dispatch { lockedRev++ } }
                    prefsL.addListener(l)
                    onDispose { delivery.close(); prefsL.removeListener(l) }
                }
                @Suppress("UNUSED_EXPRESSION") lockedRev
                val lockedIds = prefsL.security.lockedConversationIds
                com.example.chat.ui.chats.locked_chats.LockedChatsScreen(
                    lockedConversations = ServiceLocator.apiBackend.conversations.filter { it.id in lockedIds },
                    lockMethod = prefsL.security.lockMethod,
                    isConversationHidden = { id -> prefsL.isConversationHidden(id) },
                    hasSecretPhrase = { lockSvc.hasSecretPhrase() },
                    setSecretPhrase = { lockSvc.setSecretPhrase(it) },
                    clearSecretPhrase = { lockSvc.clearSecretPhrase() },
                    onSetEntryBySecretPhrase = { on ->
                        prefsL.updateSecurity(prefsL.security.copy(entryBySecretPhrase = on))
                    },
                    onToggleHide = { id, hide -> prefsL.toggleHideConversation(id, hide) },
                    onUnlockCompletely = { id -> prefsL.toggleLockConversation(id, false) },
                    onOpenChat = { conversation ->
                        scope.launch {
                            val sec = prefsL.security
                            val ok = com.example.chat.data.services.ProtectedResourceGate.authorizeConversation(
                                conversationId = conversation.id,
                                isProtected = prefsL.isConversationLocked(conversation.id),
                                autoLockTimeout = sec.autoLockTimeout,
                                lockMethod = sec.lockMethod,
                                lockService = lockSvc,
                                setupPrompt = gate.setupPrompt,
                                lockPrompt = gate.lockPrompt,
                            )
                            if (ok) {
                                ServiceLocator.apiBackend.setActiveConversation(conversation.id)
                                selectedConversation = conversation
                                route = AuthRoute.ChatDetail
                            }
                        }
                    },
                    onOpenSecuritySettings = { route = AuthRoute.Security },
                    onBack = { navigation.goBack() },
                )
            }
            AuthRoute.HiddenVault -> {
                // Dart _openLockedChatsVault: push HiddenVaultScreen(dataStore).
                androidx.compose.runtime.LaunchedEffect(Unit) { ServiceLocator.hiddenVaultService.loadVaultRegistry() }
                var vaultConvRev by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                androidx.compose.runtime.DisposableEffect(Unit) {
                    // val l: () -> Unit = { vaultConvRev++ }
                    val delivery = RootMainDelivery()
                    val l: () -> Unit = { delivery.dispatch { vaultConvRev++ } }
                    ServiceLocator.apiBackend.addListener(l)
                    onDispose { delivery.close(); ServiceLocator.apiBackend.removeListener(l) }
                }
                @Suppress("UNUSED_EXPRESSION") vaultConvRev
                com.example.chat.ui.vault.HiddenVaultScreen(
                    controller = ServiceLocator.hiddenVaultController,
                    conversationsProvider = { ServiceLocator.apiBackend.conversations },
                    onOpenConversation = { id ->
                        ServiceLocator.apiBackend.conversations.firstOrNull { it.id == id }?.let { c ->
                            ServiceLocator.apiBackend.setActiveConversation(c.id)
                            selectedConversation = c
                            route = AuthRoute.ChatDetail
                        }
                    },
                    onBack = { navigation.goBack() },
                )
            }
            AuthRoute.MessageManagement -> MessageManagementHost(onBack = { navigation.goBack() })
            AuthRoute.LinkedDevices -> {
                val linkedApi = ServiceLocator.apiBackend
                val linkedOwner = linkedApi.authSnapshot()
                fun linkedIsCurrent() = linkedApi.authSnapshot() === linkedOwner
                fun requireLinkedOwner() { check(linkedIsCurrent()) { "Account changed. Reopen linked devices." } }
                androidx.compose.runtime.key(linkedOwner) {
                    val rel = ServiceLocator.contactRelationships
                    val meL = linkedApi.currentUser
                    var devices by remember { mutableStateOf<List<com.example.chat.data.services.LinkedDevice>>(emptyList()) }
                    var loadingDevices by remember { mutableStateOf(false) }
                    var devicesError by remember { mutableStateOf<String?>(null) }
                    suspend fun reloadDevices() {
                        requireLinkedOwner()
                        loadingDevices = true
                        try {
                            val loaded = rel.linkedDevices()
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            requireLinkedOwner()
                            devices = loaded
                            devicesError = null
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            if (linkedIsCurrent()) devicesError = "Could not load devices. Check your connection and try again."
                        } finally { loadingDevices = false }
                    }
                    androidx.compose.runtime.LaunchedEffect(linkedOwner) { reloadDevices() }
                    com.example.chat.ui.chats.linked_devices.LinkedDevicesQrScreen(
                        currentUserDisplayName = meL?.displayName ?: "",
                        currentUserUsername = meL?.username ?: "",
                        devices = devices,
                        loadingDevices = loadingDevices,
                        devicesError = devicesError,
                        initialIndex = if (linkedDevicesOnly) 0 else 1,
                        qrOnly = !linkedDevicesOnly,
                        devicesOnly = linkedDevicesOnly,
                        onRefreshDevices = { reloadDevices() },
                        onRevokeDevice = { d ->
                            requireLinkedOwner()
                            rel.revokeDevice(d.id)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            requireLinkedOwner()
                            reloadDevices()
                        },
                        searchUsersRemote = { q ->
                            requireLinkedOwner()
                            val users = linkedApi.searchUsers(q, expected = linkedOwner)
                            requireLinkedOwner()
                            users
                        },
                        openDirectConversation = { u ->
                            requireLinkedOwner()
                            val conversation = linkedApi.createOrGetDirectConversation(u.id, expectedScope = linkedOwner)
                            requireLinkedOwner()
                            conversation
                        },
                        onOpenConversation = { conversation ->
                            if (linkedIsCurrent()) {
                                linkedApi.setActiveConversation(conversation.id)
                                selectedConversation = conversation
                                route = AuthRoute.ChatDetail
                            }
                        },
                        onBack = { if (linkedIsCurrent()) navigation.goBack() },
                    )
                }
            }
            /* Previous unscoped LinkedDevices host retained:
            AuthRoute.LinkedDevices -> {
                val repoL = ServiceLocator.conversationsRepository
                val rel = ServiceLocator.contactRelationships
                val meL = ServiceLocator.apiBackend.currentUser
                var devices by remember { mutableStateOf<List<com.example.chat.data.services.LinkedDevice>>(emptyList()) }
                var loadingDevices by remember { mutableStateOf(false) }
                var devicesError by remember { mutableStateOf<String?>(null) }
                suspend fun reloadDevices() {
                    loadingDevices = true
                    try {
                        devices = rel.linkedDevices(); devicesError = null
                    } catch (e: Exception) {
                        devicesError = e.message ?: e.toString()
                    }
                    loadingDevices = false
                }
                androidx.compose.runtime.LaunchedEffect(Unit) { reloadDevices() }
                com.example.chat.ui.chats.linked_devices.LinkedDevicesQrScreen(
                    currentUserDisplayName = meL?.displayName ?: "",
                    currentUserUsername = meL?.username ?: "",
                    devices = devices,
                    loadingDevices = loadingDevices,
                    devicesError = devicesError,
                    initialIndex = if (linkedDevicesOnly) 0 else 1,
                    qrOnly = !linkedDevicesOnly,
                    devicesOnly = linkedDevicesOnly,
                    onRefreshDevices = { reloadDevices() },
                    onRevokeDevice = { d -> rel.revokeDevice(d.id); reloadDevices() },
                    searchUsersRemote = { q -> ServiceLocator.apiBackend.searchUsers(q) },
                    openDirectConversation = { u -> ServiceLocator.apiBackend.createOrGetDirectConversation(u.id) },
                    onOpenConversation = { conversation ->
                        ServiceLocator.apiBackend.setActiveConversation(conversation.id)
                        selectedConversation = conversation
                        route = AuthRoute.ChatDetail
                    },
                    onBack = { navigation.goBack() },
                )
            }
            */
            AuthRoute.Starred -> {
                val starApi = ServiceLocator.apiBackend
                val starPrefs = ServiceLocator.preferencesController
                val starVault = ServiceLocator.hiddenVaultController
                val starOwner = starredSessionOwner
                var starRevision by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                val starScope = androidx.compose.runtime.rememberCoroutineScope()
                // Previous source retained (superseded below):
                // androidx.compose.runtime.DisposableEffect(Unit) {
                    // val listener: () -> Unit = { starRevision++ }
                    // ServiceLocator.apiBackend.addListener(listener)
                    // onDispose { ServiceLocator.apiBackend.removeListener(listener) }
                androidx.compose.runtime.DisposableEffect(starApi, starPrefs, starVault) {
                    val listener: () -> Unit = { starScope.launch { starRevision++ } }
                    starApi.addListener(listener)
                    starPrefs.addListener(listener)
                    starVault.addListener(listener)
                    onDispose {
                        starApi.removeListener(listener)
                        starPrefs.removeListener(listener)
                        starVault.removeListener(listener)
                    }
                }
                @Suppress("UNUSED_EXPRESSION") starRevision
                fun canShowStarred(id: String): Boolean =
                    com.example.chat.ui.chats.starred.StarredAccessRules.mayShow(
                        sameOwner = starApi.authSnapshot() === starOwner,
                        authenticated = starApi.isAuthenticated && !starAuthenticationRequired,
                        hidden = starPrefs.isConversationHidden(id),
                        protectedConversation = starPrefs.isConversationProtected(id),
                        registryLoading = starVault.registryLoading,
                        registryFailed = starVault.registryError != null,
                        vaultLocked = starVault.isConversationLocked(id),
                    )
                val visibleStarredConversations = remember(starOwner, starRevision, starAuthenticationRequired) {
                    starApi.conversations.filter { canShowStarred(it.id) }
                }
                suspend fun refreshStarred(ids: List<String>?): List<String> {
                    val failed = mutableListOf<String>()
                    val targets = visibleStarredConversations.filter { ids == null || it.id in ids }
                    for (c in targets) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        if (!canShowStarred(c.id)) continue
                        try {
                            when (starApi.loadMessagesChecked(c.id, starOwner)) {
                                com.example.chat.data.api.ApiBackendService.CheckedMessagesOutcome.LOADED -> Unit
                                com.example.chat.data.api.ApiBackendService.CheckedMessagesOutcome.AUTHENTICATION_REQUIRED -> {
                                    if (starApi.authSnapshot() === starOwner) starAuthenticationRequired = true
                                    return emptyList()
                                }
                                com.example.chat.data.api.ApiBackendService.CheckedMessagesOutcome.OWNER_CHANGED -> return emptyList()
                                else -> failed += c.id
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
                        } catch (_: Exception) { if (canShowStarred(c.id)) failed += c.id }
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        if (starApi.authSnapshot() !== starOwner) return emptyList()
                    }
                    return failed
                }
                // Previous registration retained inactive: androidx.activity.compose.BackHandler
                com.example.chat.ui.kit.ChatyPredictiveBackHandler { navigation.goBack() }
                androidx.compose.runtime.key(starOwner) {
                com.example.chat.ui.chats.starred.StarredMessagesScreen(
                    // Previous source retained (superseded below):
                    // conversations = ServiceLocator.apiBackend.conversations,
                    queryStateKey = starOwner,
                    authenticationRequired = starAuthenticationRequired || !starApi.isAuthenticated,
                    savedQueryStateKey = listOf(starOwner.userId.orEmpty(), starOwner.tenantId, starOwner.baseUrl)
                        .joinToString(":") { "${it.length}:$it" },
                    conversations = visibleStarredConversations,
                    messagesRevision = starRevision,
                    // Previous source retained (superseded below):
                    // messagesFor = { id -> ServiceLocator.apiBackend.getMessages(id) },
                    // // Dart _loadConversations: ensureConversationLoaded for every conversation (Future.wait).
                    // onRefresh = {
                        // var ok = true
                        // for (c in ServiceLocator.apiBackend.conversations) {
                            // try { ServiceLocator.apiBackend.loadMessages(c.id) } catch (_: Exception) { ok = false }
                        // }
                        // ok
                    // },
                    // // Dart toggleStarMessage -> _backend.setMessageState('starred', !isStarred): the
                    // // ChatyBackendService (Supabase RPC set_message_user_state) rail. A custom-backend
                    // // session has no Supabase auth, so this may fail at runtime; the api branch has the same rail.
                    // onToggleStar = { cid, mid ->
                        // val m = ServiceLocator.apiBackend.getMessages(cid).firstOrNull { it.id == mid }
                        // if (m != null) ServiceLocator.apiBackend.setMessageLocalState(cid, mid, "starred", !m.isStarred)
                    messagesFor = { id -> if (canShowStarred(id)) starApi.getMessages(id) else emptyList() },
                    onRefresh = { refreshStarred(null).isEmpty() },
                    refreshFailures = { ids -> refreshStarred(ids) },
                    onToggleStar = { _, _ -> }, // Rich local acknowledgment below is authoritative.
                    toggleStarLocally = { cid, mid ->
                        var updated = false
                        starApi.withAuthScope(starOwner) {
                            if (canShowStarred(cid)) {
                                val m = starApi.getMessages(cid).firstOrNull { it.id == mid && it.isStarred && !it.isDeletedForMe }
                                if (m != null) {
                                    starApi.setMessageLocalState(cid, mid, "starred", false)
                                    updated = canShowStarred(cid) && starApi.getMessages(cid).firstOrNull { it.id == mid }?.isStarred == false
                                }
                            }
                        } && updated
                    },
                    onOpenConversation = { cid, mid ->
                        // Previous source retained (superseded below):
                        // ServiceLocator.apiBackend.conversations.firstOrNull { it.id == cid }?.let { c ->
                            // ServiceLocator.apiBackend.setActiveConversation(c.id)
                            // selectedConversation = c
                            // selectedInitialMessageId = mid
                            // route = AuthRoute.ChatDetail
                        if (canShowStarred(cid)) starApi.conversations.firstOrNull { it.id == cid }?.let { c ->
                            val m = mid?.let { id -> starApi.getMessages(cid).firstOrNull { it.id == id && it.isStarred && !it.isDeletedForMe } }
                            if (mid == null || m != null) {
                                starApi.setActiveConversation(c.id)
                                selectedConversation = c
                                selectedInitialMessageId = m?.takeUnless { it.isDeletedForEveryone }?.id
                                route = AuthRoute.ChatDetail
                            }
                        }
                    },
                    // Previous source retained (superseded below):
                    // onBack = { navigation.goBack() },
                    onBack = { if (starApi.authSnapshot() === starOwner) navigation.goBack() },
                )
                }
            }
            AuthRoute.ChatDetail -> run {
                val conversation = selectedConversation
                if (conversation == null) {
                    route = AuthRoute.Home
                } else {
                    ChatDetailHost(
                        conversation = conversation,
                        initialMessageId = selectedInitialMessageId,
                        onBack = {
                            ServiceLocator.apiBackend.setActiveConversation(null)
                            selectedConversation = null
                            selectedInitialMessageId = null
                            navigation.goBack()
                        },
                        onOpenConversation = { next ->
                            ServiceLocator.apiBackend.setActiveConversation(next.id)
                            selectedConversation = next
                            selectedInitialMessageId = null
                        },
                    )
                }
            }
        }
        } // Shared safe-area route container.
        } // Predictive route presentation; app lock and overlays stay outside.
        } // ChatFontScale provider
        } // ChatyWindowMetricsProvider
        }
        // Resolved status/navigation bar colours are drawn under the bars (Compose owns the painting;
        // the window stays transparent). User-picked colours win; unset bars take the theme surface.
        // Painted from the full-window root Box, NOT the route container above: the container
        // consumes the safeDrawing top/horizontal insets, so a top-anchored child there lands
        // BELOW the status bar (capture 40760917570: scrim at window y=128-255, bar y=0-128 bare).
        ChatySystemBarScrims(ServiceLocator.preferencesController, resolvedTheme.surfaceColor)
        // App-level calls, locks and notification islands are outside the route
        // container, so they need the same consumed safe-area boundary.
        // 14 Dec 2026: the launch changelog is disabled for now, so nothing holds the app lock behind it.
        // This starts true (release notes already finished) and goes back to false when the changelog returns.
        var releaseNotesFinished by androidx.compose.runtime.remember(route) { androidx.compose.runtime.mutableStateOf(true) }
        Box(Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )) {
        gate.Host()
        // Release notes must be dismissed before app-lock UI is presented.
        if (route == AuthRoute.Home) {
            com.example.chat.ui.onboarding.NotificationPermissionSheetHost(modifier = Modifier.fillMaxSize())
            // 14 Dec 2026: the changelog is commented out on Bandi's request, because it opened on every launch.
            // It used to open over Home whenever the release-notes identity differed from the last one seen.
            // Kept, not deleted, so it can come back: restore this line together with the releaseNotesFinished
            // initial value above (which is true only because nothing gates the app lock on the changelog now).
            // com.example.chat.ui.updates.UpdateChangelogHost(onFinished = { releaseNotesFinished = true })
        } else {
            releaseNotesFinished = false
        }
        } // Shared safe-area app overlays. Island owns its hardware anchor separately.
        com.example.chat.ui.calls.GlobalCallHost(isAuthenticated = ServiceLocator.apiBackend.isAuthenticated)
        // Dart shouldShowLock: authenticated && lock enabled && _appLockRequired.
        // Previous Home-only prerequisite: releaseNotesFinished && lockRequired.
        // Other protected destinations have no changelog and must not suppress the lock.
        if ((route != AuthRoute.Home || releaseNotesFinished) && protectedRoute && lockRequired && ServiceLocator.apiBackend.isAuthenticated &&
            ServiceLocator.preferencesController.security.isAppLockEnabled
        ) {
            com.example.chat.ui.settings.security.AppLockOverlay(
                preferences = ServiceLocator.preferencesController,
                lockService = ServiceLocator.localLockService,
                onUnlocked = { ServiceLocator.appLock.onUnlocked() },
            )
        }
        val toastPrefs = ServiceLocator.preferencesController
        ChatyEventToastOverlay(
            notificationService = ServiceLocator.notifications,
            preferences = toastPrefs,
            concealWhileLocked = lockRequired && ServiceLocator.apiBackend.isAuthenticated &&
                toastPrefs.security.isAppLockEnabled && toastPrefs.security.hideLockNotificationContent,
            content = { },
        )
        }
    }
    }
    }
    } // app-wide reference layout, including pushed pages
}

/** Honest work-in-progress destination for not-yet-ported auth screens. */
@Composable
private fun AuthWipStub(title: String, onBack: () -> Unit) {
    val theme = LocalThemeConfig.current
    Scaffold(containerColor = Color(theme.backgroundColor)) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            AuthBackButton(onClick = onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(title, color = Color(theme.primaryTextColor))
            }
        }
    }
}

/** ApiBackendService's auth profile -> domain UserProfile (presence/lastSeen are
 *  not carried by the auth payload; defaults are offline / now). */
private fun toDomainUser(u: com.example.chat.data.api.ApiUserProfile): com.example.chat.domain.models.UserProfile =
    com.example.chat.domain.models.UserProfile(
        id = u.id, displayName = u.displayName, username = u.username,
        avatarInitials = u.avatarInitials, avatarColorHex = u.avatarColorHex, about = u.about,
        lastSeenAt = java.time.Instant.now(), email = u.email, phone = u.phone, avatarUrl = u.avatarUrl,
        bannerUrl = u.bannerUrl, phoneVerified = u.phoneVerified,
    )

/** settings_root_screen.dart _editAccountAvatar/_editAccountBanner: pick (camera/gallery), upload through
 *  ProfileMediaService, then dataStore.updateUser(currentUser.copyWith(...)) which the api branch sends as
 *  api.updateProfile(displayName, about, username, avatarUrl) - the banner URL is uploaded but not sent. A
 *  cancelled pick throws a "cancelled" message, which the root screen swallows like Dart. */
internal class RootProfilePhoto(
    val avatar: suspend (com.example.chat.ui.settings.ProfileMediaSource) -> Unit,
    val banner: suspend (com.example.chat.ui.settings.ProfileMediaSource) -> Unit,
)

// 14 Dec 2026 (integration review): this annotation is NOT an orphan. A comment block between an
// annotation and its declaration does not detach it, so it marks the live rememberRootProfilePhoto
// below. Commenting it out is what broke run 49199909100 (AppRoot.kt:3160, "must be marked with the
// @Composable annotation").
@androidx.compose.runtime.Composable
// private fun rememberRootProfilePhoto(): RootProfilePhoto {
//     val flow = com.example.chat.ui.profile.rememberProfileMediaFlow(
//         service = {
//             com.example.chat.data.services.ProfileMediaService(
//                 storage = ServiceLocator.storageClient,
//                 currentUserId = { ServiceLocator.apiBackend.currentUser?.id ?: ServiceLocator.sessionManager.currentUserId() },
//                 imageCompressor = { b, sq, q -> com.example.chat.ui.profile.ProfileImageCompressor.compress(b, sq, q) },
//             )
//         },
//     )
//     fun dataSource(s: com.example.chat.ui.settings.ProfileMediaSource) =
//         com.example.chat.data.services.ProfileMediaSource.valueOf(s.name)
//     return RootProfilePhoto(
//         avatar = { source ->
//             val url = flow.avatar(dataSource(source))
//             val me = ServiceLocator.apiBackend.currentUser ?: throw Exception("Not authenticated")
//             ServiceLocator.apiBackend.updateProfile(
//                 displayName = me.displayName, about = me.about, username = me.username, avatarUrl = url,
//             )
//         },
//         banner = { source ->
//             // The banner URL used to be uploaded but never sent (the backend
//             // had no field for it); PUT /profile/me accepts banner_url now.
//             val url = flow.banner(dataSource(source))
//             val me = ServiceLocator.apiBackend.currentUser ?: throw Exception("Not authenticated")
//             ServiceLocator.apiBackend.updateProfile(
//                 displayName = me.displayName, about = me.about, username = me.username,
//                 avatarUrl = me.avatarUrl, bannerUrl = url,
//             )
//         },
//     )
// }
//
private fun rememberRootProfilePhoto(): RootProfilePhoto {
    val api = ServiceLocator.apiBackend
    val owner = api.authSnapshot()
    fun requireOwner() { check(api.authSnapshot() === owner && !owner.userId.isNullOrBlank()) { "Account changed; reopen profile photo." } }
    val storage = remember(owner) {
        com.example.chat.data.api.ApiMediaStorageClient(
            baseUrl = { requireOwner(); owner.baseUrl.trimEnd('/').replace(Regex("/api/v[0-9]+$"), "") },
            tenantId = { requireOwner(); owner.tenantId },
            token = { requireOwner(); owner.token },
            strictProfileUrls = true,
        )
    }
    val flow = androidx.compose.runtime.key(owner) { com.example.chat.ui.profile.rememberProfileMediaFlow(
        service = {
            com.example.chat.data.services.ProfileMediaService(
                storage = storage,
                currentUserId = { requireOwner(); owner.userId },
                // Previous synchronous Main-thread compression:
                // imageCompressor = { b, sq, q -> com.example.chat.ui.profile.ProfileImageCompressor.compress(b, sq, q) },
                imageCompressor = { b, sq, q ->
                    requireOwner()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        com.example.chat.ui.profile.ProfileImageCompressor.compress(b, sq, q)
                    }.also { requireOwner() }
                },
            )
        },
        // Previously relied only on keyed disposal and guarded storage/upload callbacks.
        isCurrent = { api.authSnapshot() === owner && !owner.userId.isNullOrBlank() },
    ) }
    fun dataSource(s: com.example.chat.ui.settings.ProfileMediaSource) =
        com.example.chat.data.services.ProfileMediaSource.valueOf(s.name)
    return RootProfilePhoto(
        avatar = { source ->
            requireOwner()
            val url = flow.avatar(dataSource(source))
            requireOwner()
            val me = api.currentUser ?: throw Exception("Not authenticated")
            ServiceLocator.apiBackend.updateProfile(
                displayName = me.displayName, about = me.about, username = me.username, avatarUrl = url, expectedScope = owner,
            )
        },
        banner = { source ->
            // The banner URL used to be uploaded but never sent (the backend
            // had no field for it); PUT /profile/me accepts banner_url now.
            requireOwner()
            val url = flow.banner(dataSource(source))
            requireOwner()
            val me = api.currentUser ?: throw Exception("Not authenticated")
            ServiceLocator.apiBackend.updateProfile(
                displayName = me.displayName, about = me.about, username = me.username,
                avatarUrl = me.avatarUrl, bannerUrl = url, expectedScope = owner,
            )
        },
    )
}

@Composable
private fun MessageManagementHost(onBack: () -> Unit) {
                val mmToast = androidx.compose.ui.platform.LocalContext.current
                com.example.chat.ui.settings.messagemanagement.MessageManagementPage(
                    preferencesController = ServiceLocator.preferencesController,
                    server = ServiceLocator.gbFeatures,
                    conversationSource = object : com.example.chat.ui.settings.messagemanagement.MessageManagementConversationSource {
                        override val conversations
                            get() = ServiceLocator.apiBackend.conversations.map {
                                com.example.chat.ui.settings.messagemanagement.MessageManagementConversation(it.id, it.title)
                            }
                    },
                    onBack = onBack,
                    showToast = { android.widget.Toast.makeText(mmToast, it, android.widget.Toast.LENGTH_SHORT).show() },
                )
}


/** One pre-auth screen layer. A covered layer stays composed (form state kept) but is measured, placed and
 *  clipped at zero size so it neither draws, takes touches, nor appears in the accessibility tree; the
 *  visible layer blocks touches from reaching anything under it. */
@Composable
private fun PreAuthLayer(visible: Boolean, content: @Composable () -> Unit) {
    val reduced = com.example.chat.ui.kit.rememberChatyReduceMotion()
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(visible) { shown = visible }
    val alpha by androidx.compose.animation.core.animateFloatAsState(
        if (shown) 1f else 0f, androidx.compose.animation.core.tween(if(reduced) 0 else 120), label = "auth-route-entry")
    val mod = if (visible) {
        Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }.pointerInput(Unit) {}
    } else {
        Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(0, 0) { placeable.place(0, 0) }
            }
            .clipToBounds()
    }
    androidx.compose.foundation.layout.Box(mod) { content() }
}

/**
 * Dart main.dart:739 ChatyTransitions.build(entry, exit): every pushed MaterialPageRoute enters with the configured entry
 * style and pops with its reverse. DEVIATION: the covered page's secondaryAnimation (exit style on the page underneath)
 * is not reproduced; only the pushed page's own enter/pop animation is.
 */
@Composable
private fun ChatyPushedPage(visible: Boolean, bannerPlaybackSelected: Boolean = false, content: @Composable () -> Unit) {
    val appearance = ServiceLocator.appearanceVariantController
    val entry = appearance.entryAnimation
    val reduceMotion = !com.example.chat.ui.kit.rememberSystemAnimationsAllowed() ||
        com.example.chat.ui.theme.LocalThemeConfig.current.animationLevel <= 0.0 ||
        com.example.chat.ui.kit.LocalReferenceLayoutPresentation.current.animationsDisabled
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        // Previous unconditional transitions retained inactive:
        // enter = com.example.chat.ui.core.theme.ChatyTransitions.enterTransition(entry),
        // exit = com.example.chat.ui.core.theme.ChatyTransitions.popExitTransition(entry),
        enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None
            else com.example.chat.ui.core.theme.ChatyTransitions.enterTransition(entry),
        exit = if (reduceMotion) androidx.compose.animation.ExitTransition.None
            else com.example.chat.ui.core.theme.ChatyTransitions.popExitTransition(entry),
    ) {
        // Pushed pages own their touches; banner visibility predicates are unchanged.
        com.example.chat.ui.kit.ChatyPredictiveBackSurface(resetKey = visible) {
            com.example.chat.ui.kit.PushedPageTouchGuard {
                com.example.chat.ui.profile.ProfileBannerSelection(visible && bannerPlaybackSelected, content)
            }
        }
    }
}

// Superseded account-screen source retained inactive:
//                     val acct = ServiceLocator.apiBackend.currentUser
//                     if (acct != null) Box(Modifier.fillMaxSize()) {
//                                 ServiceLocator.apiBackend.updateProfile(displayName = name, about = about, username = username, avatarUrl = avatarUrl)
//                             uploadProfilePhoto = { filename, bytes -> ServiceLocator.apiBackend.uploadProfilePhoto(filename, bytes) },
//                                 ServiceLocator.apiBackend.deleteUser(id)
//                             logout = { ServiceLocator.apiBackend.signOut() },
//                     }

// Superseded Settings > Edit Profile host retained inactive for audit:
//                 ChatyPushedPage(pushedEditProfile) {
//                     val editUser = ServiceLocator.apiBackend.currentUser?.let { toDomainUser(it) }
//                     if (editUser != null) {
//                         // Dart ProfileMediaService._pickCompressUpload: bounded pick -> crop dialog -> compress -> upload.
//                         val editFlow = com.example.chat.ui.profile.rememberProfileMediaFlow(
//                             service = {
//                                 com.example.chat.data.services.ProfileMediaService(
//                                     storage = ServiceLocator.storageClient,
//                                     currentUserId = { ServiceLocator.apiBackend.currentUser?.id ?: ServiceLocator.sessionManager.currentUserId() },
//                                     imageCompressor = { b, sq, q -> com.example.chat.ui.profile.ProfileImageCompressor.compress(b, sq, q) },
//                                 )
//                             },
//                         )
//                         Box(Modifier.fillMaxSize()) {
//                             com.example.chat.ui.profile.ProfileEditScreen(
//                                 user = editUser,
//                                 onBack = { pushedEditProfile = false },
//                                 // Dart ProfileMediaService.uploadAvatar/uploadBanner (Supabase storage 'profile-media').
//                                 onPickAvatar = { source ->
//                                     try { editFlow.avatar(com.example.chat.data.services.ProfileMediaSource.valueOf(source.name)) }
//                                     catch (_: com.example.chat.data.services.ProfileMediaCancelledException) { null }
//                                 },
//                                 onPickBanner = { source ->
//                                     try { editFlow.banner(com.example.chat.data.services.ProfileMediaSource.valueOf(source.name)) }
//                                     catch (_: com.example.chat.data.services.ProfileMediaCancelledException) { null }
//                                 },
//                                 onSave = { name, username, about, avatarUrl, bannerUrl ->
//                                     // PUT /profile/me (research 5.1) so username changes persist;
//                                     // the client falls back to the legacy route on servers that
//                                     // predate the profile plane. banner_url rides the plane too
//                                     // (backend gap pass 2026-11-08) - it was uploaded but never
//                                     // sent before.
//                                     ServiceLocator.apiBackend.updateProfile(
//                                         displayName = name, about = about, username = username,
//                                         avatarUrl = avatarUrl ?: editUser.avatarUrl,
//                                         bannerUrl = bannerUrl ?: editUser.bannerUrl,
//                                     )
//                                 },
//                                 // Live username availability (research 5.1). Servers predating
//                                 // the profile plane answer "available" and the save surfaces any
//                                 // conflict as a 409 instead.
//                                 checkUsernameAvailable = { candidate ->
//                                     try {
//                                         val r = ServiceLocator.apiBackend.usernameAvailability(candidate)
//                                         r.valid && r.available
//                                     } catch (_: Exception) {
//                                         true
//                                     }
//                                 },
//                             )
//                         }
//                     }
//                 }

/** Listener producers may hold backend locks. Always enqueue UI delivery, and
 * retire queued writes when the observing composition leaves. */
private class RootMainDelivery {
    private val attached = java.util.concurrent.atomic.AtomicBoolean(true)
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    fun dispatch(block: () -> Unit) { handler.post { if (attached.get()) block() } }
    fun close() { attached.set(false) }
}

// Previous GlobalSearch policy paths retained for source history:
//                 com.example.chat.ui.search.GlobalSearchScreen(
//                     isSearchSessionCurrent = { searchApi.authSnapshot() === searchAccount },
//                         check(searchApi.authSnapshot() === searchAccount) { "Account changed." }
//                         check(searchApi.authSnapshot() === searchAccount) { "Account changed." }
//                         check(searchApi.authSnapshot() === searchAccount) { "Account changed." }
//                         check(prefsS.preferencesReady && !searchVault.registryLoading && searchVault.registryError == null && !searchVault.isDecoyMode)
//                         check(searchApi.authSnapshot() === searchAccount) { "Account changed." }
//                     onOpenLockedChats = { if (searchApi.authSnapshot() === searchAccount) route = AuthRoute.HiddenVault },
//                         searchApi.conversations.firstOrNull { it.id == id && searchApi.authSnapshot() === searchAccount }?.let { c ->
//                         searchApi.conversations.firstOrNull { it.id == id && searchApi.authSnapshot() === searchAccount }?.let { c ->

// Previous implementation retained inactive (unified v4):
//                                 accountApi.deleteUser(id, expectedScope = accountOwner)
//                                 requireAccountOwner()
//                                 ServiceLocator.purgeLocalDataForDeletedAccount(id)

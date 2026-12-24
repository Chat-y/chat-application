package com.example.chat.ui.settings.security

import com.example.chat.ui.settings.state.settingsSnapshotFlow
import com.example.chat.ui.settings.state.collectSettingsState

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Pattern
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.TouchApp
import com.example.chat.ui.kit.ChatyConfirmationDialog as AlertDialog
import androidx.compose.material3.Button
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.data.services.LocalLockService
import com.example.chat.ui.settings.ChatyChoiceTile
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.ChatySettingsSection
import com.example.chat.ui.settings.ChatySettingsTile
import com.example.chat.ui.settings.ChatySwitchTile
import com.example.chat.ui.settings.ChatyTileValue
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

private val AutoLockOptions = listOf("Immediately", "15s", "30s", "1m", "5m", "15m")

private fun autoLockLabel(stored: String): String = when (stored) {
    "15s" -> "15 seconds"; "30s" -> "30 seconds"; "1m" -> "1 minute"; "5m" -> "5 minutes"; "15m" -> "15 minutes"
    else -> stored
}

private fun lockMethodName(stored: String): String = when (stored) {
    "Biometric" -> "Fingerprint or face"; "Device Credential" -> "Phone lock"; else -> stored
}

private fun lockMethodLabel(stored: String): String = when (stored) {
    "PIN" -> "a PIN"; "Pattern" -> "a pattern"; "Password" -> "a password"
    "Biometric" -> "your fingerprint or face"; "Device Credential" -> "your phone's lock"; else -> stored
}

private sealed interface Modal {
    data object AboutProtection : Modal
    class Verify(val result: CompletableDeferred<Boolean>) : Modal
    class Pick(val current: LockMethodType, val result: CompletableDeferred<LockMethodType?>) : Modal
    class Setup(val method: String, val pinLength: Int, val result: CompletableDeferred<Boolean>) : Modal
    class TestLock(val result: CompletableDeferred<Boolean>) : Modal
    class SecretPhrase(val result: CompletableDeferred<String?>) : Modal
}

/**
 * Native Kotlin/Compose security settings screen.
 * Flow decisions live in [SecurityFlowRunner] and are covered by JVM tests.
 * [onOpenLockedChats] is supplied by the navigation host.
 */
@Composable
fun SecurityCenterScreen(
    preferences: ChatyPreferencesController,
    lockService: LocalLockService,
    onBack: () -> Unit,
    onOpenLockedChats: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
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
            snapshot = { preferences.scopeGeneration to preferences.security },
            addListener = preferences::addListener, removeListener = preferences::removeListener)
    }
//     val accountGeneration = preferences.scopeGeneration
    val selected by selectedFlow.collectSettingsState()
    val accountGeneration = selected.first
    var pinLength by remember(preferences, accountGeneration) { mutableIntStateOf(4) }
//     var biometricAvailable by remember { mutableStateOf(false) }
    var biometricAvailable by remember(preferences, accountGeneration) { mutableStateOf(false) }
    /** False until the chosen method has a saved secret, so the row never claims a PIN that was not set. */
    var methodReady by remember(preferences, accountGeneration) { mutableStateOf(false) }
    var modal by remember(preferences, accountGeneration) { mutableStateOf<Modal?>(null) }
    var active by remember(preferences, accountGeneration) { mutableStateOf(true) }
    var flowBusy by remember(preferences, accountGeneration) { mutableStateOf(false) }
    // Pending callers get a safe terminal answer if their modal or screen disappears.
    DisposableEffect(modal) {
        val pending = modal
        onDispose {
            when (pending) {
                is Modal.Verify -> pending.result.complete(false)
                is Modal.TestLock -> pending.result.complete(false)
                is Modal.Setup -> pending.result.complete(false)
                is Modal.Pick -> pending.result.complete(null)
                is Modal.SecretPhrase -> pending.result.complete(null)
                else -> Unit // Informational modals do not own a pending result.
            }
        }
    }
    DisposableEffect(preferences, accountGeneration) { onDispose { active = false } }

    suspend fun loadCapabilities() {
        val pl = lockService.getPinLength()
        val bio = lockService.canUseBiometrics()
        val method = SecurityFlowRunner.methodTypeOf(preferences.security.lockMethod)
        val ready = !SecurityFlowPlan.hasVerifiableSecret(method) || lockService.hasCredential(SecurityFlowPlan.methodStorageKey(method))
        if (!active || preferences.scopeGeneration != accountGeneration) return
        pinLength = pl
        biometricAvailable = bio
        methodReady = ready
    }
//     LaunchedEffect(preferences, accountGeneration) { loadCapabilities() }
    LaunchedEffect(preferences, accountGeneration, selected.second.lockMethod, selected.second.isAppLockEnabled) {
        try { loadCapabilities() }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) {
            if (active && preferences.scopeGeneration == accountGeneration) {
                snackbar.showSnackbar("Could not read device lock support. Reopen this page to retry.")
            }
        }
    }

    fun showToast(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    val host = remember(preferences, lockService, accountGeneration) {
        object : SecurityFlowHost {
            override fun currentLockMethod() = preferences.security.lockMethod
            override fun isAppLockEnabled() = preferences.security.isAppLockEnabled
            override suspend fun hasCredential(storageKey: String) = lockService.hasCredential(storageKey)
            override suspend fun authenticateBiometric(reason: String) = lockService.authenticateBiometric(reason)
            override suspend fun authenticateDeviceCredential(reason: String) = lockService.authenticateDeviceCredential(reason)
            override suspend fun showVerifyOverlay(): Boolean {
                val d = CompletableDeferred<Boolean>(); modal = Modal.Verify(d); return d.await().also { modal = null }
            }
            override suspend fun pickMethod(current: LockMethodType): LockMethodType? {
                val d = CompletableDeferred<LockMethodType?>(); modal = Modal.Pick(current, d); return d.await().also { modal = null }
            }
            override suspend fun setupCredential(storageKey: String, pinLength: Int): Boolean {
                val d = CompletableDeferred<Boolean>(); modal = Modal.Setup(storageKey, pinLength, d); return d.await().also { modal = null }
            }
            override suspend fun reloadCapabilities() = loadCapabilities()
            override fun toast(message: String) = showToast(message)
            override fun isActive() = active && preferences.scopeGeneration == accountGeneration
            override fun applySecurity(lockMethod: String?, appLockEnabled: Boolean?, logTitle: String) {
//                 val latest = preferences.security
//                 preferences.updateSecurity(
                if (!isActive()) return
                val latest = preferences.security
                preferences.updateSecurity(
                    latest.copy(
                        lockMethod = lockMethod ?: latest.lockMethod,
                        isAppLockEnabled = appLockEnabled ?: latest.isAppLockEnabled,
                    ),
                    logTitle = logTitle,
                )
            }
        }
    }

    // Test prompts share the same busy gate as lock-setting flows.
    fun testNativeMethod(biometric: Boolean) {
        if (flowBusy || modal != null || !host.isActive()) return
        flowBusy = true
        scope.launch {
            try {
                val ok = if (biometric) lockService.authenticateBiometric("Test biometric unlock for Chaty")
                    else lockService.authenticateDeviceCredential("Test your device screen lock for Chaty")
                if (host.isActive()) showToast(if (ok) "Device authentication works." else "Device authentication failed or was cancelled.")
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (host.isActive()) showToast("Device authentication is unavailable. Try again.")
            } finally { flowBusy = false }
        }
    }

    fun runFlow(intent: SecurityIntent, target: LockMethodType? = null, setupPinLength: Int? = null) {
//         if (flowBusy) return
//         if (flowBusy || !host.isActive()) return
        if (flowBusy || modal != null || !host.isActive()) return
        flowBusy = true
        scope.launch {
            try { SecurityFlowRunner.run(host, intent, target, setupPinLength, pinLength) }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { showToast("Could not update the lock setting. Try again.") }
            finally { flowBusy = false; modal = null }
        }
    }

//     @Suppress("UNUSED_EXPRESSION") version
//     val security = preferences.security
    // Version counter replaced by selected lifecycle state.
    val security = selected.second
    com.example.chat.ui.kit.ProtectSensitiveWindow(active = security.isAppLockEnabled)
    val lockedChats = security.lockedConversationIds.size

    Box(Modifier.fillMaxSize()) {
        ChatySettingsPage(
            title = "Security",
            subtitle = "Who can open Chaty on this phone",
            onBack = onBack,
        ) {
            ChatySettingsSection(title = "App lock", description = "Locks Chaty on this phone. It does not encrypt your messages.") {
                androidx.compose.runtime.key("security-setting-1") {
                    ChatySwitchTile(
                        icon = Icons.Rounded.Lock,
                        title = "Lock Chaty",
                        subtitle = if (security.isAppLockEnabled) "You unlock Chaty with ${lockMethodLabel(security.lockMethod)}"
                        else "Ask for a PIN, pattern, password, fingerprint or face, or your phone's lock",
                        value = security.isAppLockEnabled,
                        onChanged = { v -> runFlow(if (v) SecurityIntent.enableLock else SecurityIntent.disableLock) },
                    )
                }
                androidx.compose.runtime.key("security-setting-2") {
                    ChatySettingsTile(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "Unlock method",
                        subtitle = "Used for app lock and for locked chats",
                        trailing = { ChatyTileValue(if (methodReady) lockMethodName(security.lockMethod) else "Not set") },
                        onTap = { runFlow(SecurityIntent.changeMethod) },
                    )
                }
                if (security.isAppLockEnabled) {
                    if (security.lockMethod == "Biometric") androidx.compose.runtime.key("security-setting-3") {
                        ChatySettingsTile(
                            icon = Icons.Rounded.Fingerprint,
                            title = "Test fingerprint or face",
                            subtitle = if (biometricAvailable) "Check that Chaty can use it" else "Nothing is set up on this phone",
                            trailing = { ChatyTileValue(if (biometricAvailable) "Ready" else "Unavailable") },
                            enabled = !flowBusy,
                            onTap = { testNativeMethod(true) },
                        )
                    }
                    if (security.lockMethod == "Device Credential") androidx.compose.runtime.key("security-setting-4") {
                        ChatySettingsTile(
                            icon = Icons.Rounded.PhonelinkLock,
                            title = "Test your phone's lock",
                            subtitle = "Android checks your PIN, pattern, password, fingerprint or face",
                            enabled = !flowBusy,
                            onTap = { testNativeMethod(false) },
                        )
                    }
                    if (security.lockMethod == "PIN") {
                        androidx.compose.runtime.key("security-setting-5") {
                            ChatyChoiceTile(
                                title = "PIN length",
                                options = listOf("4 digits", "6 digits"),
                                selectedOption = if (pinLength == 6) "6 digits" else "4 digits",
                                optionLabel = { it },
                                onSelected = { v ->
                                    val requested = if (v == "6 digits") 6 else 4
                                    if (requested != pinLength) runFlow(SecurityIntent.changeCredential, LockMethodType.pin, requested)
                                },
                            )
                        }
                        androidx.compose.runtime.key("security-setting-6") {
                            ChatySettingsTile(
                                icon = Icons.Rounded.Pin,
                                title = "Change PIN",
                                subtitle = "Kept in secure storage on this phone",
                                onTap = { runFlow(SecurityIntent.changeCredential, LockMethodType.pin, pinLength) },
                            )
                        }
                    }
                    if (security.lockMethod == "Password") androidx.compose.runtime.key("security-setting-7") {
                        ChatySettingsTile(
                            icon = Icons.Rounded.Password,
                            title = "Change password",
                            subtitle = "Kept in secure storage on this phone",
                            onTap = { runFlow(SecurityIntent.changeCredential, LockMethodType.password) },
                        )
                    }
                    if (security.lockMethod == "Pattern") {
                        androidx.compose.runtime.key("security-setting-8") {
                            ChatySettingsTile(
                                icon = Icons.Rounded.Pattern,
                                title = "Change pattern",
                                subtitle = "Draw a new pattern on a 3\u00D73 grid",
                                onTap = { runFlow(SecurityIntent.changeCredential, LockMethodType.pattern) },
                            )
                        }
                        androidx.compose.runtime.key("security-setting-9") {
                            ChatySwitchTile(
                                icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.eyeOff),
                                title = "Hide the pattern",
                                subtitle = "Do not show lines while you draw",
                                value = security.makePatternInvisible,
                                onChanged = { v -> if (host.isActive()) preferences.updateSecurity(preferences.security.copy(makePatternInvisible = v), logTitle = "Pattern visibility") },
                            )
                        }
                        androidx.compose.runtime.key("security-setting-10") {
                            ChatySwitchTile(
                                icon = Icons.Rounded.TouchApp,
                                title = "Vibrate while drawing",
                                value = !security.disablePatternVibration,
                                onChanged = { v -> if (host.isActive()) preferences.updateSecurity(preferences.security.copy(disablePatternVibration = !v), logTitle = "Pattern vibration") },
                            )
                        }
                    }
                    androidx.compose.runtime.key("security-setting-11") {
                        ChatyChoiceTile(
                            title = "Lock again after",
                            subtitle = "How long Chaty can be in the background",
                            options = AutoLockOptions,
                            selectedOption = security.autoLockTimeout,
                            optionLabel = ::autoLockLabel,
                            onSelected = { v -> if (host.isActive()) preferences.updateSecurity(preferences.security.copy(autoLockTimeout = v), logTitle = "Auto Lock Timeout") },
                        )
                    }
                    androidx.compose.runtime.key("security-setting-12") {
                        ChatySwitchTile(
                            icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.notificationsOff),
                            title = "Hide message text while locked",
                            subtitle = "Alerts show dots instead of the message",
                            value = security.hideLockNotificationContent,
                            onChanged = { v -> if (host.isActive()) preferences.updateSecurity(preferences.security.copy(hideLockNotificationContent = v), logTitle = "Lock notification privacy") },
                        )
                    }
                    androidx.compose.runtime.key("security-setting-13") {
                        ChatySettingsTile(
                            icon = Icons.Rounded.LockOpen,
                            title = "Try the lock screen",
                            subtitle = "See what opening Chaty will ask for",
                            onTap = { if (!flowBusy && host.isActive()) modal = Modal.TestLock(CompletableDeferred()) },
                        )
                    }
                }
            }
            ChatySettingsSection(title = "Locked chats", description = "Locked chats need your unlock method, even when app lock is off.") {
                ChatySettingsTile(
                    icon = Icons.Outlined.Lock,
                    title = "Open locked chats",
                    subtitle = "See, open or unlock them",
                    trailing = { ChatyTileValue(if (lockedChats == 0) "None" else "$lockedChats") },
                    onTap = { if (host.isActive()) onOpenLockedChats() },
                )
                ChatySwitchTile(
                    icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.eyeOff),
                    title = "Hide locked chats",
                    subtitle = "Keep them out of the chat list",
                    value = security.hideLockedChats,
                    onChanged = { if (host.isActive()) preferences.updateSecurity(preferences.security.copy(hideLockedChats = it), logTitle = "Hide locked chats") },
                )
                ChatySwitchTile(
                    icon = Icons.Rounded.TouchApp,
                    title = "Open from the Chaty title",
                    subtitle = if (security.hideLockedChats) "Tap the title on the home screen to unlock them" else "Turn on Hide locked chats first",
                    value = security.entryByAppTitle,
                    enabled = security.hideLockedChats,
                    onChanged = { v -> if (host.isActive()) preferences.updateSecurity(preferences.security.copy(entryByAppTitle = v), logTitle = "Title tap vault entry") },
                )
                ChatySwitchTile(
                    icon = Icons.Rounded.Key,
                    title = "Open with a secret word",
                    subtitle = "Type your word or emoji in search to reveal them. You still have to unlock.",
                    value = security.entryBySecretPhrase,
                    onChanged = { v ->
                        if (!flowBusy && host.isActive()) {
                            flowBusy = true
                            scope.launch {
                                try {
                                    if (v) {
                                        if (preferences.security.isAppLockEnabled &&
                                            !SecurityFlowRunner.verifyCurrent(host, SecurityFlowRunner.methodTypeOf(preferences.security.lockMethod))) return@launch
                                        val d = CompletableDeferred<String?>()
                                        modal = Modal.SecretPhrase(d)
                                        val phrase = d.await().also { modal = null }
                                        if (phrase.isNullOrEmpty() || !host.isActive()) return@launch
                                        lockService.setSecretPhrase(phrase)
                                        if (!host.isActive()) return@launch
                                        preferences.updateSecurity(preferences.security.copy(entryBySecretPhrase = true), logTitle = "Secret search phrase entry")
                                    } else {
                                        preferences.updateSecurity(preferences.security.copy(entryBySecretPhrase = false), logTitle = "Secret search phrase disabled")
                                    }
                                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                                catch (_: Exception) { showToast("Could not save the secret word. Nothing changed.") }
                                finally { flowBusy = false; modal = null }
                            }
                        }
                    },
                )
            }
            ChatySettingsSection(title = "Screen and messages") {
                ChatySwitchTile(
                    icon = Icons.Rounded.Screenshot,
                    title = "Block screenshots",
                    subtitle = "Also blanks Chaty in the recent apps list, where the phone allows it",
                    value = security.protectFromScreenshots,
                    onChanged = { v -> if (host.isActive()) preferences.updateSecurity(preferences.security.copy(protectFromScreenshots = v), logTitle = "Screen & preview security") },
                )
                ChatySettingsTile(
                    icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.info),
                    title = "Messages are not end-to-end encrypted",
                    subtitle = "The Chaty service can read them. Tap to learn more.",
                    onTap = { modal = Modal.AboutProtection },
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    val setupAdapter = remember(lockService) { LockSetupServiceAdapter(lockService) }
    when (val m = modal) {
        Modal.AboutProtection -> AlertDialog(
            onDismissRequest = { modal = null },
            title = { Text("What is protected") },
            text = {
                Text(
                    "Messages: sent over HTTPS, so others on your network cannot read them. The Chaty service can. The same goes for photos and files you upload.\n\n" +
                        "Large files sent phone to phone: encrypted in pieces with AES-GCM. If that cannot be set up, the transfer stops.\n\n" +
                        "App lock and locked chats: stop someone else opening Chaty on this phone. They do not remove copies from other phones, the service, your gallery or backups, and may not hold on a rooted phone.",
                )
            },
            confirmButton = { TextButton(onClick = { modal = null }) { Text("Done") } },
        )
        is Modal.Verify -> LockOverlayDialog(preferences, lockService, "Confirm it's you", "Verify your current lock to continue", m.result)
        is Modal.TestLock -> LockOverlayDialog(preferences, lockService, "Test Chaty Lock", "Authenticate to verify your Chaty Lock configuration", m.result) { modal = null }
        is Modal.Pick -> LockMethodSelectorSheet(setupAdapter, m.current) { m.result.complete(it) }
        is Modal.Setup -> LockCredentialSetupSheet(m.method, m.pinLength, setupAdapter, replaceExisting = true) { m.result.complete(it) }
        is Modal.SecretPhrase -> SecretPhraseDialog(m.result)
        null -> {}
    }
}

@Composable
private fun LockOverlayDialog(
    preferences: ChatyPreferencesController,
    lockService: LocalLockService,
    title: String,
    reason: String,
    result: CompletableDeferred<Boolean>,
    onClosed: () -> Unit = {},
) {
    Dialog(
        onDismissRequest = { result.complete(false); onClosed() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
    ) {
        Box(Modifier.fillMaxSize()) {
            AppLockOverlay(
                preferences = preferences,
                lockService = lockService,
                onUnlocked = { result.complete(true); onClosed() },
                title = title,
                reason = reason,
            )
        }
    }
}

@Composable
private fun SecretPhraseDialog(result: CompletableDeferred<String?>) {
    val colors = LocalAppColors.current
    var text by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
        properties = DialogProperties(securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
        onDismissRequest = { result.complete(null) },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {

//Icon(Icons.Rounded.Key, null, tint = colors.accent)
                com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.key, Icons.Rounded.Key, null, tint = colors.accent)
                Spacer(Modifier.width(8.dp))
                Text("Choose a secret word")
            }
        },
        text = {
            Column {
                Text(
                    "Typing it in search reveals your hidden chats. You still have to unlock them.",
                    fontSize = 13.sp, color = colors.foregroundSecondary,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Secret word or emoji") },
                    placeholder = { Text("6 or more characters") },
                    singleLine = true,
                    supportingText = { Text(CredentialStrength.phraseError(text) ?: "Keep this phrase private.") },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = confirmation, onValueChange = { confirmation = it },
                    label = { Text("Type it again") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    isError = confirmation.isNotEmpty() && confirmation != text,
                    supportingText = { if (confirmation.isNotEmpty() && confirmation != text) Text("Phrases do not match.") })
            }
        },
        dismissButton = { TextButton(onClick = { result.complete(null) }) { Text("Cancel") } },
        confirmButton = {
            Button(enabled = CredentialStrength.phraseError(text) == null && text == confirmation, onClick = { val t = text.trim(); if (CredentialStrength.phraseError(t) == null && text == confirmation) { text = ""; confirmation = ""; result.complete(t) } }) { Text("Save") }
        },
    )
}

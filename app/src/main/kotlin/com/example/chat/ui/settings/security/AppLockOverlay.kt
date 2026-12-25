package com.example.chat.ui.settings.security

import androidx.compose.ui.graphics.graphicsLayer
import com.example.chat.ui.kit.springInteractiveScale
import com.example.chat.ui.kit.chatyGlassWash
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.sp
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.data.services.LocalLockService
import kotlinx.coroutines.launch

/**
 * Port of AppLockOverlayModal (app_lock_overlay.dart). Full-screen, back is
 * swallowed (PopScope canPop:false). [onUnlocked] is invoked only by
 * [AppLockController] after a verified credential or native auth success.
 * [onSetupMissingCredential] hosts the LockCredentialSetupModal flow (returns
 * true when a credential was configured, then capabilities reload).
 * Pending visual check: key press scale animation, haptics, Material icons.
 */
@Composable
fun AppLockOverlay(
    preferences: ChatyPreferencesController,
    lockService: LocalLockService,
    onUnlocked: () -> Unit,
    title: String = "Chaty Lock",
    reason: String = "Authenticate to unlock Chaty",
    onSetupMissingCredential: (suspend (method: String, pinLength: Int) -> Boolean)? = null,
) {
    com.example.chat.ui.kit.ProtectSensitiveWindow()
    val scope = rememberCoroutineScope()
    val security = preferences.security
    val method = security.lockMethod
    val owner = preferences.scopeGeneration
    val currentOnUnlocked by rememberUpdatedState(onUnlocked)
    // The prior remember(lockService) retained an old callback and authentication owner.
    val controller = remember(lockService, preferences, owner, method, reason) {
        AppLockController(lockService, { method }, reason) {
            if (preferences.scopeGeneration == owner && preferences.security.lockMethod == method) {
                currentOnUnlocked()
            }
        }
    }
    DisposableEffect(controller) { onDispose { controller.dispose() } }
    val ui by controller.state.collectAsState()
    var password by remember(controller) { mutableStateOf("") }
    val cs = MaterialTheme.colorScheme
    val locked = !ui.capabilitiesReady || ui.busy || ui.cooldownSeconds > 0

    BackHandler(enabled = true) { /* canPop: false */ }
    // Dart _setupMissingCredential: LockCredentialSetupModal.show(method, pinLength), then reload capabilities.
    // When the caller supplies no host hook (all current call sites), the overlay hosts the sheet itself.
    var setupRequest by remember(controller) { mutableStateOf<Pair<String, Int>?>(null) }
    setupRequest?.let { (setupMethod, setupPinLength) ->
        LockCredentialSetupSheet(setupMethod, setupPinLength, remember(lockService) { LockSetupServiceAdapter(lockService) }) { configured ->
            setupRequest = null
            if (configured) scope.launch { controller.loadCapabilities() }
        }
    }
    LaunchedEffect(controller) {
        controller.loadCapabilities()
        if (controller.state.value.capabilitiesReady) controller.startNativeMethodIfNeeded()
    }
    LaunchedEffect(controller, ui.cooldownSeconds > 0) {
        while (controller.state.value.cooldownSeconds > 0) {
            delay(1_000)
            controller.refreshCooldown()
        }
    }
    LaunchedEffect(ui.errorMessage) { if (ui.errorMessage.isNotEmpty() && method == "Password") password = "" }
    // A wrong try shakes the dots or the pattern sideways, the way a head shakes no.
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    val stillLock = com.example.chat.ui.kit.rememberChatyReduceMotion()
    LaunchedEffect(ui.errorMessage) {
        if (ui.errorMessage.isNotEmpty() && !stillLock) {
            for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) shake.animateTo(x, androidx.compose.animation.core.tween(45))
        }
    }
    val dark = com.example.chat.ui.theme.LocalThemeConfig.current.isDark

    Box(Modifier.fillMaxSize().semantics { paneTitle = title; isTraversalGroup = true }
        .chatyLockBackdrop(cs.background, cs.primary, dark), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().widthIn(max = 430.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Owner, 2026-12-25: lock screen redesigned in the clean style of phone lock screens (iQOO, Moto): a small
            // lock glyph, a light title, small dots and plain light numerals. Previous: a large tinted icon disc,
            // heavy title, big outlined dots and frosted keys with letters.
            com.example.chat.ui.icons.ChatyIcon(
                com.example.chat.ui.icons.ChatyIconId.lock,
                semanticLabel = null,
                modifier = Modifier.size(24.dp),
                color = cs.onBackground.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(14.dp))
            Text(when (method) { "PIN" -> "Enter PIN"; "Pattern" -> "Draw your pattern"; "Password" -> "Enter password"; else -> title },
                modifier = Modifier.semantics { heading() }, color = cs.onBackground, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(
                if (method == "Device Credential") "Use your device screen lock to continue" else "to open $title".removePrefix("to open ").let { "Unlock $it" },
                color = cs.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            if (ui.errorMessage.isNotEmpty()) {
                Text(
                    ui.errorMessage, color = cs.onErrorContainer, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.clip(RoundedCornerShape(12.dp)).background(cs.errorContainer).padding(12.dp),
                )
                Spacer(Modifier.height(16.dp))
            }
            val credentialMethod = method == "PIN" || method == "Pattern" || method == "Password"
            if (!ui.capabilitiesReady) {
                if (ui.capabilityError) {
                    Button(onClick = { scope.launch { controller.loadCapabilities() } }) { Text("Retry reading lock settings") }
                } else {
                    CircularProgressIndicator()
                    Text("Checking lock settings...", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            } else if (!ui.hasConfiguredCredential && credentialMethod) {
                Text("This lock method has not been configured securely on this device yet.", color = cs.onBackground, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Button(onClick = {
                    scope.launch {
                        // A missing/corrupt credential is not authorization to replace the lock.
                        if (!lockService.authenticateDeviceCredential("Verify your device screen lock to repair Chaty Lock")) return@launch
                        val host = onSetupMissingCredential
                        if (host == null) setupRequest = method to ui.pinLength
                        else if (host(method, ui.pinLength)) controller.loadCapabilities()
                    }
                }) { Text("Set up $method") }
            } else when (method) {
                "PIN" -> {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(Modifier.graphicsLayer { translationX = shake.value * density }) { PinDots(ui.pinLength, ui.enteredPin.length) }
                    }
                    if (ui.cooldownSeconds > 0) Text("Try again in ${ui.cooldownSeconds / 60}:${(ui.cooldownSeconds % 60).toString().padStart(2, '0')}", modifier = Modifier.semantics { stateDescription = "Retry available in ${ui.cooldownSeconds} seconds" })
                    Spacer(Modifier.height(24.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    PinKeypad(
                        cooldownSeconds = ui.cooldownSeconds,
                        enabled = !locked,
                        biometricEnabled = !ui.busy && ui.biometricAvailable,
                        deleteEnabled = !ui.busy && ui.enteredPin.isNotEmpty(),
                        onDigit = { d -> scope.launch { controller.verifyPinDigit(d) } },
                        onBiometric = { scope.launch { controller.runNativeAuthentication("Biometric") } },
                        onDelete = { controller.deleteDigit() },
                    )
                    }
                    Spacer(Modifier.height(12.dp))
                    NativeFallbacks(ui.biometricAvailable, ui.busy, controller, scope, "Use fingerprint / Face unlock")
                }
                "Pattern" -> {
                    PatternLockPad(
                        modifier = Modifier.graphicsLayer { translationX = shake.value * density },
                        hideTrace = security.makePatternInvisible,
                        enableHaptics = !security.disablePatternVibration,
                        onPatternComplete = { p -> scope.launch { controller.verifySecret("Pattern", p) } },
                    )
                    Spacer(Modifier.height(14.dp))
                    NativeFallbacks(ui.biometricAvailable, ui.busy, controller, scope, "Use fingerprint / Face unlock")
                }
                "Password" -> {
                    // Owner, 2026-12-25: password entry in the same clean style as the PIN and pattern screens: a soft
                    // filled field with no label box, the dots spaced like a phone's lock screen, and an eye to check it.
                    var reveal by remember(controller) { mutableStateOf(false) }
                    androidx.compose.material3.TextField(
                        value = password, onValueChange = { password = it },
                        enabled = !locked, singleLine = true,
                        placeholder = { Text("Password", color = cs.onSurfaceVariant) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, letterSpacing = if (reveal) 0.5.sp else 4.sp, textAlign = TextAlign.Center),
                        trailingIcon = {
                            androidx.compose.material3.IconButton(onClick = { reveal = !reveal }) {
                                com.example.chat.ui.icons.ChatyIcon(if (reveal) com.example.chat.ui.icons.ChatyIconId.eyeOff else com.example.chat.ui.icons.ChatyIconId.eye,
                                    semanticLabel = if (reveal) "Hide password" else "Show password", color = cs.onSurfaceVariant, size = 22.dp)
                            }
                        },
                        colors = androidx.compose.material3.TextFieldDefaults.colors(
                            focusedContainerColor = cs.onBackground.copy(alpha = 0.06f), unfocusedContainerColor = cs.onBackground.copy(alpha = 0.045f),
                            disabledContainerColor = cs.onBackground.copy(alpha = 0.03f),
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                        ),
                        visualTransformation = if (reveal) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (!locked) {
                                val submitted = password
                                password = ""
                                scope.launch { controller.verifySecret("Password", submitted) }
                            }
                        }),
                        shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            val submitted = password
                            password = ""
                            scope.launch { controller.verifySecret("Password", submitted) }
                        },
                        enabled = !locked, shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        if (ui.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Unlock")
                    }
                    Spacer(Modifier.height(10.dp))
                    NativeFallbacks(ui.biometricAvailable, ui.busy, controller, scope, "Use biometric instead")
                }
                else -> {
                    Spacer(Modifier.height(8.dp))
                    if (ui.busy) CircularProgressIndicator() else Button(onClick = { scope.launch { controller.runNativeAuthentication(method) } }) {
                        Text(if (method == "Device Credential") "Authenticate with device lock" else "Scan biometric")
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeFallbacks(
    biometricAvailable: Boolean,
    busy: Boolean,
    controller: AppLockController,
    scope: kotlinx.coroutines.CoroutineScope,
    biometricLabel: String,
) {
    val cs = MaterialTheme.colorScheme
    if (biometricAvailable) {
        TextButton(modifier = Modifier.heightIn(min = 48.dp), onClick = { scope.launch { controller.runNativeAuthentication("Biometric") } }, enabled = !busy) {
            Text(biometricLabel, color = cs.primary)
        }
    }
    TextButton(modifier = Modifier.heightIn(min = 48.dp), onClick = { scope.launch { controller.runNativeAuthentication("Device Credential") } }, enabled = !busy) {
        Text("Can't remember? Use device screen lock", fontSize = 14.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun PinDots(length: Int, filledCount: Int) {
    val cs = MaterialTheme.colorScheme
    val still = com.example.chat.ui.kit.rememberChatyReduceMotion()
    Row(Modifier.semantics { stateDescription = "$filledCount of $length digits entered"; liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        repeat(length) { i ->
            val on = i < filledCount
            // Each dot fills with a small pop as its digit goes in.
            val scale by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0.62f,
                if (still) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(0.42f, 520f), label = "pinDot")
            Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(cs.onBackground.copy(alpha = 0.22f)))
                Box(Modifier.size(12.dp).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (on) 1f else 0f }.clip(CircleShape).background(cs.onBackground))
            }
        }
    }
}

private val keySub = mapOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "0" to "+")

@Composable
private fun PinKeypad(
    cooldownSeconds: Int,
    enabled: Boolean,
    biometricEnabled: Boolean,
    deleteEnabled: Boolean,
    onDigit: (String) -> Unit,
    onBiometric: () -> Unit,
    onDelete: () -> Unit,
) {
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
    Column(Modifier.semantics { if (cooldownSeconds > 0) stateDescription = "Locked for $cooldownSeconds seconds" }.widthIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                r.forEach { d -> Box(Modifier.weight(1f)) { NumberKey(d, keySub[d] ?: "", enabled) { onDigit(d) } } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) { ActionKey(Icons.Rounded.Fingerprint, "Use biometric", biometricEnabled, onBiometric) }
            Box(Modifier.weight(1f)) { NumberKey("0", "+", enabled) { onDigit("0") } }
            Box(Modifier.weight(1f)) { ActionKey(Icons.AutoMirrored.Rounded.Backspace, "Delete last digit", deleteEnabled, onDelete) }
        }
    }
}

@Composable
private fun NumberKey(label: String, sub: String, enabled: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = com.example.chat.ui.theme.LocalThemeConfig.current.isDark
    // Round frosted keys, like glass buttons resting on the colour behind.
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.size(72.dp).then(Modifier.springInteractiveScale(0.9f, enableHaptic = false)).clip(CircleShape)
                .background(cs.onBackground.copy(alpha = if (dark) 0.07f else 0.045f))
                .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Digit $label", onClick = onTap),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(label, color = cs.onSurface, fontSize = 32.sp, fontWeight = FontWeight.Light)
        }
    }
}

@Composable
private fun ActionKey(icon: ImageVector, label: String, enabled: Boolean, onTap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(72.dp).clip(CircleShape)
                .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = label, onClick = onTap),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(icon, contentDescription = label, modifier = Modifier.size(26.dp),
                tint = if (enabled) cs.onSurface.copy(alpha = 0.85f) else cs.onSurface.copy(alpha = 0.25f))
        }
    }
}

/** The lock screen's own backdrop: soft pools of the accent over the page colour. */
private fun Modifier.chatyLockBackdrop(page: Color, accent: Color, dark: Boolean): Modifier =
    this.then(Modifier.chatyGlassWash(page, accent, dark))

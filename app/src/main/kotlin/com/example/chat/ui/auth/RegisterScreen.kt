package com.example.chat.ui.auth

import com.example.chat.ui.core.components.auth.ChatyUiTokens
import com.example.chat.ui.icons.ChatyIconId

import com.example.chat.ui.core.components.auth.PhoneNumberEntry
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.example.chat.core.auth.friendlyRegisterError
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.core.validators.ChatyValidators
import com.example.chat.ui.theme.LocalThemeConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Result of the workspace availability/self-registration probe
 *  (ApiBackendService.checkOrganization on the Dart side). */
data class OrgCheckResult(val name: String, val allowUserRegistration: Boolean)

/** Port of lib/features/auth/register_screen.dart.
 *
 *  Injected seams (wired by AppRoot):
 *  - [register]: default-tenant sign-up (ApiBackendService.register).
 *  - [checkOrganization]: workspace probe. The ApiBackendService slice has not
 *    landed yet; AppRoot wires a seam that surfaces the workspace-not-found
 *    banner for organization mode until then. Default-mode registration is
 *    fully functional against the real backend. */
// Keep the SMS implementation intact, but registration uses a device-selected unverified number.
// private const val SMS_VERIFICATION_VISIBLE = false
// Optional existing-server flow only: no automatic SMS, provider signup or billing.
private const val SMS_VERIFICATION_VISIBLE = true

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RegisterScreen(
    onBack: () -> Unit,
    onRegistered: (userId: String, displayName: String) -> Unit,
    onRegisterOrganization: () -> Unit,
    register: suspend (email: String, username: String, password: String, phoneNumber: String, tenant: String?, isDefaultTenant: Boolean) -> Pair<String, String>,
    checkOrganization: suspend (workspace: String) -> OrgCheckResult,
    /** Public registration preflight for the selected workspace. Missing or
     *  unavailable endpoint shows "could not check", never Available. */
    checkUsernameAvailability: (suspend (username: String, tenant: String?, isDefaultTenant: Boolean) -> UsernameAvailabilityLogic.Probe)? = null,
    /** Dart initState: getSavedTenantId + isUsingDefaultTenant. */
    loadSavedTenant: suspend () -> Pair<String?, Boolean>,
    active: Boolean = true,
    registerWithPhone: (suspend (String, String, String, String, String?, Boolean, com.example.chat.data.api.PhoneVerificationProof) -> Pair<String, String>)? = null,
) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val authFormat=com.example.chat.core.i18n.rememberAuthFormat()
    val theme = LocalThemeConfig.current
    val scope = com.example.chat.ui.core.components.auth.rememberAuthRequestScope(active)
    val feedbackView = androidx.compose.ui.platform.LocalView.current
    val online = com.example.chat.ui.core.components.auth.rememberAuthOnline()

    var email by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var username by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    // Required contact claim is unverified unless a real matching proof is provided.
    var contactNumber by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var normalizedContactNumber by remember { mutableStateOf<String?>(null) }
    // Prior unscoped state: var phoneProof by remember { mutableStateOf<PhoneVerificationProof?>(null) }
    var password by remember { mutableStateOf("") }
    val credentialSupport=rememberAuthCredentials()
    var confirmPassword by remember { mutableStateOf("") }
    var confirmHidden by remember { mutableStateOf(true) }
    com.example.chat.ui.core.components.auth.RemaskPasswordOnBackground { confirmHidden = true }

    var workspace by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var obscurePassword by remember { mutableStateOf(true) }
    // Auth screenshot blocking is off by default. Preserve the opt-in hook, do not apply globally.
    // com.example.chat.ui.kit.ProtectSensitiveWindow()
    com.example.chat.ui.kit.ProtectSensitiveWindow() // A1-14: enabled (FLAG_SECURE lease while this screen is shown)
    com.example.chat.ui.core.components.auth.RemaskPasswordOnBackground { obscurePassword = true }

    var isLoading by remember { mutableStateOf(false) }
    var retryDeadline by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val retryWait = com.example.chat.ui.core.components.auth.rememberAuthRetryWait(retryDeadline)
    var completedRegistration by remember { mutableStateOf<Pair<String,String>?>(null) }
    val modePrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("chaty_auth_ui", android.content.Context.MODE_PRIVATE)
    var useOrganization by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Proofs are bound to number, tenant and endpoint by the API contract.
    // Key the UI holder as well: a mode/workspace edit gets a fresh empty holder,
    // and a late callback from the retired form can only write its old holder.
    val phoneProofWorkspace = workspace.trim()
    val phoneProofOrganization = useOrganization
    var phoneProof by remember(normalizedContactNumber, phoneProofWorkspace, phoneProofOrganization) {
        mutableStateOf<com.example.chat.data.api.PhoneVerificationProof?>(null)
    }
    var tenantSelectionInitialized by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var emailError by remember { mutableStateOf<String?>(null) }
    var usernameError by remember { mutableStateOf<String?>(null) }
    var contactNumberError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var workspaceError by remember { mutableStateOf<String?>(null) }
    // Play UGC policy (P-06): account creation is gated on explicit acceptance.
    var acceptedTerms by remember { mutableStateOf(false) }
    var ageConfirmed by remember {mutableStateOf(false)}
    var legalDialogAsset by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Username availability indicator (approved preview 8).
    var usernameCheckJob by remember { mutableStateOf<Job?>(null) }
    var usernameCheckState by remember { mutableStateOf(UsernameAvailabilityLogic.State.Idle) }
    var usernameFormatRule by remember { mutableStateOf<String?>(null) }
    // Generation counter so a slow probe cannot overwrite a newer edit.
    var usernameCheckGeneration by remember { mutableIntStateOf(0) }

    var orgCheckJob by remember { mutableStateOf<Job?>(null) }
    var isCheckingOrg by remember { mutableStateOf(false) }
    var orgFound by remember { mutableStateOf<Boolean?>(null) }
    var orgName by remember { mutableStateOf<String?>(null) }
    var allowUserRegistration by remember { mutableStateOf(true) }
    var orgCheckError by remember { mutableStateOf<String?>(null) }


    var orgCheckGeneration by remember { mutableIntStateOf(0) }
    fun checkOrg(ws: String) {
        orgCheckJob?.cancel()
        val generation = ++orgCheckGeneration
        val checked = ws.trim()
        isCheckingOrg = true
        orgCheckJob = scope.launch {
            try {
                // A2-02: bounded wait so the workspace check cannot hang forever.
                val data = kotlinx.coroutines.withTimeoutOrNull(10_000L) { checkOrganization(checked) }
                    ?: throw Exception("Could not check this workspace in time. Try again.")
                if (generation != orgCheckGeneration || workspace.trim() != checked || !useOrganization) return@launch
                orgFound = true
                orgName = data.name
                allowUserRegistration = data.allowUserRegistration
                orgCheckError = null
                if (!data.allowUserRegistration) errorMessage = null
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (e: Exception) {
                if (generation != orgCheckGeneration || workspace.trim() != checked || !useOrganization) return@launch
                orgFound = false
                orgName = null
                allowUserRegistration = false
                // Prior raw exception rendering: orgCheckError = (e.message ?: e.toString()).replaceFirst("Exception: ", "")
                orgCheckError = authCopy("Could not check this workspace. Check the Workspace ID and try again.")
            } finally {
                if (generation == orgCheckGeneration) isCheckingOrg = false
            }
        }
    }

    LaunchedEffect(active) {
        if (!active) {
            orgCheckJob?.cancel(); orgCheckGeneration++; isCheckingOrg = false
        } else if (useOrganization && workspace.isNotBlank()) checkOrg(workspace)
    }

    /** Debounced availability probe. Any probe failure or missing endpoint
     *  lands on CouldNotCheck - never Available (approved preview 8). */
    fun launchUsernameProbe(clean: String) {
        usernameCheckJob?.cancel()
        val generation = ++usernameCheckGeneration
        val checkedWorkspace = workspace.trim()
        val checkedOrganization = useOrganization
        usernameCheckState = UsernameAvailabilityLogic.State.Checking
        usernameCheckJob = scope.launch {
            delay(UsernameAvailabilityLogic.DEBOUNCE_MS)
            val probe = checkUsernameAvailability
            val result = if (probe == null) {
                UsernameAvailabilityLogic.State.CouldNotCheck
                        // Prior: .background(Color(0xFFF59E0B).copy(alpha = 0.12f), ChatyUiTokens.cardShape)
                    // Prior: .border(ChatyUiTokens.space1, Color(0xFFF59E0B).copy(alpha = 0.4f), ChatyUiTokens.cardShape)
        } else {
                try {
                    // A2-01: bounded wait; a timeout lands on CouldNotCheck.
                    val probeResult = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                        probe(clean, checkedWorkspace.takeIf { checkedOrganization }, !checkedOrganization)
                    }
                    if (probeResult == null) UsernameAvailabilityLogic.State.CouldNotCheck
                    else UsernameAvailabilityLogic.stateForProbe(probeResult)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    UsernameAvailabilityLogic.State.CouldNotCheck
                }
            }
            if (generation == usernameCheckGeneration && workspace.trim() == checkedWorkspace && useOrganization == checkedOrganization) usernameCheckState = result
        }
    }

    LaunchedEffect(workspace, useOrganization, active) {
        usernameCheckJob?.cancel()
        // Invalidate an old response even when this screen becomes inactive.
        usernameCheckGeneration++
        if (!active) { usernameCheckState = UsernameAvailabilityLogic.State.Idle; return@LaunchedEffect }
        val value = username.trim()
        if (value.isNotEmpty() && UsernameAvailabilityLogic.localFormatError(value) == null) launchUsernameProbe(value)
        else usernameCheckState = UsernameAvailabilityLogic.State.Idle
    }

    fun onUsernameChanged(value: String) {
        username = value
        usernameError = null
        errorMessage=null
        usernameCheckJob?.cancel()
        val clean = value.trim()
        val formatError = UsernameAvailabilityLogic.localFormatError(clean)
        usernameFormatRule = formatError
        when {
            clean.isEmpty() -> {
                ++usernameCheckGeneration
                usernameCheckState = UsernameAvailabilityLogic.State.Idle
            }
            formatError != null -> {
                ++usernameCheckGeneration
                usernameCheckState = UsernameAvailabilityLogic.State.Invalid
            }
            else -> launchUsernameProbe(clean)
        }
    }

    fun onWorkspaceChanged(value: String) {
        tenantSelectionInitialized = true
        workspace = value
        workspaceError = null
        errorMessage = null
        orgCheckJob?.cancel()
        // Immediately retire the previous probe, including when clearing the
        // field. Cancellation alone cannot stop a non-cooperative callback.
        orgCheckGeneration++
        orgFound = null
        orgName = null
        orgCheckError = null
        val clean = value.trim()
        if (clean.isEmpty()) {
            isCheckingOrg = false
            orgFound = null
            orgName = null
            allowUserRegistration = true
            orgCheckError = null
            return
        }
        isCheckingOrg = true
        orgCheckError = null
        orgCheckJob = scope.launch {
            delay(400) // Dart: 400ms debounce timer
            checkOrg(clean)
        }
    }

    androidx.compose.runtime.LaunchedEffect(errorMessage, emailError, usernameError, passwordError, contactNumberError, workspaceError) {
        if (listOf(errorMessage, emailError, usernameError, passwordError, contactNumberError, workspaceError).any { !it.isNullOrBlank() }) com.example.chat.ui.kit.ChatyHapticsPort.error(feedbackView)
    }

    fun handleRegister() {
        if(AuthTemporaryPolicy.ageRuleConfirmed && !ageConfirmed) {errorMessage=authCopy("Confirm the configured age requirement before continuing.");return}
        if (isLoading || retryWait > 0) return
        confirmError = if (password.isEmpty() || AuthFormPolicy.confirmationMatches(password, confirmPassword)) null
            else authCopy("Enter the same password in Confirm password.")
        emailError = ChatyValidators.validateEmail(email.trim())
        usernameError = ChatyValidators.validateUsername(username.trim(), forRegistration = true)
        val requiredNumber = com.example.chat.data.api.RegistrationPhonePolicy.normalize(contactNumber)
        contactNumberError = if (requiredNumber != null) null else authCopy("Use your device number to continue.")
        passwordError = when {
            password.isEmpty() -> authCopy("Please enter a password")
            // Prior minimum6character check retained inactive; owner approved registration-only tightening.
            // password.length < 6 -> authCopy("Password must be at least 6 characters")
            else -> registrationPasswordError(password)?.let { authCopy(it) }
        }
        workspaceError =
            if (useOrganization && workspace.trim().isEmpty()) authCopy("Please enter your Workspace ID") else null
        if (emailError != null || usernameError != null || passwordError != null || contactNumberError != null || workspaceError != null || confirmError != null) return

        // The indicator is advisory; the server's final Create still enforces
        // uniqueness. Block only states the user must act on first.
        if (usernameCheckState == UsernameAvailabilityLogic.State.Checking) {
            errorMessage = authCopy("Checking username availability, please wait...")
            return
        }
        if (usernameCheckState == UsernameAvailabilityLogic.State.Taken) {
            errorMessage = authCopy("This username is taken. Choose a different username.")
            return
        }

        // Prior: only checking acceptanceReady() allowed signup when a configured
        // legal gate had no published policy. Fail closed without collecting draft consent.
        if (AuthTemporaryPolicy.registrationBlockedByMissingPolicy()) {
            errorMessage = authCopy("This workspace requires published terms. The local review draft is not an acceptance document yet.")
            return
        }
        if (AuthTemporaryPolicy.acceptanceReady() && !acceptedTerms) {
            errorMessage = authCopy("Please accept the Terms of Use and Privacy Policy to create your account.")
            return
        }

        if (useOrganization) {
            if (isCheckingOrg) {
                errorMessage = authCopy("Checking workspace settings, please wait...")
                return
            }
            if (!allowUserRegistration) {
                errorMessage =
                    authFormat("User self-registration is disabled for %1\$s. Contact your administrator.",orgName ?: workspace.trim())
                return
            }
        }

        val selectedProof = phoneProof
        // Prior check covered expiry/number only; also reject a same-event edit
        // before recomposition can replace the keyed proof holder.
        // if (selectedProof != null && (!selectedProof.expiresAt.isAfter(Instant.now()) || selectedProof.normalizedNumber != normalizedContactNumber)) {
        if (selectedProof != null && (!selectedProof.expiresAt.isAfter(java.time.Instant.now()) ||
                selectedProof.normalizedNumber != normalizedContactNumber ||
                phoneProofOrganization != useOrganization || phoneProofWorkspace != workspace.trim() ||
                (useOrganization && selectedProof.tenantId != workspace.trim()))) {
            phoneProof = null
            // Prior copy omitted workspace changes.
            errorMessage = authCopy("Phone verification expired, or the number or workspace changed. Verify again or continue with an unverified number.")
            return
        }
        isLoading = true
        errorMessage = null
        val submittedPassword=password
        val submittedIdentifier=email.trim()
        val submittedUsername=username.trim()
        val submittedOrganization=useOrganization
        val submittedWorkspace=workspace.trim()
        val submittedNumber=requireNotNull(requiredNumber)
        scope.launch {
            try {
                val proof = selectedProof
                check(proof == null || proof.expiresAt.isAfter(java.time.Instant.now())) { authCopy("Phone verification expired. Verify it again before creating your account.") }
                // Previous register/registerWithPhone arguments: email.trim(), username.trim(), password,
                // requireNotNull(requiredNumber), if (useOrganization) workspace.trim() else null, !useOrganization
                val result = authRequest { if (proof != null && registerWithPhone != null) registerWithPhone(
                    submittedIdentifier, submittedUsername, submittedPassword, submittedNumber, if (submittedOrganization) submittedWorkspace else null, !submittedOrganization, proof)
                else register(submittedIdentifier, submittedUsername, submittedPassword, submittedNumber, if (submittedOrganization) submittedWorkspace else null, !submittedOrganization) }
                val (userId, displayName) = result
                com.example.chat.ui.kit.ChatyHapticsPort.success(feedbackView)
                // if(useOrganization) AuthWorkspaceHistory.record(feedbackView.context,workspace)
                if(submittedOrganization) AuthWorkspaceHistory.record(feedbackView.context,submittedWorkspace)
                credentialSupport.save(submittedIdentifier,submittedPassword)
                completedRegistration = userId to displayName
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (e: Exception) {
                errorMessage = AuthFormPolicy.privateError(friendlyRegisterError(e), email)
                if (e is com.example.chat.data.api.AuthRateLimitException) retryDeadline = android.os.SystemClock.elapsedRealtime() + e.retryAfterSeconds * 1000L
            } finally { isLoading = false }
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (tenantSelectionInitialized) return@LaunchedEffect
        val (saved, usingDefault) = try { loadSavedTenant() }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { return@LaunchedEffect }
        if (tenantSelectionInitialized) return@LaunchedEffect
        tenantSelectionInitialized = true
        if (!saved.isNullOrEmpty() && !saved.equals(com.example.chat.data.api.BackendRoutingPolicy.DEFAULT_TENANT_ID, ignoreCase = true)) {
            workspace = saved
            useOrganization = true
            checkOrg(saved)
        } else {
            useOrganization = false
        }
        if (modePrefs.contains("organization")) useOrganization = modePrefs.getBoolean("organization", useOrganization)
    }

    completedRegistration?.let { (id, name) ->
        val proceed = { completedRegistration = null; onRegistered(id, name) }
        androidx.compose.material3.AlertDialog(onDismissRequest = proceed,
            shape = com.example.chat.ui.kit.ChatyModalShape, containerColor = com.example.chat.ui.kit.chatyTileColor(),
            properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false), // A2-23: outside tap no longer navigates
            title = { Text(authCopy("Account created")) },
            text = { Column {
                Text(if (name.isBlank()) authCopy("Welcome to Chaty.") else com.example.chat.core.i18n.authFormatted("Welcome, %1\$s.",name))
                Text(authCopy("Continue to check your email and finish setting up."))
            } },
            confirmButton = { androidx.compose.material3.TextButton(modifier = Modifier.padding(ChatyUiTokens.touchGap / 2), onClick = proceed) { Text(authCopy("Continue")) } })
    }
    val guardedBack = com.example.chat.ui.core.components.auth.rememberAuthBackAction(active && (email.isNotBlank() || username.isNotBlank() || password.isNotEmpty() || contactNumber.isNotBlank() || workspace.isNotBlank()), onBack)
    AuthScreenFrame(theme, title = authCopy("Register"), subtitle = authCopy("Create your Chaty account with a unique public username."), onBack = guardedBack) {
        AuthOfflineNotice(online, theme)
        AuthAccountTypeSelector(useOrganization) { org ->
            tenantSelectionInitialized = true
            useOrganization = org
            modePrefs.edit().putBoolean("organization", org).apply()
            errorMessage = null
            if (org && workspace.trim().isNotEmpty()) checkOrg(workspace.trim())
        }
        Spacer(Modifier.height(ChatyUiTokens.space16))
        if (useOrganization) {
            AuthTextField(
                label = authCopy("Organization / Workspace ID"), hintText = authCopy("e.g. acme-corp or school_123"), capsule = true, theme = theme,
                value = workspace, onValueChange = { onWorkspaceChanged(it) }, error = workspaceError,
                supporting = if (workspace.isBlank()) authCopy("Use the Workspace ID shared by your organization. Your account belongs to the selected workspace.") else null,
                prefixIcon = { AuthFieldIcon(ChatyIconId.organization) },
            )
            AuthWorkspaceSuggestions(workspace, theme) { tenantSelectionInitialized = true; workspace = it; workspaceError = null; errorMessage = null; checkOrg(it) }
            OrgStatusBanner(
                theme = theme, workspace = workspace.trim(), isChecking = active && isCheckingOrg, orgFound = orgFound, orgName = orgName,
                allowUserRegistration = allowUserRegistration, orgCheckError = orgCheckError,
                onDefaultMode = { tenantSelectionInitialized = true; useOrganization = false; errorMessage = null },
                onNewOrg = onRegisterOrganization,
            )
            Spacer(Modifier.height(ChatyUiTokens.space8))
        }
        AuthTextField(
            autofillTypes = listOf("EmailAddress"),
            label = authCopy("Email"), hintText = authCopy("Enter email"), capsule = true, theme = theme,
            value = email, onValueChange = { email = it; emailError = null; errorMessage = null },
            keyboardType = KeyboardType.Email, error = emailError,
            prefixIcon = { AuthFieldIcon(ChatyIconId.mail) },
        )
        com.example.chat.ui.core.components.auth.EmailSuggestion(email, !isLoading, theme) { email = it; emailError = null }
        Spacer(Modifier.height(ChatyUiTokens.space8))
        PhoneNumberEntry(contactNumber, theme = theme, enabled = !isLoading, deviceNumberOnly = true,
            onValueChange = { contactNumber = it; normalizedContactNumber = null; phoneProof = null; contactNumberError = null; errorMessage = null },
            onNormalized = { if (it != normalizedContactNumber) phoneProof = null; normalizedContactNumber = it })
        contactNumberError?.let { AuthNotice(authCopy(it), theme, AuthNoticeTone.Error) }
        if (SMS_VERIFICATION_VISIBLE && registerWithPhone != null) PhoneVerificationSection(normalizedContactNumber,
            if (useOrganization) workspace.trim() else null, !useOrganization, !isLoading,
            onProof = { phoneProof = it })
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthTextField(
            autofillTypes = listOf("NewUsername"),
            label = authCopy("Username"), hintText = authCopy("Choose a unique username"), capsule = true, theme = theme,
            value = username, onValueChange = { onUsernameChanged(it) }, error = usernameError,
            prefixIcon = { AuthFieldIcon(ChatyIconId.profile) },
        )
        UsernameAvailabilityIndicator(
            theme = theme, state = usernameCheckState, formatRule = usernameFormatRule,
            onRetry = {
                val clean = username.trim()
                if (clean.isNotEmpty() && UsernameAvailabilityLogic.localFormatError(clean) == null) launchUsernameProbe(clean)
            },
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthTextField(
            autofillTypes = listOf("NewPassword"), keyboardType = KeyboardType.Password,
            label = authCopy("Password"), hintText = authCopy("Enter password"), capsule = true, theme = theme,
            value = password, onValueChange = { password = it; passwordError = null; confirmError = null; errorMessage = null },
            obscureText = obscurePassword, error = passwordError,
            // The rule stays until it is met, then the strength of the password replaces it.
            supporting = if (registrationPasswordError(password) != null) authCopy("12 to 128 characters with an uppercase letter, a lowercase letter and a number.")
                else authCopy(AuthFormPolicy.strengthLabel(password)),
            prefixIcon = { AuthFieldIcon(ChatyIconId.lock) },
            suffixIcon = { AuthPasswordToggle(obscurePassword, authCopy("Show password"), authCopy("Hide password")) { obscurePassword = !obscurePassword } },
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthTextField(
            label = authCopy("Confirm password"), hintText = authCopy("Re-enter to check the match"), capsule = true, theme = theme,
            value = confirmPassword, onValueChange = { confirmPassword = it; confirmError = null; errorMessage = null },
            obscureText = confirmHidden, error = confirmError, keyboardType = KeyboardType.Password,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
            onDone = { if (!isLoading) handleRegister() },
            supporting = if (confirmPassword.isEmpty()) null
                else if (confirmPassword == password) authCopy("Passwords match") else authCopy("Passwords do not match yet"),
            prefixIcon = { AuthFieldIcon(ChatyIconId.lock) },
            suffixIcon = { AuthPasswordToggle(confirmHidden, authCopy("Show confirmation password"), authCopy("Hide confirmation password")) { confirmHidden = !confirmHidden } },
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthAgeConsentStep(theme, ageConfirmed, { ageConfirmed = it })
        if (AuthTemporaryPolicy.acceptanceReady()) TermsAcceptanceRow(
            theme = theme, checked = acceptedTerms,
            onCheckedChange = { acceptedTerms = it; if (it) errorMessage = null },
            onOpenTerms = { legalDialogAsset = authCopy("Terms of Use") to "legal/terms_of_use.md" },
            onOpenPrivacy = { legalDialogAsset = authCopy("Privacy Policy") to "legal/privacy_policy.md" },
        )
        com.example.chat.ui.core.components.auth.AuthRetryNotice(retryWait, theme)
        AuthErrorNotice(errorMessage, theme, email)
        if (errorMessage?.contains("already registered", ignoreCase = true) == true || errorMessage?.contains("already exists", ignoreCase = true) == true)
            com.example.chat.ui.core.components.auth.ChatyAuthLink(authCopy("Log In"), theme, guardedBack)
        val registrationBlocked by remember { androidx.compose.runtime.derivedStateOf { useOrganization && !allowUserRegistration } }
        AuthPrimaryButton(
            enabled = !registrationBlocked && retryWait == 0,
            text = if (registrationBlocked) authCopy("Registration Disabled") else authCopy("Create account"),
            theme = theme, onClick = { if (!registrationBlocked) handleRegister() }, isLoading = isLoading, capsule = true,
        )
        Spacer(Modifier.height(ChatyUiTokens.space16))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                Text(authCopy("Already have an account? "), Modifier.align(Alignment.CenterVertically),
                    color = authReadable(theme, theme.secondaryTextColor), fontSize = ChatyUiTokens.text14)
                com.example.chat.ui.core.components.auth.ChatyAuthLink(authCopy("Log In"), theme, guardedBack, !isLoading)
            }
            com.example.chat.ui.core.components.auth.ChatyAuthLink(authCopy("Register a New Organization"), theme, onRegisterOrganization, !isLoading)
        }
        legalDialogAsset?.let { (title, asset) ->
            LegalTextDialog(theme = theme, title = title, assetPath = asset, onDismiss = { legalDialogAsset = null })
        }
    }
}

/** Whether the username is free, under the field. "Could not check" never claims a name is free and never blocks sign-up. */
@Composable
private fun UsernameAvailabilityIndicator(
    theme: ThemeConfig,
    state: UsernameAvailabilityLogic.State,
    formatRule: String?,
    onRetry: () -> Unit,
) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val colors = com.example.chat.ui.theme.LocalAppColors.current
    val (icon, title, detail, tint) = when (state) {
        UsernameAvailabilityLogic.State.Idle -> return
        UsernameAvailabilityLogic.State.Checking -> UsernameStatus(null, "Checking...", null, colors.foregroundSecondary)
        UsernameAvailabilityLogic.State.Available -> UsernameStatus(ChatyIconId.checkCircle, "Username available", null, colors.success)
        UsernameAvailabilityLogic.State.Taken -> UsernameStatus(ChatyIconId.errorOutline, "Username taken", "Choose a different username.", colors.error)
        UsernameAvailabilityLogic.State.Invalid -> UsernameStatus(ChatyIconId.errorOutline, "Invalid username", formatRule, colors.error)
        UsernameAvailabilityLogic.State.CouldNotCheck -> UsernameStatus(ChatyIconId.info, "Could not check",
            "Availability isn't confirmed. You can retry; the final Create still enforces uniqueness.", colors.foregroundSecondary)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ChatyUiTokens.space4).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon == null) CircularProgressIndicator(Modifier.size(ChatyUiTokens.space18), color = colors.primary, strokeWidth = ChatyUiTokens.space2)
        else com.example.chat.ui.icons.ChatyIcon(icon, size = ChatyUiTokens.space18, color = tint)
        Column(Modifier.weight(1f).padding(start = ChatyUiTokens.space10, end = ChatyUiTokens.space8)) {
            Text(authCopy(title), color = authReadable(theme, theme.primaryTextColor), fontSize = ChatyUiTokens.text13, fontWeight = FontWeight.SemiBold)
            detail?.let { Text(authCopy(it), color = authReadable(theme, theme.secondaryTextColor), fontSize = ChatyUiTokens.text12) }
        }
        if (state == UsernameAvailabilityLogic.State.CouldNotCheck)
            com.example.chat.ui.core.components.auth.ChatyAuthLink(authCopy("Retry"), theme, onRetry)
    }
}

private data class UsernameStatus(val icon: ChatyIconId?, val title: String, val detail: String?, val tint: Color)

/** What the server said about the entered workspace. */
@Composable
private fun OrgStatusBanner(
    theme: ThemeConfig,
    workspace: String,
    isChecking: Boolean,
    orgFound: Boolean?,
    orgName: String?,
    allowUserRegistration: Boolean,
    orgCheckError: String?,
    onDefaultMode: () -> Unit,
    onNewOrg: () -> Unit,
) {
    if (workspace.isEmpty()) return
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val authFormat = com.example.chat.core.i18n.rememberAuthFormat()
    when {
        isChecking -> AuthNotice(authCopy("Checking workspace registration support..."), theme, AuthNoticeTone.Neutral, icon = ChatyIconId.hourglass)
        orgFound == true && allowUserRegistration -> AuthNotice(
            (if (orgName.isNullOrEmpty()) authCopy("Valid Organization") else authFormat("Organization: %1\$s", orgName)) + "\n" +
                authCopy("User self-registration is enabled for this workspace."),
            theme, AuthNoticeTone.Success,
        )
        orgFound == true -> Column(Modifier.fillMaxWidth()) {
            AuthNotice(
                authFormat("Organization %1\$s has restricted user self-registration. Only administrators can add or invite members to this workspace.", orgName ?: workspace),
                theme, AuthNoticeTone.Neutral, icon = ChatyIconId.lock,
            )
            AuthSecondaryButton(authCopy("Use a personal account"), theme, onDefaultMode)
            AuthSecondaryButton(authCopy("Register a New Organization"), theme, onNewOrg)
        }
        orgFound == false && orgCheckError != null -> AuthNotice(authCopy(orgCheckError), theme, AuthNoticeTone.Error)
    }
}

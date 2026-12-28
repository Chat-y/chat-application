package com.example.chat.ui.auth

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading

import com.example.chat.ui.core.components.auth.ChatyUiTokens
import com.example.chat.ui.icons.ChatyIconId
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.example.chat.core.auth.friendlyOrgRegisterError
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.core.validators.ChatyValidators
import com.example.chat.ui.theme.LocalThemeConfig
import kotlinx.coroutines.launch

/** Port of lib/features/auth/register_organization_screen.dart. The backend
 *  call is injected; AppRoot wires ApiBackendService.registerOrganization
 *  (REST) plus the stored-user-id persistence. [onRegistered] receives
 *  (userId, organizationId, organizationName) and routes to the subscription
 *  plan screen destination. */
@Composable
fun RegisterOrganizationScreen(
    onBack: () -> Unit,
    onRegistered: (userId: String, organizationId: String, organizationName: String) -> Unit,
    active:Boolean=true,
    registerOrganization: suspend (
        tenantId: String,
        organizationName: String,
        adminUsername: String,
        adminEmail: String,
        adminPassword: String,
        adminFullName: String,
        allowUserRegistration: Boolean,
    ) -> Triple<String, String, String>,
) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val theme = LocalThemeConfig.current
    val scope = com.example.chat.ui.core.components.auth.rememberAuthRequestScope(active)
    val online = com.example.chat.ui.core.components.auth.rememberAuthOnline()

    var orgName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var tenantId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var adminFullName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var adminUsername by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var adminEmail by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var adminPassword by remember { mutableStateOf("") }
    var obscurePassword by remember { mutableStateOf(true) }
    com.example.chat.ui.core.components.auth.RemaskPasswordOnBackground {obscurePassword=true}
    val credentialSupport=rememberAuthCredentials()
    var isLoading by remember { mutableStateOf(false) }
    var retryDeadline by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val retryWait = com.example.chat.ui.core.components.auth.rememberAuthRetryWait(retryDeadline)
    var hasManuallyEditedSlug by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var allowUserRegistration by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    // Play UGC policy (P-06): account creation is gated on explicit acceptance.
    var acceptedTerms by remember { mutableStateOf(false) }
    var ageConfirmed by remember {mutableStateOf(false)}
    var legalDialogAsset by remember { mutableStateOf<Pair<String, String>?>(null) }

    var orgNameError by remember { mutableStateOf<String?>(null) }
    var tenantIdError by remember { mutableStateOf<String?>(null) }
    var fullNameError by remember { mutableStateOf<String?>(null) }
    var usernameError by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }

    fun onOrgNameChanged(value: String) {
        orgName = value
        orgNameError = null
        errorMessage = null
        if (!hasManuallyEditedSlug) {
            tenantIdError = null
            tenantId = value.lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .replace(Regex("^-+|-+$"), "")
        }
    }

    fun validateTenantId(raw: String): String? {
        val clean = raw.trim().lowercase()
        if (clean.isEmpty()) return authCopy("Workspace ID is required")
        if (clean.length < 3) return authCopy("Workspace ID must be at least 3 characters")
        if (!Regex("^[a-z0-9_-]+$").matches(clean)) return authCopy("Use lowercase letters, numbers, hyphens, and underscores only")
        return null
    }

    fun handleRegister() {
        if (isLoading || retryWait > 0) return
        if(AuthTemporaryPolicy.ageRuleConfirmed && !ageConfirmed) {errorMessage=authCopy("Confirm the configured age requirement before continuing.");return}
        orgNameError = when {
            orgName.trim().isEmpty() -> authCopy("Please enter your organization name")
            orgName.trim().length < 2 -> authCopy("Name must be at least 2 characters")
            else -> null
        }
        tenantIdError = validateTenantId(tenantId)
        fullNameError = if (adminFullName.trim().isEmpty()) authCopy("Please enter administrator full name") else null
        usernameError = ChatyValidators.validateUsername(adminUsername.trim(), forRegistration = true)
        emailError = ChatyValidators.validateEmail(adminEmail.trim())
        passwordError = when {
            adminPassword.isEmpty() -> authCopy("Please enter a password")
            // Prior minimum6character check retained inactive; owner approved registration-only tightening.
            // adminPassword.length < 6 -> authCopy("Password must be at least 6 characters")
            else -> registrationPasswordError(adminPassword)?.let { authCopy(it) }
        }
        if (listOf(orgNameError, tenantIdError, fullNameError, usernameError, emailError, passwordError)
                .any { it != null } || isLoading
        ) return

        // Prior: only checking acceptanceReady() allowed signup when a configured
        // legal gate had no published policy. Fail closed without collecting draft consent.
        if (AuthTemporaryPolicy.registrationBlockedByMissingPolicy()) {
            errorMessage = authCopy("This workspace requires published terms. The local review draft is not an acceptance document yet.")
            return
        }
        if (AuthTemporaryPolicy.acceptanceReady() && !acceptedTerms) {
            errorMessage = authCopy("Please accept the Terms of Use and Privacy Policy to create your organization.")
            return
        }

        isLoading = true
        errorMessage = null
        // Freeze the validated request and credential-save pair before launch.
        val submittedTenant=tenantId.trim().lowercase()
        val submittedName=orgName.trim()
        val submittedUsername=adminUsername.trim()
        val submittedEmail=adminEmail.trim()
        val submittedPassword=adminPassword
        val submittedFullName=adminFullName.trim()
        val submittedAllowRegistration=allowUserRegistration
        scope.launch {
            try {
                val (userId, orgId, resolvedName) = authRequest {registerOrganization(
                    // Previous validated arguments: tenantId.trim().lowercase(), orgName.trim(),
                    // adminUsername.trim(), adminEmail.trim(), adminPassword, adminFullName.trim(), allowUserRegistration
                    submittedTenant,
                    submittedName,
                    submittedUsername,
                    submittedEmail,
                    submittedPassword,
                    submittedFullName,
                    submittedAllowRegistration,
                )}
                // credentialSupport.save(adminEmail.trim(),adminPassword)
                credentialSupport.save(submittedEmail,submittedPassword)
                onRegistered(userId, orgId, resolvedName)
            } catch(cancel:kotlinx.coroutines.CancellationException){throw cancel}
            catch (e: Exception) {
                // Previous: errorMessage = AuthFormPolicy.privateError(friendlyOrgRegisterError(e),adminEmail)
                errorMessage = AuthFormPolicy.privateError(friendlyOrgRegisterError(e),submittedEmail)
                if (e is com.example.chat.data.api.AuthRateLimitException) retryDeadline = android.os.SystemClock.elapsedRealtime() + e.retryAfterSeconds * 1000L
            } finally {isLoading=false}
        }
    }

    val guardedBack=com.example.chat.ui.core.components.auth.rememberAuthBackAction(active && (orgName.isNotBlank() || adminPassword.isNotBlank() || adminEmail.isNotBlank()),onBack)
    AuthScreenFrame(theme, title = authCopy("Register Organization"), subtitle = authCopy("Create a dedicated workspace for your team"), onBack = guardedBack) {
        AuthOfflineNotice(online, theme)
        AuthSectionTitle(theme, authCopy("1. Organization Details"))
        AuthTextField(
            label = authCopy("Organization Name"), hintText = authCopy("e.g. Acme Corporation"), capsule = true, theme = theme,
            value = orgName, onValueChange = { onOrgNameChanged(it) }, error = orgNameError,
            prefixIcon = { AuthFieldIcon(ChatyIconId.organization) },
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthTextField(
            label = authCopy("Workspace / Tenant ID"), hintText = authCopy("e.g. acme-corp"), capsule = true, theme = theme,
            value = tenantId,
            onValueChange = { tenantId = it; hasManuallyEditedSlug = true; tenantIdError = null; errorMessage = null },
            error = tenantIdError,
            supporting = authCopy("Your team members will use this Workspace ID to sign into your organization."),
            prefixIcon = { AuthFieldIcon(ChatyIconId.link) },
        )
        AuthSectionTitle(theme, authCopy("2. Admin Account"))
        AuthTextField(
            label = authCopy("Admin Full Name"), hintText = authCopy("e.g. Alex Rivera"), capsule = true, theme = theme,
            value = adminFullName, onValueChange = { adminFullName = it; fullNameError = null; errorMessage = null }, error = fullNameError,
            prefixIcon = { AuthFieldIcon(ChatyIconId.badge) },
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthTextField(
            label = authCopy("Admin Username"), hintText = authCopy("e.g. alex_admin"), capsule = true, theme = theme,
            value = adminUsername, onValueChange = { adminUsername = it; usernameError = null; errorMessage = null }, error = usernameError,
            prefixIcon = { AuthFieldIcon(ChatyIconId.atSign) },
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthTextField(
            label = authCopy("Admin Email"), hintText = authCopy("e.g. alex@acme.com"), capsule = true, theme = theme,
            value = adminEmail, onValueChange = { adminEmail = it; emailError = null; errorMessage = null }, error = emailError,
            keyboardType = KeyboardType.Email, prefixIcon = { AuthFieldIcon(ChatyIconId.mail) },
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthTextField(
            label = authCopy("Admin Password"), hintText = authCopy("Enter password"), capsule = true, theme = theme,
            value = adminPassword, onValueChange = { adminPassword = it; passwordError = null; errorMessage = null },
            obscureText = obscurePassword, error = passwordError, keyboardType = KeyboardType.Password, autofillTypes = listOf("NewPassword"),
            imeAction = androidx.compose.ui.text.input.ImeAction.Done, onDone = { if (!isLoading && retryWait == 0) handleRegister() },
            supporting = if (registrationPasswordError(adminPassword) != null) authCopy("12 to 128 characters with an uppercase letter, a lowercase letter and a number.")
                else authCopy(AuthFormPolicy.strengthLabel(adminPassword)),
            prefixIcon = { AuthFieldIcon(ChatyIconId.lock) },
            suffixIcon = { AuthPasswordToggle(obscurePassword, authCopy("Show password"), authCopy("Hide password")) { obscurePassword = !obscurePassword } },
        )
        Spacer(Modifier.height(ChatyUiTokens.space16))
        AllowRegistrationTile(theme, allowUserRegistration) { allowUserRegistration = it }
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthAgeConsentStep(theme, ageConfirmed, { ageConfirmed = it })
        if (AuthTemporaryPolicy.acceptanceReady()) TermsAcceptanceRow(
            theme = theme, checked = acceptedTerms,
            onCheckedChange = { acceptedTerms = it; if (it) errorMessage = null },
            onOpenTerms = { legalDialogAsset = authCopy("Terms of Use") to "legal/terms_of_use.md" },
            onOpenPrivacy = { legalDialogAsset = authCopy("Privacy Policy") to "legal/privacy_policy.md" },
        )
        AuthErrorNotice(errorMessage, theme, adminEmail)
        com.example.chat.ui.core.components.auth.AuthRetryNotice(retryWait, theme)
        AuthPrimaryButton(
            enabled = !isLoading && retryWait == 0, text = authCopy("Create Organization"), capsule = true, theme = theme,
            onClick = { handleRegister() }, isLoading = isLoading,
        )
        legalDialogAsset?.let { (title, asset) ->
            LegalTextDialog(theme = theme, title = title, assetPath = asset, onDismiss = { legalDialogAsset = null })
        }
        Box(Modifier.fillMaxWidth().padding(top = ChatyUiTokens.space8), contentAlignment = Alignment.Center) {
            com.example.chat.ui.core.components.auth.ChatyAuthLink(authCopy("Already have an organization? Log in"), theme, guardedBack)
        }
    }
}

@Composable
private fun AuthSectionTitle(theme: ThemeConfig, title: String) {
    Text(
        title, Modifier.padding(top = ChatyUiTokens.space16, bottom = ChatyUiTokens.space8).semantics { heading() },
        color = authReadable(theme, theme.accentColor), fontSize = ChatyUiTokens.text14, fontWeight = FontWeight.W700,
    )
}

@Composable
private fun AllowRegistrationTile(theme: ThemeConfig, allow: Boolean, onChange: (Boolean) -> Unit) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    Row(
        Modifier.fillMaxWidth().clip(authFieldShape()).background(com.example.chat.ui.kit.chatyTileColor())
            .toggleable(allow, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = ChatyUiTokens.space16, vertical = ChatyUiTokens.space14),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = ChatyUiTokens.space12)) {
            Text(authCopy("Allow Member Self-Registration"), color = authReadable(theme, theme.primaryTextColor),
                fontSize = ChatyUiTokens.text15, fontWeight = FontWeight.W600)
            Text(
                if (allow) authCopy("Team members can join this workspace with the Workspace ID.")
                else authCopy("Self-registration disabled (only admins can invite members)."),
                color = authReadable(theme, theme.secondaryTextColor), fontSize = ChatyUiTokens.text12_5,
            )
        }
        com.example.chat.ui.kit.GbCustomSwitch(allow, onChange, interactive = false)
    }
}

package com.example.chat.ui.auth

import com.example.chat.ui.core.components.auth.ChatyUiTokens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.example.chat.ui.theme.LocalThemeConfig
import kotlinx.coroutines.launch

/** Port of lib/features/auth/forgot_password_screen.dart. The recovery call is
 *  injected; AppRoot wires ApiBackendService.resetPasswordWithCode (the
 *  path — the ApiBackendService variant lands with the organization slice). */
@Composable
fun ForgotPasswordScreen(
    onBack: () -> Unit,
    sendRecovery: suspend (email: String) -> Unit,
    /** Called once the reset code email is accepted: the flow continues on the
     *  OTP screen (research 4a.5: the masked destination on the OTP screen IS
     *  the generic confirmation — no separate "check your email" page). */
    onSent: (email: String) -> Unit = {},
) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val theme = LocalThemeConfig.current
    val online=com.example.chat.ui.core.components.auth.rememberAuthOnline()
    val scope = rememberCoroutineScope()

    var email by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    // Prior: var emailSent by remember { mutableStateOf(false) }
    var emailSent by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) } // A2-15: survives rotation
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }

    fun validateEmail(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return authCopy("Please enter your email")
        // A1-02: use the shared validator so Login, Register and Forgot password accept the same addresses.
        return com.example.chat.core.validators.ChatyValidators.validateEmail(value)?.let { authCopy(it) }
    }

    // A1-19: client-side resend cooldown (60 s), same monotonic helper as the OTP screen.
    var resendNotBefore by remember { mutableStateOf(0L) }
    fun handleSend() {
        if (isLoading) return
        if (emailSent) {
            val waitSeconds = OtpVerificationLogic.cooldownSeconds(resendNotBefore, android.os.SystemClock.elapsedRealtime())
            if (waitSeconds > 0) {
                errorMessage = authCopy("Please wait $waitSeconds seconds before requesting another code.")
                return
            }
        }
        emailError = validateEmail(email)
        if (emailError != null || isLoading) return
        isLoading = true
        errorMessage = null
        val submittedEmail = email.trim()
        scope.launch {
            try {
                authRequest { sendRecovery(submittedEmail) }
                isLoading = false
                emailSent = true
                resendNotBefore = OtpVerificationLogic.cooldownDeadline(android.os.SystemClock.elapsedRealtime(), 60)
                onSent(submittedEmail)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (e: Exception) {
                isLoading = false
                errorMessage = AuthFormPolicy.privateError((e.message ?: e.toString()).replaceFirst("Exception: ", ""), submittedEmail)
            } finally { isLoading = false }
        }
    }

    val guardedBack = com.example.chat.ui.core.components.auth.rememberAuthBackAction(email.isNotBlank(), onBack)
    AuthScreenFrame(
        theme, title = authCopy("Forgot Password?"),
        subtitle = if (emailSent) authCopy("If an account exists with this email, a 6-digit reset code is on its way.")
            else authCopy("Enter the email registered with your Chaty account."),
        onBack = guardedBack, showLegal = false,
    ) {
        AuthOfflineNotice(online, theme)
        AuthTextField(
            autofillTypes = listOf("EmailAddress"),
            label = authCopy("Email"), hintText = authCopy("Enter email"), capsule = true, theme = theme,
            value = email, onValueChange = { email = it; emailError = null; errorMessage = null },
            keyboardType = KeyboardType.Email, error = emailError,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done, onDone = { handleSend() },
            prefixIcon = { AuthFieldIcon(com.example.chat.ui.icons.ChatyIconId.mail) },
        )
        AuthErrorNotice(errorMessage, theme, email)
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthPrimaryButton(
            text = if (emailSent) authCopy("Resend Code") else authCopy("Send Reset Code"),
            theme = theme, onClick = { handleSend() }, isLoading = isLoading, capsule = true,
        )
        if (emailSent) Box(Modifier.padding(ChatyUiTokens.touchGap / 2)) { AuthSecondaryButton(authCopy("Back to Sign In"), theme, guardedBack) }
    }
}

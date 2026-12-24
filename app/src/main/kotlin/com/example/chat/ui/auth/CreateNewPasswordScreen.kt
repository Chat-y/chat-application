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
import com.example.chat.ui.theme.LocalThemeConfig
import kotlinx.coroutines.launch

/** Port of lib/features/auth/create_new_password_screen.dart (api @ 3bee780d).
 *
 *  Reached from OtpVerificationScreen (ResetPassword purpose) after the
 *  forgot-password email arrives. AppRoot wires submitNewPassword to the
 *  custom backend: auth/reset-password with the emailed code, then an
 *  explicit login after completion. Previous behavior signed in automatically
 *  with the new password and landed on Home. showSuccess is wired to a Toast.
 *
 *  [email] is part of the Dart widget contract (main.dart passes
 *  state.session?.user.email) but is never rendered in the source; kept
 *  unused for parity.
 */
@Composable
fun CreateNewPasswordScreen(
    email: String,
    onBack: () -> Unit,
    submitNewPassword: suspend (newPassword: String) -> Unit,
    showSuccess: (message: String) -> Unit,
    onPasswordUpdated: () -> Unit,
) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val theme = LocalThemeConfig.current
    val online=com.example.chat.ui.core.components.auth.rememberAuthOnline()
    val scope = rememberCoroutineScope()

    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var obscurePassword by remember { mutableStateOf(true) }
    var obscureConfirm by remember { mutableStateOf(true) }
    // Auth screenshot blocking is off by default. Preserve the opt-in hook, do not apply globally.
    // com.example.chat.ui.kit.ProtectSensitiveWindow()
    com.example.chat.ui.kit.ProtectSensitiveWindow() // A1-14: enabled (FLAG_SECURE lease while this screen is shown)
    com.example.chat.ui.core.components.auth.RemaskPasswordOnBackground { obscurePassword = true; obscureConfirm = true }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }

    fun handleResetPassword() {
        if (isLoading) return
        // Dart step 1: validate every field in one pass.
        val errors = CreateNewPasswordLogic.validateForm(password, confirmPassword)
        passwordError = errors.passwordError
        confirmError = errors.confirmError
        // Dart step 2: redundant top-level mismatch guard (kept for parity).
        if (errors.topLevelError != null) {
            errorMessage = errors.topLevelError
            return
        }
        if (!errors.isValid) return

        isLoading = true
        errorMessage = null
        val submittedPassword = password
        scope.launch {
            try {
                authRequest { submitNewPassword(submittedPassword) }
                // Previous: showSuccess(CreateNewPasswordLogic.SUCCESS_MESSAGE)
                showSuccess(authCopy(CreateNewPasswordLogic.SUCCESS_MESSAGE))
                onPasswordUpdated()
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (e: Exception) {
                errorMessage = CreateNewPasswordLogic.displayError(e)
            } finally { isLoading = false }
        }
    }

    val guardedBack = com.example.chat.ui.core.components.auth.rememberAuthBackAction(password.isNotEmpty() || confirmPassword.isNotEmpty(), onBack)
    AuthScreenFrame(theme, title = authCopy("Create New Password"), onBack = guardedBack, showLegal = false,
        subtitle = authCopy("Use 12 to 128 characters with uppercase, lowercase, a number, and a symbol.")) {
        AuthOfflineNotice(online, theme)
        AuthTextField(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autofillTypes = listOf("NewPassword"),
            label = authCopy("Password"), hintText = authCopy("Enter a strong password"), capsule = true, theme = theme,
            value = password, onValueChange = { password = it; passwordError = null; errorMessage = null },
            obscureText = obscurePassword, error = passwordError, supporting = AuthFormPolicy.strengthLabel(password).ifEmpty { null },
            prefixIcon = { AuthFieldIcon(com.example.chat.ui.icons.ChatyIconId.lock) },
            suffixIcon = { AuthPasswordToggle(obscurePassword, authCopy("Show password"), authCopy("Hide password")) { obscurePassword = !obscurePassword } },
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthTextField(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done, onDone = { if (!isLoading) handleResetPassword() },
            label = authCopy("Confirm Password"), hintText = authCopy("Confirm password"), capsule = true, theme = theme,
            value = confirmPassword, onValueChange = { confirmPassword = it; confirmError = null; errorMessage = null },
            obscureText = obscureConfirm, error = confirmError,
            prefixIcon = { AuthFieldIcon(com.example.chat.ui.icons.ChatyIconId.lock) },
            suffixIcon = { AuthPasswordToggle(obscureConfirm, authCopy("Show confirmation password"), authCopy("Hide confirmation password")) { obscureConfirm = !obscureConfirm } },
        )
        AuthErrorNotice(errorMessage, theme)
        Box(Modifier.padding(ChatyUiTokens.touchGap / 2)) {
            AuthPrimaryButton(text = authCopy("Reset Password"), theme = theme, onClick = { handleResetPassword() }, isLoading = isLoading, capsule = true)
        }
    }
}

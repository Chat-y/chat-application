package com.example.chat.ui.auth

import com.example.chat.ui.core.components.auth.OtpCodeCells
import com.example.chat.ui.core.components.auth.ChatyAuthLink
import com.example.chat.ui.core.components.auth.ChatyUiTokens
import com.example.chat.ui.icons.ChatyIconId
import androidx.compose.foundation.layout.FlowRow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.chat.ui.theme.LocalThemeConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Email OTP entry, reached after registration (VerifyEmail) or after the
 *  forgot-password request (ResetPassword). Layout follows the approved
 *  preview 7: six code cells with dash placeholders, "Code sent to" masked
 *  destination, "Verify and continue" primary action, and a
 *  resend-countdown / change-email row.
 *
 *  Behavior follows the auth-flow research report:
 *  - Digits shown as typed, numeric keyboard, paste accepted (4a.1).
 *  - Destination shown masked so a typo is visible without the full address.
 *  - Resend sits behind a countdown; the server's escalating cooldown and
 *    429 message still apply and are shown inline (4a.2).
 *  - Wrong/expired codes show the server's detail inline, including the
 *    attempts remaining (4a.3).
 *
 *  For ResetPassword there is no server "check code" endpoint: the code is
 *  only validated by auth/reset-password at the final step, so Continue just
 *  carries it forward and a wrong code reports on the new-password screen.
 *
 *  Debug builds only: the approved offline-demo code (000000) short-circuits
 *  to onVerified through DebugOtpGate before any backend call - no request,
 *  no token. Release builds never contain the gate. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun OtpVerificationScreen(
    email: String,
    purpose: OtpPurpose,
    onBack: () -> Unit,
    /** VerifyEmail only: confirm the code with the server. Not called for
     *  ResetPassword (the code is carried to the new-password screen). */
    verify: suspend (code: String) -> Unit,
    resend: suspend () -> String,
    onVerified: (code: String) -> Unit,
    /** VerifyEmail only: verification is a nudge, not a gate — skipping lands
     *  on Home, where the banner offers to verify later. */
    onSkip: (() -> Unit)? = null,
    deliveryMessage: String? = null,
    initialResendSeconds: Int = OtpVerificationLogic.RESEND_COUNTDOWN_SECONDS,
    resendAllowed: Boolean = true,
) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val authFormat=com.example.chat.core.i18n.rememberAuthFormat()
    val theme = LocalThemeConfig.current
    val online=com.example.chat.ui.core.components.auth.rememberAuthOnline()
    val scope = rememberCoroutineScope()
    // Auth screenshot blocking is off by default. Preserve the opt-in hook, do not apply globally.
    // com.example.chat.ui.kit.ProtectSensitiveWindow()
    com.example.chat.ui.kit.ProtectSensitiveWindow() // A1-14: enabled (FLAG_SECURE lease while this screen is shown)
    val clipboardForCode = androidx.compose.ui.platform.LocalClipboardManager.current
    val feedbackView = androidx.compose.ui.platform.LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var mailAppMissing by remember { mutableStateOf(false) }
    var submittedCode by remember { mutableStateOf<String?>(null) }
    var explicitlyPastedText by remember { mutableStateOf<String?>(null) }


    // A2-14 skipped by owner pick: one-time codes stay out of saved state.
    var code by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val completeCode by remember {androidx.compose.runtime.derivedStateOf {OtpVerificationLogic.isComplete(code)}}
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var resendMessage by remember(email, deliveryMessage) { mutableStateOf(deliveryMessage) }
    var resendDeadline by remember { androidx.compose.runtime.mutableLongStateOf(
        OtpVerificationLogic.cooldownDeadline(android.os.SystemClock.elapsedRealtime(), initialResendSeconds)) }
    var resendIn by remember { mutableIntStateOf(OtpVerificationLogic.cooldownSeconds(resendDeadline, android.os.SystemClock.elapsedRealtime())) }

    LaunchedEffect(resendDeadline) {
        while (true) {
            resendIn = OtpVerificationLogic.cooldownSeconds(resendDeadline, android.os.SystemClock.elapsedRealtime())
            if (resendIn <= 0) break
            delay(250)
        }
    }

    fun handleContinue() {
        if (isLoading || !completeCode) return
        if (purpose == OtpPurpose.ResetPassword) {
            onVerified(code)
            return
        }
        // Debug-only offline demo gate (approved preview 7): in any debug build, as explicitly requested13:51
        // the demo code skips the server entirely - no production request, no
        // token. Release builds never contain the gate, so this is always
        // false there.
        if (purpose == OtpPurpose.VerifyEmail && DebugOtpGate.acceptsDebugCode(code)) {
            errorMessage = null
            onVerified(code)
            return
        }
        val submitted = code
        val pasted = explicitlyPastedText
        isLoading = true
        errorMessage = null
        scope.launch {
            try {
                authRequest { verify(submitted) }
                isLoading = false
                if (AuthFormPolicy.shouldClearCodeClipboard(clipboardForCode.getText()?.text, submitted, pasted)) clipboardForCode.setText(androidx.compose.ui.text.AnnotatedString(""))
                com.example.chat.ui.kit.ChatyHapticsPort.success(feedbackView)
                onVerified(submitted)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (e: Exception) {
                isLoading = false
                errorMessage = AuthFormPolicy.privateError(OtpVerificationLogic.displayError(e), email)
            } finally { isLoading = false }
        }
    }

    LaunchedEffect(code, isLoading) {
        if (!isLoading && completeCode && submittedCode != code) {
            submittedCode = code
            handleContinue()
        }
    }

    fun handleResend() {
        if (isLoading || !resendAllowed || resendIn > 0) return
        isLoading = true
        errorMessage = null
        resendMessage = null
        scope.launch {
            try {
                resendMessage = authRequest {resend()}
                code = ""; submittedCode = null
                resendDeadline = OtpVerificationLogic.cooldownDeadline(android.os.SystemClock.elapsedRealtime(), OtpVerificationLogic.RESEND_COUNTDOWN_SECONDS)
                resendIn = OtpVerificationLogic.cooldownSeconds(resendDeadline, android.os.SystemClock.elapsedRealtime())
                isLoading = false
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (e: Exception) {
                errorMessage = AuthFormPolicy.privateError(OtpVerificationLogic.displayError(e), email)
            } finally { isLoading = false }
        }
    }

    val guardedBack = com.example.chat.ui.core.components.auth.rememberAuthBackAction(code.isNotEmpty(), onBack)
    AuthScreenFrame(
        theme,
        title = when (purpose) { OtpPurpose.VerifyEmail -> authCopy("Verify Your Email"); OtpPurpose.SignIn -> authCopy("Sign in with email code"); OtpPurpose.ResetPassword -> authCopy("Enter Reset Code") },
        subtitle = authFormat("Code sent to %1\$s.", OtpVerificationLogic.maskEmail(email)),
        onBack = guardedBack, showLegal = false,
    ) {
        AuthOfflineNotice(online, theme)
        resendMessage?.let { AuthNotice(authCopy(it), theme, AuthNoticeTone.Neutral, icon = ChatyIconId.mail) }
        Spacer(Modifier.height(ChatyUiTokens.space8))
        OtpCodeCells(
            code = code,
            onCodeChange = {
                val next = OtpVerificationLogic.sanitizeCode(it)
                if (next.length == code.length + 1) com.example.chat.ui.kit.ChatyHapticsPort.selection(feedbackView)
                code = next
                errorMessage = null
            },
            theme = theme,
        )
        AuthErrorNotice(errorMessage, theme, email)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ChatyAuthLink(authCopy("Paste email code"), theme, {
                clipboardForCode.getText()?.text?.let {
                    explicitlyPastedText = it
                    code = OtpVerificationLogic.sanitizeCode(it)
                    errorMessage = null
                }
            }, enabled = !isLoading)
            ChatyAuthLink(authCopy("Open mail app"), theme, {
                mailAppMissing = runCatching {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_APP_EMAIL))
                }.isFailure
            }, enabled = !isLoading)
        }
        if (mailAppMissing) AuthNotice(authCopy("No mail app is available. Open your email in your usual app or browser."), theme, AuthNoticeTone.Neutral)
        Spacer(Modifier.height(ChatyUiTokens.space8))
        AuthPrimaryButton(
            text = when (purpose) { OtpPurpose.VerifyEmail -> authCopy("Verify and continue"); OtpPurpose.SignIn -> authCopy("Verify and sign in"); OtpPurpose.ResetPassword -> authCopy("Continue") },
            theme = theme, onClick = { handleContinue() }, isLoading = isLoading, capsule = true, enabled = completeCode,
        )
        Column(Modifier.fillMaxWidth().padding(ChatyUiTokens.touchGap / 2), horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { handleResend() }, enabled = resendAllowed && !isLoading && resendIn <= 0,
                    modifier = Modifier.heightIn(min = AuthCapsuleTokens.tapTarget)) {
                    Text(
                        if (resendIn > 0) authFormat("Resend code in %1\$ds", resendIn) else authCopy("Resend code"),
                        color = authReadable(theme, if (resendIn > 0 || !resendAllowed) theme.secondaryTextColor else theme.accentColor),
                        fontWeight = FontWeight.SemiBold, fontSize = ChatyUiTokens.text13_5,
                    )
                }
                ChatyAuthLink(authCopy("Change email"), theme, guardedBack, !isLoading)
            }
            if (onSkip != null && purpose == OtpPurpose.VerifyEmail)
                TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = AuthCapsuleTokens.tapTarget)) {
                    Text(authCopy("Skip for now"), color = authReadable(theme, theme.secondaryTextColor), fontSize = ChatyUiTokens.text13_5)
                }
        }
    }
}

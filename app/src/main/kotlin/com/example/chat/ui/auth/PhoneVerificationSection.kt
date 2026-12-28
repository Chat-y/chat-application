package com.example.chat.ui.auth
import androidx.compose.foundation.layout.padding

import com.example.chat.ui.core.components.auth.ChatyUiTokens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.chat.ServiceLocator
import com.example.chat.data.api.PhoneVerificationChallenge
import com.example.chat.data.api.PhoneVerificationFailure
import com.example.chat.data.api.PhoneVerificationProof
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Optional verification, not login or account creation. No automatic SMS request or READ_SMS access. */
@Composable
internal fun PhoneVerificationSection(number: String?, tenant: String?, useDefault: Boolean, enabled: Boolean,
    onProof: (PhoneVerificationProof?) -> Unit) {
    val authCopy=com.example.chat.core.i18n.rememberAuthCopy()
    val theme=com.example.chat.ui.theme.LocalThemeConfig.current
    key(number, tenant, useDefault) {
        val api = ServiceLocator.apiBackend
        val owner = remember { api.authSnapshot() }
        val latestProof by rememberUpdatedState(onProof)
        val scope = rememberCoroutineScope()
        var challenge by remember { mutableStateOf<PhoneVerificationChallenge?>(null) }
        var proof by remember { mutableStateOf<PhoneVerificationProof?>(null) }
        var code by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var status by remember { mutableStateOf<String?>(null) }
        var retryAt by remember { mutableStateOf<Instant?>(null) }
        var now by remember { mutableStateOf(Instant.now()) }
        LaunchedEffect(Unit) { latestProof(null) }
        LaunchedEffect(retryAt, challenge, proof) {
            while (true) {
                now = Instant.now()
                if (proof?.expiresAt?.isAfter(now) == false) { proof = null; latestProof(null); status = authCopy("Phone proof expired. Verify again or continue unverified.") }
                if (challenge?.expiresAt?.isAfter(now) == false) { challenge = null; code = ""; status = authCopy("Code expired. Request a new code.") }
                if (retryAt?.isAfter(now) != true && challenge == null && proof == null) break
                delay(1_000)
            }
        }
        fun failure(error: Exception) {
            status = error.message ?: authCopy("Verification failed. Continue with an unverified number or try again.")
            (error as? PhoneVerificationFailure)?.retryAfterSeconds?.let { retryAt = Instant.now().plusSeconds(it.toLong()) }
        }
        if (number != null) Column(Modifier.fillMaxWidth(),verticalArrangement=androidx.compose.foundation.layout.Arrangement.spacedBy(ChatyUiTokens.touchGap)) {
            Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.auth_phone_verification_optional),
                color = authReadable(theme, theme.secondaryTextColor), fontSize = ChatyUiTokens.text12_5)
            AuthSecondaryButton(
                text = if (busy) authCopy("Working...") else if (retryAt?.isAfter(now) == true) authCopy("Resend available shortly") else if (challenge == null) authCopy("Verify number by SMS") else authCopy("Resend code"),
                theme = theme,
                enabled = enabled && !busy && proof == null && retryAt?.isAfter(now) != true,
                onClick = {
                    val target = number
                    if (busy || api.authSnapshot() !== owner) return@AuthSecondaryButton
                    busy = true; status = null; code = ""
                    scope.launch {
                        try {
                            val result = api.requestPhoneVerification(target, tenant, useDefault, owner)
                            if (api.authSnapshot() === owner) { challenge = result; retryAt = result.resendAt; status = authCopy("Enter the code sent by SMS.") }
                        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch (error: Exception) { failure(error) }
                        finally { busy = false }
                    }
                })
            challenge?.let { pending ->
                if (proof == null) {
                    AuthTextField(label = authCopy("Six-digit SMS code"), hintText = "", theme = theme, capsule = true, value = code,
                        onValueChange = { if (enabled && !busy) code = it.filter { ch -> ch in '0'..'9' }.take(6) },
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, autofillTypes = listOf("SmsOtpCode"))
                    TextButton(modifier = Modifier.padding(ChatyUiTokens.touchGap / 2), enabled = enabled && !busy && code.length == 6, onClick = {
                        if (busy || api.authSnapshot() !== owner) return@TextButton
                        busy = true; status = null
                        val captured = code
                        scope.launch {
                            try {
                                val result = api.verifyPhoneNumber(pending, captured, owner)
                                if (api.authSnapshot() === owner) { proof = result; latestProof(result); code = ""; status = authCopy("Number verified") }
                            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                            catch (error: Exception) { failure(error) }
                            finally { busy = false }
                        }
                    }) { Text(authCopy("Confirm code")) }
                }
            }
            // Prior: status?.let { Text(authCopy(it)) }
            status?.let { AuthNotice(authCopy(it), theme, if (proof != null) AuthNoticeTone.Success else AuthNoticeTone.Neutral) } // A1-42
            if (proof != null) TextButton(modifier = Modifier.padding(ChatyUiTokens.touchGap / 2), onClick = { proof = null; challenge = null; code = ""; latestProof(null); status = authCopy("Number will be stored as unverified.") }, enabled = !busy) { Text(authCopy("Continue unverified")) }
        }
    }
}

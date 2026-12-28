package com.example.chat.ui.settings.about

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.theme.LocalAppColors

private val policySections = listOf(
    "Messages and calls" to "Chats are sent over HTTPS to the Chaty service. They are not end-to-end encrypted in this version, so the service can access their content. Calls, typing and online status also exchange the information needed to connect you.",
    "Files" to "Large files sent directly between phones are encrypted in pieces with AES-GCM, and the invitation to receive them is protected separately. Ordinary messages and files uploaded to the service are not end-to-end encrypted.",
    "App lock" to "A PIN, pattern, password, fingerprint, face or your phone's screen lock can stop someone else opening Chaty on this phone. It does not encrypt what the service stores.",
    "Dynamic Island" to "This is optional. If you turn it on and allow notification access, Chaty can read the text and buttons of your notifications and what is playing, to show them and carry out what you tap. Display over other apps, or the optional accessibility service, only lets the island appear above other apps; it does not read your screen or tap for you. You can turn the island off in Chaty or remove its access in Android settings.",
    "What Chaty sends" to "Chaty contacts its service for signing in, messages, presence, calls and uploads. This version does not promise zero diagnostics, or that every linked device is signed out remotely.",
    "Clearing your data" to "Clearing the local media cache removes copies on this phone only. Copies on the service and on other people's phones stay.",
)

/** Privacy policy as an ordinary settings page. */
@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    ChatySettingsPage("Privacy policy", onBack = onBack) {
        Text(
            "A summary of what this version of Chaty does. The final legal policy has not been published yet.",
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            color = LocalAppColors.current.foregroundSecondary, fontSize = 14.sp, lineHeight = 20.sp,
        )
        ConnectedGroup { policySections.forEach { (title, body) -> AboutText(title, body) } }
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
}

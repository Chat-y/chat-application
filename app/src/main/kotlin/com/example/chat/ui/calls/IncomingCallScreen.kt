package com.example.chat.ui.calls

import androidx.compose.runtime.Composable
import com.example.chat.data.services.ChatyCallSession
import com.example.chat.ui.calls.bundles.BundleIncomingCallView
import com.example.chat.ui.calls.bundles.CallBundleId

/** Older layout names, kept for saved values. Each one opens the design that replaced it. */
@Composable
fun IncomingCallScreen(session: ChatyCallSession, template: CallScreenTemplate, onAccept: () -> Unit, onDecline: () -> Unit) {
    BundleIncomingCallView(
        bundleId = when (template) {
            CallScreenTemplate.chatyClassic -> CallBundleId.LIQUID_GLASS
            CallScreenTemplate.sheet -> CallBundleId.GOOGLE_PHONE_LATEST
            CallScreenTemplate.card -> CallBundleId.VIVO_IQOO
            CallScreenTemplate.edge -> CallBundleId.MONO_CHEVRON_DARK
        },
        session = session, onAccept = onAccept, onDecline = onDecline,
    )
}

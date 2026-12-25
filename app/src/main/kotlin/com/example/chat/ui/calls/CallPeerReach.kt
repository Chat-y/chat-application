package com.example.chat.ui.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.ChatyCallSession
import kotlinx.coroutines.delay

/**
 * Calling or Ringing (owner, 2026-12-25). An outgoing call says "Calling" until the other phone is confirmed online,
 * then "Ringing". The proof is the server's own presence for that person, read every few seconds while the call
 * waits. When the server hides their presence or they are offline, the call keeps saying "Calling".
 */
object CallPeerReach {
    private val reachableCall = mutableStateOf<String?>(null)

    fun isReachable(session: ChatyCallSession): Boolean = reachableCall.value == session.callId

    /** The waiting line for an outgoing call. */
    fun waitingLabel(session: ChatyCallSession, ellipsis: Boolean = false): String =
        (if (isReachable(session)) "Ringing" else "Calling") + (if (ellipsis) "…" else "")

    @Composable
    fun Watch(session: ChatyCallSession?) {
        val waiting = session != null && session.isOutgoing &&
            (session.state == CallSessionState.initiating || session.state == CallSessionState.ringing)
        LaunchedEffect(session?.callId, waiting) {
            if (!waiting || session == null) return@LaunchedEffect
            val api = runCatching { com.example.chat.ServiceLocator.apiBackend }.getOrNull() ?: return@LaunchedEffect
            while (true) {
                val online = api.isUserOnline(session.remoteUserId) || runCatching {
                    api.fetchPresence(session.remoteUserId) is com.example.chat.data.api.ApiPresenceClient.PresenceView.Online
                }.getOrDefault(false)
                if (online) { reachableCall.value = session.callId; return@LaunchedEffect }
                delay(3_000)
            }
        }
    }
}

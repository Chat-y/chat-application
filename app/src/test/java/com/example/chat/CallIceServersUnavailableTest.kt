package com.example.chat

import com.example.chat.data.services.CallFailureStage
import com.example.chat.data.services.CallIceServersUnavailable
import com.example.chat.data.services.CallMediaController
import com.example.chat.data.services.CallSessionState
import com.example.chat.data.services.CallSignalSender
import com.example.chat.data.services.CallSignalingService
import com.example.chat.data.services.CallTransportState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 13 Dec 2026: the app no longer substitutes its own Google/Cloudflare STUN list. A call
 * uses exactly what the authenticated /chat/call/ice-servers endpoint returns, and when
 * that is empty the call fails with a plain reason instead of a silent third-party fallback.
 */
class CallIceServersUnavailableTest {

    private class SilentMedia : CallMediaController {
        var prepared = false
        var iceServersSeen: List<Map<String, Any?>> = emptyList()
        override var hasLocalMedia = false
        override var hasRemoteMedia = false
        override var onLocalIceCandidate: ((String, String?, Int?) -> Unit)? = null
        override var onRemoteStream: (() -> Unit)? = null
        override var onConnectionState: ((CallTransportState) -> Unit)? = null
        override var onIceFailed: (() -> Unit)? = null

        override suspend fun prepare(isVideo: Boolean, lowData: Boolean, iceServers: List<Map<String, Any?>>) {
            prepared = true
            iceServersSeen = iceServers
            hasLocalMedia = true
        }

        override suspend fun createOffer(isVideo: Boolean): String = "offer-sdp"
        override suspend fun createAnswer(isVideo: Boolean): String = "answer-sdp"
        override suspend fun setRemoteDescription(sdp: String, type: String) {}
        override suspend fun addRemoteCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?) {}
        override fun setAudioEnabled(enabled: Boolean): Boolean = true
        override fun setVideoEnabled(enabled: Boolean): Boolean = true
        override suspend fun switchCamera(): Boolean = true
        override suspend fun setSpeakerphoneOn(on: Boolean) {}
        override suspend fun startScreenShare(): Boolean = true
        override suspend fun stopScreenShare() {}
        override suspend fun dispose() { hasLocalMedia = false }
    }

    private fun service(
        scope: CoroutineScope,
        media: SilentMedia,
        ice: suspend () -> List<Map<String, Any?>>,
    ) = CallSignalingService(
        scope = scope,
        currentUserId = { "me" },
        signalSender = CallSignalSender { _, _ -> },
        mediaFactory = { media },
        iceServersProvider = ice,
        monotonicMillis = { 0L },
    )

    @Test
    fun `no ICE servers fails the call with a plain reason and never opens media`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val media = SilentMedia()
            val calls = service(scope, media) { emptyList() }

            val error = assertThrows(CallIceServersUnavailable::class.java) {
                runBlocking { calls.initiateCall("peer", "Peer", isVideo = false) }
            }

            assertEquals(CallSignalingService.CALL_SERVERS_MISSING_MESSAGE, error.message)
            assertFalse("media must never be prepared without ICE servers", media.prepared)
            val session = calls.currentSession
            assertNotNull(session)
            assertEquals(CallSessionState.failed, session!!.state)
            assertEquals(CallFailureStage.ICE_CONFIG, session.failureStage)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `a failing ICE endpoint fails the call the same way, with no fallback list`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val media = SilentMedia()
            val calls = service(scope, media) { throw java.io.IOException("ice endpoint offline") }

            assertThrows(CallIceServersUnavailable::class.java) {
                runBlocking { calls.initiateCall("peer", "Peer", isVideo = false) }
            }
            assertFalse(media.prepared)
            assertEquals(CallFailureStage.ICE_CONFIG, calls.currentSession!!.failureStage)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `server-provided ICE servers are used exactly, with nothing added`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val media = SilentMedia()
            val serverIce = listOf(mapOf("urls" to "turn:turn.example.test:3478", "username" to "u", "credential" to "c"))
            val calls = service(scope, media) { serverIce }

            calls.initiateCall("peer", "Peer", isVideo = false)

            assertTrue(media.prepared)
            assertEquals(serverIce, media.iceServersSeen)
            assertEquals(1, media.iceServersSeen.size)
            assertTrue(media.iceServersSeen.single()["urls"].toString().startsWith("turn:"))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `the built-in list is empty and is never a substitute`() {
        assertTrue(CallSignalingService.defaultIceServers().isEmpty())
    }
}

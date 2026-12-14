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
 * 14 Dec 2026: the owner reversed the "own servers only" rule, so the app carries a built-in ICE floor
 * again. The authenticated /chat/call/ice-servers route still wins whenever it returns anything; when it
 * is empty, missing or fails, the call proceeds on the built-in list instead of dying before it starts.
 *
 * History: 13 Dec 2026 to 14 Dec 2026 the built-in list was empty on purpose and a call with no servers
 * failed with a plain reason. The two tests that pinned that behaviour now pin the floor instead.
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
    fun `an empty ICE endpoint falls back to the built-in floor and still opens media`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val media = SilentMedia()
            val calls = service(scope, media) { emptyList() }

            calls.initiateCall("peer", "Peer", isVideo = false)

            assertTrue("media is prepared on the built-in floor", media.prepared)
            val urls = media.iceServersSeen.flatMap { entry ->
                when (val value = entry["urls"]) {
                    is List<*> -> value.mapNotNull { it?.toString() }
                    is String -> listOf(value)
                    else -> emptyList()
                }
            }
            assertTrue("a STUN server is present", urls.any { it.startsWith("stun:") })
            assertTrue("a TURN relay is present", urls.any { it.startsWith("turn") })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `a failing ICE endpoint falls back to the built-in floor`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val media = SilentMedia()
            val calls = service(scope, media) { throw java.io.IOException("ice endpoint offline") }

            calls.initiateCall("peer", "Peer", isVideo = false)

            assertTrue(media.prepared)
            assertTrue(media.iceServersSeen.isNotEmpty())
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
    fun `the built-in floor carries STUN and a relay with credentials`() {
        val servers = CallSignalingService.defaultIceServers()
        val urls = servers.flatMap { entry ->
            when (val value = entry["urls"]) {
                is List<*> -> value.mapNotNull { it?.toString() }
                is String -> listOf(value)
                else -> emptyList()
            }
        }
        assertTrue("the floor is never empty", servers.isNotEmpty())
        assertTrue(urls.any { it.startsWith("stun:") })
        assertTrue(urls.any { it.startsWith("turn:") })
        assertTrue("TLS variant present", urls.any { it.startsWith("turns:") })
        val relay = servers.first { it["urls"].toString().contains("turn") }
        assertNotNull(relay["username"])
        assertNotNull(relay["credential"])
    }
}

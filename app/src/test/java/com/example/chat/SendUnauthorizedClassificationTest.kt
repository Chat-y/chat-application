package com.example.chat

import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.api.ApiChatClient
import com.example.chat.data.api.ApiHttpTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The send plane must tell an expired credential apart from an outage (14 Dec 2026).
 *
 * A 401 used to be folded into `SendResult.Offline`, so the outbox could not distinguish "no network,
 * try again later" from "this token is dead, renew it first". In a warm process that meant the retry
 * worker spent every attempt re-sending with the same rejected token. The read plane already made this
 * distinction (`ApiChatClient.MessagesReadResult.AuthenticationRequired`); the send plane now does too.
 */
class SendUnauthorizedClassificationTest {

    private fun client(code: Int, body: String = "{}") = ApiChatClient(
        { "https://fixture.invalid" }, { "fixture" }, { "fixture" },
        ApiHttpTransport { _, _, _, _ -> code to body },
    )

    /** CHATY-002: the send entry point is account-bound, so the scope is explicit. */
    private fun scope(token: String? = "fixture") =
        ApiAccountScope("me", token, "fixture", "https://fixture.invalid", "wss://fixture.invalid/ws", 1)

    private fun send(code: Int, body: String = "{}") =
        client(code, body).sendMessageResult(scope(), { true }, "room", "hello", clientId = "temp_1")

    @Test
    fun anExpiredCredentialIsItsOwnOutcomeNotAnOutage() {
        assertEquals(ApiChatClient.SendResult.Unauthorized, send(401))
    }

    @Test
    fun outagesAndThrottlingStayOffline() {
        assertEquals(ApiChatClient.SendResult.Offline, send(0))
        assertEquals(ApiChatClient.SendResult.Offline, send(408))
        assertEquals(ApiChatClient.SendResult.Offline, send(429))
        assertEquals(ApiChatClient.SendResult.Offline, send(500))
        assertEquals(ApiChatClient.SendResult.Offline, send(503))
    }

    @Test
    fun aRefusalStaysRejectedAndKeepsItsCode() {
        val result = send(403, """{"detail":"not a member"}""")
        assertTrue(result is ApiChatClient.SendResult.Rejected)
        assertEquals(403, (result as ApiChatClient.SendResult.Rejected).code)
        assertEquals("not a member", result.detail)
    }

    @Test
    fun aMissingCredentialMakesNoRequest() {
        var calls = 0
        val c = ApiChatClient({ "https://fixture.invalid" }, { "fixture" }, { null },
            ApiHttpTransport { _, _, _, _ -> calls++; error("Unexpected request") })
        assertEquals(ApiChatClient.SendResult.Offline, c.sendMessageResult(scope(token = null), { true }, "room", "hello", clientId = "temp_1"))
        assertEquals(0, calls)
    }
}

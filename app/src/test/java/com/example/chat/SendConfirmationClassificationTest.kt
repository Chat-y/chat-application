package com.example.chat

import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.api.ApiChatClient
import com.example.chat.data.api.ApiHttpTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Audit D-21: a 2xx that cannot be read as the committed message is a protocol failure, not
 * an outage.
 *
 * `sendMessageResult` used to answer `SendResult.Offline` both for "the network is down" and
 * for "the server said 200 but the body was not a message". The outbox treats Offline as
 * "keep it queued and try again", so a confirmation the client could never parse meant the
 * same message was re-sent forever with nothing recorded anywhere. It is now
 * `SendResult.Rejected`, which the outbox turns into a visible failed row with the detail
 * string - the message is not lost, and it stops pretending the network is at fault.
 */
class SendConfirmationClassificationTest {

    private fun client(code: Int, body: String) = ApiChatClient(
        { "https://fixture.invalid" }, { "fixture" }, { "fixture" },
        ApiHttpTransport { _, _, _, _ -> code to body },
    )

    /** CHATY-002: the send entry point is account-bound, so the scope is explicit. */
    private fun scope() =
        ApiAccountScope("me", "fixture", "fixture", "https://fixture.invalid", "wss://fixture.invalid/ws", 1)

    private fun send(code: Int, body: String) =
        client(code, body).sendMessageResult(scope(), { true }, "room", "hello", clientId = "temp_1")

    private fun rejected(result: ApiChatClient.SendResult): ApiChatClient.SendResult.Rejected {
        assertTrue("expected Rejected, got $result", result is ApiChatClient.SendResult.Rejected)
        return result as ApiChatClient.SendResult.Rejected
    }

    @Test
    fun anUnreadableConfirmationStopsTheRetryInsteadOfLookingLikeAnOutage() {
        val result = rejected(send(200, "<html>gateway</html>"))
        assertEquals(200, result.code)
        assertTrue(result.detail!!.contains("could not be read"))
    }

    @Test
    fun aConfirmationWithoutAnIdentityStopsToo() {
        assertEquals(200, rejected(send(200, """{"data":{"content":"hello"}}""")).code)
        assertEquals(200, rejected(send(200, """{"data":[]}""")).code)
        assertEquals(201, rejected(send(201, """{"data":{"id":"","room_id":"room"}}""")).code)
        assertEquals(200, rejected(send(200, """{"data":{"id":"m1","room_id":"some-other-room"}}""")).code)
    }

    @Test
    fun aRealConfirmationIsStillOk() {
        val result = send(201, """{"data":{"id":"m1","room_id":"room","sender_id":"u1","content":"hello"}}""")
        assertTrue("expected Ok, got $result", result is ApiChatClient.SendResult.Ok)
        assertEquals("m1", (result as ApiChatClient.SendResult.Ok).message.id)
    }

    @Test
    fun aServerErrorIsStillAnOutage() {
        assertEquals(ApiChatClient.SendResult.Offline, send(503, "{}"))
        assertEquals(ApiChatClient.SendResult.Offline, send(0, ""))
    }
}

package com.example.chat

import com.example.chat.data.api.ApiErrorDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** FastAPI sends `detail` as a string, an object or an array. Reading it with
 *  optString put raw JSON in the snackbar for the last two. */
class ApiErrorDetailTest {

    @Test
    fun aStringDetailIsUsedAsIs() {
        assertEquals(
            "Message could not be sent",
            ApiErrorDetail.readable("""{"detail":"Message could not be sent"}"""),
        )
    }

    @Test
    fun aCodedConflictUsesItsMessage() {
        assertEquals(
            "client_id was used for a different original message.",
            ApiErrorDetail.readable(
                """{"detail":{"code":"IDEMPOTENCY_CONFLICT","message":"client_id was used for a different original message."}}""",
            ),
        )
    }

    @Test
    fun aCodedConflictWithoutAMessageFallsBackToTheCode() {
        assertEquals(
            "IDEMPOTENCY_STATE_UNAVAILABLE",
            ApiErrorDetail.readable("""{"detail":{"code":"IDEMPOTENCY_STATE_UNAVAILABLE"}}"""),
        )
    }

    @Test
    fun aValidationArrayIsFlattened() {
        assertEquals(
            "content too long; msg_type invalid",
            ApiErrorDetail.readable(
                """{"detail":[{"loc":["body","content"],"msg":"content too long","type":"value_error"},""" +
                    """{"loc":["body","msg_type"],"msg":"msg_type invalid","type":"value_error"}]}""",
            ),
        )
    }

    @Test
    fun junkAMissingDetailOrAnEmptyStringGiveNull() {
        assertNull(ApiErrorDetail.readable("<html>maintenance</html>"))
        assertNull(ApiErrorDetail.readable("""{"success":false}"""))
        assertNull(ApiErrorDetail.readable("""{"detail":""}"""))
        assertNull(ApiErrorDetail.readable("""{"detail":{}}"""))
    }
}

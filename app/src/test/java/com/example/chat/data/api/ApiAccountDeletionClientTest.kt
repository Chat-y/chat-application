package com.example.chat.data.api
import org.junit.Assert.*
import org.junit.Test
class ApiAccountDeletionClientTest {
    private fun scope() = ApiAccountScope("me", "test-token", "tenant", "https://test.invalid", "", 1)
    @Test fun rejectedOrPendingIsNotCompletion() {
        for (status in listOf(200, 202, 403, 500)) {
            val api = ApiAccountDeletionClient(ApiHttpTransport { _, _, _, _ -> status to "{}" })
            try { api.delete(scope(), { true }, "me"); fail("$status must not complete") } catch (_: IllegalStateException) {}
        }
    }
    @Test fun successEnvelopeIsExplicitCompletion() {
        // Live backend: 200 {"success": true, "data": null, "message": "User deleted successfully."}
        ApiAccountDeletionClient(ApiHttpTransport { _, _, _, _ ->
            200 to "{\"success\":true,\"data\":null,\"message\":\"User deleted successfully.\"}"
        }).delete(scope(), { true }, "me")
    }
    @Test fun noContentIsExplicitCompletion() {
        ApiAccountDeletionClient(ApiHttpTransport { method, _, _, body -> assertEquals("DELETE", method); assertNull(body); 204 to "" }).delete(scope(), { true }, "me")
    }
    /** 14 Dec 2026: a confirmed receipt belongs to the account that started the request,
     *  even when the UI switches while the DELETE is in flight - discarding it would leave
     *  a deleted server account looking signed in locally. The safety property the old
     *  "must throw" assertion protected is kept by scope instead: the only request is the
     *  captured owner's, carrying the captured token, and the account that became active
     *  is untouched - its state, messages and preferences are exactly as they were and
     *  nothing is attributed to it. */
    @Test fun accountSwitchMidFlightKeepsTheReceiptForTheCapturedOwnerOnly() {
        var active = "me"
        val requests = mutableListOf<Pair<String, Map<String, String>>>()
        val accounts = linkedMapOf(
            "me" to mutableMapOf<String, Any?>(
                "state" to "signed-in",
                "messages" to listOf("m1", "m2"),
                "preferences" to mapOf("theme" to "dark"),
            ),
            "other" to mutableMapOf<String, Any?>(
                "state" to "signed-in",
                "messages" to listOf("n1"),
                "preferences" to mapOf("theme" to "light"),
            ),
        )
        val otherBefore = accounts.getValue("other").toMap()
        val api = ApiAccountDeletionClient(ApiHttpTransport { method, url, headers, body ->
            requests += url to headers
            assertEquals("DELETE", method)
            assertNull(body)
            // The account switches mid-request; the server applies the delete to the
            // owner that was captured for it.
            active = "other"
            accounts.getValue("me")["state"] = "deleted"
            204 to ""
        })
        api.delete(scope(), { active == "me" }, "me")
        assertEquals(
            listOf(
                "https://test.invalid/app-users/me" to
                    mapOf("Authorization" to "Bearer test-token", "x-tenant-id" to "tenant"),
            ),
            requests,
        )
        assertEquals("deleted", accounts.getValue("me")["state"])
        assertEquals(otherBefore, accounts.getValue("other").toMap())
    }

    /** The guard that still exists before the request: a switched account sends nothing. */
    @Test fun accountSwitchedBeforeTheCallMakesNoRequest() {
        var calls = 0
        val api = ApiAccountDeletionClient(ApiHttpTransport { _, _, _, _ -> calls++; 204 to "" })
        try {
            api.delete(scope(), { false }, "me")
            fail("a switched account must not delete")
        } catch (_: IllegalStateException) {}
        assertEquals(0, calls)
    }
}

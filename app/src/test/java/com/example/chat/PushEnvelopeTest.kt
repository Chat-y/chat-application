package com.example.chat

import com.example.chat.notifications.PushEnvelope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FCM phase two: the rules that decide what one data-only push means. These are the exact rules
 * ChatyFirebaseMessagingService applies, extracted so they can be exercised without Android.
 */
class PushEnvelopeTest {

    private val binding = "3f2b9c1e-4a5d-4c6b-8e7f-0123456789ab"

    private fun data(vararg pairs: Pair<String, String>) = mapOf(*pairs)

    @Test
    fun syncNudgeWithValidBindingIsRouted() {
        val route = PushEnvelope.route(data("type" to "sync", "account_binding" to binding))
        assertEquals(PushEnvelope.Route.Sync(binding), route)
    }

    @Test
    fun incomingCallCarriesBindingCallIdAndVideoFlag() {
        val route = PushEnvelope.route(
            data("type" to "incoming_call", "account_binding" to binding, "call_id" to "call-1", "is_video" to "true"),
        )
        assertEquals(PushEnvelope.Route.IncomingCall(binding, "call-1", true), route)

        val voice = PushEnvelope.route(
            data("type" to "incoming_call", "account_binding" to binding, "call_id" to "call-2"),
        )
        assertEquals(PushEnvelope.Route.IncomingCall(binding, "call-2", false), voice)
    }

    @Test
    fun incomingCallWithoutCallIdIsIgnored() {
        assertEquals(
            PushEnvelope.Route.Ignore,
            PushEnvelope.route(data("type" to "incoming_call", "account_binding" to binding)),
        )
        assertEquals(
            PushEnvelope.Route.Ignore,
            PushEnvelope.route(data("type" to "incoming_call", "account_binding" to binding, "call_id" to "   ")),
        )
    }

    @Test
    fun overlongCallIdIsIgnored() {
        val long = "c".repeat(PushEnvelope.MAX_CALL_ID_LENGTH + 1)
        assertEquals(
            PushEnvelope.Route.Ignore,
            PushEnvelope.route(data("type" to "incoming_call", "account_binding" to binding, "call_id" to long)),
        )
    }

    @Test
    fun missingOrMalformedBindingIsIgnored() {
        assertEquals(PushEnvelope.Route.Ignore, PushEnvelope.route(data("type" to "sync")))
        assertEquals(PushEnvelope.Route.Ignore, PushEnvelope.route(data("type" to "sync", "account_binding" to "")))
        assertEquals(
            PushEnvelope.Route.Ignore,
            PushEnvelope.route(data("type" to "sync", "account_binding" to "not-a-uuid")),
        )
        // Uppercase hex is not the canonical form AccountPushRecoveryWorker accepts.
        assertEquals(
            PushEnvelope.Route.Ignore,
            PushEnvelope.route(data("type" to "sync", "account_binding" to binding.uppercase())),
        )
    }

    @Test
    fun unknownTypeOrNotificationOnlyPayloadIsIgnored() {
        assertEquals(
            PushEnvelope.Route.Ignore,
            PushEnvelope.route(data("type" to "message", "account_binding" to binding)),
        )
        assertEquals(PushEnvelope.Route.Ignore, PushEnvelope.route(emptyMap()))
        assertEquals(PushEnvelope.Route.Ignore, PushEnvelope.route(data("title" to "New message", "body" to "hi")))
    }

    @Test
    fun uuidCheckMatchesTheWorkerBound() {
        assertTrue(PushEnvelope.isCanonicalUuid(binding))
        assertFalse(PushEnvelope.isCanonicalUuid(""))
        assertFalse(PushEnvelope.isCanonicalUuid(binding.dropLast(1)))
        assertFalse(PushEnvelope.isCanonicalUuid(binding.replace("-", "x")))
        assertFalse(PushEnvelope.isCanonicalUuid("3f2b9c1e4a5d4c6b8e7f0123456789ab0000"))
    }
}

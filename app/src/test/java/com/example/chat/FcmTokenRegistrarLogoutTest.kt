package com.example.chat

import com.example.chat.data.api.DeviceTokenSink
import com.example.chat.data.api.FcmTokenRegistrar
import com.example.chat.data.demo.DemoMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FCM phase two: sign-out must remove the server binding even in a process that never saw a token.
 *
 * The old body returned early when the in-memory token was null, so a signed-out device kept a live
 * binding and kept receiving notifications. These tests exercise the new policy: remembered token, then
 * the persisted copy, then one last fetch; and the delete goes through the async seam so the bearer is
 * captured while the session still exists and no network call runs on the main thread.
 */
class FcmTokenRegistrarLogoutTest {

    private class FakeSink : DeviceTokenSink {
        val registered = mutableListOf<String>()
        val unregistered = mutableListOf<String>()
        override fun registerDeviceToken(fcmToken: String, deviceType: String) {
            registered.add(fcmToken)
        }

        override fun unregisterDeviceToken(fcmToken: String) {
            unregistered.add(fcmToken)
        }
    }

    @After
    fun resetDemo() {
        DemoMode.active = false
    }

    @Test
    fun logoutRemovesTheRememberedTokenThroughTheAsyncSeam() {
        val sink = FakeSink()
        var deferred: (() -> Unit)? = null
        val registrar = FcmTokenRegistrar(sink, runAsync = { block -> deferred = block })

        registrar.onTokenReceived("tok-remembered")
        assertEquals(listOf("tok-remembered"), sink.registered)

        registrar.unregisterOnLogout()
        // Nothing has run yet: the delete is deferred, which is what lets sign-out clear the session first.
        assertTrue(sink.unregistered.isEmpty())
        deferred?.invoke()
        assertEquals(listOf("tok-remembered"), sink.unregistered)
        assertNull(registrar.currentToken)
    }

    @Test
    fun coldProcessLogoutUsesThePersistedToken() {
        val sink = FakeSink()
        var persisted: String? = "tok-persisted"
        val registrar = FcmTokenRegistrar(
            sink,
            loadPersistedToken = { persisted },
            persistToken = { persisted = it },
        )

        registrar.unregisterOnLogout()

        assertEquals(listOf("tok-persisted"), sink.unregistered)
        assertNull("a removed binding must not be re-persisted", persisted)
    }

    @Test
    fun logoutFetchesOnceWhenNothingIsRemembered() {
        val sink = FakeSink()
        var fetches = 0
        val registrar = FcmTokenRegistrar(
            sink,
            tokenFetcher = { ok, _ -> fetches += 1; ok("tok-fetched") },
        )

        registrar.unregisterOnLogout()

        assertEquals(1, fetches)
        assertEquals(listOf("tok-fetched"), sink.unregistered)
    }

    @Test
    fun logoutWithNothingKnownAndNoFetcherDoesNothing() {
        val sink = FakeSink()
        FcmTokenRegistrar(sink).unregisterOnLogout()
        assertTrue(sink.unregistered.isEmpty())
    }

    @Test
    fun logoutSurvivesAFailingFetch() {
        val sink = FakeSink()
        val logs = mutableListOf<String>()
        FcmTokenRegistrar(
            sink,
            log = { logs.add(it) },
            tokenFetcher = { _, err -> err(IllegalStateException("no firebase app")) },
        ).unregisterOnLogout()

        assertTrue(sink.unregistered.isEmpty())
        assertTrue(logs.single().contains("Logout could not read the platform token"))
    }

    @Test
    fun demoSessionNeverTouchesTheBackend() {
        val sink = FakeSink()
        DemoMode.active = true
        FcmTokenRegistrar(sink, loadPersistedToken = { "tok-persisted" }).unregisterOnLogout()
        assertTrue(sink.unregistered.isEmpty())
    }

    @Test
    fun tokenIsPersistedOnFirstSightSoALaterSignOutCanFindIt() {
        val sink = FakeSink()
        var persisted: String? = null
        val registrar = FcmTokenRegistrar(sink, persistToken = { persisted = it })
        registrar.onTokenReceived("tok-new")
        assertEquals("tok-new", persisted)
    }
}

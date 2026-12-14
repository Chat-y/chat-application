package com.example.chat

import com.example.chat.data.api.MessageRetryPolicy
import com.example.chat.data.api.ScopedCallHttpTransport
import com.example.chat.data.api.TransportProfile
import com.example.chat.data.api.withConnectionRetry
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression test for the message plane running on the call plane's timeouts
 *  and having no connection retry. Nothing here needs a device or a server. */
class MessageTransportProfileTest {

    @Test
    fun theCallPlaneKeepsItsShortTimeoutsAndTheMessagePlaneGetsRoomToFinish() {
        val call = ScopedCallHttpTransport.buildClient(TransportProfile.Call)
        assertEquals(5_000, call.callTimeoutMillis)
        assertEquals(3_000, call.connectTimeoutMillis)
        assertEquals(3_000, call.readTimeoutMillis)

        val message = ScopedCallHttpTransport.buildClient(TransportProfile.Message)
        assertEquals(30_000, message.callTimeoutMillis)
        assertEquals(15_000, message.connectTimeoutMillis)
        assertEquals(30_000, message.readTimeoutMillis)
        assertEquals(30_000, message.writeTimeoutMillis)

        // The retry count is ours (one attempt, in withConnectionRetry). The client
        // must never add attempts of its own, or "once" stops being true.
        assertFalse(call.retryOnConnectionFailure)
        assertFalse(message.retryOnConnectionFailure)
    }

    @Test
    fun onlyFailuresThatProveNoConnectionWasMadeAreRetryable() {
        assertTrue(MessageRetryPolicy.retryable(ConnectException("connection refused")))
        assertTrue(MessageRetryPolicy.retryable(NoRouteToHostException("no route to host")))
        assertTrue(MessageRetryPolicy.retryable(UnknownHostException("chat.example")))
        // The request may already be on the wire, so these are left to the outbox,
        // which retries them with the same client_id and lets the server dedupe.
        assertFalse(MessageRetryPolicy.retryable(SocketTimeoutException("read timed out")))
        assertFalse(MessageRetryPolicy.retryable(IOException("unexpected end of stream")))
    }

    @Test
    fun aMessageAttemptIsRetriedOnceAndThenReported() {
        var calls = 0
        val result = withConnectionRetry(TransportProfile.Message) {
            calls += 1
            if (calls == 1) throw ConnectException("connection refused") else 7
        }
        assertEquals(7, result)
        assertEquals(2, calls)

        calls = 0
        val failure = assertThrows(ConnectException::class.java) {
            withConnectionRetry<Int>(TransportProfile.Message) {
                calls += 1
                throw ConnectException("connection refused")
            }
        }
        assertEquals("exactly one retry, never a loop", 2, calls)
        assertEquals("connection refused", failure.message)
    }

    @Test
    fun theCallPlaneIsNeverRetried() {
        var calls = 0
        assertThrows(ConnectException::class.java) {
            withConnectionRetry<Int>(TransportProfile.Call) {
                calls += 1
                throw ConnectException("connection refused")
            }
        }
        assertEquals(1, calls)
    }

    @Test
    fun aReadTimeoutOnTheMessagePlaneIsNotRetried() {
        var calls = 0
        assertThrows(SocketTimeoutException::class.java) {
            withConnectionRetry<Int>(TransportProfile.Message) {
                calls += 1
                throw SocketTimeoutException("read timed out")
            }
        }
        assertEquals(1, calls)
    }
}

package com.example.chat

import com.example.chat.data.network.DiagnosticThrottle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The sink has to be loud enough for a support read and quiet enough for an
 *  outage, where the same failure can fire thousands of times a minute. */
class DiagnosticThrottleTest {

    @Test
    fun theFirstReportIsAdmittedAndRepeatsInsideTheWindowAreCounted() {
        var now = 0L
        val throttle = DiagnosticThrottle(windowMs = 30_000L, now = { now })
        assertEquals(0, throttle.admit("backgroundSync.tick|SocketTimeoutException"))
        repeat(4) { assertNull(throttle.admit("backgroundSync.tick|SocketTimeoutException")) }
        now = 30_000L
        assertEquals(4, throttle.admit("backgroundSync.tick|SocketTimeoutException"))
    }

    @Test
    fun differentSitesAndFailureKindsAreIndependent() {
        var now = 0L
        val throttle = DiagnosticThrottle(30_000L) { now }
        assertEquals(0, throttle.admit("a|IOException"))
        assertEquals(0, throttle.admit("a|SocketTimeoutException"))
        assertEquals(0, throttle.admit("b|IOException"))
        assertNull(throttle.admit("a|IOException"))
        assertNull(throttle.admit("b|IOException"))
    }

    @Test
    fun theSuppressedCountIsReportedOnceAndThenResets() {
        var now = 0L
        val throttle = DiagnosticThrottle(30_000L) { now }
        assertEquals(0, throttle.admit("a"))
        assertNull(throttle.admit("a"))
        now = 30_000L
        assertEquals(1, throttle.admit("a"))
        assertNull(throttle.admit("a"))
        now = 60_000L
        assertEquals(1, throttle.admit("a"))
    }
}

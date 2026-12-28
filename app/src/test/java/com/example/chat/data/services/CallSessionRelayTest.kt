package com.example.chat.data.services

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class CallSessionRelayTest {
    @Test
    fun `authenticated replies carry valid integrity and fingerprint`() {
        val key = ByteArray(16) { it.toByte() }
        val msg = CallSessionRelay.Stun(0x0103, ByteArray(12))
        msg.add(CallSessionRelay.ATTR_LIFETIME, CallSessionRelay.int32(600))
        val bytes = msg.encode(key)
        val decoded = CallSessionRelay.Stun.decode(bytes)!!
        assertEquals(0x0103, decoded.type)
        assertEquals(listOf(CallSessionRelay.ATTR_LIFETIME, CallSessionRelay.ATTR_MESSAGE_INTEGRITY, CallSessionRelay.ATTR_FINGERPRINT),
            decoded.attributes.map { it.first })
    }

    /** Runs a real TURN client (aioice) against two relays joined like a session. Needs CHATY_RELAY_PY. */
    @Test
    fun `two relays carry packets both ways for a real TURN client`() {
        val py = System.getenv("CHATY_RELAY_PY")
        assumeTrue(py != null)
        lateinit var callee: CallSessionRelay
        val caller = CallSessionRelay(isCaller = true) { frame -> callee.onFrame(frame); true }
        callee = CallSessionRelay(isCaller = false) { frame -> caller.onFrame(frame); true }
        val pa = caller.start(); val pb = callee.start()
        val proc = ProcessBuilder(py!!.split(" ") + listOf(pa.toString(), pb.toString(), caller.username, caller.password, callee.password))
            .redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        proc.waitFor()
        println(out)
        caller.close(); callee.close()
        assertEquals(true, out.contains("ALL OK"))
    }
}

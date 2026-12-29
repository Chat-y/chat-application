package com.example.chat.data.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Security review 2026-12-28 (A5): relay requests must be signed with this call's password. */
class CallSessionRelayIntegrityTest {
    private val key = ByteArray(16) { (it * 7).toByte() }
    private fun signed(k: ByteArray = key) = CallSessionRelay.Stun(0x0003, ByteArray(12) { it.toByte() }).apply {
        add(CallSessionRelay.ATTR_LIFETIME, CallSessionRelay.int32(600))
    }.encode(k)

    @Test fun `a request signed with the call key passes`() = assertTrue(CallSessionRelay.Stun.integrityValid(signed(), key))

    @Test fun `a request signed with another key fails`() =
        assertFalse(CallSessionRelay.Stun.integrityValid(signed(ByteArray(16) { 1 }), key))

    @Test fun `a changed request fails`() {
        val raw = signed(); raw[25] = (raw[25].toInt() xor 1).toByte()
        assertFalse(CallSessionRelay.Stun.integrityValid(raw, key))
    }

    @Test fun `an unsigned request fails`() {
        val raw = CallSessionRelay.Stun(0x0003, ByteArray(12)).apply { add(CallSessionRelay.ATTR_LIFETIME, CallSessionRelay.int32(600)) }.encode(null)
        assertFalse(CallSessionRelay.Stun.integrityValid(raw, key))
    }
}

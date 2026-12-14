package com.example.chat.data.services

import org.junit.Assert.assertEquals
import org.junit.Test

class CallRingPolicyTest {
    @Test fun ringingBoundMatchesSettingsCopy() {
        // 14 Dec 2026: the bound follows the server, which closes a ringing call at 45 s. The settings
        // copy in CallSettingsScreen interpolates TIMEOUT_SECONDS, so this constant is the one place the
        // number lives. Was 30 before the server moved.
        assertEquals(45, CallRingPolicy.TIMEOUT_SECONDS)
        assertEquals(45_000L, CallRingPolicy.TIMEOUT_MILLIS)
    }
}

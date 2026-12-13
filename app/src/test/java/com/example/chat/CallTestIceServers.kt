package com.example.chat

/**
 * 13 Dec 2026: the app no longer carries a built-in STUN list, so a call only gathers
 * candidates from what /chat/call/ice-servers returns. Unit tests inject this fixed list
 * where they exercise call setup, so they test the call state machine rather than ICE
 * discovery. Nothing here reaches the app: it lives in the test source set.
 */
internal val CALL_TEST_ICE_SERVERS: List<Map<String, Any?>> =
    listOf(mapOf("urls" to "stun:test.invalid:3478"))

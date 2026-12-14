package com.example.chat.data.services

/**
 * Built-in ICE floor (14 Dec 2026).
 *
 * The owner cleared the earlier "own servers only" rule in his own words: "you can use whatever you want
 * with the flutter webrtc even stun or the turn i dont care I want working I can t provide anything in env
 * so make that the using the flutter webrtc +stun use and make connection like the different networks".
 *
 * The rule this list follows is his other requirement: a relay that does not work is worse than no relay,
 * because ICE spends its gathering budget on it and the call still fails. Every entry below was probed
 * before it was written down, and the ones that failed are named in the report rather than listed here.
 *
 * The authenticated `/chat/call/ice-servers` route still wins whenever it returns anything, so a real
 * coturn later needs no app build: this list is only the floor under an empty or missing route.
 */
object CallIceDefaults {

    /**
     * STUN, verified 14 Dec 2026 by sending a Binding request and reading back a XOR-MAPPED-ADDRESS:
     * stun.l.google.com:19302, stun1.l.google.com:19302, stun.cloudflare.com:3478,
     * global.stun.twilio.com:3478. Two families of provider on purpose - one vendor's DNS or outage must
     * not be the whole list.
     */
    private val STUN_URLS = listOf(
        "stun:stun.l.google.com:19302",
        "stun:stun1.l.google.com:19302",
        "stun:stun.cloudflare.com:3478",
        "stun:global.stun.twilio.com:3478",
    )

    /**
     * A relay for the networks STUN cannot fix: two phones behind carrier-grade NAT, which is the normal
     * case on Indian mobile data.
     *
     * turn.evan-brass.net is the free public TURN server published at github.com/evan-brass/swbrd with the
     * static credentials below. Verified 14 Dec 2026, from this build's own probe: TURN Allocate with
     * long-term credentials succeeded over UDP 3478, TCP 3478 and TLS 443, and a CreatePermission plus
     * Send/Data Indication round trip carried a STUN binding request to a peer and back through the relay.
     *
     * One limit, measured and not assumed: the relayed address it hands back is IPv6 (2a01:4ff:...), even
     * when the Allocate arrives over IPv4, and an IPv4 relay family request is refused. So this entry
     * connects two dual-stack devices - the usual case on Jio/Airtel/Vi mobile data - and cannot help a
     * peer that has no IPv6 at all. It costs one failed gathering attempt there, not the call.
     */
    private val TURN_SERVERS: List<Map<String, Any?>> = listOf(
        mapOf(
            "urls" to listOf(
                "turn:turn.evan-brass.net:3478",
                "turn:turn.evan-brass.net:3478?transport=tcp",
                "turns:turn.evan-brass.net:443?transport=tcp",
            ),
            "username" to "user",
            "credential" to "password",
        ),
    )

    /** Never empty: this is the floor a call falls back to when the backend returns nothing. */
    fun servers(): List<Map<String, Any?>> =
        listOf(mapOf<String, Any?>("urls" to STUN_URLS)) + TURN_SERVERS
}

package com.example.chat.data.services

/**
 * One client ringing bound for both directions.
 *
 * 14 Dec 2026: raised from 30 s to match the server, which now closes a ringing call at 45 s, writes it
 * as missed and stops offering it. Two different numbers meant the phone could stop ringing while the
 * server still considered the call live, or the reverse. This constant is the only ringing number in the
 * app: the incoming-call notification timeout, the ring service deadline, and both ring timers in
 * CallSignalingService read it.
 *
 * The active-call view carries the server's own `ring_deadline`, which would be better still. Using it
 * needs plumbing through ApiBackendService and CallSignalingService, which are outside this change, so
 * the constant is kept in step with the server instead.
 */
object CallRingPolicy {
    const val TIMEOUT_SECONDS = 45
    const val TIMEOUT_MILLIS = TIMEOUT_SECONDS * 1_000L
}

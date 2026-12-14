package com.example.chat.notifications

/**
 * When a platform token rotation leaves an old binding behind (14 Dec 2026).
 *
 * FCM issues a new token and calls onNewToken; the old token's binding on the server stays until FCM
 * answers UNREGISTERED for it on some later send, and until then that account's notifications go to a
 * token no device holds. The app knows both tokens, so it can remove the old binding itself.
 *
 * This is only the decision - which token, if any, is stale - kept free of Android so it can be
 * tested. The router performs the delete with each retained account's own credentials.
 */
object PushTokenRotation {

    /** FCM tokens are URL-safe base64 plus the occasional ':' separator; anything else is not one. */
    fun looksLikeToken(value: String): Boolean =
        value.length in 1..4096 &&
            value.all { ch -> ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == ':' || ch == '-' || ch == '_' || ch == '.' }

    /** The previously registered token to remove, or null when there is nothing to sweep.
     *
     *  Null for: no previous token (first registration on this install), the same token as now (no
     *  rotation), and anything that does not look like a token (a corrupt preference must never become
     *  a request path).
     */
    fun staleToken(previous: String?, current: String): String? {
        val old = previous?.trim().orEmpty()
        val now = current.trim()
        if (old.isEmpty() || now.isEmpty()) return null
        if (old == now) return null
        if (!looksLikeToken(old) || !looksLikeToken(now)) return null
        return old
    }
}

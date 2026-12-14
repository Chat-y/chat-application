package com.example.chat.notifications

/**
 * Pure routing rules for one FCM payload (FCM phase two, 13 Dec 2026).
 *
 * The pushes are data-only now, so `onMessageReceived` is the only entry point and every payload has to
 * be classified here instead of being re-parsed inline in the service. Kept free of Android types so the
 * exact rules the service uses are JVM-testable.
 *
 * A payload is meaningful only when it carries a well-formed `account_binding`; the binding is an opaque
 * routing hint, never an authorisation (AccountPushBindingRouter re-validates it against the owner's own
 * token). Anything else - a notification-only message, an unknown type, a missing or malformed binding -
 * is ignored, never guessed at.
 */
object PushEnvelope {
    const val KEY_TYPE = "type"
    const val KEY_BINDING = "account_binding"
    const val KEY_CALL_ID = "call_id"
    const val KEY_IS_VIDEO = "is_video"
    const val KEY_ROOM_ID = "room_id"

    const val TYPE_SYNC = "sync"
    const val TYPE_INCOMING_CALL = "incoming_call"

    /** Delivery/read ticks moved for a message this device sent (14 Dec 2026). Same meaning as a
     *  sync nudge - "check in" - so it routes the same way. The backend does not send it yet; the app
     *  is ready for the day it does, and the resume path below covers the gap until then. */
    const val TYPE_RECEIPT = "receipt"

    /** Matches the call-id bound the recovery worker already enforces. */
    const val MAX_CALL_ID_LENGTH = 256

    sealed class Route {
        /** Content-free catch-up nudge for one account binding. */
        data class Sync(val binding: String) : Route()

        /** Incoming-call ring for one account binding and one call. */
        data class IncomingCall(val binding: String, val callId: String, val isVideo: Boolean) : Route()

        /** Not ours, malformed, or a shape this build does not handle. */
        object Ignore : Route()
    }

    /** Canonical lowercase UUID text, the same test AccountPushRecoveryWorker.validBinding applies. */
    fun isCanonicalUuid(value: String): Boolean {
        if (value.length != 36) return false
        for (i in value.indices) {
            val c = value[i]
            if (i == 8 || i == 13 || i == 18 || i == 23) {
                if (c != '-') return false
            } else if (!(c in '0'..'9' || c in 'a'..'f')) {
                return false
            }
        }
        return true
    }

    fun bindingOf(data: Map<String, String>): String? =
        data[KEY_BINDING]?.takeIf { it.isNotBlank() && isCanonicalUuid(it) }

    fun route(data: Map<String, String>): Route {
        val binding = bindingOf(data) ?: return Route.Ignore
        return when (data[KEY_TYPE]) {
            TYPE_SYNC, TYPE_RECEIPT -> Route.Sync(binding)
            TYPE_INCOMING_CALL -> {
                val callId = data[KEY_CALL_ID]?.takeIf { it.isNotBlank() && it.length <= MAX_CALL_ID_LENGTH }
                    ?: return Route.Ignore
                Route.IncomingCall(binding, callId, isVideo = data[KEY_IS_VIDEO] == "true")
            }
            else -> Route.Ignore
        }
    }
}

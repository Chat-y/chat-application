package com.example.chat.data.api

/** Device-token plane this registrar talks to. Implemented by [ApiDeviceTokenClient] in production and by
 *  a fake in JVM tests, so the registration policy stays context-free. */
interface DeviceTokenSink {
    fun registerDeviceToken(fcmToken: String, deviceType: String)
    fun unregisterDeviceToken(fcmToken: String)

    /** Logout variant: capture the session credentials now, perform the DELETE on [runAsync].
     *  Sign-out clears the session immediately after this call, so a delete dispatched later would
     *  otherwise find no bearer. Default keeps simple fakes working. */
    fun unregisterDeviceTokenOnLogout(fcmToken: String, runAsync: (() -> Unit) -> Unit) =
        runAsync { unregisterDeviceToken(fcmToken) }

    /** Outcome-reporting logout variant (FCM token audit, 14 Dec 2026). The registrar must not forget a
     *  token whose DELETE never landed, so a sink that knows the server's answer reports it here. This
     *  default keeps sinks without status reporting (test fakes) on the previous policy. */
    fun unregisterDeviceTokenOnLogout(
        fcmToken: String,
        runAsync: (() -> Unit) -> Unit,
        onOutcome: (DeviceTokenUnregisterOutcome) -> Unit,
    ) {
        runAsync {
            try {
                unregisterDeviceToken(fcmToken)
                onOutcome(DeviceTokenUnregisterOutcome.REMOVED)
            } catch (_: Exception) {
                onOutcome(DeviceTokenUnregisterOutcome.RETRY_LATER)
            }
        }
    }
}

/** What one unregister attempt proved about the server binding (FCM token audit, 14 Dec 2026).
 *  Only the first three outcomes let the local token copy be dropped; [RETRY_LATER] keeps it. */
enum class DeviceTokenUnregisterOutcome {
    /** 2xx: the server removed the binding. */
    REMOVED,
    /** 404/410: there is no binding left to remove. */
    ALREADY_ABSENT,
    /** 4xx: the server answered definitively about this binding and credential; a retry cannot help. */
    REJECTED,
    /** Transport failure or 5xx: the binding may still exist, so the token is kept for a retry. */
    RETRY_LATER,
}

/** Port of the api branch's FirebaseNotificationService token lifecycle
 *  (lib/core/services/firebase_notification_service.dart:120-172):
 *  _registerWithBackends / syncTokenOnLogin / unregisterOnLogout. The
 *  FirebaseMessaging hooks live in ChatyFirebaseMessagingService; this class
 *  owns only the dual-registration policy so it stays context-free and
 *  JVM-testable with both backend seams injected.
 *
 *  Dart registers with two backends: api-hub (registerDeviceToken) and
 *  PushTokenService (the Supabase device registry). The Supabase registry
 *  is not yet ported, so the second registration is an optional seam:
 *  when absent, only api-hub is used. Both registrations swallow failures
 *  after logging, exactly like Dart.
 */
class FcmTokenRegistrar(
    private val apiDevices: DeviceTokenSink,
    /** Supabase PushTokenService.registerPlatformToken equivalent; null while
     *  the Supabase device registry remains unported. */
    private val pushRegistry: ((String) -> Unit)? = null,
    private val platform: String = "android",
    private val log: (String) -> Unit = {},
    /** FirebaseMessaging.getToken() seam (Dart _messaging.getToken): invokes exactly one of the callbacks,
     *  possibly on another thread. Null (or a throwing seam, e.g. FirebaseApp not initialised) means no
     *  current token can be fetched; the registrar then waits for onNewToken like before. */
    private val tokenFetcher: ((onToken: (String?) -> Unit, onError: (Throwable) -> Unit) -> Unit)? = null,
    /** Executor for the network registration after a fetch or sync (the app installs a background thread,
     *  because the hook can be invoked on the main thread; the default runs inline for JVM tests). */
    private val runAsync: (() -> Unit) -> Unit = { block -> block() },
    private val registerRetainedAccounts: ((String) -> Unit)? = null,
    /** Last platform token this installation registered, so sign-out can remove the binding in a process
     *  that never fetched a token (FCM phase two, 13 Dec 2026). */
    private val loadPersistedToken: () -> String? = { null },
    private val persistToken: (String?) -> Unit = {},
) {
    @Volatile
    private var fcmToken: String? = null

    val currentToken: String?
        get() = fcmToken

    fun getOrFetchToken(onResult: (String?) -> Unit) {
        val token = fcmToken
        if (!token.isNullOrEmpty()) {
            onResult(token)
            return
        }
        val fetch = tokenFetcher
        if (fetch != null) {
            try {
                fetch({ t ->
                    if (!t.isNullOrEmpty()) remember(t)
                    onResult(t)
                }, { onResult(null) })
            } catch (_: Throwable) {
                onResult(null)
            }
        } else {
            onResult(null)
        }
    }

    /** FirebaseMessagingService.onNewToken and the initial getToken() both
     *  funnel here: remember the token and register it with every backend
     *  that is currently available (Dart _registerWithBackends). */
    fun onTokenReceived(token: String) {
        remember(token)
        registerWithBackends(token)
    }

    /** Dart _registerWithBackends: api-hub first (only when authenticated,
     *  which ApiDeviceTokenClient enforces through its null-token guard),
     *  then the Supabase registry; each failure is logged, never thrown. */
    fun registerWithBackends(token: String) {
        // Offline demo: never dispatch registrations (api-hub or the
        // optional Supabase registry seam) while a demo session is active.
        if (com.example.chat.data.demo.DemoMode.active) return
        try {
            val retained = registerRetainedAccounts
            if (retained != null) retained(token) else apiDevices.registerDeviceToken(token, deviceType = platform)
        } catch (e: Exception) {
            log("[FcmTokenRegistrar] Failed to register token with api-hub: $e")
        }
        val registry = pushRegistry
        if (registry != null) {
            try {
                registry(token)
            } catch (e: Exception) {
                log("[FcmTokenRegistrar] Failed to register token with PushTokenService: $e")
            }
        }
    }

    /** Dart syncTokenOnLogin: re-push the remembered token, or wait for the
     *  next onTokenReceived when none has been delivered yet. */
    fun syncTokenOnLogin() {
        val token = fcmToken
        if (!token.isNullOrEmpty()) {
            runAsync { registerWithBackends(token) }
        } else {
            fetchAndRegisterToken()
        }
    }

    /** Retry fetching the platform token only when none has been observed yet
     *  (e.g. cold boot while offline before Play Services could issue a token). */
    fun retryIfTokenMissing() {
        if (com.example.chat.data.demo.DemoMode.active) return
        if (fcmToken.isNullOrEmpty()) {
            fetchAndRegisterToken()
        }
    }

    /** Dart _fetchAndRegisterToken: getToken(); when non-empty remember it and register with the
     *  backends. Failures are logged only. */
    fun fetchAndRegisterToken() {
        val fetch = tokenFetcher ?: return
        try {
            fetch({ token ->
                if (!token.isNullOrEmpty()) {
                    remember(token)
                    runAsync { registerWithBackends(token) }
                }
            }, { e -> log("[FcmTokenRegistrar] Failed to get FCM token: $e") })
        } catch (e: Exception) {
            log("[FcmTokenRegistrar] Failed to get FCM token: $e")
        }
    }

    /** Dart unregisterOnLogout: api-hub DELETE for the remembered token.
     *
     *  FCM phase two (13 Dec 2026). The previous body returned without doing anything whenever this
     *  process had not seen a token, which left the server binding alive and kept a signed-out device
     *  receiving notifications. The token is now taken from the persisted copy first (no network, no
     *  Firebase needed), and only fetched as a last resort. The DELETE captures the bearer before
     *  sign-out clears the session, then runs off the main thread.
     *  Previous source: val token = fcmToken; if (!token.isNullOrEmpty()) { try { apiDevices
     *  .unregisterDeviceToken(token) } catch (_: Exception) { } } */
    fun unregisterOnLogout() {
        if (com.example.chat.data.demo.DemoMode.active) return
        val known = fcmToken?.takeIf { it.isNotEmpty() }
            ?: loadPersistedToken()?.takeIf { it.isNotEmpty() }
        if (known != null) {
            unregisterKnown(known)
            return
        }
        val fetch = tokenFetcher ?: return
        try {
            fetch({ token ->
                if (!token.isNullOrEmpty()) unregisterKnown(token)
            }, { e -> log("[FcmTokenRegistrar] Logout could not read the platform token: $e") })
        } catch (e: Exception) {
            log("[FcmTokenRegistrar] Logout could not read the platform token: $e")
        }
    }

    /** One logout delete whose outcome decides whether the token is forgotten (FCM token audit,
     *  14 Dec 2026). The previous body called forget() unconditionally, so a DELETE that failed left the
     *  server binding alive and also threw away the only credential-free handle that could remove it.
     *  Previous source: try { apiDevices.unregisterDeviceTokenOnLogout(known, runAsync) } catch (_:
     *  Exception) { }; forget() */
    private fun unregisterKnown(token: String) {
        try {
            apiDevices.unregisterDeviceTokenOnLogout(token, runAsync) { outcome ->
                when (outcome) {
                    DeviceTokenUnregisterOutcome.REMOVED,
                    DeviceTokenUnregisterOutcome.ALREADY_ABSENT,
                    DeviceTokenUnregisterOutcome.REJECTED -> forget()
                    DeviceTokenUnregisterOutcome.RETRY_LATER -> {
                        // Keep both copies: this token is the only handle a later attempt has for
                        // removing the binding, and it is not a credential.
                        remember(token)
                        log("[FcmTokenRegistrar] Logout delete did not complete; keeping the token for a retry")
                    }
                }
            }
        } catch (e: Exception) {
            remember(token)
            log("[FcmTokenRegistrar] Logout delete could not be dispatched; keeping the token for a retry: $e")
        }
    }

    /** In-memory copy plus the persisted copy sign-out relies on. The token is a routing handle, not a
     *  credential: it is already stored server-side and is useless without a project key. */
    private fun remember(token: String) {
        fcmToken = token
        try {
            persistToken(token)
        } catch (_: Exception) {
        }
    }

    private fun forget() {
        fcmToken = null
        try {
            persistToken(null)
        } catch (_: Exception) {
        }
    }
}

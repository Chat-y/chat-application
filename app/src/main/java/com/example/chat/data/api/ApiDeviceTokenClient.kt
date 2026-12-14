package com.example.chat.data.api

import okhttp3.MediaType.Companion.toMediaType

/** FCM device-token plane of the api branch's ApiBackendService
 *  (lib/data/services/api_backend_service.dart:1975-2036): POST
 *  {fcm_token, device_type} to {restApiBaseUrl}/me/devices with Bearer auth
 *  and x-tenant-id, falling back to /app-users/me/devices on a 404, and the
 *  matching DELETE on unregister. Both calls swallow every failure after
 *  logging, exactly like Dart (push registration must never break chat), so
 *  this client reports outcomes through its injected logger and never
 *  throws. Context-free and JVM-testable through the [Transport] seam.
 */
class ApiDeviceTokenClient(
    private val restApiBaseUrl: () -> String,
    private val tenantId: () -> String,
    private val token: () -> String?,
    private val transport: Transport = OkHttpTransport(),
    private val log: (String) -> Unit = {},
    /** Persisted copy of the last platform token this installation registered (FCM token audit,
     *  14 Dec 2026), so an account being removed can still delete its own binding in a cold process.
     *  The defaults keep the client context-free for JVM tests. */
    private val loadPersistedToken: () -> String? = { null },
    private val persistToken: (String?) -> Unit = {},
) : DeviceTokenSink {

    /** Last platform token registered from this process. A routing handle, never a credential. */
    @Volatile
    private var lastRegisteredToken: String? = null

    /** Token to use for a delete when this process never registered one itself. */
    fun knownToken(): String? =
        lastRegisteredToken?.takeIf { it.isNotEmpty() } ?: loadPersistedToken()?.takeIf { it.isNotEmpty() }

    /** Minimal HTTP seam so the client is JVM-testable without OkHttp. */
    interface Transport {
        fun send(method: String, url: String, headers: Map<String, String>, body: String?): Int
    }

    /** Port of ApiBackendService.registerDeviceToken. */
    private fun safeFcmToken(value: String): String? =
        value.takeIf { it.length in 1..4096 && it.all { ch ->
            ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                ch == ':' || ch == '-' || ch == '_' || ch == '.'
        } }

    override fun registerDeviceToken(fcmToken: String, deviceType: String) {
        val bearer = token()?.takeIf { it.isNotBlank() } ?: return
        if (com.example.chat.data.demo.DemoMode.active || bearer == com.example.chat.data.demo.DemoMode.TOKEN) return
        val safeToken = safeFcmToken(fcmToken) ?: return
        val safeDeviceType = deviceType.takeIf { it in setOf("android", "ios", "web") } ?: return
        val base = restApiBaseUrl().trimEnd('/')
        val headers = mapOf(
            "Authorization" to "Bearer $bearer",
            "Content-Type" to "application/json",
            "x-tenant-id" to tenantId(),
        )
        val body = org.json.JSONObject()
            .put("fcm_token", safeToken)
            .put("device_type", safeDeviceType)
            .toString()
        try {
            val status = transport.send("POST", "$base/me/devices", headers, body)
            val finalStatus = if (status == 404) {
                transport.send("POST", "$base/app-users/me/devices", headers, body)
            } else status
            // FCM phase two (13 Dec 2026): report the outcome instead of always claiming success.
            // Previous source logged "registered" after any status, so a rejected registration looked
            // healthy in the log while no binding existed.
            if (finalStatus in 200..299) {
                // FCM token audit (14 Dec 2026): keep the token that actually reached the server, so a
                // delete for a removed account has a handle even in a process that never fetched one.
                rememberToken(safeToken)
                log("[ApiDeviceTokenClient] FCM token registered with backend")
            } else {
                log("[ApiDeviceTokenClient] FCM token registration failed with HTTP $finalStatus")
            }
        } catch (e: Exception) {
            log("[ApiDeviceTokenClient] Error registering FCM token: $e")
        }
    }

    /** Port of ApiBackendService.unregisterDeviceToken. */
    override fun unregisterDeviceToken(fcmToken: String) {
        val bearer = token()?.takeIf { it.isNotBlank() } ?: return
        if (com.example.chat.data.demo.DemoMode.active || bearer == com.example.chat.data.demo.DemoMode.TOKEN) return
        val safeToken = safeFcmToken(fcmToken) ?: return
        if (bearer.isNullOrBlank()) return
        val base = restApiBaseUrl().trimEnd('/')
        val headers = mapOf(
            "Authorization" to "Bearer $bearer",
            "x-tenant-id" to tenantId(),
        )
        try {
            // FCM token audit (14 Dec 2026): report the outcome instead of always claiming success.
            // Previous source logged "unregistered" after any status, so a rejected delete looked
            // healthy while the binding stayed alive.
            when (deleteDeviceToken(base, headers, safeToken)) {
                DeviceTokenUnregisterOutcome.REMOVED ->
                    log("[ApiDeviceTokenClient] FCM token unregistered from backend")
                DeviceTokenUnregisterOutcome.ALREADY_ABSENT ->
                    log("[ApiDeviceTokenClient] FCM token was already absent from the backend")
                DeviceTokenUnregisterOutcome.REJECTED ->
                    log("[ApiDeviceTokenClient] FCM token unregister rejected by the server")
                DeviceTokenUnregisterOutcome.RETRY_LATER ->
                    log("[ApiDeviceTokenClient] FCM token unregister did not complete; retry needed")
            }
        } catch (e: Exception) {
            log("[ApiDeviceTokenClient] Error unregistering FCM token: $e")
        }
    }

    /** Logout variant (FCM phase two, 13 Dec 2026): the bearer is captured HERE, at sign-out time,
     *  because sign-out clears the session immediately after the hook returns; the DELETE itself runs on
     *  [runAsync] so no network call lands on the main thread.
     *
     *  FCM token audit (14 Dec 2026): the DELETE's status now reaches the caller. The previous body
     *  logged "unregistered" after any status, so a failed delete looked healthy and the registrar then
     *  forgot the only handle that could have removed the binding. */
    override fun unregisterDeviceTokenOnLogout(
        fcmToken: String,
        runAsync: (() -> Unit) -> Unit,
        onOutcome: (DeviceTokenUnregisterOutcome) -> Unit,
    ) {
        val bearer = token()?.takeIf { it.isNotBlank() }
        // Demo never reached a real server, so no binding exists to remove.
        if (com.example.chat.data.demo.DemoMode.active || bearer == com.example.chat.data.demo.DemoMode.TOKEN) {
            onOutcome(DeviceTokenUnregisterOutcome.ALREADY_ABSENT)
            return
        }
        if (bearer == null) { onOutcome(DeviceTokenUnregisterOutcome.RETRY_LATER); return }
        val safeToken = safeFcmToken(fcmToken)
        if (safeToken == null) { onOutcome(DeviceTokenUnregisterOutcome.ALREADY_ABSENT); return }
        val base = restApiBaseUrl().trimEnd('/')
        val headers = mapOf(
            "Authorization" to "Bearer $bearer",
            "x-tenant-id" to tenantId(),
        )
        runAsync {
            val outcome = try {
                deleteDeviceToken(base, headers, safeToken)
            } catch (e: Exception) {
                log("[ApiDeviceTokenClient] Error unregistering FCM token on logout: $e")
                DeviceTokenUnregisterOutcome.RETRY_LATER
            }
            when (outcome) {
                DeviceTokenUnregisterOutcome.REMOVED ->
                    log("[ApiDeviceTokenClient] FCM token unregistered on logout")
                DeviceTokenUnregisterOutcome.ALREADY_ABSENT ->
                    log("[ApiDeviceTokenClient] FCM token was already absent on logout")
                DeviceTokenUnregisterOutcome.REJECTED ->
                    log("[ApiDeviceTokenClient] FCM token logout delete rejected by the server")
                DeviceTokenUnregisterOutcome.RETRY_LATER ->
                    log("[ApiDeviceTokenClient] FCM token logout delete did not complete; retry needed")
            }
            onOutcome(outcome)
        }
    }

    /** Deletes one account's device binding with THAT account's own credentials, for an account that is
     *  being removed and is not the active session (FCM token audit, 14 Dec 2026). The active-session
     *  paths above cannot be reused here: their bearer belongs to whichever account is signed in. */
    fun unregisterDeviceTokenForAccount(
        baseUrl: String,
        tenant: String,
        bearer: String,
        fcmToken: String,
    ): DeviceTokenUnregisterOutcome {
        if (com.example.chat.data.demo.DemoMode.active) return DeviceTokenUnregisterOutcome.ALREADY_ABSENT
        val base = safeHttpsBase(baseUrl) ?: return DeviceTokenUnregisterOutcome.RETRY_LATER
        if (bearer.isBlank()) return DeviceTokenUnregisterOutcome.RETRY_LATER
        val safeToken = safeFcmToken(fcmToken) ?: return DeviceTokenUnregisterOutcome.ALREADY_ABSENT
        val headers = mapOf("Authorization" to "Bearer $bearer", "x-tenant-id" to tenant)
        return try {
            val outcome = deleteDeviceToken(base, headers, safeToken)
            log("[ApiDeviceTokenClient] Account device binding delete: $outcome")
            outcome
        } catch (e: Exception) {
            log("[ApiDeviceTokenClient] Error removing the account device binding: $e")
            DeviceTokenUnregisterOutcome.RETRY_LATER
        }
    }

    /** One DELETE with the app-users fallback on 404, classified for the caller (14 Dec 2026).
     *  A 4xx is a definitive answer from the server; 5xx and transport failures are not. */
    private fun deleteDeviceToken(
        base: String,
        headers: Map<String, String>,
        safeToken: String,
    ): DeviceTokenUnregisterOutcome {
        val status = transport.send("DELETE", "$base/me/devices/$safeToken", headers, null)
        val finalStatus = if (status == 404) {
            transport.send("DELETE", "$base/app-users/me/devices/$safeToken", headers, null)
        } else status
        return when {
            finalStatus in 200..299 -> DeviceTokenUnregisterOutcome.REMOVED
            finalStatus == 404 || finalStatus == 410 -> DeviceTokenUnregisterOutcome.ALREADY_ABSENT
            finalStatus in 400..499 -> DeviceTokenUnregisterOutcome.REJECTED
            else -> DeviceTokenUnregisterOutcome.RETRY_LATER
        }
    }

    /** Only an https origin with no userinfo, query or fragment, so a stored account URL can never
     *  point a delete at another host. */
    private fun safeHttpsBase(base: String): String? = runCatching {
        val uri = java.net.URI(base)
        base.trimEnd('/').takeIf {
            uri.scheme == "https" && !uri.host.isNullOrBlank() &&
                uri.userInfo == null && uri.query == null && uri.fragment == null
        }
    }.getOrNull()

    private fun rememberToken(token: String) {
        lastRegisteredToken = token
        try { persistToken(token) } catch (_: Exception) { }
    }

    /** Device transport over OkHttp, mirroring package:http's post/delete. */
    class OkHttpTransport : Transport {
        private val client = com.example.chat.data.api.ChatyOkHttp.shared

        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): Int {
            val requestBody = body?.let {
                okhttp3.RequestBody.create(
                    "application/json".toMediaType(), it,
                )
            }
            val builder = okhttp3.Request.Builder().url(url)
            headers.forEach { (k, v) -> builder.header(k, v) }
            when (method) {
                "POST" -> builder.post(
                    requestBody ?: okhttp3.RequestBody.create(null, ByteArray(0)),
                )
                "DELETE" -> if (requestBody != null) builder.delete(requestBody) else builder.delete()
                else -> throw IllegalArgumentException("unsupported method $method")
            }
            client.newCall(builder.build()).execute().use { return it.code }
        }
    }
}

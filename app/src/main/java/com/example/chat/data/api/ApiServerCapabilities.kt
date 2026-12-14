package com.example.chat.data.api

import org.json.JSONObject

/** What the server said about one optional feature.
 *
 *  [Unknown] is a first-class answer, not a failure to be rounded down. An
 *  unreachable host, a timeout, an expired token, a 5xx or a body that cannot
 *  be parsed prove nothing about what the server supports, and must never be
 *  reported to the user as a missing feature or cached as one. */
enum class Capability { Supported, Unsupported, Unknown }

/** Never infer capability from a version, local source file or successful unrelated request. */
object ApiServerCapabilities {

    /** One probe of one feature.
     *
     *  [Capability.Unsupported] only when the server answered and the answer was
     *  no: a 200 whose feature table does not claim the feature, or a 404 on
     *  both the primary and the `/api/v1` route, which means the route itself is
     *  not deployed.
     *
     *  Everything else is [Capability.Unknown]: 401, 403, 408, 429, any 5xx, a
     *  200 with no feature table, a body that is not JSON, a DNS failure, a
     *  timeout, or a missing token. Callers must treat Unknown as "could not
     *  check", never as "not supported". */
    fun probe(owner: ApiAccountScope, transport: ApiHttpTransport, feature: String): Capability = try {
        val uri = java.net.URI(owner.baseUrl)
        val loopback = uri.host in setOf("localhost", "127.0.0.1", "10.0.2.2", "::1")
        require((uri.scheme == "https" || (loopback && uri.scheme == "http")) && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null)
        require(feature.matches(Regex("[a-z][a-z0-9_]{0,63}")))
        val token = owner.token
        if (token.isNullOrBlank()) {
            Capability.Unknown
        } else {
            val base = owner.baseUrl.trimEnd('/')
            val headers = mapOf("Authorization" to "Bearer $token", "x-tenant-id" to owner.tenantId)
            var response = transport.execute("GET", "$base/chat/capabilities", headers, null)
            if (response.first == 404) {
                response = transport.execute("GET", "$base/api/v1/chat/capabilities", headers, null)
            }
            when {
                response.first == 404 -> Capability.Unsupported
                response.first != 200 -> Capability.Unknown
                else -> {
                    val data = runCatching { JSONObject(response.second).optJSONObject("data") }.getOrNull()
                    when {
                        data == null -> Capability.Unknown
                        data.opt(feature) == true -> Capability.Supported
                        else -> Capability.Unsupported
                    }
                }
            }
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        Capability.Unknown
    }
}

package com.example.chat

import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.api.ApiHttpTransport
import com.example.chat.data.api.ApiServerCapabilities
import com.example.chat.data.api.Capability
import org.junit.Assert.assertEquals
import org.junit.Test

/** The probe must never turn "cannot reach the server" into "the server does
 *  not support this". That conflation was the user-facing half of the defect. */
class ApiServerCapabilitiesTest {
    private val owner = ApiAccountScope("me", "token", "t", "https://api.example.invalid", "", 1)

    private fun answering(vararg responses: Pair<Int, String>): ApiHttpTransport {
        var index = 0
        return ApiHttpTransport { _, _, _, _ -> responses[minOf(index++, responses.size - 1)] }
    }

    @Test
    fun anAdvertisedFeatureIsSupported() {
        assertEquals(
            Capability.Supported,
            ApiServerCapabilities.probe(owner, answering(200 to """{"data":{"reactions_v1":true}}"""), "reactions_v1"),
        )
    }

    @Test
    fun anAnsweredNoIsUnsupported() {
        assertEquals(
            Capability.Unsupported,
            ApiServerCapabilities.probe(owner, answering(200 to """{"data":{"reactions_v1":false}}"""), "reactions_v1"),
        )
    }

    @Test
    fun aRouteMissingOnBothPathsIsUnsupported() {
        assertEquals(
            Capability.Unsupported,
            ApiServerCapabilities.probe(owner, answering(404 to "", 404 to ""), "reactions_v1"),
        )
    }

    @Test
    fun anUnreachableServerIsUnknownNotUnsupported() {
        val refused = ApiHttpTransport { _, _, _, _ -> throw java.net.ConnectException("refused") }
        assertEquals(Capability.Unknown, ApiServerCapabilities.probe(owner, refused, "reactions_v1"))
        val timedOut = ApiHttpTransport { _, _, _, _ -> throw java.net.SocketTimeoutException("read timed out") }
        assertEquals(Capability.Unknown, ApiServerCapabilities.probe(owner, timedOut, "reactions_v1"))
        val noDns = ApiHttpTransport { _, _, _, _ -> throw java.net.UnknownHostException("api.example.invalid") }
        assertEquals(Capability.Unknown, ApiServerCapabilities.probe(owner, noDns, "reactions_v1"))
    }

    @Test
    fun anAuthOrServerErrorIsUnknown() {
        assertEquals(Capability.Unknown, ApiServerCapabilities.probe(owner, answering(401 to ""), "reactions_v1"))
        assertEquals(Capability.Unknown, ApiServerCapabilities.probe(owner, answering(429 to ""), "reactions_v1"))
        assertEquals(Capability.Unknown, ApiServerCapabilities.probe(owner, answering(503 to ""), "reactions_v1"))
    }

    @Test
    fun aMalformedSuccessBodyIsUnknown() {
        assertEquals(
            Capability.Unknown,
            ApiServerCapabilities.probe(owner, answering(200 to "<html>maintenance</html>"), "reactions_v1"),
        )
        assertEquals(
            Capability.Unknown,
            ApiServerCapabilities.probe(owner, answering(200 to """{"data":null}"""), "reactions_v1"),
        )
    }

    @Test
    fun aMissingTokenIsUnknown() {
        val anonymous = ApiAccountScope("me", null, "t", "https://api.example.invalid", "", 1)
        assertEquals(
            Capability.Unknown,
            ApiServerCapabilities.probe(anonymous, answering(200 to """{"data":{"reactions_v1":true}}"""), "reactions_v1"),
        )
    }
}

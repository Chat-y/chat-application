package com.example.chat

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The transport profile is chosen per client construction, so a message-plane client
 *  added or edited on the default gets the call plane's 5 s total and 3 s read without
 *  anyone noticing. This pins the four that carry a send or an acknowledgement. */
class MessagePlaneProfileSitesTest {
    private val root get() = if (File("app/src/main").exists()) File("app/src/main") else File("src/main")
    private val service by lazy {
        File(root, "kotlin/com/example/chat/data/api/ApiBackendService.kt")
            .readText()
            .replace(Regex("\\s+"), " ")
    }

    @Test
    fun aScheduledSendUsesTheMessagePlane() {
        assertTrue(
            service.contains(
                "ApiScheduledMessagesClient(expected, ScopedCallHttpTransport(expected, ::withAuthScope, " +
                    "sendRequests, TransportProfile.Message)",
            ),
        )
    }

    @Test
    fun theClientThatCarriesAcknowledgementsUsesTheMessagePlane() {
        assertTrue(
            service.contains(
                "transport = ScopedCallHttpTransport(owner, ::withAuthScope, sendRequests, TransportProfile.Message))",
            ),
        )
    }

    @Test
    fun aReactionAndAViewOnceReadUseTheMessagePlane() {
        assertTrue(
            service.contains(
                "ApiReactionsClient(owner, ScopedCallHttpTransport(owner, ::withAuthScope, sendRequests, " +
                    "TransportProfile.Message)",
            ),
        )
        assertTrue(
            service.contains(
                "ApiViewOnceTextClient(expected, ScopedCallHttpTransport(expected, ::withAuthScope, " +
                    "sendRequests, TransportProfile.Message)",
            ),
        )
    }

    @Test
    fun theSendPathAndThePushWakeStayOnTheMessagePlane() {
        assertTrue(
            service.contains(
                "transportFor = { ScopedCallHttpTransport(it, ::withAuthScope, sendRequests, TransportProfile.Message) }",
            ),
        )
        // The push wake's own reader, which is the call-site that ends with its own close.
        assertTrue(
            service.contains(
                "transport = ScopedCallHttpTransport(owner, ::withAuthScope, sendRequests, TransportProfile.Message), )",
            ),
        )
    }
}

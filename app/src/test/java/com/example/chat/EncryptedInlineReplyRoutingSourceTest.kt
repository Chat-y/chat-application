package com.example.chat

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** UNRUN structural guard, not notification/MLS/queue runtime proof. */
class EncryptedInlineReplyRoutingSourceTest {
    private fun source(path: String): String {
        val local = File(path)
        return (if (local.exists()) local else File("app", path)).readText()
    }
    @Test fun notificationUsesInjectedOwnerAndStableNonceInsteadOfRegularOnlySend() {
        val source = source("src/main/java/com/example/chat/notifications/ChatyNotificationCoordinator.kt")
        // 14 Dec 2026: the send runs on the scope the pre-send token refresh returns, which is still an
        // injected owner and never the ambient snapshot, and it is wrapped so a throw becomes a visible
        // failure instead of silence. The in-flight nonce re-check is skipped only for a route restored
        // from the persisted store, which restoreAction has already matched to the live account.
        assertTrue(source.contains("val owner = runCatching { api.ensureFreshToken(account) }.getOrNull() ?: account"))
        assertTrue(source.contains("replySender(owner, id, text, replyNonce)"))
        assertTrue(source.contains("val sent = try {"))
        assertTrue(source.contains("if (!restored && !registry.isCurrent(replyNonce, e)) return"))
        // A refreshed owner may differ by generation only, never by account identity.
        assertTrue(source.contains("owner.userId != account.userId || owner.tenantId != account.tenantId"))
        // A restored route is admitted only for the account it was minted for.
        assertTrue(source.contains("if (accountKeyOf(owner) != parts[1]) return null"))
    }
    @Test fun secureBranchKeepsExactOwnerAndNonceAndHasNoRestCatchFallback() {
        val source = source("src/main/kotlin/com/example/chat/ServiceLocator.kt")
        val lane = source.substringAfter("replySender = { owner, conversationId, text, nonce ->").substringBefore("val appLock:")
        assertTrue(lane.contains("conversationsRepository.isSecureChannel(conversationId)"))
        assertTrue(lane.contains("java.util.UUID.nameUUIDFromBytes"))
        assertTrue(lane.contains("expectedScope = owner"))
        assertTrue(lane.contains("chaty-notification-reply-v1:"))
        assertTrue(lane.contains("SecureSendPendingException"))
        assertEquals(1, Regex("apiBackend.sendMessageForScope").findAll(lane).count())
        assertTrue(lane.contains("} else {"))
    }
}

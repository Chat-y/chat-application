package com.example.chat

import com.example.chat.notifications.PushPreviewCrypto
import com.example.chat.notifications.PushPreviewDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.SecureRandom

/** Encrypted push previews (owner, 2026-12-29: closed app showed "Chaty / New message", sender stuck on one tick). */
class PushPreviewTest {
    // Made by the backend's app/services/push_preview.py with a fixed nonce, so this checks the real wire format.
    private val key = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
    private val binding = "3c1d2e4f-5a6b-4c7d-8e9f-0a1b2c3d4e5f"
    private val messageId = "0b6a9f62-6d55-4c1e-9d43-2f1b7c3e8a10"
    private val roomId = "5f0c2a77-1d3e-4b8a-9c21-7e6d5a4b3c2d"
    private val enc = "AAAAAAAAAAAAAAAAdZ7Y_I8Os98-yZBTLh68r7Z2Y34c4lFKrafXt_bSbzB_PdHfGZeAZwLzU9njvEt0izIn1hpDJ5Jnmw5CeQVj0ItXXyeosmLT_r628XIRKa0_JlWrRIppY0eELmHHPunS4DJ4YwFqiZ1_VFJVsEaXZU-PNkbZGSH66XMfmFNHDeZckrTiyRMtG30IvJItxv9bA3RvC_yQ4Y7uKhE7Tpbxc7RA6Ady3uGt8eXJox4myLES13DjwequpkemOHedLDdNVI3Rc7ovrUiTbgeRbWivOcXTpKjNqGD_"

    private fun data(vararg overrides: Pair<String, String>) = mapOf(
        "type" to "sync", "account_binding" to binding, "room_id" to roomId, "v" to "1",
        "message_id" to messageId, "enc" to enc,
    ) + overrides

    @Test fun opensTheServersPayload() {
        val p = PushPreviewCrypto.open(key, data())
        assertNotNull(p)
        p!!
        assertEquals("bandimaya", p.senderName)
        assertEquals("hi hi \uD83D\uDC4B", p.text)
        assertEquals(messageId, p.messageId)
        assertEquals(roomId, p.roomId)
        assertEquals("9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d", p.senderId)
        assertEquals(1798516800000L, p.sentAtEpochMs)
        assertEquals("bandimaya", p.fallbackTitle)
    }

    @Test fun refusesAnythingThatDoesNotMatch() {
        assertNull("other binding", PushPreviewCrypto.open(key, data("account_binding" to "4c1d2e4f-5a6b-4c7d-8e9f-0a1b2c3d4e5f")))
        assertNull("moved to another chat", PushPreviewCrypto.open(key, data("room_id" to "6f0c2a77-1d3e-4b8a-9c21-7e6d5a4b3c2d")))
        assertNull("other message id", PushPreviewCrypto.open(key, data("message_id" to "1b6a9f62-6d55-4c1e-9d43-2f1b7c3e8a10")))
        assertNull("unknown version", PushPreviewCrypto.open(key, data("v" to "2")))
        assertNull("no key", PushPreviewCrypto.open(null, data()))
        assertNull("other key", PushPreviewCrypto.open(PushPreviewCrypto.newKey(SecureRandom()), data()))
        val flipped = enc.substring(0, 40) + (if (enc[40] == 'A') 'B' else 'A') + enc.substring(41)
        assertNull("tampered", PushPreviewCrypto.open(key, data("enc" to flipped)))
        assertNull("garbage", PushPreviewCrypto.open(key, data("enc" to "!".repeat(60))))
        assertNull("old push without enc", PushPreviewCrypto.open(key, data() - "enc"))
    }

    @Test fun keysAreBase64UrlOf32Bytes() {
        val k = PushPreviewCrypto.newKey(SecureRandom())
        assertEquals(43, k.length)
        assertTrue(k.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertEquals(key, PushPreviewCrypto.encodeKey(ByteArray(32) { it.toByte() }))
    }

    @Test fun previewIsShownOnlyForTheOpenAccountsVerifiedBinding() {
        val p = PushPreviewCrypto.open(key, data())
        assertEquals(PushPreviewDecision.Action.SHOW_THEN_SYNC, PushPreviewDecision.decide(p, "acct-a", "acct-a"))
        assertEquals(PushPreviewDecision.Action.SYNC_ONLY, PushPreviewDecision.decide(p, "acct-b", "acct-a"))
        assertEquals(PushPreviewDecision.Action.SYNC_ONLY, PushPreviewDecision.decide(p, null, "acct-a"))
        assertEquals(PushPreviewDecision.Action.SYNC_ONLY, PushPreviewDecision.decide(null, "acct-a", "acct-a"))
    }

    private fun src(path: String) = listOf(File("src/main/$path"), File("app/src/main/$path")).first { it.exists() }.readText()

    @Test fun pushHandlerShowsThePreviewBeforeTheSync() {
        val s = src("java/com/example/chat/notifications/ChatyFirebaseMessagingService.kt")
        assertTrue(s.indexOf("handler.onMessagePreview(message.data)") in 0 until s.indexOf("handler.onAccountSyncNudgeAndWait(binding, message.data[\"room_id\"]"))
    }

    @Test fun pushRouterRenewsTheOpenAccountsTokenBeforeConfirmingDelivery() {
        val s = src("kotlin/com/example/chat/data/api/AccountPushBindingRouter.kt")
        val renew = s.indexOf("try { api.ensureFreshToken() }")
        assertTrue(renew > 0)
        assertTrue(renew < s.indexOf("val credentials = api.multiAccount.credentialsFor(key) ?: return@withContext true"))
        assertTrue(s.contains(".first in 200..299 }"))
        assertTrue("both registrations send the key", s.contains("b.put(\"push_key\", it)"))
        val api = src("kotlin/com/example/chat/data/api/ApiBackendService.kt")
        assertTrue(api.contains("if (remaining > 0 && System.currentTimeMillis() - lastAdoptEpochMs < 60_000L)"))
        assertTrue(api.contains("pushKey = { com.example.chat.notifications.PushPreviewKeys.get(appContext) }"))
    }
}

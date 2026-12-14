package com.example.chat

import com.example.chat.notifications.PushTokenRotation
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Token-rotation sweep (14 Dec 2026).
 *
 * A rotated platform token used to leave its old server binding alive until FCM answered UNREGISTERED
 * on some later send. The decision of which token to remove is pure, so it is tested here; the router
 * performs the delete with each retained account's own credentials.
 */
class PushTokenRotationTest {

    private val oldToken = "fM1a:APA91bH-old_token_value_1234567890"
    private val newToken = "fM1a:APA91bH-new_token_value_0987654321"

    @Test
    fun aRotationLeavesTheOldTokenToSweep() {
        assertEquals(oldToken, PushTokenRotation.staleToken(oldToken, newToken))
    }

    @Test
    fun theSameTokenIsNotSwept() {
        assertNull(PushTokenRotation.staleToken(newToken, newToken))
    }

    @Test
    fun aFirstRegistrationHasNothingToSweep() {
        assertNull(PushTokenRotation.staleToken(null, newToken))
        assertNull(PushTokenRotation.staleToken("", newToken))
        assertNull(PushTokenRotation.staleToken("   ", newToken))
    }

    @Test
    fun aCorruptPreferenceNeverBecomesARequest() {
        // A stored value with path separators or spaces must never reach a DELETE URL.
        assertNull(PushTokenRotation.staleToken("../../me/devices/x", newToken))
        assertNull(PushTokenRotation.staleToken("token with spaces", newToken))
        assertNull(PushTokenRotation.staleToken(oldToken, "not a token either"))
    }

    @Test
    fun theDecisionIsTrimmedOnBothSides() {
        assertEquals(oldToken, PushTokenRotation.staleToken("  $oldToken  ", "  $newToken  "))
    }

    @Test
    fun theRouterSweepsWithEachAccountsOwnCredentialsAndOnlyThenPersistsTheNewToken() {
        val router = File(if (File("app/src/main").exists()) "app/src/main" else "src/main")
            .resolve("kotlin/com/example/chat/data/api/AccountPushBindingRouter.kt").readText()
        val register = router.substringAfter("suspend fun registerRetained(")
            .substringBefore("fun hasRetainedBindingMapping")
        assertTrue(register.contains("PushTokenRotation.staleToken("))
        // Swept with this account's own bearer, through the classified delete that already handles
        // the app-users fallback and a 404.
        assertTrue(register.contains("unregisterDeviceTokenForAccount("))
        assertTrue(register.contains("meta.baseUrl, meta.tenantId, bearer, staleToken"))
        // The old binding is only removed after this account's new token was accepted, so a failed
        // registration can never leave the device with no binding at all.
        val post = register.indexOf("\"POST\"")
        val sweep = register.indexOf("unregisterDeviceTokenForAccount(")
        assertTrue(post in 0 until sweep)
        // And the new token is remembered only when every retained account was registered.
        assertTrue(register.contains("if (complete) prefs.edit().putString(KEY_LAST_TOKEN, fcmToken).commit()"))
        // The binding-cleanup pass must not delete the remembered token on its next run.
        assertTrue(register.contains("key != KEY_LAST_TOKEN"))
        assertFalse(register.contains("push_notify"))
    }
}

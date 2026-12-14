package com.example.chat

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A rotated token must not be dropped on the floor (14 Dec 2026).
 *
 * onNewToken called `FcmRegistrarHolder.registrar?.onTokenReceived(token)`. The registrar is wired by
 * ServiceLocator's init, so if that had not landed yet - or threw - the token was discarded with
 * nothing to retry it, and the device received no pushes until the app was next opened and refetched
 * the token itself. The recovery worker already exists for exactly this; it just was not called.
 *
 * Source contract: a FirebaseMessagingService cannot be driven from a JVM test.
 */
class NewTokenRecoveryTest {

    private val source: String
        get() = File(if (File("app/src/main").exists()) "app/src/main" else "src/main")
            .resolve("java/com/example/chat/notifications/ChatyFirebaseMessagingService.kt")
            .readText()

    private val onNewToken: String
        get() = source.substringAfter("override fun onNewToken(token: String)").substringBefore("override fun onDeletedMessages")

    @Test
    fun aMissingRegistrarSchedulesDurableRecovery() {
        assertTrue(onNewToken.contains("val registrar = FcmRegistrarHolder.registrar"))
        assertTrue(onNewToken.contains("if (registrar == null)"))
        assertTrue(onNewToken.contains("PushRegistrationRecoveryWorker.enqueue(applicationContext)"))
        // The recovery must happen instead of the old silent drop, not after it.
        val nullCheck = onNewToken.indexOf("if (registrar == null)")
        val enqueue = onNewToken.indexOf("PushRegistrationRecoveryWorker.enqueue(applicationContext)")
        assertTrue(enqueue > nullCheck)
    }

    @Test
    fun aRegistrationThatThrowsStillLeavesTheTokenOwed() {
        assertTrue(onNewToken.contains("registrar.onTokenReceived(token)"))
        assertTrue(onNewToken.contains("catch (_: Exception)"))
        // Two enqueue sites: the null registrar and the throwing one.
        assertTrue(Regex("PushRegistrationRecoveryWorker\\.enqueue\\(applicationContext\\)").findAll(onNewToken).count() == 2)
    }
}

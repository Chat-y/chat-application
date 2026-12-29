package com.example.chat

import com.example.chat.data.api.ApiRealtimeClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Security review 2026-12-28: the app-side fixes stay in place. */
class SecurityReviewAppFixesTest {
    private fun read(path: String) = File(path).readText()

    @Test fun socketTokenMovesFromTheAddressToTheHeader() {
        assertEquals("wss://h/ws/u?wire=cw1" to "a b", ApiRealtimeClient.splitAuthToken("wss://h/ws/u?token=a+b&wire=cw1"))
        assertEquals("wss://h/ws/u" to "t", ApiRealtimeClient.splitAuthToken("wss://h/ws/u?token=t"))
        assertEquals("wss://h/ws/u" to null, ApiRealtimeClient.splitAuthToken("wss://h/ws/u"))
        val src = read("src/main/java/com/example/chat/data/api/ApiRealtimeClient.kt")
        assertTrue(src.contains("header(\"Authorization\", \"Bearer \$authToken\")"))
    }

    @Test fun lockedChatsAndUnsignedRoutesDoNotOpenDirectly() {
        val root = read("src/main/kotlin/com/example/chat/ui/AppRoot.kt")
        assertTrue(root.contains("hiddenVaultController.isConversationLocked(target.id)") && root.contains("route = AuthRoute.HiddenVault"))
        val main = read("src/main/kotlin/com/example/chat/MainActivity.kt")
        assertTrue(main.contains("launchedFromPackage") && main.contains("\"com.google.android.gms\""))
        assertTrue(main.contains("N.linkSignature(\"call:\$call\", \"account:\$hash\")"))
    }

    @Test fun backupAndTransferExcludeChats() {
        val manifest = read("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
        val rules = read("src/main/res/xml/data_extraction_rules.xml")
        for (part in listOf("cloud-backup", "device-transfer")) {
            val block = rules.substringAfter("<$part>").substringBefore("</$part>")
            for (domain in listOf("root", "file", "database", "sharedpref", "external")) assertTrue(block.contains("domain=\"$domain\""))
        }
    }

    @Test fun ciPinsActionsReadsOnlyAndNeverSignsWithAThrowawayKeyFromKotlin() {
        val wf = read("../.github/workflows/build-kotlin-apk.yml")
        assertTrue(wf.contains("permissions:\n  contents: read"))
        assertFalse(wf.contains("contents: write"))
        Regex("uses: (\\S+)").findAll(wf).forEach { assertTrue(it.value, Regex("@[0-9a-f]{40}$").containsMatchIn(it.groupValues[1])) }
        assertFalse(wf.contains("storepass android"))
        assertTrue(wf.contains("refs/heads/kotlin") && wf.contains("exit 1"))
    }

    @Test fun debugBuildsNeverUseTheReleaseKey() {
        val gradle = read("build.gradle.kts")
        val debug = gradle.substringAfter("        debug {").substringBefore("\n        }")
        assertFalse(debug.contains("signingConfigs[\"chaty\"]"))
    }

    @Test fun signOutEndsTheServerSession() {
        val api = read("src/main/kotlin/com/example/chat/data/api/ApiBackendService.kt")
        val signOut = api.substringAfter("fun signOut(forExpiredSession: Boolean = false) {").substringBefore("resetSyncTracking()")
        assertTrue(signOut.contains("revokeServerSession(authSnapshot())"))
        assertTrue(api.contains("\"\$base/auth/sessions/\$sid\""))
    }
}

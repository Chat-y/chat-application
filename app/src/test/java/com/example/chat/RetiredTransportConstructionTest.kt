package com.example.chat

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-01 source contract. The Supabase/PostgREST stack stays in the tree for now, but nothing
 * in the app may build one: each of these classes carries `@RetiredSupabaseTransport` on its
 * constructor, so a new construction site is a compile error, and this test is the second
 * lock - it fails if the marker is removed from a constructor or if a construction site
 * appears in app/src/main.
 */
class RetiredTransportConstructionTest {

    /** Class name -> the file that declares it. */
    private val retired = mapOf(
        "PostgrestQueryClient" to "java/com/example/chat/data/remote/PostgrestQueryClient.kt",
        "PostgrestRpcClient" to "java/com/example/chat/data/remote/PostgrestRpcClient.kt",
        "SupabaseRealtimeChannel" to "java/com/example/chat/data/remote/SupabaseRealtimeChannel.kt",
        "SupabaseStorageClient" to "java/com/example/chat/data/remote/SupabaseStorageClient.kt",
        "CallHistoryService" to "java/com/example/chat/data/services/CallHistoryService.kt",
    )

    private fun root(): File = if (File("app/src/main").exists()) File("app/src/main") else File("src/main")

    private fun mainSources(): List<File> =
        root().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test
    fun everyRetiredTransportNeedsAnExplicitOptInToConstruct() {
        for ((name, path) in retired) {
            val text = File(root(), path).readText()
            assertTrue(
                "$name must carry @RetiredSupabaseTransport on its constructor",
                Regex("@RetiredSupabaseTransport\\s+constructor").containsMatchIn(text),
            )
            assertTrue("$name must be marked @Deprecated", text.contains("@Deprecated(RETIRED_SUPABASE_MESSAGE)"))
        }
    }

    @Test
    fun nothingInTheAppConstructsARetiredTransport() {
        val declaring = retired.values.map { File(root(), it).canonicalFile }.toSet()
        val offenders = mutableListOf<String>()
        for (file in mainSources()) {
            if (file.canonicalFile in declaring) continue
            val text = file.readText()
            for (name in retired.keys) {
                // A construction site, not a type reference: the class name followed by "(".
                val constructions = Regex("(?<![A-Za-z0-9_.])$name\\s*\\(").findAll(text).count()
                if (constructions > 0) offenders += "${file.path}: $name x$constructions"
            }
        }
        assertEquals("app/src/main must not construct a retired transport: $offenders", emptyList<String>(), offenders)
    }
}

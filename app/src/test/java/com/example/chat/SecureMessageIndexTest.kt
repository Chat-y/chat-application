package com.example.chat

import com.example.chat.data.local.SecureMessageStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Audit D-14: the local message table is read with
 * `WHERE conversationId = :conversationId ORDER BY createdAtMillis` and searched with
 * `ORDER BY createdAtMillis DESC`, and it had no index on either column, so every
 * conversation open scanned and sorted the whole table.
 *
 * The entity declares the indexes and a 1 -> 2 migration creates them on installs that
 * already have a database. Room's own schema validation only runs on a device (no
 * Robolectric or room-testing dependency here), so this test holds the two things it can:
 * the entity declares both indexes, and the migration creates exactly the index names
 * Room generates from that declaration. If either side drifts, an existing install fails
 * Room's identity check at open - which is worse than the scan it fixes.
 */
class SecureMessageIndexTest {

    private fun text(p: String): String {
        val root = if (File("app/src/main").exists()) File("app/src/main") else File("src/main")
        return File(root, p).readText()
    }

    private val entity = "java/com/example/chat/data/local/SecureMessageDatabase.kt"

    @Test
    fun theEntityDeclaresAnIndexOnConversationAndTime() {
        val source = text(entity)
        assertTrue(
            "conversationId + createdAtMillis must be a declared index",
            source.contains("""Index(value = ["conversationId", "createdAtMillis"])"""),
        )
        assertTrue(
            "global search orders by createdAtMillis alone",
            source.contains("""Index(value = ["createdAtMillis"])"""),
        )
        assertTrue("adding an index is a schema change, so the version must move", source.contains("version = 2"))
    }

    @Test
    fun theMigrationCreatesRoomGeneratedIndexNames() {
        val sql = SecureMessageStore.INDEX_SQL
        assertEquals(2, sql.size)
        assertTrue(
            "Room names a composite index index_messages_<columns>",
            sql.any { it.contains("index_messages_conversationId_createdAtMillis ON messages (conversationId, createdAtMillis)") },
        )
        assertTrue(
            "Room names a single-column index index_messages_<column>",
            sql.any { it.contains("index_messages_createdAtMillis ON messages (createdAtMillis)") },
        )
        assertTrue("the migration must be re-runnable on a partially migrated file", sql.all { it.contains("IF NOT EXISTS") })
        assertEquals(1, SecureMessageStore.MIGRATION_1_2.startVersion)
        assertEquals(2, SecureMessageStore.MIGRATION_1_2.endVersion)
    }
}

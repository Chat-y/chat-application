package com.example.chat

import com.example.chat.domain.models.UserProfile
import com.example.chat.ui.chats.detail.MentionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MentionPolicyTest {
    private fun user(id: String, name: String, handle: String) = UserProfile(id, name, handle, name.take(2), "0xFF000000", "", lastSeenAt = java.time.Instant.EPOCH)
    private val people = listOf(user("1", "Anika Rao", "anika"), user("2", "Rohan Das", "rohan.d"), user("3", "Me", "me"), user("4", "Diana Anand", "diana"))

    @Test fun onlyAnOpenNameAtTheEndCounts() {
        assertEquals("", MentionPolicy.query("hi @")); assertEquals("ani", MentionPolicy.query("@ani"))
        assertNull(MentionPolicy.query("mail a@b")); assertNull(MentionPolicy.query("@anika hello")); assertNull(MentionPolicy.query("hello"))
    }

    @Test fun suggestsMembersNeverYourself() {
        assertEquals(listOf("1", "4"), MentionPolicy.suggest("an", people, "3").map { it.id })
        assertEquals(listOf("1", "4", "2"), MentionPolicy.suggest("", people, "3").map { it.id })
    }

    @Test fun completesInPlace() = assertEquals("see @rohan.d ", MentionPolicy.complete("see @ro", people[1]))

    @Test fun highlightsKnownNamesOnly() {
        val text = "@anika and @ghost, ask @rohan.d."
        assertEquals(listOf("@anika", "@rohan.d"), MentionPolicy.spans(text, setOf("anika", "rohan.d")).map { text.substring(it) })
        assertEquals(emptyList<IntRange>(), MentionPolicy.spans("a@anika", setOf("anika")))
    }
}

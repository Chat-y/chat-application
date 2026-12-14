package com.example.chat.ui.communities

import com.example.chat.domain.models.Conversation
import com.example.chat.domain.models.ConversationType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Communities are the groups the app already has, so the only logic worth testing is which
 * conversations become rows and what the row says. Pure: no Compose, no services.
 */
class CommunitiesLogicTest {

    private fun conversation(
        id: String,
        type: ConversationType,
        title: String,
        participants: Int = 3,
        archived: Boolean = false,
        initials: String? = null,
        unread: Int = 0,
    ) = Conversation(
        id = id,
        type = type,
        title = title,
        participantIds = (1..participants).map { "u$it" },
        avatarInitials = initials,
        lastMessageText = "",
        lastMessageTime = Instant.parse("2026-12-14T00:00:00Z"),
        lastMessageSenderId = "u1",
        unreadCount = unread,
        isArchived = archived,
    )

    @Test
    fun onlyGroupsBecomeCommunities() {
        val rows = CommunitiesLogic.rows(
            listOf(
                conversation("d1", ConversationType.direct, "Asha"),
                conversation("g1", ConversationType.group, "Digital Development Services Logbyte"),
                conversation("d2", ConversationType.direct, "Ravi"),
            ),
        )
        assertEquals(listOf("g1"), rows.map { it.id })
    }

    @Test
    fun archivedGroupsAreNotCommunities() {
        val rows = CommunitiesLogic.rows(
            listOf(
                conversation("g1", ConversationType.group, "Old room", archived = true),
                conversation("g2", ConversationType.group, "Current room"),
            ),
        )
        assertEquals(listOf("g2"), rows.map { it.id })
    }

    @Test
    fun theOrderIsTheOrderTheAppAlreadyListsGroupsIn() {
        val rows = CommunitiesLogic.rows(
            listOf(
                conversation("g3", ConversationType.group, "Third"),
                conversation("g1", ConversationType.group, "First"),
                conversation("g2", ConversationType.group, "Second"),
            ),
        )
        assertEquals(listOf("g3", "g1", "g2"), rows.map { it.id })
    }

    @Test
    fun theMemberCountIsTheConversationsOwnParticipantList() {
        val row = CommunitiesLogic.rows(
            listOf(conversation("g1", ConversationType.group, "Room", participants = 7)),
        ).single()
        assertEquals(7, row.memberCount)
        assertEquals("7 members", CommunitiesLogic.memberLabel(row.memberCount))
    }

    @Test
    fun oneMemberReadsAsSingular() {
        assertEquals("1 member", CommunitiesLogic.memberLabel(1))
        assertEquals("0 members", CommunitiesLogic.memberLabel(0))
        assertEquals("2 members", CommunitiesLogic.memberLabel(2))
    }

    @Test
    fun theRowCarriesTheConversationsOwnAvatarAndUnreadState() {
        val row = CommunitiesLogic.rows(
            listOf(
                conversation(
                    "g1", ConversationType.group, "Room",
                    initials = "DD", unread = 4,
                ),
            ),
        ).single()
        assertEquals("DD", row.initials)
        assertEquals(4, row.unreadCount)
    }

    @Test
    fun initialsFallBackToTheFirstLettersOfTheTitle() {
        assertEquals(
            "DD",
            CommunitiesLogic.initialsFor(conversation("g", ConversationType.group, "Digital Development")),
        )
        assertEquals(
            "LO",
            CommunitiesLogic.initialsFor(conversation("g", ConversationType.group, "Logbyte")),
        )
        assertEquals(
            "GI",
            CommunitiesLogic.initialsFor(conversation("g", ConversationType.group, "  global  india  ")),
        )
    }

    @Test
    fun anEmptyListOfGroupsProducesNoRows() {
        assertTrue(CommunitiesLogic.rows(emptyList()).isEmpty())
    }
}

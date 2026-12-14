package com.example.chat.ui.communities

import com.example.chat.domain.models.Conversation

/**
 * What a community row shows, derived from a group conversation the app already has.
 *
 * Communities are front end only: a community is one of the group conversations already in the
 * app, and nothing here invents a backend field. The member count is the conversation's own
 * participant list, and the order is the order the app already lists groups in, so a community
 * does not appear somewhere the user did not put it.
 */
data class CommunityRow(
    val id: String,
    val title: String,
    val memberCount: Int,
    val initials: String,
    val avatarColorHex: String?,
    val avatarUrl: String?,
    val unreadCount: Int,
    val isPinned: Boolean,
)

object CommunitiesLogic {

    /** The communities shown for a conversation list: groups only, archived ones left out. */
    fun rows(conversations: List<Conversation>): List<CommunityRow> =
        conversations
            .asSequence()
            .filter { it.isGroup && !it.isArchived }
            .map { c ->
                CommunityRow(
                    id = c.id,
                    title = c.title,
                    memberCount = c.participantIds.size,
                    initials = initialsFor(c),
                    avatarColorHex = c.avatarColorHex,
                    avatarUrl = c.avatarUrl,
                    unreadCount = c.unreadCount,
                    isPinned = c.isPinned,
                )
            }
            .toList()

    /**
     * The member line. "1 member" is singular because a group with one member is a real state
     * while an invitation is pending.
     */
    fun memberLabel(memberCount: Int): String =
        if (memberCount == 1) "1 member" else "$memberCount members"

    /** The conversation's own initials when it has them, otherwise the first two letters. */
    fun initialsFor(conversation: Conversation): String {
        val given = conversation.avatarInitials?.trim().orEmpty()
        if (given.isNotEmpty()) return given
        val words = conversation.title.trim().split(" ").filter { it.isNotEmpty() }
        val letters = when {
            words.isEmpty() -> ""
            words.size == 1 -> words[0].take(2)
            else -> words[0].take(1) + words[1].take(1)
        }
        return letters.uppercase()
    }
}

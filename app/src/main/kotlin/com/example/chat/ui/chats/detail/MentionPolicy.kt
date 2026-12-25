package com.example.chat.ui.chats.detail

import com.example.chat.domain.models.UserProfile

/** Finding and completing @names in text. Names are usernames, which is what the reading side matches on. */
object MentionPolicy {
    private const val LIMIT = 6
    private val OPEN = Regex("(?:^|[\\s(\\[{])@([\\p{L}\\p{N}_.]{0,32})$")
    private val WHOLE = Regex("(?<![\\p{L}\\p{N}_@.])@([\\p{L}\\p{N}_][\\p{L}\\p{N}_.]*[\\p{L}\\p{N}_]|[\\p{L}\\p{N}_])")

    /** What has been typed after an @ at the end of the draft, or null when no name is being typed. */
    fun query(text: String): String? = OPEN.find(text)?.groupValues?.get(1)

    /** People in this chat who match, those whose name starts with the query first. */
    fun suggest(query: String, members: List<UserProfile>, currentUserId: String): List<UserProfile> {
        val q = query.lowercase()
        return members.asSequence().filter { it.id != currentUserId && it.username.isNotBlank() }.distinctBy { it.id }
            .mapNotNull { user ->
                val name = user.displayName.lowercase(); val handle = user.username.lowercase()
                when {
                    handle.startsWith(q) || name.startsWith(q) -> 0 to user
                    name.split(' ').any { it.startsWith(q) } -> 1 to user
                    // A match inside a word ("an" in Rohan) is noise for one or two letters.
                    q.length >= 3 && (handle.contains(q) || name.contains(q)) -> 2 to user
                    else -> null
                }
            }.sortedWith(compareBy({ it.first }, { it.second.displayName.lowercase() })).map { it.second }.take(LIMIT).toList()
    }

    fun complete(text: String, user: UserProfile): String {
        val typed = query(text) ?: return text
        return text.dropLast(typed.length + 1) + "@" + user.username + " "
    }

    /** Ranges to highlight. [handles] are the usernames in this chat, so an unknown @word stays plain. */
    fun spans(text: String, handles: Set<String>): List<IntRange> =
        if (handles.isEmpty() || '@' !in text) emptyList()
        else WHOLE.findAll(text).filter { it.groupValues[1].lowercase() in handles }.map { it.range }.toList()
}

/** Usernames of the people in the open chat, lower case. Empty outside a chat. */
val LocalMentionHandles = androidx.compose.runtime.compositionLocalOf { emptySet<String>() }

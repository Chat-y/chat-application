package com.example.chat.island.engine

/** Highest first. The order of the constants is the policy. */
enum class IslandRank { IncomingCall, ActiveCall, Timer, Music, Message, Other }

fun islandRank(content: IslandMode): IslandRank = when (content) {
    is IslandMode.Call -> if (content.incoming) IslandRank.IncomingCall else IslandRank.ActiveCall
    is IslandMode.Timer, is IslandMode.Recording -> IslandRank.Timer
    is IslandMode.Media -> IslandRank.Music
    is IslandMode.Notification -> if (content.brief) IslandRank.Other else IslandRank.Message
    else -> IslandRank.Other
}

/**
 * One thing that is going on. [key] stays the same for as long as it goes on, so an update changes
 * the picture in place instead of starting it again. [since] orders activities of equal rank.
 */
data class IslandActivity(val key: String, val content: IslandMode, val since: Long)

/** What the island shows: one activity, at most one more beside it, and a count for the rest. */
data class IslandArrangement(
    val primary: IslandActivity? = null,
    val secondary: IslandActivity? = null,
    /** Messages waiting behind the one that is showing, newest first. */
    val stack: List<IslandActivity> = emptyList(),
    /** Other activities that have no place on screen. */
    val more: Int = 0,
) {
    val waiting: Int get() = stack.size + more
    companion object { val Empty = IslandArrangement() }
}

/**
 * All messages count as one activity, a stack led by the newest.
 *
 * [announcing] is an activity that has just arrived. It comes to the front for a moment even when
 * something of higher rank is running, except over a call, where it takes the place beside the call.
 * [open] is the card the person has opened. Only an incoming call may take its place.
 * [chosen] is the activity the person switched to. An arrival interrupts it, and it comes back after.
 */
fun arrangeIsland(
    activities: List<IslandActivity>, announcing: String? = null, open: String? = null, chosen: String? = null,
): IslandArrangement {
    if (activities.isEmpty()) return IslandArrangement.Empty
    val (messages, others) = activities.partition { islandRank(it.content) == IslandRank.Message }
    val byNewest = messages.sortedByDescending { it.since }
    val leadMessage = byNewest.firstOrNull { it.key == open } ?: byNewest.firstOrNull { it.key == announcing }
        ?: byNewest.firstOrNull { it.key == chosen } ?: byNewest.firstOrNull()
    val shownGroups = (others + listOfNotNull(leadMessage))
        .sortedWith(compareBy({ islandRank(it.content).ordinal }, { it.since }, { it.key }))

    val lead = shownGroups.first()
    val leadRank = islandRank(lead.content)
    val opened = shownGroups.firstOrNull { it.key == open }
    val announced = shownGroups.firstOrNull { it.key == announcing }
    val primary = when {
        leadRank == IslandRank.IncomingCall -> lead
        opened != null -> opened
        announced != null && leadRank != IslandRank.ActiveCall -> announced
        else -> shownGroups.firstOrNull { it.key == chosen } ?: lead
    }
    val secondary = announced?.takeIf { it.key != primary.key } ?: shownGroups.firstOrNull { it.key != primary.key }
    return IslandArrangement(
        primary = primary,
        secondary = secondary,
        stack = byNewest.filter { it.key != leadMessage?.key },
        more = shownGroups.size - if (secondary == null) 1 else 2,
    )
}

/**
 * The activity a sideways swipe leads to, or null when there is only one. Every message has its own
 * place here, so swiping also goes through the stack. The order is by rank and does not follow what
 * is showing, which is why the same number of swipes always leads round to the start.
 */
fun nextIslandActivity(activities: List<IslandActivity>, current: String?, step: Int): String? {
    if (activities.size < 2) return null
    val order = activities.sortedWith(compareBy({ islandRank(it.content).ordinal },
        { if (islandRank(it.content) == IslandRank.Message) -it.since else it.since }, { it.key })).map { it.key }
    val from = order.indexOf(current)
    return if (from < 0) order.first() else order[Math.floorMod(from + step, order.size)]
}

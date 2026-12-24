package com.example.chat.island.engine

enum class IslandPhase {
    /** Nothing on screen and nothing running. */
    Hidden,
    Compact,
    /** Two activities: the first in the pill, the second in a round one beside it. */
    MinimalPair,
    /** Something new, shown wide enough to read, on its way back to a resting phase. */
    Arriving,
    Expanded,
    /** The last picture is still leaving. Anything new turns it round. */
    Dismissing,
}

data class IslandState(
    val phase: IslandPhase = IslandPhase.Hidden,
    val arrangement: IslandArrangement = IslandArrangement.Empty,
)

sealed interface IslandEvent {
    /** The set of activities changed. [arrived] is named once, at the moment it arrives. */
    data class Changed(
        val arrangement: IslandArrangement,
        val announcing: String? = null,
        val arrived: String? = null,
    ) : IslandEvent
    data object Open : IslandEvent
    data object Close : IslandEvent
    /** The leaving picture has gone. Sent by whoever draws the island. */
    data object Settled : IslandEvent
}

/**
 * Every transition starts from the state as it is now, so events may come in the middle of a
 * movement: the island gets a new target and carries on from where it stands.
 */
fun reduceIsland(state: IslandState, event: IslandEvent): IslandState = when (event) {
    is IslandEvent.Changed -> changed(state, event)
    IslandEvent.Open -> when (state.phase) {
        IslandPhase.Hidden, IslandPhase.Dismissing -> state
        else -> state.copy(phase = IslandPhase.Expanded)
    }
    IslandEvent.Close -> when (state.phase) {
        IslandPhase.Expanded, IslandPhase.Arriving -> state.copy(phase = resting(state.arrangement))
        else -> state
    }
    IslandEvent.Settled -> if (state.phase == IslandPhase.Dismissing) IslandState() else state
}

private fun resting(arrangement: IslandArrangement): IslandPhase =
    if (arrangement.secondary == null) IslandPhase.Compact else IslandPhase.MinimalPair

private fun changed(state: IslandState, event: IslandEvent.Changed): IslandState {
    val next = event.arrangement
    val primary = next.primary ?: return when (state.phase) {
        IslandPhase.Hidden, IslandPhase.Dismissing -> state
        // The arrangement is kept so that what leaves is what was there, not an empty shape.
        else -> state.copy(phase = IslandPhase.Dismissing)
    }
    val same = state.phase != IslandPhase.Dismissing && state.arrangement.primary?.key == primary.key
    val arrives = event.arrived == primary.key
    val phase = when {
        // A ringing call opens by itself, because its buttons are the point of it.
        arrives && islandRank(primary.content) == IslandRank.IncomingCall -> IslandPhase.Expanded
        state.phase == IslandPhase.Expanded && same -> IslandPhase.Expanded
        arrives -> IslandPhase.Arriving
        state.phase == IslandPhase.Arriving && same && event.announcing == primary.key -> IslandPhase.Arriving
        else -> resting(next)
    }
    return IslandState(phase, next)
}

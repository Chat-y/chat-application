package com.example.chat.island.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.chat.R
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.engine.IslandActivity
import com.example.chat.island.engine.IslandEvent
import com.example.chat.island.engine.IslandHandlers
import com.example.chat.island.engine.IslandMode
import com.example.chat.island.engine.IslandPhase
import com.example.chat.island.engine.IslandState
import com.example.chat.island.engine.IslandSurface
import com.example.chat.island.engine.arrangeIsland
import com.example.chat.island.engine.reduceIsland
import com.example.chat.island.engine.rememberIslandLook
import com.example.chat.ui.kit.ChatyChoiceTile
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.theme.LocalChatyForm
import kotlinx.coroutines.delay

private enum class Sample(val label: Int) {
    Message(R.string.isl_sample_message), Music(R.string.isl_sample_music),
    Call(R.string.isl_sample_call), Pair(R.string.isl_sample_pair),
}

/** Sample activities through the real rules and the real drawing. Nothing here reaches another app. */
@Stable
private class PreviewIsland(private val messageText: String, private val callName: String, private val songTitle: String) {
    var state by mutableStateOf(IslandState())
        private set
    private var activities = emptyList<IslandActivity>()

    fun show(sample: Sample) {
        val now = SystemClock.elapsedRealtime()
        val song = IslandActivity("song", IslandMode.Media(songTitle, "", true, durationMs = 214_000, positionMs = 61_000,
            updatedAt = now, canPlayPause = true, canPrevious = true, canNext = true), 1)
        // Each round has its own keys, so pressing the same button twice shows the arrival twice.
        val (list, arrived) = when (sample) {
            Sample.Message -> listOf(
                IslandActivity("older$now", IslandMode.Notification("Chaty", "Ravi", messageText), 1),
                IslandActivity("newer$now", IslandMode.Notification("Chaty", com.example.chat.ui.kit.chatyPreviewName(), messageText, canReply = true, canMarkRead = true), 2),
            ) to "newer$now"
            Sample.Music -> listOf(song) to null
            Sample.Call -> listOf(IslandActivity("call$now", IslandMode.Call(callName, true, 0L, canAnswer = true, canDecline = true), 1)) to "call$now"
            Sample.Pair -> listOf(song, IslandActivity("timer", IslandMode.Timer(now + 272_000, 300), 1)) to null
        }
        activities = list
        state = reduceIsland(reduceIsland(state, IslandEvent.Close),
            IslandEvent.Changed(arrangeIsland(list, arrived), arrived, arrived))
    }

    fun send(event: IslandEvent) { state = reduceIsland(state, event) }

    fun open(key: String?) {
        if (key == null) return
        state = reduceIsland(reduceIsland(state, IslandEvent.Changed(arrangeIsland(activities, open = key))), IslandEvent.Open)
    }

    fun close() {
        state = reduceIsland(reduceIsland(state, IslandEvent.Close), IslandEvent.Changed(arrangeIsland(activities)))
    }

    private fun toggle() = if (state.phase == IslandPhase.Expanded) close() else open(state.arrangement.primary?.key)

    val handlers = IslandHandlers(
        tap = { if (state.phase == IslandPhase.Expanded || !IslandSettings.expandOnHold.value) toggle() },
        hold = { if (IslandSettings.expandOnHold.value) toggle() },
        tapSecondary = { open(state.arrangement.secondary?.key) },
        settled = { send(IslandEvent.Settled) },
        markRead = { close() }, startReply = { close() },
    )
}

/** The live preview. Every option on the page shows here at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IslandPreviewCard(modifier: Modifier = Modifier) {
    val text = stringResource(R.string.isl_sample_text)
    val caller = stringResource(R.string.isl_sample_caller)
    val song = stringResource(R.string.isl_sample_song)
    val island = remember(text, caller, song) { PreviewIsland(text, caller, song) }
    var chosen by remember { mutableStateOf(Sample.Message) }
    LaunchedEffect(island) { island.show(chosen) }
    LaunchedEffect(island, island.state) {
        if (island.state.phase == IslandPhase.Arriving) { delay(2600); island.close() }
    }
    val look = rememberIslandLook().copy(haptics = false)
    Column(
        modifier.fillMaxWidth().clip(LocalChatyForm.current.tileShape(first = true, last = true)).background(chatyTileColor())
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(206.dp).clipToBounds()) {
            IslandSurface(island.state, look, island.handlers, availableWidth = maxWidth + 12.dp, draggable = false)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Sample.entries.forEach { sample ->
                ChatyChoiceTile(label = stringResource(sample.label), selected = chosen == sample, role = Role.RadioButton,
                    onClick = { chosen = sample; island.show(sample) }, modifier = Modifier.heightInTouch())
            }
        }
    }
}

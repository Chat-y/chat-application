package com.example.chat.ui.settings

import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.example.chat.ui.kit.ChatyMotionSpec
import com.example.chat.ui.kit.motionDurationMs
import com.example.chat.ui.theme.LocalAppColors

/**
 * The one animated switch for the Chaty UI system.
 *
 * Visuals are the switch Settings already renders (52 x 30dp track, 22dp thumb, a check when on
 * and a bar when off), kept exactly so a migrated row does not change shape. What is new is that
 * the timing is a token instead of a literal 200ms, and that reduce-motion zeroes it.
 *
 * Exactly one control owns the toggle. With [interactive] true this is that control; with it
 * false the switch is pure visuals and the caller owns the gesture, which is what a switch row
 * needs so TalkBack announces one control with a state rather than a row and a switch that
 * duplicate each other.
 */
@Composable
fun ChatyAnimatedSwitch(
    value: Boolean,
    onValueChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactive: Boolean = true,
    activeColor: Color = LocalAppColors.current.primary,
    label: String? = null,
    stateLabel: String? = null,
) {
    // 14 Dec 2026: one drawing implementation. The track, thumb, check icon and off bar were
    // duplicated here and in GbCustomSwitch value for value, so the drawing now lives in the kit
    // primitive and this keeps only what actually differed: the gesture owner and the semantics.
    val owner = if (interactive) {
        Modifier
            .toggleable(value = value, enabled = enabled, role = Role.Switch, onValueChange = onValueChange)
            .semantics {
                label?.let { contentDescription = it }
                stateLabel?.let { stateDescription = it }
            }
    } else {
        Modifier.clearAndSetSemantics { }
    }
    com.example.chat.ui.kit.GbCustomSwitch(
        value = value,
        onChanged = onValueChange,
        activeColor = activeColor,
        interactive = false,
        modifier = modifier.then(owner),
        durationMs = motionDurationMs(ChatyMotionSpec.FAST_MS),
    )
}

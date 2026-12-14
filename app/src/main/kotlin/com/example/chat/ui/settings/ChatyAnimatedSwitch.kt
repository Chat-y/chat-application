package com.example.chat.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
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
    val colors = LocalAppColors.current
    val duration = motionDurationMs(ChatyMotionSpec.FAST_MS)
    val track by animateColorAsState(
        targetValue = if (value) activeColor else colors.foregroundSecondary.copy(alpha = 0.22f),
        animationSpec = tween(duration),
        label = "chatySwitchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (value) 22.dp else 0.dp,
        animationSpec = tween(duration),
        label = "chatySwitchThumb",
    )
    val owner = if (interactive) {
        Modifier
            .toggleable(value = value, enabled = enabled, role = Role.Switch, onValueChange = onValueChange)
            .semantics {
                label?.let { contentDescription = it }
                stateLabel?.let { stateDescription = it }
            }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(owner)
            .size(width = 52.dp, height = 30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(track)
            // Audit A-04 (non-text): the off outline is a control boundary, so it uses the
            // computed 3:1 role instead of a hand-picked 0.7 alpha.
            .border(1.2.dp, if (value) activeColor else colors.inputBorder, RoundedCornerShape(15.dp))
            .then(if (interactive) Modifier else Modifier.clearAndSetSemantics {})
            .padding(3.dp),
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .shadow(4.dp, CircleShape, ambientColor = colors.shadow, spotColor = colors.shadow)
                .background(if (value) colors.onPrimary else colors.foregroundSecondary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (value) {
                ChatyIcon(ChatyIconId.check, semanticLabel = null, color = activeColor, modifier = Modifier.size(14.dp))
            } else {
                Box(Modifier.size(width = 8.dp, height = 2.dp).background(colors.surface, RoundedCornerShape(1.dp)))
            }
        }
    }
}

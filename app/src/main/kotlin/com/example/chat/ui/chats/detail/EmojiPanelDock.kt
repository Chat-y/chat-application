package com.example.chat.ui.chats.detail

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Heights for the docked emoji panel. Pure, so the rules are unit-tested. */
object EmojiPanelLayout {
    const val MIN_KEYBOARD_DP = 180f
    const val MAX_SCREEN_SHARE = 0.62f

    /** The panel is as tall as the phone's keyboard once that is known, so switching between them does not move the
     *  message box; until then a keyboard-like height. */
    fun panelHeightDp(keyboardDp: Float, screenDp: Float): Float =
        if (keyboardDp >= MIN_KEYBOARD_DP && keyboardDp <= screenDp * MAX_SCREEN_SHARE) keyboardDp
        else (screenDp * 0.40f).coerceIn(260f, 340f)

    /** Part of the panel left uncovered while the keyboard slides in or out over it: panel plus keyboard lift stays
     *  the same, so the message box above them stays still. */
    fun visibleHeightDp(panelDp: Float, keyboardLiftDp: Float): Float = (panelDp - keyboardLiftDp).coerceAtLeast(0f)

    /** How far the keyboard currently lifts the chat: the inset minus what the screen already pads below it. */
    fun liftPx(imeBottomPx: Int, offsetPx: Float): Float = (imeBottomPx - offsetPx).coerceAtLeast(0f)
}

/** Learns how far the keyboard lifts the message box (measured, not guessed, and saved), and tracks the live
 *  keyboard inset, so the emoji panel can stand in for the keyboard at exactly its height. */
@Stable
class EmojiPanelDock internal constructor(
    private val prefs: android.content.SharedPreferences?,
    private val density: Float,
) {
    companion object {
        const val KEY_KEYBOARD_DP = "chaty_emoji_panel_keyboard_dp"
        const val KEY_OFFSET_DP = "chaty_emoji_panel_inset_offset_dp"
    }

    var keyboardDp by mutableFloatStateOf(prefs?.getFloat(KEY_KEYBOARD_DP, 0f) ?: 0f)
        private set
    private var offsetPx by mutableFloatStateOf((prefs?.getFloat(KEY_OFFSET_DP, 0f) ?: 0f) * density)
    internal var imeBottomPx by mutableIntStateOf(0)
    internal var imeTargetPx by mutableIntStateOf(0)
    private var restBottomPx = -1f
    private var probeBottomPx = -1f

    /** The keyboard is fully up (not sliding). */
    val keyboardUp: Boolean get() = imeTargetPx > 0 && imeBottomPx == imeTargetPx

    val keyboardLiftDp: Float get() = EmojiPanelLayout.liftPx(imeBottomPx, offsetPx) / density

    fun panelHeightDp(screenDp: Float): Float = EmojiPanelLayout.panelHeightDp(keyboardDp, screenDp)

    fun visibleHeightDp(screenDp: Float): Float = EmojiPanelLayout.visibleHeightDp(panelHeightDp(screenDp), keyboardLiftDp)

    internal fun onInsets(bottom: Int, target: Int) {
        imeBottomPx = bottom
        imeTargetPx = target
        calibrate()
    }

    internal fun onProbe(bottomPx: Float) {
        probeBottomPx = bottomPx
        calibrate()
    }

    private fun calibrate() {
        if (probeBottomPx < 0f) return
        if (imeBottomPx == 0 && imeTargetPx == 0) {
            restBottomPx = probeBottomPx
            return
        }
        if (!keyboardUp || restBottomPx < 0f) return
        val liftPx = restBottomPx - probeBottomPx
        val liftDp = liftPx / density
        if (liftDp < EmojiPanelLayout.MIN_KEYBOARD_DP) return
        val newOffset = (imeBottomPx - liftPx).coerceAtLeast(0f)
        if (kotlin.math.abs(liftDp - keyboardDp) < 0.5f && kotlin.math.abs(newOffset - offsetPx) < 1f) return
        keyboardDp = liftDp
        offsetPx = newOffset
        prefs?.edit()?.putFloat(KEY_KEYBOARD_DP, liftDp)?.putFloat(KEY_OFFSET_DP, newOffset / density)?.apply()
    }

    /** Waits (bounded) until the keyboard is fully up, so the panel gives way only once the keyboard covers it. */
    suspend fun awaitKeyboardUp(timeoutMs: Long = 650) {
        withTimeoutOrNull(timeoutMs) { snapshotFlow { keyboardUp }.first { it } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberEmojiPanelDock(): EmojiPanelDock {
    val context = LocalContext.current
    val density = LocalDensity.current
    val dock = remember(context, density.density) {
        EmojiPanelDock(context.getSharedPreferences(EmojiRecentStore.PREFS_FILE, android.content.Context.MODE_PRIVATE), density.density)
    }
    EmojiPanelDockInsets(dock)
    return dock
}

/** Reads the keyboard inset in its own small scope, so the keyboard sliding redraws only this, not the chat. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmojiPanelDockInsets(dock: EmojiPanelDock) {
    val density = LocalDensity.current
    val bottom = WindowInsets.ime.getBottom(density)
    val target = WindowInsets.imeAnimationTarget.getBottom(density)
    SideEffect { dock.onInsets(bottom, target) }
}

/** Put on a zero-height spacer at the very bottom of the chat column: its position shows how far the keyboard lifts
 *  the message box. */
fun Modifier.emojiPanelDockProbe(dock: EmojiPanelDock): Modifier =
    onGloballyPositioned { dock.onProbe(it.positionInRoot().y) }

/** Screen height in dp, for the panel's fallback height. */
@Composable
fun emojiPanelScreenDp(): Float = LocalConfiguration.current.screenHeightDp.toFloat()

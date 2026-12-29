package com.example.chat

import com.example.chat.ui.chats.detail.EmojiDisplayMode
import com.example.chat.ui.chats.detail.EmojiPlaybackPolicy
import org.junit.Assert.*
import org.junit.Test

class EmojiPlaybackBudgetPolicyTest {
    @Test fun reducedMotionAndStaticAssetsNeverRequestPlayback() {
        for (mode in EmojiDisplayMode.entries) {
            assertFalse(EmojiPlaybackPolicy.wantsAnimation(mode, true, true, true))
            assertFalse(EmojiPlaybackPolicy.wantsAnimation(mode, false, true, false))
            assertFalse(EmojiPlaybackPolicy.wantsAnimation(mode, true, false, false))
        }
    }
    @Test fun reactionsStayStaticEvenWithAvailableArtAndSlot() {
        assertFalse(EmojiPlaybackPolicy.wantsAnimation(EmojiDisplayMode.reaction, true, true, false))
        assertFalse(EmojiPlaybackPolicy.plays(EmojiDisplayMode.reaction, false, true))
        assertFalse(EmojiPlaybackPolicy.plays(EmojiDisplayMode.reaction, true, true))
    }
    @Test fun bothInlineAndPickerRequireTheirOwnSlot() {
        for (mode in listOf(EmojiDisplayMode.inline, EmojiDisplayMode.picker)) {
            val requested = EmojiPlaybackPolicy.wantsAnimation(mode, true, true, false)
            assertTrue(requested)
            assertFalse(EmojiPlaybackPolicy.plays(mode, requested, false))
            assertTrue(EmojiPlaybackPolicy.plays(mode, requested, true))
        }
    }
    @Test fun expressiveMessagesKeepOwnersLoopPreferenceButRespectReducedMotion() {
        for (mode in listOf(EmojiDisplayMode.jumboSingle, EmojiDisplayMode.mediumFew, EmojiDisplayMode.mediumMany)) {
            assertTrue(EmojiPlaybackPolicy.plays(mode, EmojiPlaybackPolicy.wantsAnimation(mode, true, true, false), false))
            assertFalse(EmojiPlaybackPolicy.plays(mode, EmojiPlaybackPolicy.wantsAnimation(mode, true, true, true), false))
        }
    }
}

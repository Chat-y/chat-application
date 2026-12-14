package com.example.chat.ui.kit

import androidx.compose.ui.unit.dp
import com.example.chat.ui.navigation.ReferenceLayoutMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the one dimension source: the values did not move when they were seeded here, the
 * legacy names still read them, and the resolvers behave at each width bucket.
 */
class ChatyDimensTest {

    @Test fun seededHeaderGeometryMatchesTheShippedReference() {
        assertEquals(56, ChatyDimens.actionBarHeightDp)
        assertEquals(160, ChatyDimens.compactHeaderHeightDp)
        assertEquals(104, ChatyDimens.compactIdentityHeightDp)
        assertEquals(250, ChatyDimens.expandedHeaderHeightDp)
        assertEquals(194, ChatyDimens.expandedIdentityHeightDp)
        assertEquals(28, ChatyDimens.identityCenterOffsetDp)
        assertEquals(26, ChatyDimens.compactIdentityTextSizeSp)
        assertEquals(30, ChatyDimens.identityTextSizeSp)
    }

    @Test fun seededRowGeometryMatchesTheShippedReference() {
        assertEquals(44, ChatyDimens.homeChatAvatarSizeDp)
        assertEquals(48, ChatyDimens.homeChatReferenceAvatarSizeDp)
        assertEquals(50, ChatyDimens.homeChatTemplateAvatarSizeDp)
        assertEquals(64, ChatyDimens.homeChatRowMinHeightDp)
        assertEquals(12, ChatyDimens.homeChatAvatarGapDp)
        assertEquals(8, ChatyDimens.homeChatReferenceAvatarGapDp)
        assertEquals(3f, ChatyDimens.homeRowContentWeight, 0f)
        assertEquals(1f, ChatyDimens.homeRowMetadataWeight, 0f)
    }

    /** The legacy object must keep returning exactly what it returned before it delegated. */
    @Test fun legacyMetricsStillReadTheSameValues() {
        assertEquals(160, ReferenceLayoutMetrics.compactHeaderHeightDp)
        assertEquals(
            ReferenceLayoutMetrics.compactHeaderHeightDp,
            ReferenceLayoutMetrics.compactIdentityHeightDp + ReferenceLayoutMetrics.actionBarHeightDp,
        )
        assertEquals(26, ReferenceLayoutMetrics.compactIdentityTextSizeSp)
        assertEquals(250, ReferenceLayoutMetrics.expandedHeaderHeightDp)
        assertEquals(30, ReferenceLayoutMetrics.identityTextSizeSp)
        assertEquals(48, ReferenceLayoutMetrics.homeChatReferenceAvatarSizeDp)
        assertEquals(105, ReferenceLayoutMetrics.homePresenceMaxWidthDp)
        assertEquals(0.18f, ReferenceLayoutMetrics.identityDismissFraction, 0f)
    }

    @Test fun expandedIdentityPlusActionLaneIsTheExpandedHeader() {
        for (fontScale in listOf(0.85f, 1f, 1.3f, 2f)) {
            val resolved = ChatyDimens.resolve(ChatyWidthBucket.Compact, fontScale)
            assertEquals(
                resolved.headerIdentity + ChatyDimens.actionBarHeightDp.dp,
                resolved.headerExpanded,
            )
            assertEquals(ChatyDimens.actionBarHeightDp.dp, resolved.headerCollapsed)
            assertEquals(ChatyDimens.actionBarHeightDp.dp, resolved.actionLane)
        }
    }

    @Test fun identityHeightNeverShrinksBelowItsToken() {
        // Large type grows the block; a small theme scale must not shrink it, because the block
        // holds text and clipping it is the failure this guard exists for.
        assertTrue(ChatyDimens.headerIdentityHeight(ChatyWidthBucket.Compact, 0.5f) >= ChatyDimens.homeCompactIdentityMinHeightDp.dp)
        assertTrue(ChatyDimens.headerIdentityHeight(ChatyWidthBucket.Expanded, 0.5f) >= ChatyDimens.compactIdentityHeightDp.dp)
        assertTrue(ChatyDimens.headerIdentityHeight(ChatyWidthBucket.Expanded, 1.5f) > ChatyDimens.compactIdentityHeightDp.dp)
    }

    @Test fun compactWindowsUseTheCompactAvatarAndWideWindowsTheReferenceAvatar() {
        assertEquals(44.dp, ChatyDimens.rowAvatar(ChatyWidthBucket.Compact, 1f))
        assertEquals(48.dp, ChatyDimens.rowAvatar(ChatyWidthBucket.Medium, 1f))
        assertEquals(48.dp, ChatyDimens.rowAvatar(ChatyWidthBucket.Expanded, 1f))
    }

    @Test fun rowGeometryFollowsTheRowDensityWithinBounds() {
        assertEquals(64.dp, ChatyDimens.rowMinHeight(1f))
        assertEquals(96.dp, ChatyDimens.rowMinHeight(1.5f))
        // Clamped, so a hostile density cannot produce an unusable row.
        assertEquals(102.4f, ChatyDimens.rowMinHeight(4f).value, 0.01f)
    }

    @Test fun gutterWidensWithTheWindow() {
        assertEquals(16.dp, ChatyDimens.gutter(ChatyWidthBucket.Compact))
        assertEquals(24.dp, ChatyDimens.gutter(ChatyWidthBucket.Medium))
        assertEquals(32.dp, ChatyDimens.gutter(ChatyWidthBucket.Expanded))
    }

    @Test fun contentCapIsTheExistingListColumnCap() {
        assertEquals(ChatyAdaptiveLogic.LIST_COLUMN_MAX_DP.dp, ChatyDimens.contentMaxWidth())
    }
}

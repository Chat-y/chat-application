package com.example.chat.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.chat.ui.theme.LocalThemeConfig

/**
 * One dimension source for the Chaty UI system.
 *
 * Layout geometry only: header, conversation row, avatar, dock, profile, message menu and QR
 * extents. Spacing already has a home ([ChatyUiTokens], a Dp scale in
 * ui/core/components/auth) and shapes already have two ([ChatyModalShape], [ChatyActionShape]),
 * so this object duplicates neither and a spacing change still has exactly one place to happen.
 *
 * Every constant keeps the name it already had in [ReferenceLayoutMetrics], which now reads its
 * values from here. That is deliberate: no call site and no grep result changes in this commit,
 * and there is no second vocabulary to learn. The values are the ones the shipped screens
 * already use, so nothing moves on screen.
 *
 * The resolvers at the bottom are the new part. They are not called yet; the screens migrate one
 * at a time, Home first. Width buckets come from [ChatyAdaptiveLogic] (600 / 840), measured once
 * at the root by [ChatyWindowMetricsProvider].
 */
object ChatyDimens {

    // --- Header -------------------------------------------------------------------------
    const val actionBarHeightDp = 56
    const val compactHeaderHeightDp = 160
    const val compactIdentityHeightDp = compactHeaderHeightDp - actionBarHeightDp
    const val compactIdentityTextSizeSp = 26
    const val expandedHeaderHeightDp = 250
    const val expandedIdentityHeightDp = expandedHeaderHeightDp - actionBarHeightDp
    /** GB's toolbar overlays the expanded container, so a split Column offsets the identity by half. */
    const val identityCenterOffsetDp = actionBarHeightDp / 2
    const val identityIconSizeDp = 38
    const val identityTextSizeSp = 30
    /** Opt-in compact Home identity (R1-47): a minimum, so large type is not clipped. */
    const val homeCompactIdentityMinHeightDp = 64
    const val homeCompactIdentityIconSizeDp = 28
    const val homeCompactIdentityTextSizeSp = 20
    const val homeActionTextBudgetSp = 35
    const val homeActionVerticalBudgetDp = 14
    const val homeBannerActionLanes = 2
    const val homeTabIndicatorDp = 3
    const val homeTabsHeightDp = 48

    // --- Conversation row ---------------------------------------------------------------
    const val homeChatAvatarSizeDp = 44
    const val homeChatReferenceAvatarSizeDp = 48
    const val homeChatTemplateAvatarSizeDp = 50
    const val homeChatRowMinHeightDp = 64
    const val homeChatRowVerticalPaddingDp = 6
    const val homeChatTemplateVerticalPaddingDp = 10
    const val homeChatRowHorizontalPaddingDp = 10
    const val homeChatAvatarGapDp = 12
    const val homeChatReferenceAvatarGapDp = 8
    const val homeChatDividerEndPaddingDp = 16
    const val homeRowContentWeight = 3f
    const val homeRowMetadataWeight = 1f
    const val homeRowMetadataIconDp = 14
    const val homePresenceTextSp = 9.5

    /** Row timestamp, measured off the 411 dp reference at 11 sp. */
    const val homeRowTimestampSp = 11
    const val homePresenceMaxWidthDp = 105

    // --- Dock ---------------------------------------------------------------------------
    const val navigationUnderlineHeightDp = 3
    const val navigationUnderlineWidthDp = 24

    // --- Profile and identity -----------------------------------------------------------
    const val profileHeaderHorizontalDp = 16
    const val profileHeaderVerticalDp = 12
    const val profileBannerWideBreakpointDp = 480
    const val profileBannerWideHeightDp = 180
    const val profileBannerAspect = 16f / 9f
    const val profileAvatarOuterDp = 92
    const val profileAvatarRingDp = 4
    const val profileAvatarOverlapDp = 40
    const val profileHeaderFollowingGapDp = 8
    const val profileCropHorizontalDp = 24
    const val profileCropTopDp = 16
    const val profileCropBottomDp = 40
    const val profileCropActionHeightDp = 50
    const val identityGroupAvatarDp = 68
    const val identityExpandedMaxWidthDp = 420
    const val identityExpandedMaxHeightDp = 360
    const val identityToolbarAvatarDp = 32
    const val identityToolbarGapDp = 10
    const val identityScrollLiftDp = 12
    const val identityToolbarLiftDp = 8
    const val identityDismissFraction = 0.18f

    // --- Message menu and reaction rail --------------------------------------------------
    const val messageMenuPreferredHeightDp = 416
    const val messageMenuTitleHorizontalPaddingDp = 16
    const val messageMenuTitleVerticalPaddingDp = 12
    const val messageMenuScrimAlpha = 0.25f
    const val messageMenuOuterMarginDp = 0
    const val messageMenuInnerPaddingDp = 0
    const val messageReactionTargetSizeDp = 48
    const val messageReactionEmojiSizeDp = 32
    const val messageReactionRailHeightDp = 56
    const val messageReactionRailHorizontalPaddingDp = 6
    const val messageReactionRailVerticalPaddingDp = 2
    const val messageReactionRailGapDp = 4
    const val messageReactionRailShadowDp = 6

    // --- Media progress label ------------------------------------------------------------
    const val compactMediaProgressLabelMinHeightDp = 88
    const val compactMediaProgressLabelMinWidthDp = 144
    const val compactMediaProgressLabelMaxFontScale = 1.15f
    const val compactMediaProgressLabelGapDp = 2
    const val compactMediaProgressLabelHorizontalPaddingDp = 4
    const val compactMediaProgressLabelSurfaceAlpha = 0.9f

    // --- Recorder card -------------------------------------------------------------------
    const val recorderCardHorizontalPaddingDp = 16
    const val recorderCardVerticalPaddingDp = 12
    const val recorderContentGapDp = 12
    const val recorderControlGapDp = 8
    const val recorderMicrophoneSizeDp = 56
    const val recorderPauseMinWidthDp = 104
    const val recorderCardMarginDp = 0

    // --- QR ------------------------------------------------------------------------------
    const val qrPagePaddingDp = 24
    const val qrCodeSideDp = 230
    const val qrFramePaddingDp = 24
    const val qrBadgeSideDp = 44
    const val qrBrandGlyphDp = 26

    // --- Resolved values -----------------------------------------------------------------

    /**
     * Geometry for one window, resolved once per composition. Read with [rememberChatyDimens] so
     * rotation, split screen, folding and a font-scale change all re-resolve from one measurement.
     */
    data class Resolved(
        val bucket: ChatyWidthBucket,
        val fontScale: Float,
        val headerExpanded: Dp,
        val headerIdentity: Dp,
        val headerCollapsed: Dp,
        val actionLane: Dp,
        val rowMinHeight: Dp,
        val rowAvatar: Dp,
        val rowAvatarGap: Dp,
        val gutter: Dp,
        val contentMaxWidth: Dp,
        /** Gap between the row avatar and its text when the reference row is active (8 dp). */
        val rowAvatarGapReference: Dp,
        /** The row density this geometry was resolved for, already clamped to 0.8-1.6. */
        val rowDensity: Float,
    ) {

        /**
         * Row geometry for a template's own base value.
         *
         * The conversation row carries three seeded avatar sizes (44, 48, 50) and a per-template row
         * height, so the resolver cannot choose one for it. It supplies the rule instead: the same
         * 0.8-1.6 density clamp the seeded values use, applied to whatever base the template holds.
         * At a density of 1 the base comes back unchanged, which is why the row looks identical on
         * the reference phone and why this could be wired without a device pass.
         */
        fun rowAvatarFor(baseDp: Double): Dp = scaled(baseDp)

        fun rowHeightFor(baseDp: Double): Dp = scaled(baseDp)

        private fun scaled(baseDp: Double): Dp =
            (baseDp * rowDensity.coerceIn(0.8f, 1.6f)).toFloat().dp
    }

    /**
     * Identity block height. Compact windows use the compact identity, wider windows the reference
     * one, and the theme font scale grows it. It never shrinks below the token, because the block
     * holds text and clipping it is the failure this is meant to prevent.
     */
    fun headerIdentityHeight(bucket: ChatyWidthBucket, fontScale: Float): Dp {
        val base = if (bucket == ChatyWidthBucket.Compact) homeCompactIdentityMinHeightDp else compactIdentityHeightDp
        val scaled = (base.toFloat() * fontScale.coerceIn(0.85f, 1.6f)).toInt()
        return scaled.coerceAtLeast(base).dp
    }

    fun rowMinHeight(rowDensity: Float): Dp =
        (homeChatRowMinHeightDp.toFloat() * rowDensity.coerceIn(0.8f, 1.6f)).dp

    /** Avatar edge: the compact row avatar on phones, the reference avatar on wider windows. */
    fun rowAvatar(bucket: ChatyWidthBucket, rowDensity: Float): Dp {
        val base = if (bucket == ChatyWidthBucket.Compact) homeChatAvatarSizeDp else homeChatReferenceAvatarSizeDp
        return (base.toFloat() * rowDensity.coerceIn(0.8f, 1.6f)).dp
    }

    /** Page gutter: wider windows get more breathing room, phones keep the reference value. */
    fun gutter(bucket: ChatyWidthBucket): Dp = when (bucket) {
        ChatyWidthBucket.Compact -> 16.dp
        ChatyWidthBucket.Medium -> 24.dp
        ChatyWidthBucket.Expanded -> 32.dp
    }

    /**
     * Widest a single column of content may be drawn; centre it beyond this. This is the existing
     * list-column cap, so a phone column is unchanged and a tablet column stops growing.
     */
    fun contentMaxWidth(): Dp = ChatyAdaptiveLogic.LIST_COLUMN_MAX_DP.dp

    fun resolve(bucket: ChatyWidthBucket, fontScale: Float, rowDensity: Float = 1f): Resolved = Resolved(
        bucket = bucket,
        fontScale = fontScale,
        headerExpanded = headerIdentityHeight(bucket, fontScale) + actionBarHeightDp.dp,
        headerIdentity = headerIdentityHeight(bucket, fontScale),
        headerCollapsed = actionBarHeightDp.dp,
        actionLane = actionBarHeightDp.dp,
        rowMinHeight = rowMinHeight(rowDensity),
        rowAvatar = rowAvatar(bucket, rowDensity),
        rowAvatarGap = homeChatAvatarGapDp.dp,
        gutter = gutter(bucket),
        contentMaxWidth = contentMaxWidth(),
        rowAvatarGapReference = homeChatReferenceAvatarGapDp.dp,
        rowDensity = rowDensity.coerceIn(0.8f, 1.6f),
    )
}

/** The window's resolved geometry, re-resolved when the window, font scale or theme changes. */
@Composable
fun rememberChatyDimens(rowDensity: Float = 1f): ChatyDimens.Resolved {
    val window = LocalChatyWindowMetrics.current
    val systemFontScale = LocalDensity.current.fontScale
    val themeFontScale = LocalThemeConfig.current.fontScale.toFloat()
    return ChatyDimens.resolve(window.bucket, systemFontScale * themeFontScale, rowDensity)
}

package com.example.chat.ui.navigation

import com.example.chat.ui.kit.ChatyDimens

/** Shared geometry from the supplied Default references and inspected GB home resource.
 * Geometry does not own data, destination inventory, colors, or the persisted style ID.
 */
object ReferenceLayoutMetrics {
    const val compactMediaProgressLabelMinHeightDp = ChatyDimens.compactMediaProgressLabelMinHeightDp
    const val compactMediaProgressLabelMinWidthDp = ChatyDimens.compactMediaProgressLabelMinWidthDp
    const val compactMediaProgressLabelMaxFontScale = ChatyDimens.compactMediaProgressLabelMaxFontScale
    const val compactMediaProgressLabelGapDp = ChatyDimens.compactMediaProgressLabelGapDp
    const val compactMediaProgressLabelHorizontalPaddingDp = ChatyDimens.compactMediaProgressLabelHorizontalPaddingDp
    const val compactMediaProgressLabelSurfaceAlpha = ChatyDimens.compactMediaProgressLabelSurfaceAlpha
    const val messageMenuPreferredHeightDp = ChatyDimens.messageMenuPreferredHeightDp
    const val messageReactionRailHorizontalPaddingDp = ChatyDimens.messageReactionRailHorizontalPaddingDp
    const val messageReactionRailVerticalPaddingDp = ChatyDimens.messageReactionRailVerticalPaddingDp
    const val messageReactionRailGapDp = ChatyDimens.messageReactionRailGapDp
    const val messageReactionRailShadowDp = ChatyDimens.messageReactionRailShadowDp
    const val messageMenuTitleHorizontalPaddingDp = ChatyDimens.messageMenuTitleHorizontalPaddingDp
    const val messageMenuTitleVerticalPaddingDp = ChatyDimens.messageMenuTitleVerticalPaddingDp
    const val messageMenuScrimAlpha = ChatyDimens.messageMenuScrimAlpha
    const val messageMenuOuterMarginDp = ChatyDimens.messageMenuOuterMarginDp
    const val messageMenuInnerPaddingDp = ChatyDimens.messageMenuInnerPaddingDp
    const val messageReactionTargetSizeDp = ChatyDimens.messageReactionTargetSizeDp
    const val messageReactionEmojiSizeDp = ChatyDimens.messageReactionEmojiSizeDp
    const val messageReactionRailHeightDp = ChatyDimens.messageReactionRailHeightDp
    const val actionBarHeightDp = ChatyDimens.actionBarHeightDp
    const val compactHeaderHeightDp = ChatyDimens.compactHeaderHeightDp
    const val compactIdentityHeightDp = ChatyDimens.compactIdentityHeightDp
    const val compactIdentityTextSizeSp = ChatyDimens.compactIdentityTextSizeSp
    const val expandedHeaderHeightDp = ChatyDimens.expandedHeaderHeightDp
    const val expandedIdentityHeightDp = ChatyDimens.expandedIdentityHeightDp
    // GB's toolbar overlays the expanded container, not a second block below it.
    // In a split Column, offset the identity by half the overlaid toolbar height.
    const val identityCenterOffsetDp = ChatyDimens.identityCenterOffsetDp
    const val identityIconSizeDp = ChatyDimens.identityIconSizeDp
    const val identityTextSizeSp = ChatyDimens.identityTextSizeSp

    // R1-47: opt-in compact Home identity geometry; existing shared metrics stay
    // unchanged for other screens. Use the height as a minimum and allow text
    // to grow at large font scales rather than clipping personalization.
    const val homeCompactIdentityMinHeightDp = ChatyDimens.homeCompactIdentityMinHeightDp
    const val homeCompactIdentityIconSizeDp = ChatyDimens.homeCompactIdentityIconSizeDp
    const val homeCompactIdentityTextSizeSp = ChatyDimens.homeCompactIdentityTextSizeSp

    // Compact chat-list geometry. Minimum only: text and metadata may grow the row.
    // Existing non-default template geometry, named without changing its values.
    const val homeChatReferenceAvatarSizeDp = ChatyDimens.homeChatReferenceAvatarSizeDp
    const val homeChatTemplateAvatarSizeDp = ChatyDimens.homeChatTemplateAvatarSizeDp
    const val homeChatTemplateVerticalPaddingDp = ChatyDimens.homeChatTemplateVerticalPaddingDp
    const val homeChatDividerEndPaddingDp = ChatyDimens.homeChatDividerEndPaddingDp
    const val recorderCardHorizontalPaddingDp = ChatyDimens.recorderCardHorizontalPaddingDp
    const val recorderCardVerticalPaddingDp = ChatyDimens.recorderCardVerticalPaddingDp
    const val recorderContentGapDp = ChatyDimens.recorderContentGapDp
    const val recorderControlGapDp = ChatyDimens.recorderControlGapDp
    const val recorderMicrophoneSizeDp = ChatyDimens.recorderMicrophoneSizeDp
    const val recorderPauseMinWidthDp = ChatyDimens.recorderPauseMinWidthDp
    const val recorderCardMarginDp = ChatyDimens.recorderCardMarginDp
    const val homeChatAvatarSizeDp = ChatyDimens.homeChatAvatarSizeDp
    const val homeChatRowMinHeightDp = ChatyDimens.homeChatRowMinHeightDp
    const val homeChatRowVerticalPaddingDp = ChatyDimens.homeChatRowVerticalPaddingDp
    const val homeChatRowHorizontalPaddingDp = ChatyDimens.homeChatRowHorizontalPaddingDp
    const val homeChatReferenceAvatarGapDp = ChatyDimens.homeChatReferenceAvatarGapDp
    const val homeChatAvatarGapDp = ChatyDimens.homeChatAvatarGapDp

    // Header v5g geometry merged with shared-UI v2; existing row metrics retained.
    const val homeActionTextBudgetSp = ChatyDimens.homeActionTextBudgetSp
    const val homeActionVerticalBudgetDp = ChatyDimens.homeActionVerticalBudgetDp
    const val homeBannerActionLanes = ChatyDimens.homeBannerActionLanes
    const val homeTabIndicatorDp = ChatyDimens.homeTabIndicatorDp
    const val homeTabsHeightDp = ChatyDimens.homeTabsHeightDp
    const val homeRowMetadataWeight = ChatyDimens.homeRowMetadataWeight
    const val homeRowContentWeight = ChatyDimens.homeRowContentWeight
    const val homePresenceTextSp = ChatyDimens.homePresenceTextSp
    const val homePresenceMaxWidthDp = ChatyDimens.homePresenceMaxWidthDp
    const val homeRowMetadataIconDp = ChatyDimens.homeRowMetadataIconDp

    // Opt-in shared profile/identity presentation. Existing Home metrics are unchanged.
    const val profileHeaderHorizontalDp = ChatyDimens.profileHeaderHorizontalDp
    const val profileHeaderVerticalDp = ChatyDimens.profileHeaderVerticalDp
    const val profileBannerWideBreakpointDp = ChatyDimens.profileBannerWideBreakpointDp
    const val profileBannerWideHeightDp = ChatyDimens.profileBannerWideHeightDp
    const val profileBannerAspect = ChatyDimens.profileBannerAspect
    const val profileAvatarOuterDp = ChatyDimens.profileAvatarOuterDp
    const val profileAvatarRingDp = ChatyDimens.profileAvatarRingDp
    const val profileAvatarOverlapDp = ChatyDimens.profileAvatarOverlapDp
    const val profileHeaderFollowingGapDp = ChatyDimens.profileHeaderFollowingGapDp
    const val profileCropHorizontalDp = ChatyDimens.profileCropHorizontalDp
    const val profileCropTopDp = ChatyDimens.profileCropTopDp
    // Previous: const val profileCropBottomDp = 28
    // Shared by avatar and banner crop footer, in addition to consumed safe/mandatory insets.
    const val profileCropBottomDp = ChatyDimens.profileCropBottomDp
    const val profileCropActionHeightDp = ChatyDimens.profileCropActionHeightDp
    const val identityGroupAvatarDp = ChatyDimens.identityGroupAvatarDp
    const val identityExpandedMaxWidthDp = ChatyDimens.identityExpandedMaxWidthDp
    const val identityExpandedMaxHeightDp = ChatyDimens.identityExpandedMaxHeightDp
    const val identityToolbarAvatarDp = ChatyDimens.identityToolbarAvatarDp
    const val identityToolbarGapDp = ChatyDimens.identityToolbarGapDp
    const val identityScrollLiftDp = ChatyDimens.identityScrollLiftDp
    const val identityToolbarLiftDp = ChatyDimens.identityToolbarLiftDp
    const val identityDismissFraction = ChatyDimens.identityDismissFraction
    const val navigationUnderlineHeightDp = ChatyDimens.navigationUnderlineHeightDp
    const val navigationUnderlineWidthDp = ChatyDimens.navigationUnderlineWidthDp
    const val qrPagePaddingDp = ChatyDimens.qrPagePaddingDp
    const val qrCodeSideDp = ChatyDimens.qrCodeSideDp
    const val qrFramePaddingDp = ChatyDimens.qrFramePaddingDp
    const val qrBadgeSideDp = ChatyDimens.qrBadgeSideDp
    const val qrBrandGlyphDp = ChatyDimens.qrBrandGlyphDp
}

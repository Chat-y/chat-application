package com.example.chat.ui.calls.bundles

import androidx.compose.ui.graphics.Color

/**
 * The ten call designs a person can choose. IDs are saved, so they never change; constant names
 * date from the first version of each design and may differ from the name shown. The default is
 * [CallBundleId.LIQUID_GLASS], shown as Chaty default. An unknown ID falls back to it.
 */
enum class CallBundleId(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val badge: String? = null,
    /** False for designs that keep their own light or dark whatever the theme. */
    val followsTheme: Boolean = true,
) {
    CHATY_DEFAULT(
        id = "chaty_default",
        displayName = "Immersive",
        subtitle = "The caller fills the screen. Press and hold a ring to answer.",
        followsTheme = false,
    ),
    APPLE_IOS(
        id = "apple_ios",
        displayName = "iOS",
        subtitle = "Name first, a large portrait. Drag the drop to answer.",
    ),
    SAMSUNG_ONE_UI(
        id = "samsung_one_ui",
        displayName = "One UI",
        subtitle = "Swipe out of a circle to answer. Controls sit in one bottom card.",
    ),
    GOOGLE_PHONE_LATEST(
        id = "google_phone_latest",
        displayName = "Material Expressive",
        subtitle = "Swipe one pill left or right. Pill buttons square off when on.",
    ),
    GOOGLE_PHONE_CLASSIC(
        id = "google_phone_classic",
        displayName = "Classic Android",
        subtitle = "One full colour. Swipe up to answer, down to decline.",
    ),
    VIVO_IQOO(
        id = "vivo_iqoo",
        displayName = "Gradient",
        subtitle = "Their colour fades into yours. Flick a tile up to answer or decline.",
        followsTheme = false,
    ),
    AZURE_RING_VERTICAL(
        id = "azure_ring_vertical",
        displayName = "Portrait focus",
        subtitle = "Pull the portrait down to answer. Controls curve around End.",
        followsTheme = false,
    ),
    MONO_CHEVRON_DARK(
        id = "mono_chevron_dark",
        displayName = "Minimal",
        subtitle = "Black, mostly words. Swipe along the arrows.",
        followsTheme = false,
    ),
    NEXTCLOUD_TALK(
        id = "nextcloud_talk",
        displayName = "Compact",
        subtitle = "Everything in one strip. Swipe the card right to answer.",
    ),
    LIQUID_GLASS(
        id = "liquid_glass",
        displayName = "Chaty default",
        subtitle = "Liquid glass over the caller's picture. Slide to answer, swipe left to decline.",
        badge = "Default",
        followsTheme = false,
    );

    companion object {
        /** Order in the picker. */
        val all: List<CallBundleId> = listOf(
            LIQUID_GLASS, APPLE_IOS, GOOGLE_PHONE_CLASSIC, MONO_CHEVRON_DARK, GOOGLE_PHONE_LATEST,
            SAMSUNG_ONE_UI, CHATY_DEFAULT, NEXTCLOUD_TALK, VIVO_IQOO, AZURE_RING_VERTICAL,
        )

        fun fromId(rawId: String?): CallBundleId =
            entries.firstOrNull { it.id == rawId } ?: LIQUID_GLASS
    }
}

/** Visual design tokens specific to each Call Experience Bundle. */
data class CallBundleThemeTokens(
    val bundleId: CallBundleId,
    val primaryAccent: Color,
    val acceptColor: Color,
    val declineColor: Color,
    val surfaceBackground: Color,
    val cardBackground: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val controlBarBackground: Color,
    val pillCornerRadiusDp: Int,
    val cardCornerRadiusDp: Int,
    val iconButtonSizeDp: Int,
    val isGlassmorphic: Boolean = false,
)

/** Theme registry returning specific tokens for each bundle. */
object CallBundleRegistry {
    val ChatyDefaultTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.CHATY_DEFAULT,
        primaryAccent = Color(0xFF8B5CF6), // Royal violet
        acceptColor = Color(0xFF10B981),   // Emerald green
        declineColor = Color(0xFFEF4444),  // Bright crimson
        surfaceBackground = Color(0xFF0F172A), // Dark slate navy
        cardBackground = Color(0xFF1E293B),
        primaryText = Color(0xFFF8FAFC),
        secondaryText = Color(0xFF94A3B8),
        controlBarBackground = Color(0xD91E293B),
        pillCornerRadiusDp = 24,
        cardCornerRadiusDp = 20,
        iconButtonSizeDp = 56,
        isGlassmorphic = true,
    )

    val AppleIosTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.APPLE_IOS,
        primaryAccent = Color(0xFF0A84FF), // iOS system blue
        acceptColor = Color(0xFF34C759),   // iOS system green
        declineColor = Color(0xFFFF3B30),  // iOS system red
        surfaceBackground = Color(0xFF1C1C1E), // Deep dark iOS gray
        cardBackground = Color(0xFF2C2C2E),
        primaryText = Color(0xFFFFFFFF),
        secondaryText = Color(0xFF8E8E93),
        controlBarBackground = Color(0xE62C2C2E),
        pillCornerRadiusDp = 30,
        cardCornerRadiusDp = 24,
        iconButtonSizeDp = 64,
        isGlassmorphic = true,
    )

    val SamsungOneUiTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.SAMSUNG_ONE_UI,
        primaryAccent = Color(0xFF2E86DE), // One UI cobalt blue
        acceptColor = Color(0xFF00C853),   // Pure green
        declineColor = Color(0xFFD50000),  // Vivid red
        surfaceBackground = Color(0xFF121417), // Deep charcoal
        cardBackground = Color(0xFF20242A),
        primaryText = Color(0xFFFFFFFF),
        secondaryText = Color(0xFFA0A6B2),
        controlBarBackground = Color(0xF020242A),
        pillCornerRadiusDp = 20,
        cardCornerRadiusDp = 28,
        iconButtonSizeDp = 58,
        isGlassmorphic = false,
    )

    val GoogleLatestTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.GOOGLE_PHONE_LATEST,
        primaryAccent = Color(0xFF6750A4), // Material 3 deep violet
        acceptColor = Color(0xFF388E3C),   // Material green
        declineColor = Color(0xFFD32F2F),  // Material red
        surfaceBackground = Color(0xFF141218), // M3 dark surface
        cardBackground = Color(0xFF2B2930),
        primaryText = Color(0xFFE6E0E9),
        secondaryText = Color(0xFFCAC4D0),
        controlBarBackground = Color(0xFF211F26),
        pillCornerRadiusDp = 28,
        cardCornerRadiusDp = 28,
        iconButtonSizeDp = 60,
        isGlassmorphic = false,
    )

    val GoogleClassicTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.GOOGLE_PHONE_CLASSIC,
        primaryAccent = Color(0xFF009688), // Classic dialer Teal 500
        acceptColor = Color(0xFF4CAF50),   // Classic green
        declineColor = Color(0xFFF44336),  // Classic red
        surfaceBackground = Color(0xFF004D40), // Classic Teal 900
        cardBackground = Color(0xFF00695C),
        primaryText = Color(0xFFFFFFFF),
        secondaryText = Color(0xFFB2DFDB),
        controlBarBackground = Color(0xD9004D40),
        pillCornerRadiusDp = 16,
        cardCornerRadiusDp = 12,
        iconButtonSizeDp = 56,
        isGlassmorphic = false,
    )

    val VivoIqooTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.VIVO_IQOO,
        primaryAccent = Color(0xFF00C4B4), // OriginOS neon cyan
        acceptColor = Color(0xFF00E676),   // Neon green
        declineColor = Color(0xFFFF1744),  // Neon coral red
        surfaceBackground = Color(0xFF0D1B2A), // Deep oceanic midnight
        cardBackground = Color(0xFF1B263B),
        primaryText = Color(0xFFFFFFFF),
        secondaryText = Color(0xFF778DA9),
        controlBarBackground = Color(0xCC1B263B),
        pillCornerRadiusDp = 24,
        cardCornerRadiusDp = 22,
        iconButtonSizeDp = 58,
        isGlassmorphic = true,
    )

    val AzureRingVerticalTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.AZURE_RING_VERTICAL,
        primaryAccent = Color(0xFF3D8BFD), // Azure pulse blue
        acceptColor = Color(0xFF22C55E),   // Answer green
        declineColor = Color(0xFFEF4444),  // Decline red
        surfaceBackground = Color(0xFF0B1E3A), // Deep azure navy
        cardBackground = Color(0xFF16305C),
        primaryText = Color(0xFFF8FAFC),
        secondaryText = Color(0xFF9FB4D8),
        controlBarBackground = Color(0xD916305C),
        pillCornerRadiusDp = 24,
        cardCornerRadiusDp = 22,
        iconButtonSizeDp = 58,
        isGlassmorphic = false,
    )

    val MonoChevronDarkTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.MONO_CHEVRON_DARK,
        primaryAccent = Color(0xFFEDEDED), // Near-white mono accent
        acceptColor = Color(0xFF2FD35F),   // Chevron green
        declineColor = Color(0xFFF04438),  // Chevron red
        surfaceBackground = Color(0xFF0A0A0C), // Near black
        cardBackground = Color(0xFF17181C),
        primaryText = Color(0xFFFFFFFF),
        secondaryText = Color(0xFF9CA0AA),
        controlBarBackground = Color(0xF017181C),
        pillCornerRadiusDp = 26,
        cardCornerRadiusDp = 24,
        iconButtonSizeDp = 60,
        isGlassmorphic = false,
    )

    val NextcloudTalkTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.NEXTCLOUD_TALK,
        primaryAccent = Color(0xFF0082C9), // Nextcloud brand teal-blue
        acceptColor = Color(0xFF46BA61),   // Nextcloud accept green
        declineColor = Color(0xFFE9322D),  // Nextcloud decline red
        surfaceBackground = Color(0xFF1B2A34), // Dark slate body
        cardBackground = Color(0xFF243643),
        primaryText = Color(0xFFFFFFFF),
        secondaryText = Color(0xFFA9BAC6),
        controlBarBackground = Color(0xFF0082C9),
        pillCornerRadiusDp = 18,
        cardCornerRadiusDp = 16,
        iconButtonSizeDp = 56,
        isGlassmorphic = false,
    )

    val LiquidGlassTokens = CallBundleThemeTokens(
        bundleId = CallBundleId.LIQUID_GLASS,
        primaryAccent = Color(0xFFDCE6F2),
        acceptColor = Color(0xFF34C759),
        declineColor = Color(0xFFFF3B30),
        surfaceBackground = Color(0xFF0B0F14),
        cardBackground = Color(0xFF18202A),
        primaryText = Color(0xFFFFFFFF),
        secondaryText = Color(0xFFC3CCD6),
        controlBarBackground = Color(0x5918202A),
        pillCornerRadiusDp = 36,
        cardCornerRadiusDp = 32,
        iconButtonSizeDp = 64,
        isGlassmorphic = true,
    )

    fun getTokens(bundleId: CallBundleId): CallBundleThemeTokens = when (bundleId) {
        CallBundleId.CHATY_DEFAULT -> ChatyDefaultTokens
        CallBundleId.APPLE_IOS -> AppleIosTokens
        CallBundleId.SAMSUNG_ONE_UI -> SamsungOneUiTokens
        CallBundleId.GOOGLE_PHONE_LATEST -> GoogleLatestTokens
        CallBundleId.GOOGLE_PHONE_CLASSIC -> GoogleClassicTokens
        CallBundleId.VIVO_IQOO -> VivoIqooTokens
        CallBundleId.AZURE_RING_VERTICAL -> AzureRingVerticalTokens
        CallBundleId.MONO_CHEVRON_DARK -> MonoChevronDarkTokens
        CallBundleId.NEXTCLOUD_TALK -> NextcloudTalkTokens
        CallBundleId.LIQUID_GLASS -> LiquidGlassTokens
    }
}



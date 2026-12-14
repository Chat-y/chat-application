package com.example.chat.core.theme

/** Exact port of lib/ui/core/theme/theme_presets.dart: the 23 built-in
 *  presets, registry order, getById fallback, and the system-default rule. */
object ThemePresets {
    val monochromeDark = ThemeConfig(
        id = "monochrome_dark",
        name = "Monochrome Dark",
        isDark = true,
        accentColor = 0xFFFFFFFFL,
        backgroundColor = 0xFF000000L,
        surfaceColor = 0xFF121212L,
        cardColor = 0xFF1C1C1EL,
        primaryTextColor = 0xFFFFFFFFL,
        secondaryTextColor = 0xFFA1A1AAL,
        outgoingBubbleColor = 0xFF27272AL,
        incomingBubbleColor = 0xFF18181BL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFF4F4F5L,
        linkColor = 0xFFE4E4E7L,
        dangerColor = 0xFFEF4444L,
        successColor = 0xFF10B981L,
        cornerRadius = 16.0,
        density = 1.0,
        fontScale = 1.0,
        wallpaperId = "none",
    )

    val monochromeLight = ThemeConfig(
        id = "monochrome_light",
        name = "Monochrome Light",
        isDark = false,
        accentColor = 0xFF000000L,
        backgroundColor = 0xFFFFFFFFL,
        surfaceColor = 0xFFF4F4F5L,
        cardColor = 0xFFFFFFFFL,
        primaryTextColor = 0xFF09090BL,
        secondaryTextColor = 0xFF6B6B74L,
        outgoingBubbleColor = 0xFF09090BL,
        incomingBubbleColor = 0xFFF4F4F5L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFF09090BL,
        linkColor = 0xFF18181BL,
        dangerColor = 0xFFDC2626L,
        successColor = 0xFF059669L,
        cornerRadius = 16.0,
        density = 1.0,
        fontScale = 1.0,
        wallpaperId = "none",
    )

    val midnight = ThemeConfig(
        id = "midnight",
        name = "Midnight",
        isDark = true,
        accentColor = 0xFF818CF8L,
        backgroundColor = 0xFF0B0F19L,
        surfaceColor = 0xFF111827L,
        cardColor = 0xFF1E293BL,
        primaryTextColor = 0xFFF9FAFBL,
        secondaryTextColor = 0xFF94A3B8L,
        outgoingBubbleColor = 0xFF4F46E5L,
        incomingBubbleColor = 0xFF1E293BL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFF1F5F9L,
        linkColor = 0xFF38BDF8L,
        dangerColor = 0xFFEF4444L,
        successColor = 0xFF10B981L,
        cornerRadius = 16.0,
        density = 1.0,
        fontScale = 1.0,
        wallpaperId = "subtle_dots",
    )

    val paper = ThemeConfig(
        id = "paper",
        name = "Paper",
        isDark = false,
        accentColor = 0xFF0F172AL,
        backgroundColor = 0xFFF8FAFCL,
        surfaceColor = 0xFFFFFFFFL,
        cardColor = 0xFFFFFFFFL,
        primaryTextColor = 0xFF0F172AL,
        secondaryTextColor = 0xFF64748BL,
        outgoingBubbleColor = 0xFF0F172AL,
        incomingBubbleColor = 0xFFE2E8F0L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFF0F172AL,
        linkColor = 0xFF2563EBL,
        dangerColor = 0xFFDC2626L,
        successColor = 0xFF059669L,
        cornerRadius = 14.0,
        density = 1.0,
        fontScale = 1.0,
        wallpaperId = "none",
    )

    val ocean = ThemeConfig(
        id = "ocean",
        name = "Ocean",
        isDark = true,
        accentColor = 0xFF06B6D4L,
        backgroundColor = 0xFF071A2EL,
        surfaceColor = 0xFF0B2942L,
        cardColor = 0xFF113857L,
        primaryTextColor = 0xFFECFEFFL,
        secondaryTextColor = 0xFF7DD3FCL,
        outgoingBubbleColor = 0xFF0369A1L,
        incomingBubbleColor = 0xFF0F3656L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFE0F2FEL,
        linkColor = 0xFF38BDF8L,
        dangerColor = 0xFFF87171L,
        successColor = 0xFF34D399L,
        cornerRadius = 18.0,
        density = 1.0,
        fontScale = 1.0,
        wallpaperId = "constellation",
    )

    val sunset = ThemeConfig(
        id = "sunset",
        name = "Sunset",
        isDark = true,
        accentColor = 0xFFFB7185L,
        backgroundColor = 0xFF1C1326L,
        surfaceColor = 0xFF2B1C3AL,
        cardColor = 0xFF3B274FL,
        primaryTextColor = 0xFFFFF1F2L,
        secondaryTextColor = 0xFFFDA4AFL,
        outgoingBubbleColor = 0xFFE11D48L,
        incomingBubbleColor = 0xFF38234CL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFFFE4E6L,
        linkColor = 0xFFFB923CL,
        dangerColor = 0xFFEF4444L,
        successColor = 0xFF10B981L,
        cornerRadius = 20.0,
        density = 1.0,
        fontScale = 1.0,
        wallpaperId = "gradient_mesh",
    )

    val forest = ThemeConfig(
        id = "forest",
        name = "Forest",
        isDark = true,
        accentColor = 0xFF10B981L,
        backgroundColor = 0xFF091E15L,
        surfaceColor = 0xFF0E2E20L,
        cardColor = 0xFF15402DL,
        primaryTextColor = 0xFFECFDF5L,
        secondaryTextColor = 0xFF6EE7B7L,
        outgoingBubbleColor = 0xFF047857L,
        incomingBubbleColor = 0xFF163E2CL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFD1FAE5L,
        linkColor = 0xFF34D399L,
        dangerColor = 0xFFF87171L,
        successColor = 0xFF10B981L,
        cornerRadius = 16.0,
        density = 1.0,
        fontScale = 1.0,
        wallpaperId = "geometric",
    )

    val highContrast = ThemeConfig(
        id = "high_contrast",
        name = "High Contrast",
        isDark = true,
        accentColor = 0xFFFFFF00L,
        backgroundColor = 0xFF000000L,
        surfaceColor = 0xFF121212L,
        cardColor = 0xFF1E1E1EL,
        primaryTextColor = 0xFFFFFFFFL,
        secondaryTextColor = 0xFFCCCCCCL,
        outgoingBubbleColor = 0xFFFFFF00L,
        incomingBubbleColor = 0xFF262626L,
        outgoingTextColor = 0xFF000000L,
        incomingTextColor = 0xFFFFFFFFL,
        linkColor = 0xFF00E5FFL,
        dangerColor = 0xFFFF5252L,
        successColor = 0xFF00E676L,
        cornerRadius = 8.0,
        density = 1.1,
        fontScale = 1.1,
        highContrast = true,
        wallpaperId = "none",
    )

    val graphite = ThemeConfig(
        id = "graphite",
        name = "Graphite",
        isDark = true,
        accentColor = 0xFF94A3B8L,
        backgroundColor = 0xFF121212L,
        surfaceColor = 0xFF1E1E1EL,
        cardColor = 0xFF2B2B2BL,
        primaryTextColor = 0xFFF8FAFCL,
        secondaryTextColor = 0xFF94A3B8L,
        outgoingBubbleColor = 0xFF334155L,
        incomingBubbleColor = 0xFF1E293BL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFF1F5F9L,
        linkColor = 0xFF60A5FAL,
        dangerColor = 0xFFF87171L,
        successColor = 0xFF4ADE80L,
        cornerRadius = 12.0,
    )

    val lavender = ThemeConfig(
        id = "lavender",
        name = "Lavender",
        isDark = false,
        accentColor = 0xFF7C3AEDL,
        backgroundColor = 0xFFF5F3FFL,
        surfaceColor = 0xFFFFFFFFL,
        cardColor = 0xFFEDE9FEL,
        primaryTextColor = 0xFF4C1D95L,
        secondaryTextColor = 0xFF6D28D9L,
        outgoingBubbleColor = 0xFF7C3AEDL,
        incomingBubbleColor = 0xFFDDD6FEL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFF4C1D95L,
        linkColor = 0xFF6D28D9L,
        dangerColor = 0xFFEF4444L,
        successColor = 0xFF10B981L,
        cornerRadius = 18.0,
    )

    val rose = ThemeConfig(
        id = "rose",
        name = "Rose",
        isDark = false,
        accentColor = 0xFFE11D48L,
        backgroundColor = 0xFFFFF1F2L,
        surfaceColor = 0xFFFFFFFFL,
        cardColor = 0xFFFFE4E6L,
        primaryTextColor = 0xFF881337L,
        secondaryTextColor = 0xFF9F1239L,
        outgoingBubbleColor = 0xFFE11D48L,
        incomingBubbleColor = 0xFFFECDD3L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFF881337L,
        linkColor = 0xFFE11D48L,
        dangerColor = 0xFFE11D48L,
        successColor = 0xFF10B981L,
        cornerRadius = 18.0,
    )

    val coffee = ThemeConfig(
        id = "coffee",
        name = "Coffee",
        isDark = true,
        accentColor = 0xFFD97706L,
        backgroundColor = 0xFF1C1917L,
        surfaceColor = 0xFF292524L,
        cardColor = 0xFF44403CL,
        primaryTextColor = 0xFFFAFAF9L,
        secondaryTextColor = 0xFFB8B3AFL,
        outgoingBubbleColor = 0xFFB45309L,
        incomingBubbleColor = 0xFF292524L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFF5F5F4L,
        linkColor = 0xFFF59E0BL,
        dangerColor = 0xFFEF4444L,
        successColor = 0xFF10B981L,
        cornerRadius = 16.0,
    )

    val arctic = ThemeConfig(
        id = "arctic",
        name = "Arctic",
        isDark = false,
        accentColor = 0xFF0369A1L,
        backgroundColor = 0xFFF0F9FFL,
        surfaceColor = 0xFFFFFFFFL,
        cardColor = 0xFFE0F2FEL,
        primaryTextColor = 0xFF0C4A6EL,
        secondaryTextColor = 0xFF0369A1L,
        outgoingBubbleColor = 0xFF0369A1L,
        incomingBubbleColor = 0xFFBAE6FDL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFF0C4A6EL,
        linkColor = 0xFF0284C7L,
        dangerColor = 0xFFEF4444L,
        successColor = 0xFF10B981L,
        cornerRadius = 16.0,
    )

    val amoled = ThemeConfig(
        id = "amoled",
        name = "AMOLED",
        isDark = true,
        accentColor = 0xFF38BDF8L,
        backgroundColor = 0xFF000000L,
        surfaceColor = 0xFF0A0A0AL,
        cardColor = 0xFF141414L,
        primaryTextColor = 0xFFFFFFFFL,
        secondaryTextColor = 0xFFA3A3A3L,
        outgoingBubbleColor = 0xFF0369A1L,
        incomingBubbleColor = 0xFF171717L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFFAFAFAL,
        linkColor = 0xFF38BDF8L,
        dangerColor = 0xFFEF4444L,
        successColor = 0xFF22C55EL,
        cornerRadius = 14.0,
    )

    /**
     * The default light identity: Ink and Mint.
     *
     * Approved on 15 Dec 2026 after the palette proposal, replacing a default that was WhatsApp's
     * palette hex for hex (accent 008069, bubble D9FDD3, text 111B21). Warm off-white paper rather
     * than pure white, near-black ink rather than blue-grey, one deep forest accent, pale mint
     * bubbles. ThemeContrastTest asserts every derived role across the whole preset set.
     */
    val warmNeutral = ThemeConfig(
        id = "warm_neutral",
        name = "Chaty Light",
        isDark = false,
        accentColor = 0xFF14532DL,
        backgroundColor = 0xFFFAFAF7L,
        surfaceColor = 0xFFFFFFFFL,
        cardColor = 0xFFF0EFE9L,
        primaryTextColor = 0xFF101413L,
        secondaryTextColor = 0xFF525A55L,
        outgoingBubbleColor = 0xFFDCF3E4L,
        incomingBubbleColor = 0xFFFFFFFFL,
        outgoingTextColor = 0xFF101413L,
        incomingTextColor = 0xFF101413L,
        linkColor = 0xFF1D4ED8L,
        dangerColor = 0xFFB91C1CL,
        successColor = 0xFF166534L,
        cornerRadius = 16.0,
    )

    /**
     * The default dark identity: Ink and Mint dark.
     *
     * Near-black ink rather than a cold black, warm card surfaces, one mint accent. The outgoing
     * bubble is #124E2A rather than the proposal's #14532D: a 12% luminance drop, so a long thread is
     * not a column of glowing blocks on OLED at night. Its text still measures 8.64:1.
     */
    val warmNeutralDark = ThemeConfig(
        id = "warm_neutral_dark",
        name = "Chaty Dark",
        isDark = true,
        accentColor = 0xFF4ADE80L,
        backgroundColor = 0xFF0A0A09L,
        surfaceColor = 0xFF121312L,
        cardColor = 0xFF1A1B19L,
        primaryTextColor = 0xFFF2F1ECL,
        secondaryTextColor = 0xFFA8A69CL,
        outgoingBubbleColor = 0xFF124E2AL,
        incomingBubbleColor = 0xFF1A1B19L,
        outgoingTextColor = 0xFFF2F1ECL,
        incomingTextColor = 0xFFF2F1ECL,
        linkColor = 0xFF93C5FDL,
        dangerColor = 0xFFFCA5A5L,
        successColor = 0xFF4ADE80L,
        cornerRadius = 16.0,
    )

    val cobalt = ThemeConfig(
        id = "cobalt",
        name = "Cobalt",
        isDark = true,
        accentColor = 0xFF60A5FAL,
        backgroundColor = 0xFF07111FL,
        surfaceColor = 0xFF0D1D33L,
        cardColor = 0xFF142A47L,
        primaryTextColor = 0xFFF8FBFFL,
        secondaryTextColor = 0xFF9CC5F1L,
        outgoingBubbleColor = 0xFF2563EBL,
        incomingBubbleColor = 0xFF17304FL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFF3F8FFL,
        linkColor = 0xFF93C5FDL,
        dangerColor = 0xFFF87171L,
        successColor = 0xFF34D399L,
        cornerRadius = 17.0,
    )

    val sage = ThemeConfig(
        id = "sage",
        name = "Sage",
        isDark = false,
        accentColor = 0xFF3F6550L,
        backgroundColor = 0xFFF4F7F2L,
        surfaceColor = 0xFFFFFFFFL,
        cardColor = 0xFFE6EEE8L,
        primaryTextColor = 0xFF173326L,
        secondaryTextColor = 0xFF52695CL,
        outgoingBubbleColor = 0xFF3F6550L,
        incomingBubbleColor = 0xFFDCE8DFL,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFF173326L,
        linkColor = 0xFF2E6B4AL,
        dangerColor = 0xFFB42318L,
        successColor = 0xFF287A4BL,
        cornerRadius = 18.0,
    )

    val burgundy = ThemeConfig(
        id = "burgundy",
        name = "Burgundy",
        isDark = true,
        accentColor = 0xFFFB7185L,
        backgroundColor = 0xFF1A0B10L,
        surfaceColor = 0xFF291119L,
        cardColor = 0xFF3B1923L,
        primaryTextColor = 0xFFFFF7F8L,
        secondaryTextColor = 0xFFE8A1AEL,
        outgoingBubbleColor = 0xFF9F1239L,
        incomingBubbleColor = 0xFF3A1721L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFFFF1F3L,
        linkColor = 0xFFFDA4AFL,
        dangerColor = 0xFFFF6B6BL,
        successColor = 0xFF4ADE80L,
        cornerRadius = 18.0,
    )

    val daylight = ThemeConfig(
        id = "daylight",
        name = "Daylight",
        isDark = false,
        accentColor = 0xFF1D4ED8L,
        backgroundColor = 0xFFFFFEFAL,
        surfaceColor = 0xFFFFFFFFL,
        cardColor = 0xFFF1F5F9L,
        primaryTextColor = 0xFF111827L,
        secondaryTextColor = 0xFF586174L,
        outgoingBubbleColor = 0xFF1D4ED8L,
        incomingBubbleColor = 0xFFE8EEF7L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFF111827L,
        linkColor = 0xFF1D4ED8L,
        dangerColor = 0xFFB91C1CL,
        successColor = 0xFF15803DL,
        cornerRadius = 14.0,
    )

    val violetNight = ThemeConfig(
        id = "violet_night",
        name = "Violet Night",
        isDark = true,
        accentColor = 0xFFA78BFAL,
        backgroundColor = 0xFF100D1AL,
        surfaceColor = 0xFF191428L,
        cardColor = 0xFF28203EL,
        primaryTextColor = 0xFFF8F5FFL,
        secondaryTextColor = 0xFFC4B5FDL,
        outgoingBubbleColor = 0xFF7C3AEDL,
        incomingBubbleColor = 0xFF2A2141L,
        outgoingTextColor = 0xFFFFFFFFL,
        incomingTextColor = 0xFFF5F3FFL,
        linkColor = 0xFFC4B5FDL,
        dangerColor = 0xFFFB7185L,
        successColor = 0xFF34D399L,
        cornerRadius = 20.0,
    )

    /**
     * Was "WhatsApp iOS", id whatsapp_ios_light. Naming a preset after another product had to go
     * whatever palette won; the palette moves with the default identity so it stops being a copy of
     * another app's look. The id changes, so a user who had selected it falls back to the default
     * theme and can pick "iOS Light" again.
     */
    val iosLight = ThemeConfig(
        id = "ios_light",
        name = "iOS Light",
        isDark = false,
        accentColor = 0xFF14532DL,
        backgroundColor = 0xFFFAFAF7L,
        surfaceColor = 0xFFFFFFFFL,
        cardColor = 0xFFF0EFE9L,
        primaryTextColor = 0xFF101413L,
        secondaryTextColor = 0xFF525A55L,
        outgoingBubbleColor = 0xFFDCF3E4L,
        incomingBubbleColor = 0xFFFFFFFFL,
        outgoingTextColor = 0xFF101413L,
        incomingTextColor = 0xFF101413L,
        linkColor = 0xFF1D4ED8L,
        dangerColor = 0xFFB91C1CL,
        successColor = 0xFF166534L,
        cornerRadius = 14.0,
        density = 1.0,
        fontScale = 1.0,
        bubbleStyle = BubbleStyleId.rcIos11,
        deliveryTickStyle = DeliveryIconStyle.rcIos11,
        wallpaperId = "none",
    )

    val iosDark = ThemeConfig(
        id = "ios_dark",
        name = "iOS Dark",
        isDark = true,
        accentColor = 0xFF4ADE80L,
        backgroundColor = 0xFF0A0A09L,
        surfaceColor = 0xFF121312L,
        cardColor = 0xFF1A1B19L,
        primaryTextColor = 0xFFF2F1ECL,
        secondaryTextColor = 0xFFA8A69CL,
        outgoingBubbleColor = 0xFF124E2AL,
        incomingBubbleColor = 0xFF1A1B19L,
        outgoingTextColor = 0xFFF2F1ECL,
        incomingTextColor = 0xFFF2F1ECL,
        linkColor = 0xFF93C5FDL,
        dangerColor = 0xFFFCA5A5L,
        successColor = 0xFF4ADE80L,
        cornerRadius = 14.0,
        density = 1.0,
        fontScale = 1.0,
        bubbleStyle = BubbleStyleId.rcIos11,
        deliveryTickStyle = DeliveryIconStyle.rcIos11,
        wallpaperId = "none",
    )

    /** Registry order exactly as Dart. */
    val all: List<ThemeConfig> = listOf(
        iosLight,
        iosDark,
        monochromeDark,
        monochromeLight,
        midnight,
        paper,
        ocean,
        sunset,
        forest,
        highContrast,
        graphite,
        lavender,
        rose,
        coffee,
        arctic,
        amoled,
        warmNeutral,
        warmNeutralDark,
        cobalt,
        sage,
        burgundy,
        daylight,
        violetNight,
    )

    /** Overridable platform-brightness probe (the Compose shell installs the
     *  real one from Configuration.uiMode); true = light. Defaults to light
     *  so JVM tests are deterministic. */
    var platformIsLightProvider: () -> Boolean = { true }

    fun getSystemDefaultTheme(platformIsLight: Boolean? = null): ThemeConfig {
        val light = platformIsLight ?: platformIsLightProvider()
        return if (light) warmNeutral else warmNeutralDark
    }

    fun getById(id: String): ThemeConfig =
        all.firstOrNull { it.id == id } ?: monochromeDark
}

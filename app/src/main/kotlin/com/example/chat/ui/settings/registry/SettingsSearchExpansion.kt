package com.example.chat.ui.settings.registry

/**
 * Search-index expansion: the original registry indexes 57 entries while the
 * app ships far more working controls, so most settings were unreachable from
 * settings search. Every entry below points at an EXISTING, verified control
 * and reuses an already-mapped canonicalRoute (unknown routes only show a
 * notice, so this data-only file cannot break navigation). Icon resolution
 * falls back to the category icon when iconName is null.
 *
 * Ids use the "x_" prefix so parallel helper patches adding their own
 * registry entries cannot collide with these.
 */
internal val settingsSearchExpansionClusters: List<SettingsCluster> = listOf(
    SettingsCluster(
        id = "x_cluster_chats_reading", title = "Reading & Bubbles", description = "Text size, quick reactions and conversation reading controls",
        category = SettingsCategory.chats,
        settings = listOf(
        SettingDefinition(
            id = "x_chats_message_text_size", title = "Message text size", description = "Text inside conversations",
            category = SettingsCategory.chats, subcategory = "Conversation",
            controlType = SettingControlType.slider, iconName = null,
            searchKeywords = listOf("font size", "text size", "message size", "bigger text", "smaller text"),
            canonicalRoute = "/settings/conversation", defaultValue = 16.0,
        ),
        SettingDefinition(
            id = "x_chats_make_text_selectable", title = "Selectable message text", description = "Select words inside a message",
            category = SettingsCategory.chats, subcategory = "Conversation",
            controlType = SettingControlType.toggle, iconName = null,
            searchKeywords = listOf("select text", "copy message", "selectable", "highlight text"),
            canonicalRoute = "/settings/conversation", defaultValue = true,
        ),
        SettingDefinition(
            id = "x_chats_profile_pic_wallpaper", title = "Photo as wallpaper", description = "Uses the person's photo behind the chat",
            category = SettingsCategory.chats, subcategory = "Wallpaper",
            controlType = SettingControlType.toggle, iconName = null,
            searchKeywords = listOf("profile pic wallpaper", "avatar background", "photo wallpaper"),
            canonicalRoute = "/settings/conversation", defaultValue = false,
        ),
        SettingDefinition(
            id = "x_chats_entry_style", title = "Message box style", description = "The layout of the box, microphone and send button",
            category = SettingsCategory.chats, subcategory = "Composer",
            controlType = SettingControlType.singleChoice, iconName = null,
            searchKeywords = listOf("entry style", "message box", "composer layout", "input bar style"),
            canonicalRoute = "/settings/conversation", defaultValue = "Stock",
        ),
        ),
    ),
    SettingsCluster(
        id = "x_cluster_home_lists", title = "Home List & Header", description = "Chat list layout, rows and home header controls",
        category = SettingsCategory.homeAndNavigation,
        settings = listOf(
        SettingDefinition(
            id = "x_home_screen_text_size", title = "Home text size", description = "Names and previews in the chat list",
            category = SettingsCategory.homeAndNavigation, subcategory = "Rows",
            controlType = SettingControlType.slider, iconName = null,
            searchKeywords = listOf("row text size", "home font", "list text size"),
            canonicalRoute = "/settings/home", defaultValue = 17.0,
        ),
        SettingDefinition(
            id = "x_home_ghost_mode", title = "Ghost mode button", description = "A home button that hides your activity",
            category = SettingsCategory.homeAndNavigation, subcategory = "Header",
            controlType = SettingControlType.toggle, iconName = null,
            searchKeywords = listOf("ghost mode", "ghost pill", "hide activity"),
            canonicalRoute = "/settings/home", defaultValue = false,
        ),
        SettingDefinition(
            id = "x_home_list_animation", title = "List animation", description = "How chats and messages appear",
            category = SettingsCategory.homeAndNavigation, subcategory = "Motion",
            controlType = SettingControlType.singleChoice, iconName = null,
            searchKeywords = listOf("list animation", "entrance animation", "list motion"),
            canonicalRoute = "/settings/effects", defaultValue = "Standard",
        ),
        ),
    ),
    SettingsCluster(
        id = "x_cluster_appearance_brand", title = "Branding & Icons", description = "App icon, icon packs, emoji style and font",
        category = SettingsCategory.appearance,
        settings = listOf(
        SettingDefinition(
            id = "x_appearance_icon_pack", title = "Icon pack", description = "The symbols used across Chaty",
            category = SettingsCategory.appearance, subcategory = "Icons",
            controlType = SettingControlType.singleChoice, iconName = null,
            searchKeywords = listOf("icon pack", "icon theme", "hugeicons", "icons"),
            canonicalRoute = "/settings/universal", defaultValue = "Hugeicons Free",
        ),
        SettingDefinition(
            id = "x_appearance_emoji_style", title = "Emoji style", description = "The emoji artwork in chats",
            category = SettingsCategory.appearance, subcategory = "Emoji",
            controlType = SettingControlType.singleChoice, iconName = null,
            searchKeywords = listOf("emoji style", "emoji pack", "emoji design"),
            canonicalRoute = "/settings/universal", defaultValue = "Chaty Motion",
        ),
        SettingDefinition(
            id = "x_appearance_font_style", title = "Font", description = "The typeface used across Chaty",
            category = SettingsCategory.appearance, subcategory = "Typography",
            controlType = SettingControlType.singleChoice, iconName = null,
            searchKeywords = listOf("font style", "typeface", "font family", "load font"),
            canonicalRoute = "/settings/universal", defaultValue = "Default",
        ),
        SettingDefinition(
            id = "x_appearance_component_styles", title = "Part styles", description = "Shapes for bubbles, ticks, the message box and menus",
            category = SettingsCategory.appearance, subcategory = "Components",
            controlType = SettingControlType.navigationLink, iconName = null,
            searchKeywords = listOf("component styles", "bubble shape", "tick style", "composer style"),
            canonicalRoute = "/settings/customization", defaultValue = null,
        ),
        ),
    ),
    SettingsCluster(
        id = "x_cluster_storage_controls", title = "Storage Controls", description = "Upload quality, cache limit and gallery hiding",
        category = SettingsCategory.storageAndMedia,
        settings = listOf(
        SettingDefinition(
            id = "x_storage_cache_limit", title = "Space limit", description = "How much media Chaty keeps on this phone",
            category = SettingsCategory.storageAndMedia, subcategory = "Cache",
            controlType = SettingControlType.singleChoice, iconName = null,
            searchKeywords = listOf("cache limit", "storage limit", "media cache", "free up space"),
            canonicalRoute = "/settings/storage", defaultValue = "1 GB",
        ),
        SettingDefinition(
            id = "x_storage_clear_cache", title = "Clear saved media", description = "Frees space. Copies on the service stay.",
            category = SettingsCategory.storageAndMedia, subcategory = "Cache",
            controlType = SettingControlType.action, iconName = null,
            searchKeywords = listOf("clear cache", "delete cache", "free space", "storage cleanup"),
            canonicalRoute = "/settings/storage", defaultValue = null,
        ),
        SettingDefinition(
            id = "x_storage_hide_media_gallery", title = "Hide media from the gallery", description = "Keeps photos, videos and GIFs out of gallery apps",
            category = SettingsCategory.storageAndMedia, subcategory = "Gallery",
            controlType = SettingControlType.toggle, iconName = null,
            searchKeywords = listOf("hide from gallery", "nomedia", "gallery visibility", "hide photos"),
            canonicalRoute = "/settings/universal", defaultValue = false,
        ),
        ),
    ),
    SettingsCluster(
        id = "x_cluster_chats_automation", title = "Automation", description = "Auto-reply rules and scheduled messages",
        category = SettingsCategory.chats,
        settings = listOf(
        SettingDefinition(
            id = "x_chats_auto_reply", title = "Auto Reply Rules", description = "Automatic responses matched on keywords",
            category = SettingsCategory.chats, subcategory = "Automation",
            controlType = SettingControlType.navigationLink, iconName = null,
            searchKeywords = listOf("auto reply", "automatic reply", "keyword reply", "away message"),
            canonicalRoute = "/settings/message_management", defaultValue = null,
        ),
        SettingDefinition(
            id = "x_chats_scheduled_messages", title = "Scheduled Messages", description = "Queue messages to send at a future time",
            category = SettingsCategory.chats, subcategory = "Automation",
            controlType = SettingControlType.navigationLink, iconName = null,
            searchKeywords = listOf("scheduled message", "send later", "schedule", "timed message"),
            canonicalRoute = "/settings/message_management", defaultValue = null,
        ),
        ),
    ),
    SettingsCluster(
        id = "x_cluster_effects_particles", title = "Particles & Motion", description = "Touch particles and falling-item effects",
        category = SettingsCategory.effects,
        settings = listOf(
        SettingDefinition(
            id = "x_effects_falling_particles", title = "Falling shapes", description = "Shapes that drift down the screen",
            category = SettingsCategory.effects, subcategory = "Particles",
            controlType = SettingControlType.toggle, iconName = null,
            searchKeywords = listOf("falling particles", "falling stars", "screen effect"),
            canonicalRoute = "/settings/effects", defaultValue = false,
        ),
        ),
    ),
    SettingsCluster(
        id = "x_cluster_pages", title = "Pages", description = "Settings pages that have no single switch to list",
        category = SettingsCategory.about,
        settings = listOf(
            page("x_page_dynamic_island", "Dynamic Island", "Live activity shown around the camera", SettingsCategory.notifications, "/settings/dynamic_island", "island", "notch", "live activity", "pill"),
            page("x_page_about", "About Chaty", "Version and open-source licences", SettingsCategory.about, "/settings/about", "version", "build", "licence", "license"),
            page("x_page_privacy_policy", "Privacy policy", "How your information is handled", SettingsCategory.about, "/settings/privacy_policy", "legal", "terms", "data"),
            page("x_page_data_usage", "Data usage", "How much you have sent and received", SettingsCategory.storageAndMedia, "/settings/data_usage", "mobile data", "traffic", "uploaded", "downloaded"),
            page("x_page_network", "Network", "Connection status and speed", SettingsCategory.storageAndMedia, "/settings/network", "wifi", "internet", "speed", "connection"),
            page("x_page_backup", "Backup and restore", "Save your settings or bring them back", SettingsCategory.storageAndMedia, "/settings/backup", "backup", "restore", "export", "import"),
            page("x_page_translation", "Translation", "Translate with an online service or this phone only", SettingsCategory.chats, "/settings/universal", "translate", "language"),
            page("x_page_developer", "Developer options", "Advanced controls", SettingsCategory.about, "/settings/developer", "advanced", "push token", "fcm", "view once", "forwarded tag", "always online", "appear offline"),
        ),
    ),
)

private fun page(id: String, title: String, description: String, category: SettingsCategory, route: String, vararg keywords: String) = SettingDefinition(
    id = id, title = title, description = description, category = category, subcategory = "Page",
    controlType = SettingControlType.navigationLink, iconName = null, searchKeywords = keywords.toList(), canonicalRoute = route,
)

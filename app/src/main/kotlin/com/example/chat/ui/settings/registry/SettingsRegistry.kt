package com.example.chat.ui.settings.registry

import com.example.chat.ReleaseFeatures
import com.example.chat.ui.settings.SettingsDestination

/** Port of lib/ui/core/settings/settings_models.dart + settings_registry.dart.
 *  iconName holds the Material icon identifier used by Dart (Icons.<name>); resolve via a icon-name map in UI. */
enum class SettingsCategory(val id: String, val title: String, val subtitle: String, val iconName: String) {
    account("account", "Account & Profile", "Profile, security credentials & account details", "person_outline_rounded"),
    privacy("privacy", "Privacy", "Last seen, online presence, read receipts & status privacy", "visibility_off_outlined"),
    security("security", "Security & Lock", "App lock, biometric, PIN, hidden chats & permissions", "lock_outline_rounded"),
    chats("chats", "Chats", "Bubbles, ticks, wallpaper, automation & conversation tools", "chat_bubble_outline_rounded"),
    appearance("appearance", "Appearance", "Theme presets, custom palette, typography & motion effects", "palette_outlined"),
    homeAndNavigation("home_navigation", "Home & Navigation", "Layout mode, bottom bar design, header shortcuts & tabs", "home_outlined"),
    notifications("notifications", "Notifications", "Toast alerts, sound, preview, vibration & presence alerts", "notifications_outlined"),
    calls("calls", "Calls", "Call permissions, who can call you & call appearance", "call_outlined"),
    storageAndMedia("storage_media", "Storage & Data", "Media quality, upload limits & device cache retention", "storage_rounded"),
    devices("devices", "Linked Devices", "Active web/desktop sessions, QR code scanner & sync", "devices_rounded"),
    effects("effects", "Interactive Effects", "Touch particle animations, navigation effects & falling items", "animation_rounded"),
    permissions("permissions", "System Permissions", "Hardware, notifications, storage & OS rights", "admin_panel_settings_outlined"),
    about("about", "About", "Version info, open source licenses & system status", "info_outline_rounded");
}

enum class SettingControlType { toggle, singleChoice, previewSelector, slider, action, navigationLink }

data class SettingDefinition(
    val id: String,
    val title: String,
    val description: String,
    val category: SettingsCategory,
    val subcategory: String,
    val controlType: SettingControlType,
    val iconName: String?,
    val searchKeywords: List<String> = emptyList(),
    val canonicalRoute: String,
    val defaultValue: Any? = null,
)

data class SettingsCluster(
    val id: String,
    val title: String,
    val description: String,
    val category: SettingsCategory,
    val settings: List<SettingDefinition>,
)

object SettingsRegistry {
    val clusters: List<SettingsCluster> = listOf(
        SettingsCluster(
            id = "cluster_account", title = "Profile & Account", description = "Display name, username, bio, and account credentials",
            category = SettingsCategory.account,
            settings = listOf(
            SettingDefinition(
                id = "account_display_name", title = "Display name", description = "The name people see in chats",
                category = SettingsCategory.account, subcategory = "Profile Details",
                controlType = SettingControlType.action,
                iconName = "badge_outlined",
                searchKeywords = listOf("name", "display name", "nickname", "profile name"),
                canonicalRoute = "/settings/account", defaultValue = null,
            ),
            SettingDefinition(
                id = "account_username", title = "Username", description = "The @name people use to find you",
                category = SettingsCategory.account, subcategory = "Profile Details",
                controlType = SettingControlType.action,
                iconName = "alternate_email_rounded",
                searchKeywords = listOf("username", "handle", "tag", "id"),
                canonicalRoute = "/settings/account", defaultValue = null,
            ),
            SettingDefinition(
                id = "account_bio", title = "About", description = "A short line on your profile",
                category = SettingsCategory.account, subcategory = "Profile Details",
                controlType = SettingControlType.action,
                iconName = "info_outline_rounded",
                searchKeywords = listOf("bio", "status message", "about", "tagline"),
                canonicalRoute = "/settings/account", defaultValue = null,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_privacy_presence", title = "Last Seen & Online Presence", description = "Freeze last seen timestamp and audience visibility",
            category = SettingsCategory.privacy,
            settings = listOf(
            SettingDefinition(
                id = "privacy_freeze_last_seen", title = "Freeze last seen", description = "Stop sending your last seen time from this phone",
                category = SettingsCategory.privacy, subcategory = "Presence & Online",
                controlType = SettingControlType.toggle,
                iconName = "ac_unit_rounded",
                searchKeywords = listOf("freeze last seen", "last seen", "online timestamp", "hide online"),
                canonicalRoute = "/settings/developer", defaultValue = false,
            ),
            SettingDefinition(
                id = "privacy_who_can_see_last_seen", title = "Last seen and online", description = "Who can see when you were last here",
                category = SettingsCategory.privacy, subcategory = "Presence & Online",
                controlType = SettingControlType.singleChoice,
                iconName = "visibility_outlined",
                searchKeywords = listOf("who can see last seen", "last seen audience", "presence visibility"),
                canonicalRoute = "/settings/privacy", defaultValue = "Everyone",
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_privacy_chat_protection", title = "Chat Privacy & Anti-Revoke", description = "Message protection, read receipts and status privacy",
            category = SettingsCategory.privacy,
            settings = listOf(
            SettingDefinition(
                id = "privacy_anti_delete_messages", title = "Keep deleted messages", description = "Your copy stays when a sender deletes a message",
                category = SettingsCategory.privacy, subcategory = "Message Protection",
                controlType = SettingControlType.toggle,
                iconName = "delete_forever_rounded",
                searchKeywords = listOf("anti delete", "deleted messages", "anti revoke", "keep deleted"),
                canonicalRoute = "/settings/privacy", defaultValue = true,
            ),
            SettingDefinition(
                id = "privacy_anti_delete_status", title = "Keep deleted updates", description = "Deleted stories stay visible to you until they expire",
                category = SettingsCategory.privacy, subcategory = "Status Privacy",
                controlType = SettingControlType.toggle,
                iconName = "history_toggle_off_rounded",
                searchKeywords = listOf("anti delete status", "deleted story", "keep status"),
                canonicalRoute = "/settings/privacy", defaultValue = true,
            ),
            SettingDefinition(
                id = "privacy_read_receipts", title = "Read receipts", description = "Let people know you read their message",
                category = SettingsCategory.privacy, subcategory = "Receipts",
                controlType = SettingControlType.toggle,
                iconName = "done_all_rounded",
                searchKeywords = listOf("read receipts", "blue ticks", "seen", "delivered"),
                canonicalRoute = "/settings/privacy", defaultValue = true,
            ),
            SettingDefinition(
                id = "privacy_blue_ticks_after_reply", title = "Blue ticks only after I reply", description = "People see that you read a message once you answer",
                category = SettingsCategory.privacy, subcategory = "Receipts",
                controlType = SettingControlType.toggle,
                iconName = "mark_chat_read_rounded",
                searchKeywords = listOf("blue ticks after reply", "delayed ticks", "reply receipt"),
                canonicalRoute = "/settings/privacy", defaultValue = false,
            ),
            SettingDefinition(
                id = "privacy_typing_indicators", title = "Typing", description = "Show others when you are typing",
                category = SettingsCategory.privacy, subcategory = "Presence & Online",
                controlType = SettingControlType.toggle,
                iconName = "edit_note_rounded",
                searchKeywords = listOf("typing indicator", "hide typing", "recording audio"),
                canonicalRoute = "/settings/privacy", defaultValue = true,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_security_lock", title = "App Lock & Biometrics", description = "Hardware biometric, PIN, Pattern & Password protection",
            category = SettingsCategory.security,
            settings = listOf(
            SettingDefinition(
                id = "security_app_lock_enabled", title = "App lock", description = "Ask to unlock when Chaty opens",
                category = SettingsCategory.security, subcategory = "Authentication",
                controlType = SettingControlType.toggle,
                iconName = "lock_outline_rounded",
                searchKeywords = listOf("app lock", "passcode", "pin lock", "lock chaty", "security lock"),
                canonicalRoute = "/settings/security", defaultValue = false,
            ),
            SettingDefinition(
                id = "security_lock_method", title = "Unlock method", description = "PIN, pattern, password, fingerprint or face, or phone lock",
                category = SettingsCategory.security, subcategory = "Authentication",
                controlType = SettingControlType.singleChoice,
                iconName = "fingerprint_rounded",
                searchKeywords = listOf("fingerprint", "biometric", "face unlock", "pin", "pattern", "password"),
                canonicalRoute = "/settings/security", defaultValue = "PIN",
            ),
            SettingDefinition(
                id = "security_autolock_timeout", title = "Lock again after", description = "How long Chaty can be in the background",
                category = SettingsCategory.security, subcategory = "Authentication",
                controlType = SettingControlType.singleChoice,
                iconName = "timer_outlined",
                searchKeywords = listOf("timeout", "auto lock", "lock delay", "lock immediately"),
                canonicalRoute = "/settings/security", defaultValue = "1m",
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_security_chats", title = "Hidden & Locked Chats", description = "Manage secluded chat conversations with stealth lock",
            category = SettingsCategory.security,
            settings = listOf(
            SettingDefinition(
                id = "security_hide_locked_chats", title = "Hide locked chats", description = "Keep them out of the chat list",
                category = SettingsCategory.security, subcategory = "Chat Protection",
                controlType = SettingControlType.toggle,
                iconName = "visibility_off_rounded",
                searchKeywords = listOf("hide locked chats", "hidden chats", "stealth mode", "locked chats"),
                canonicalRoute = "/settings/security", defaultValue = false,
            ),
            SettingDefinition(
                id = "security_protect_screenshots", title = "Block screenshots", description = "Also blanks Chaty in recent apps",
                category = SettingsCategory.security, subcategory = "Protection",
                controlType = SettingControlType.toggle,
                iconName = "screenshot_outlined",
                searchKeywords = listOf("screenshot", "screen capture", "screen protection", "block screenshot"),
                canonicalRoute = "/settings/security", defaultValue = false,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_chat_bubbles", title = "Bubbles, Ticks & Wallpaper", description = "Chat visual contours, tick styles and per-chat backgrounds",
            category = SettingsCategory.chats,
            settings = listOf(
            SettingDefinition(
                id = "chats_bubble_style", title = "Bubble style", description = "The shape of messages",
                category = SettingsCategory.chats, subcategory = "Visuals",
                controlType = SettingControlType.previewSelector,
                iconName = "chat_bubble_outline_rounded",
                searchKeywords = listOf("bubble style", "chat bubbles", "rounded bubble", "3d bubble"),
                canonicalRoute = "/settings/conversation", defaultValue = "Stock",
            ),
            SettingDefinition(
                id = "chats_tick_style", title = "Tick style", description = "Symbols for sent, delivered and read",
                category = SettingsCategory.chats, subcategory = "Visuals",
                controlType = SettingControlType.previewSelector,
                iconName = "done_all_rounded",
                searchKeywords = listOf("ticks", "checkmarks", "delivery ticks", "blue tick icon"),
                canonicalRoute = "/settings/conversation", defaultValue = "RC iOS 11",
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_chat_interactions", title = "Chat Interactions & Gestures", description = "Swipe actions, double-tap emoji, animated stickers and sidebar",
            category = SettingsCategory.chats,
            settings = listOf(
            SettingDefinition(
                id = "chats_enable_sidebar", title = "Contact bar in chats", description = "Switch chats without going back, on wide screens",
                category = SettingsCategory.chats, subcategory = "Interactions",
                controlType = SettingControlType.toggle,
                iconName = "view_sidebar_outlined",
                searchKeywords = listOf("sidebar", "quick contact", "contact bar", "chat sidebar"),
                canonicalRoute = "/settings/conversation", defaultValue = false,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_chat_automation", title = "Message Automation", description = "Auto-reply rules, quick responses and scheduled messages",
            category = SettingsCategory.chats,
            settings = listOf(
            SettingDefinition(
                id = "chats_auto_reply_enabled", title = "Auto-Reply Rules", description = "Automated responses based on keywords and schedules",
                category = SettingsCategory.chats, subcategory = "Automation",
                controlType = SettingControlType.toggle,
                iconName = "schedule_send_rounded",
                searchKeywords = listOf("auto reply", "auto responder", "quick reply", "scheduled message"),
                canonicalRoute = "/settings/message_management", defaultValue = false,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_appearance_templates", title = "UI Templates & Layout Systems", description = "Original layout systems and component-level overrides (Navigation, Composer, Conversation, Profile)",
            category = SettingsCategory.appearance,
            settings = listOf(
            SettingDefinition(
                id = "appearance_ui_template", title = "Layout templates", description = "Change how whole screens are arranged",
                category = SettingsCategory.appearance, subcategory = "Layout System",
                controlType = SettingControlType.previewSelector,
                iconName = "dashboard_customize_rounded",
                searchKeywords = listOf("template", "layout", "bottom bar style", "composer style", "visual social", "camera first", "stream", "power chat", "community"),
                canonicalRoute = "/settings/templates", defaultValue = null,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_appearance_theme", title = "Theme & Design Studio", description = "Presets, custom color generator, JSON import/export",
            category = SettingsCategory.appearance,
            settings = listOf(
            SettingDefinition(
                id = "appearance_theme_preset", title = "Themes", description = "Ready-made colours, light and dark",
                category = SettingsCategory.appearance, subcategory = "Color & Theme",
                controlType = SettingControlType.previewSelector,
                iconName = "palette_outlined",
                searchKeywords = listOf("theme", "dark mode", "light mode", "amoled", "emerald", "midnight", "warm neutral"),
                canonicalRoute = "/settings/themes", defaultValue = null,
            ),
            SettingDefinition(
                id = "appearance_app_icon", title = "App icon", description = "The icon on your phone, or your own picture",
                category = SettingsCategory.appearance, subcategory = "Branding",
                controlType = SettingControlType.previewSelector,
                iconName = "apps_rounded",
                searchKeywords = listOf("app icon", "launcher icon", "icon style", "custom icon"),
                canonicalRoute = "/settings/app_icon", defaultValue = null,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_appearance_typography_motion", title = "Typography & Motion", description = "Scale, density, and animated transition styles",
            category = SettingsCategory.appearance,
            settings = listOf(
            SettingDefinition(
                id = "appearance_typography_style", title = "Text spacing", description = "How large and spaced out text is",
                category = SettingsCategory.appearance, subcategory = "Typography",
                controlType = SettingControlType.singleChoice,
                iconName = "text_fields_rounded",
                searchKeywords = listOf("font size", "typography", "text scale", "font style"),
                canonicalRoute = "/settings/universal_appearance", defaultValue = "Standard",
            ),
            SettingDefinition(
                id = "appearance_entry_motion", title = "Page opening animation", description = "How a page appears when you open it",
                category = SettingsCategory.appearance, subcategory = "Motion",
                controlType = SettingControlType.singleChoice,
                iconName = "login_rounded",
                searchKeywords = listOf("entry animation", "screen transition", "open animation", "motion"),
                canonicalRoute = "/settings/universal_appearance", defaultValue = "Fluid Slide Up",
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_home_layout", title = "Home Screen Layout", description = "Styles, stories strip, tab separation & ghost mode",
            category = SettingsCategory.homeAndNavigation,
            settings = listOf(
            SettingDefinition(
                id = "home_style", title = "Home style", description = "The layout of the home screen",
                category = SettingsCategory.homeAndNavigation, subcategory = "Layout",
                controlType = SettingControlType.singleChoice,
                iconName = "dashboard_outlined",
                searchKeywords = listOf("home style", "chat layout", "cards layout", "compact home"),
                canonicalRoute = "/settings/home", defaultValue = "Chaty Default",
            ),
            SettingDefinition(
                id = "home_enable_stories_strip", title = "People above chats", description = "A row of photos you can swipe",
                category = SettingsCategory.homeAndNavigation, subcategory = "Stories",
                controlType = SettingControlType.toggle,
                iconName = "auto_stories_outlined",
                searchKeywords = listOf("stories strip", "status strip", "stories on home", "top stories"),
                canonicalRoute = "/settings/home", defaultValue = false,
            ),
            SettingDefinition(
                id = "home_separate_chats_groups", title = "Separate chats and groups", description = "Adds a Groups tab",
                category = SettingsCategory.homeAndNavigation, subcategory = "Tabs",
                controlType = SettingControlType.toggle,
                iconName = "groups_outlined",
                searchKeywords = listOf("separate groups", "group tabs", "direct chats", "chat tabs"),
                canonicalRoute = "/settings/home", defaultValue = false,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_notification_alerts", title = "Toast & Event Alerts", description = "Contact activity, presence toasts, duration and sounds",
            category = SettingsCategory.notifications,
            settings = listOf(
            SettingDefinition(
                id = "notifications_toast_customization", title = "Online and typing alerts",
                description = "Alerts when someone comes online or types, and how they look",
                category = SettingsCategory.notifications, subcategory = "Toast appearance",
                controlType = SettingControlType.navigationLink, iconName = "notifications_outlined",
                searchKeywords = listOf("toast", "online toast", "typing toast", "toast colors", "toast radius", "toast position"),
                canonicalRoute = "/settings/notifications/toasts",
            ),
            SettingDefinition(
                id = "notifications_global_enabled", title = "Message notifications", description = "Turn message and activity alerts on or off",
                category = SettingsCategory.notifications, subcategory = "Global",
                controlType = SettingControlType.toggle,
                iconName = "notifications_active_outlined",
                searchKeywords = listOf("notifications", "push alerts", "enable alerts"),
                canonicalRoute = "/settings/notifications", defaultValue = true,
            ),
            SettingDefinition(
                id = "notifications_show_preview", title = "Show message text", description = "What a notification reveals",
                category = SettingsCategory.notifications, subcategory = "Content",
                controlType = SettingControlType.toggle,
                iconName = "preview_outlined",
                searchKeywords = listOf("preview", "message preview", "hide preview", "notification content"),
                canonicalRoute = "/settings/notifications", defaultValue = true,
            ),
            SettingDefinition(
                id = "notifications_contact_online", title = "Online alert", description = "When a contact comes online",
                category = SettingsCategory.notifications, subcategory = "Presence Alerts",
                controlType = SettingControlType.toggle,
                iconName = "online_prediction_rounded",
                searchKeywords = listOf("contact online alert", "online toast", "presence notification"),
                canonicalRoute = "/settings/notifications", defaultValue = false,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_calls", title = "Call Privacy & Presentation", description = "Incoming call permissions, dynamic island, and audio optimization",
            category = SettingsCategory.calls,
            settings = listOf(
            SettingDefinition(
                id = "calls_who_can_call_me", title = "Who can call me", description = "Choose who can call you",
                category = SettingsCategory.calls, subcategory = "Privacy",
                controlType = SettingControlType.singleChoice,
                iconName = "ring_volume_rounded",
                searchKeywords = listOf("who can call me", "call permissions", "block calls", "call privacy"),
                canonicalRoute = "/settings/calls", defaultValue = "Everyone",
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_devices", title = "Linked Devices & Sessions", description = "Manage active sessions, scan QR code, and desktop link",
            category = SettingsCategory.devices,
            settings = listOf(
            SettingDefinition(
                id = "devices_qr_scan", title = "Link a device", description = "Scan a code to use Chaty on a computer",
                category = SettingsCategory.devices, subcategory = "Linking",
                controlType = SettingControlType.action,
                iconName = "qr_code_scanner_rounded",
                searchKeywords = listOf("link device", "qr code", "scan qr", "desktop", "web session"),
                canonicalRoute = "/settings/devices", defaultValue = null,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_interactive_effects", title = "Interactive Effects", description = "Touch particle animations & falling emoji effects",
            category = SettingsCategory.effects,
            settings = listOf(
            SettingDefinition(
                id = "effects_touch_particles", title = "Tap particles", description = "A small burst where your finger lands",
                category = SettingsCategory.effects, subcategory = "Touch Effects",
                controlType = SettingControlType.toggle,
                iconName = "auto_fix_high_rounded",
                searchKeywords = listOf("touch particles", "click effects", "falling emoji", "interactive effects"),
                canonicalRoute = "/settings/effects", defaultValue = false,
            ),
            ),
        ),
        SettingsCluster(
            id = "cluster_system_permissions", title = "System Permissions", description = "Camera, microphone, media, contacts and push rights",
            category = SettingsCategory.permissions,
            settings = listOf(
            SettingDefinition(
                id = "permissions_manage", title = "App permissions", description = "Camera, microphone, contacts and battery",
                category = SettingsCategory.permissions, subcategory = "Permissions",
                controlType = SettingControlType.navigationLink,
                iconName = "admin_panel_settings_outlined",
                searchKeywords = listOf("permissions", "camera access", "microphone access", "media permission"),
                canonicalRoute = "/settings/permissions", defaultValue = null,
            ),
            ),
        ),
    ) + settingsSearchExpansionClusters + conversationVisualSearchClusters

    val allSettings: List<SettingDefinition> get() = clusters.flatMap { it.settings }

    /** What settings search may show now: nothing from a hidden page or an unreleased feature. */
    fun searchable(developerMode: Boolean): List<SettingDefinition> = allSettings.filter { setting ->
        when (setting.canonicalRoute) {
            "/settings/developer" -> developerMode
            "/settings/message_management" -> ReleaseFeatures.MESSAGE_AUTOMATION
            "/settings/devices" -> ReleaseFeatures.LINKED_DEVICES
            else -> setting.id != "privacy_anti_delete_status" || ReleaseFeatures.STATUS_UPDATES
        }
    }

    fun clustersForCategory(category: SettingsCategory): List<SettingsCluster> =
        clusters.filter { it.category == category }

    /** ONE SETTING = ONE CANONICAL LOCATION. Throws on duplicate ids (source message omitted the id interpolation). */
    fun validateInvariants(): Boolean {
        val ids = HashSet<String>()
        for (s in allSettings) {
            if (!ids.add(s.id)) throw AssertionError("Duplicate setting ID found: ")
        }
        return true
    }
}

/** Settings page behind a search result, or null for the few routes the host opens itself. */
fun settingsDestinationForRoute(route: String): SettingsDestination? = when (route) {
    "/settings/account" -> SettingsDestination.Account
    "/settings/privacy" -> SettingsDestination.Privacy
    "/settings/security" -> SettingsDestination.Security
    "/settings/conversation" -> SettingsDestination.Conversation
    "/settings/themes" -> SettingsDestination.ThemeEngine
    "/settings/templates" -> SettingsDestination.TemplateStudio
    "/settings/universal" -> SettingsDestination.Universal
    "/settings/home" -> SettingsDestination.HomeScreen
    "/settings/effects" -> SettingsDestination.Effects
    "/settings/notifications" -> SettingsDestination.Notifications
    "/settings/notifications/toasts" -> SettingsDestination.ToastNotifications
    "/settings/calls" -> SettingsDestination.Calls
    "/settings/dynamic_island" -> SettingsDestination.DynamicIsland
    "/settings/storage" -> SettingsDestination.StorageMedia
    "/settings/data_usage" -> SettingsDestination.DataUsage
    "/settings/network" -> SettingsDestination.NetworkUsage
    "/settings/backup" -> SettingsDestination.BackupRestore
    "/settings/permissions" -> SettingsDestination.Permissions
    "/settings/devices" -> SettingsDestination.LinkedDevices
    "/settings/message_management" -> SettingsDestination.Automation
    "/settings/about" -> SettingsDestination.About
    "/settings/privacy_policy" -> SettingsDestination.PrivacyPolicy
    "/settings/developer" -> SettingsDestination.Developer
    else -> null
}

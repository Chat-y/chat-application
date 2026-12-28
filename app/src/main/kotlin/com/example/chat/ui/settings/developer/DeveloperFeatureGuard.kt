package com.example.chat.ui.settings.developer

import android.content.Context
import com.example.chat.core.preferences.ChatyPreferencesController

/**
 * The features on the Developer options page work only while Developer mode is on. With it off, they are switched
 * off whatever was saved before, also after an update, a restart or an account switch. The saved keys stay as they
 * are; only their values become off.
 */
object DeveloperFeatureGuard {
    private var attached = false
    private var enforcing = false

    /** Before the first request of a process: airplane mode in Chaty must not survive with Developer mode off. */
    fun restoreOffline(context: Context) {
        DeveloperMode.load(context)
        OfflineModeSwitch.restore(context)
        if (!DeveloperMode.enabled && OfflineModeSwitch.on) OfflineModeSwitch.set(context, false)
    }

    fun attach(preferences: ChatyPreferencesController) {
        if (attached) return
        attached = true
        enforce(preferences)
        preferences.addListener { enforce(preferences) }
    }

    /** True when any Developer options feature is on in [preferences]. */
    fun anyOn(preferences: ChatyPreferencesController): Boolean =
        preferences.home.ghostMode || preferences.home.airplaneModeSimulator ||
            preferences.privacy.freezeLastSeen || preferences.privacy.antiViewOnce || preferences.privacy.disableForwardedLabel ||
            preferences.universal.enableAlwaysOnline ||
            GB_KEYS.any { preferences.gbBool(it) }

    fun enforce(preferences: ChatyPreferencesController) {
        if (enforcing || DeveloperMode.enabled || !anyOn(preferences)) return
        enforcing = true
        try { switchOff(preferences) } finally { enforcing = false }
    }

    private fun switchOff(preferences: ChatyPreferencesController) {
        val title = "Developer mode off"
        if (preferences.home.ghostMode || preferences.home.airplaneModeSimulator)
            preferences.updateHome(preferences.home.copy(ghostMode = false, airplaneModeSimulator = false), logTitle = title)
        val privacy = preferences.privacy
        if (privacy.freezeLastSeen || privacy.antiViewOnce || privacy.disableForwardedLabel)
            preferences.updatePrivacy(privacy.copy(freezeLastSeen = false, antiViewOnce = false, disableForwardedLabel = false), logTitle = title)
        if (preferences.universal.enableAlwaysOnline)
            preferences.updateUniversal(preferences.universal.copy(enableAlwaysOnline = false), logTitle = title)
        GB_KEYS.filter { preferences.gbBool(it) }.forEach { preferences.updateGbFeature(it, false, logTitle = title) }
    }

    private val GB_KEYS = listOf("yo_want_ghostmode", "yo_want_airplanemode", "always_online")
}

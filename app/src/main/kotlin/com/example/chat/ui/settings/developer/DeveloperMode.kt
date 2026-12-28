package com.example.chat.ui.settings.developer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether advanced controls are shown. Off on a new install. Turning it off hides the controls and
 * their routes; it never rewrites a preference the person already set.
 */
object DeveloperMode {
    const val TAPS_TO_UNLOCK = 7
    private const val FILE = "chaty_developer_mode"
    private const val KEY = "enabled"

    var enabled by mutableStateOf(false)
        private set

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        enabled = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)
    }

    fun set(context: Context, value: Boolean) {
        loaded = true
        enabled = value
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }

    /** Null while more than three taps remain, so the first taps stay quiet. */
    fun hintFor(taps: Int): String? {
        val left = TAPS_TO_UNLOCK - taps
        return when {
            left <= 0 || left > 3 -> null
            left == 1 -> "1 more tap"
            else -> "$left more taps"
        }
    }
}

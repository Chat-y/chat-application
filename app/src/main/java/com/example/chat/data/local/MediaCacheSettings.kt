package com.example.chat.data.local

import android.content.Context

/** User-adjustable limit for the local offline-media store (encrypted bytes on disk).
 *  Default 500 MB (lowered from 1 GB on approval, 14 Dec 2026). 1 GB and 2 GB remain options, so
 *  the choice the 1 GB default represented is still one tap away. The reason for the lower
 *  default is where the store lives: filesDir, which the OS will not reclaim under storage
 *  pressure, so a new user who never opens this setting should not start with a gigabyte of it. */
object MediaCacheSettings {
    val OPTIONS_MB: List<Int> = listOf(500, 1024, 2048)
    /** P-11 (performance audit): applies only where no value was ever stored. A user who chose
     *  an option keeps it, because [limitMb] returns the stored value whenever the key exists. */
    const val DEFAULT_MB = 500
    private const val PREFS = "chaty_prefs"
    private const val KEY = "chaty_media_cache_limit_mb"

    fun limitMb(context: Context): Int {
        val v = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, DEFAULT_MB)
        // ST1-08: map an unknown stored value to the nearest option instead of silently resetting to 1 GB.
        return if (v in OPTIONS_MB) v else OPTIONS_MB.minByOrNull { kotlin.math.abs(it - v) } ?: DEFAULT_MB
    }

    fun limitBytes(context: Context): Long = limitMb(context) * 1024L * 1024L

    fun setLimitMb(context: Context, mb: Int) {
        if (mb !in OPTIONS_MB) return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, mb).apply()
    }
}

package com.example.chat.ui.settings.gb

import java.io.File
import java.util.Locale

/** Finds and removes the shrunken image copies Chaty leaves in the cache folder. */
object GbSettingsLogic {
    private val generatedImage = Regex("^chaty_[0-9a-fA-F-]{36}\\.jpg$")

    data class CacheStats(val count: Int, val bytes: Long)

    fun scanExpiredCompressedImages(temp: File, nowMillis: Long = System.currentTimeMillis()): CacheStats =
        walkExpired(temp, nowMillis, delete = false)

    fun cleanExpiredCompressedImages(temp: File, nowMillis: Long = System.currentTimeMillis()): CacheStats =
        walkExpired(temp, nowMillis, delete = true)

    private fun walkExpired(temp: File, nowMillis: Long, delete: Boolean): CacheStats {
        if (!temp.exists()) return CacheStats(0, 0)
        val cutoff = nowMillis - 24L * 60 * 60 * 1000
        var count = 0
        var bytes = 0L
        for (entity in temp.listFiles().orEmpty()) {
            if (!entity.isFile || !generatedImage.matches(entity.name)) continue
            try {
                if (entity.lastModified() >= cutoff) continue
                val length = entity.length()
                if (delete && !entity.delete()) continue
                count++
                bytes += length
            } catch (_: Exception) {
            }
        }
        return CacheStats(count, bytes)
    }

    fun formatCacheSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024))
    }
}

package com.example.chat.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UploadFile
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import com.example.chat.ui.settings.state.collectSettingsState
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.data.services.ChatMediaService
import com.example.chat.core.preferences.ChatyPreferencesController
import com.example.chat.data.local.MediaCacheSettings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import com.example.chat.ui.theme.LocalAppColors

/** Cache limit choices, built once (ST1-21). */
private val CACHE_OPTIONS: List<Pair<Int, String>> = listOf(500 to "500 MB", 1024 to "1 GB", 2048 to "2 GB")

private fun storageSizeLabel(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format(java.util.Locale.getDefault(), "%.1f GB", mb / 1024.0)
    else String.format(java.util.Locale.getDefault(), "%d MB", mb.toLong())
}

/**
 * Storage controls backed by the same preference keys consumed by the media
 * pipeline. Unsupported automatic-download switches are deliberately not
 * rendered until a real background-download policy is available.
 */
@Composable
fun StorageMediaScreen(
    preferences: ChatyPreferencesController,
    onBack: () -> Unit,
    onClearCache: suspend () -> Unit, // awaited completion, not a launch-and-return callback
    cacheLimitMb: Int,
    onCacheLimitChange: (Int) -> Unit,
    cacheUsedBytes: Long = 0L,
) {
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    // ST1-20 / ST1-47: collect just the two rendered preferences, only while STARTED.
    val selectedFlow = remember(preferences, scope) {
        com.example.chat.ui.settings.state.settingsSnapshotFlow(
            scope,
            { preferences.gbInt("Img_share_limit", 30).coerceIn(1, 100) },
            preferences::addListener, preferences::removeListener,
        )
    }
    val selected by selectedFlow.collectSettingsState()
    var confirmClear by remember { mutableStateOf(false) }
    // ST1-30: spoken/visible result after clearing the cache.
    var clearedNotice by remember { mutableStateOf(false) }
    var clearingCache by remember { mutableStateOf(false) }
    var cacheClearError by remember { mutableStateOf(false) }
    fun clearCache() {
        if (clearingCache) return
        clearingCache = true
        clearedNotice = false
        cacheClearError = false
        scope.launch {
            try {
                onClearCache()
                clearedNotice = true
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                cacheClearError = true
            } finally { clearingCache = false }
        }
    }
    var pendingLimitMb by remember { mutableStateOf<Int?>(null) }
    // Superseded broad listener retained inactive:
    // DisposableEffect(preferences) {
    // val listener: () -> Unit = { revision += 1 }
    // preferences.addListener(listener)
    // onDispose { preferences.removeListener(listener) }
    // }
    // @Suppress("UNUSED_EXPRESSION") revision
    //
    val serverLimitMb = ChatMediaService.STORAGE_LIMIT_MB
    val imageShareLimit = selected
    val batchShareEnabled = imageShareLimit >= 100

    ChatySettingsPage("Storage and media", "Sending limits and media saved on this phone", onBack = onBack) {
        ChatySettingsSection("Sending") {
            ChatySwitchTile(
                icon = Icons.Outlined.PhotoLibrary,
                title = "Send up to 100 photos at once",
                subtitle = "Now $imageShareLimit. Off allows 30.",
                value = batchShareEnabled,
                onChanged = { enabled -> preferences.updateGbFeature("Img_share_limit", if (enabled) 100 else 30, logTitle = "Image batch selection limit") },
            )
            ChatySettingsTile(
                icon = Icons.Rounded.UploadFile,
                title = "Largest file you can send",
                subtitle = "The same for photos, videos and documents",
                trailing = { Text("$serverLimitMb MB", color = colors.foregroundSecondary, fontSize = 13.sp) },
            )
        }
        ChatySettingsSection("Downloads") {
            ChatySettingsTile(
                icon = com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.download),
                title = "Media downloads when you tap it",
                subtitle = "Chaty does not download media by itself in this version",
            )
        }
        ChatySettingsSection(
            "Saved on this phone",
            "Media you opened, stored encrypted so it opens faster next time. Clearing it never deletes anything from the service.",
        ) {
            ChatySettingsTile(
                icon = Icons.Rounded.Storage,
                title = "Space used",
                subtitle = "Of the ${storageSizeLabel(cacheLimitMb * 1024L * 1024L)} you allow",
                trailing = { Text(storageSizeLabel(cacheUsedBytes), color = colors.foregroundSecondary, fontSize = 13.sp) },
            )
            ChatyChoiceTile(
                title = "Space limit",
                subtitle = "The oldest media is removed first",
                options = CACHE_OPTIONS,
                selectedOption = CACHE_OPTIONS.firstOrNull { it.first == cacheLimitMb } ?: (cacheLimitMb to storageSizeLabel(cacheLimitMb * 1024L * 1024L)),
                optionLabel = { it.second },
                onSelected = { (mb, _) ->
                    if (mb != cacheLimitMb && !clearingCache) {
                        clearedNotice = false
                        if (mb * 1024L * 1024L < cacheUsedBytes) pendingLimitMb = mb else onCacheLimitChange(mb)
                    }
                },
            )
            ChatySettingsTile(
                title = "Clear saved media",
                icon = Icons.Rounded.CleaningServices,
                // ST1-36: destructive icon uses the same error token as its action.
                iconColor = colors.error,
                subtitle = "Frees space. You can download it again.",
                trailing = { Text(if (clearingCache) "Clearing..." else "Clear", color = colors.error) },
                enabled = !clearingCache,
                onTap = { confirmClear = true },
            )
            if (clearingCache || cacheClearError) {
                Text(
                    if (clearingCache) "Clearing\u2026" else "Could not clear everything. Try again.",
                    color = if (cacheClearError) colors.error else colors.foregroundSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                )
            }
            if (clearedNotice) {
                Text(
                    "Saved media cleared.",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                )
            }
        }
    }

    if (confirmClear) {
        com.example.chat.ui.kit.ChatyConfirmationDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear saved media?") },
            text = {
                Text(
                    "This frees ${storageSizeLabel(cacheUsedBytes)}. Media kept only on this phone, such as view-once items, goes too. Copies on the service stay.",
                )
            },
            dismissButton = { // Previous stock text action:
            // TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = colors.primary) }
            com.example.chat.ui.kit.ChatyTextButton(
                label = "Cancel",
                onClick = { confirmClear = false },
                color = colors.primary,
            ) },
            confirmButton = {
                // Previous optimistic result: confirmClear = false; onClearCache(); clearedNotice = true
                // Previous stock text action:
                // TextButton(onClick = { confirmClear = false; clearCache() }, enabled = !clearingCache) { Text("Clear", color = colors.error) }
                com.example.chat.ui.kit.ChatyTextButton(
                    label = "Clear",
                    onClick = { confirmClear = false; clearCache() },
                    enabled = !clearingCache,
                    color = colors.error,
                )
            },
        )
    }
    pendingLimitMb?.let { newMb ->
        com.example.chat.ui.kit.ChatyConfirmationDialog(
            onDismissRequest = { pendingLimitMb = null },
            title = { Text("Lower the limit?") },
            text = {
                Text(
                    "You are using ${storageSizeLabel(cacheUsedBytes)}. A limit of ${storageSizeLabel(newMb * 1024L * 1024L)} removes the oldest media from this phone now. Copies on the service stay.",
                )
            },
            dismissButton = { // Previous stock text action:
            // TextButton(onClick = { pendingLimitMb = null }) { Text("Cancel", color = colors.primary) }
            com.example.chat.ui.kit.ChatyTextButton(
                label = "Cancel",
                onClick = { pendingLimitMb = null },
                color = colors.primary,
            ) },
            confirmButton = {
                // Previous stock text action:
                // TextButton(onClick = { pendingLimitMb = null; onCacheLimitChange(newMb) }) { Text("Lower limit", color = colors.error) }
                com.example.chat.ui.kit.ChatyTextButton(
                    label = "Lower limit",
                    onClick = { pendingLimitMb = null; onCacheLimitChange(newMb) },
                    color = colors.error,
                )
            },
        )
    }
}

// Complete original-line retention for review (inactive).
            //             dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = colors.primary) } },
            //             dismissButton = { TextButton(onClick = { pendingLimitMb = null }) { Text("Cancel", color = colors.primary) } },

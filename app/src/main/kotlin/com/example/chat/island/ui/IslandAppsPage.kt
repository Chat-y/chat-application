package com.example.chat.island.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.chat.R
import com.example.chat.island.core.IslandSettings
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyAppBar
import com.example.chat.ui.kit.ChatyTaskField
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.GbSettingRow
import com.example.chat.ui.kit.chatyTileColor
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppEntry(val packageName: String, val label: String)

private val icons = LruCache<String, ImageBitmap>(120)

/** Which other apps may appear. Calls come through in any case, as the note says. */
@Composable
internal fun IslandAppsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val form = LocalChatyForm.current
    val blocked by IslandSettings.blockedApps.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val installed by produceState<List<AppEntry>?>(null) { value = withContext(Dispatchers.IO) { loadApps(context) } }
    val entries = remember(installed, blocked, query) {
        val known = installed ?: return@remember null
        // A blocked app that has been removed stays in the list, so that it can be allowed again.
        val names = known.map { it.packageName }.toSet()
        (known + (blocked - names).sorted().map { AppEntry(it, it) })
            .filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
    }
    Column(Modifier.fillMaxSize().background(colors.background)) {
        ChatyAppBar(title = stringResource(R.string.isl_apps_title), onBack = onBack)
        ChatyTaskField(value = query, onValueChange = { query = it }, placeholder = stringResource(R.string.apps_search_hint),
            leadingIcon = { ChatyIcon(ChatyIconId.search, size = 20.dp, color = colors.foregroundSecondary) },
            imeAction = ImeAction.Search, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.apps_blocked_count, blocked.size), Modifier.weight(1f), color = colors.foregroundSecondary, fontSize = 13.sp)
            ChatyTextButton(onClick = { IslandSettings.blockedApps.value = emptySet(); IslandSettings.save() }, label = stringResource(R.string.apps_allow_all))
            ChatyTextButton(onClick = {
                IslandSettings.blockedApps.value = blocked + entries.orEmpty().map { it.packageName }
                IslandSettings.save()
            }, label = stringResource(R.string.apps_block_all))
        }
        when {
            entries == null -> Centered(stringResource(R.string.isl_apps_loading))
            entries.isEmpty() -> Centered(stringResource(R.string.apps_empty))
            else -> LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                itemsIndexed(entries, key = { _, app -> app.packageName }) { index, app ->
                    Box(Modifier.padding(bottom = form.groupGap)
                        .clip(form.tileShape(first = index == 0, last = index == entries.lastIndex)).background(chatyTileColor())) {
                        GbSettingRow(title = app.label, iconContent = { AppIcon(app.packageName) },
                            switchValue = app.packageName !in blocked, onSwitchChanged = { IslandSettings.setBlocked(app.packageName, !it) })
                    }
                }
                item(key = "note") { IslandNote(stringResource(R.string.isl_apps_note)) }
            }
        }
    }
}

@Composable
private fun Centered(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = LocalAppColors.current.foregroundSecondary, fontSize = 15.sp) }
}

@Composable
private fun AppIcon(packageName: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(icons.get(packageName), packageName) {
        if (value == null) value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(width = 96, height = 96).asImageBitmap() }
                .getOrNull()?.also { icons.put(packageName, it) }
        }
    }
    val bitmap = icon
    if (bitmap != null) Image(bitmap, null, Modifier.size(28.dp))
    else ChatyIcon(ChatyIconId.devices, size = 20.dp, color = LocalAppColors.current.foregroundSecondary)
}

private fun loadApps(context: Context): List<AppEntry> {
    val packages = context.packageManager
    val launchers = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packages.queryIntentActivities(launchers, PackageManager.MATCH_ALL)
        .map { it.activityInfo.packageName }.distinct().filter { it != context.packageName }
        .mapNotNull { name -> runCatching { AppEntry(name, packages.getApplicationLabel(packages.getApplicationInfo(name, 0)).toString()) }.getOrNull() }
        .sortedBy { it.label.lowercase() }
}

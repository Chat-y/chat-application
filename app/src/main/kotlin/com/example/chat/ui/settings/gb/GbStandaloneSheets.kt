package com.example.chat.ui.settings.gb

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ServiceLocator
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Clean up: removes only old compressed image copies made by Chaty. */
@Composable
fun GbWasteCleaningSheetContent(onDismissSheet: () -> Unit, toast: (String) -> Unit) {
    val theme = ServiceLocator.themeController.globalTheme
    val colors = LocalAppColors.current
    val accent = Color(theme.accentColor)
    val fs = theme.fontScale.toFloat()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
            Text("Clean up old files", color = Color(theme.primaryTextColor), fontSize = (18f * fs).sp, fontWeight = FontWeight.W700)
            Spacer(Modifier.height(10.dp))
            Text("Removes shrunken image copies older than 24 hours. Your chats, voice notes, unsent media and profile photos are kept.", color = Color(theme.secondaryTextColor), fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            val stats by produceState<Result<GbSettingsLogic.CacheStats>?>(null) {
                value = withContext(Dispatchers.IO) { runCatching { GbSettingsLogic.scanExpiredCompressedImages(context.cacheDir) } }
            }
            val r = stats
            when {
                r == null -> Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                r.isFailure -> Text("Could not read the temporary files on this device.", color = Color(theme.secondaryTextColor))
                else -> {
                    val st = r.getOrThrow()
                    Row(
                        Modifier.fillMaxWidth().background(colors.primary.copy(alpha = 0.08f), RoundedCornerShape(14.dp)).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {

                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.clean, size = 28.dp, color = accent)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Old image copies", fontWeight = FontWeight.Bold, color = Color(theme.primaryTextColor))
                            Text("${st.count} ${if (st.count == 1) "file" else "files"} \u2022 ${GbSettingsLogic.formatCacheSize(st.bytes)}", fontSize = 12.sp, color = Color(theme.secondaryTextColor))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = colors.onPrimary),
                        enabled = st.count != 0,
                        onClick = {
                            // The sheet owns this scope, so it closes only after the files are gone.
                            scope.launch {
                                val removed = withContext(Dispatchers.IO) { GbSettingsLogic.cleanExpiredCompressedImages(context.cacheDir) }
                                toast("Removed ${removed.count} old ${if (removed.count == 1) "file" else "files"}, ${GbSettingsLogic.formatCacheSize(removed.bytes)}.")
                                onDismissSheet()
                            }
                        },
                    ) {

                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.deleteSweep, size = 20.dp, color = if (st.count != 0) colors.onPrimary else colors.disabledForeground)
                        Spacer(Modifier.width(8.dp))
                        Text(if (st.count == 0) "Nothing to clean" else "Remove ${st.count} ${if (st.count == 1) "file" else "files"}")
                    }
                }
            }
}

/** Standalone host: Dart showModalBottomSheet(surfaceColor, top radius 24). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GbStandaloneSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val theme = ServiceLocator.themeController.globalTheme
    ModalBottomSheet(dragHandle = { com.example.chat.ui.kit.ChatySheetGrabber() }, tonalElevation = 0.dp,
        onDismissRequest = onDismiss,
        containerColor = Color(theme.surfaceColor),
        shape = com.example.chat.ui.kit.ChatyModalShape,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp)) { content() }
    }
}

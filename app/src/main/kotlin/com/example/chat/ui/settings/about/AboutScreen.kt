package com.example.chat.ui.settings.about

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ServiceLocator
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.kit.ChatyPredictiveBackHandler
import com.example.chat.ui.kit.ChatyPredictiveBackSurface
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.kit.ConnectedGroup
import com.example.chat.ui.kit.ConnectedGroupHeading
import com.example.chat.ui.settings.ChatyLicenseData
import com.example.chat.ui.settings.ChatySettingsPage
import com.example.chat.ui.settings.ChatyShareService
import com.example.chat.ui.settings.appicon.ChatyBrandMark
import com.example.chat.ui.settings.developer.DeveloperMode
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalChatyForm
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AboutPage { Main, Licences, Policy }

private data class AppVersion(val name: String, val build: String)

private fun readAppVersion(context: Context): AppVersion = try {
    val info = if (Build.VERSION.SDK_INT >= 33) context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    else @Suppress("DEPRECATION") context.packageManager.getPackageInfo(context.packageName, 0)
    val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    AppVersion(info.versionName ?: "Unknown", code.toString())
} catch (_: Exception) { AppVersion("Unknown", "Unknown") }

/** About: who made this build, which one it is, and the legal pages. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(AboutPage.Main) }
    var licence by rememberSaveable { mutableStateOf<String?>(null) }
    ChatyPredictiveBackSurface(resetKey = page to licence) {
        ChatyPredictiveBackHandler(enabled = page != AboutPage.Main) { if (licence != null) licence = null else page = AboutPage.Main }
        when (page) {
            AboutPage.Main -> AboutMain(onBack, onLicences = { page = AboutPage.Licences }, onPolicy = { page = AboutPage.Policy })
            AboutPage.Policy -> PrivacyPolicyScreen(onBack = { page = AboutPage.Main })
            AboutPage.Licences -> LicencesPage(licence, onOpen = { licence = it }, onBack = { if (licence != null) licence = null else page = AboutPage.Main })
        }
    }
}

@Composable
private fun AboutMain(onBack: () -> Unit, onLicences: () -> Unit, onPolicy: () -> Unit) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val version = remember { readAppVersion(context) }
    val lockService = ServiceLocator.localLockService
    var taps by remember { mutableIntStateOf(0) }
    // Null while no question is open; otherwise whether the phone's own lock can confirm it.
    var confirmWithPhoneLock by remember { mutableStateOf<Boolean?>(null) }
    var confirming by remember { mutableStateOf(false) }

    fun say(message: String) { scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(message) } }
    // A pause starts the count again, so stray taps never add up.
    LaunchedEffect(taps) { if (taps > 0) { delay(4_000); taps = 0 } }

    fun onVersionTap() {
        if (DeveloperMode.enabled) { say("Developer options are already on."); return }
        if (confirming || confirmWithPhoneLock != null) return
        taps += 1
        if (taps >= DeveloperMode.TAPS_TO_UNLOCK) {
            taps = 0
            confirming = true
            scope.launch {
                try { confirmWithPhoneLock = lockService.canUseDeviceCredential() } finally { confirming = false }
            }
        }
    }
    fun unlock(withPhoneLock: Boolean) {
        confirmWithPhoneLock = null
        if (confirming) return
        confirming = true
        scope.launch {
            try {
                val allowed = !withPhoneLock || lockService.authenticateDeviceCredential("Confirm it's you to turn on developer options")
                if (allowed) {
                    DeveloperMode.set(context, true)
                    say("Developer options are on. Find them at the end of Settings.")
                } else say("Nothing changed. Your phone's screen lock was not confirmed.")
            } catch (cancelled: CancellationException) { throw cancelled }
            finally { confirming = false }
        }
    }

    Box(Modifier.fillMaxSize()) {
        ChatySettingsPage("About", onBack = onBack) {
            Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(88.dp).background(colors.primary.copy(alpha = 0.15f), LocalChatyForm.current.wellShape(88.dp)),
                    contentAlignment = Alignment.Center,
                ) { ChatyBrandMark(size = 48.dp) }
                Spacer(Modifier.height(16.dp))
                Text("Chaty", color = colors.foreground, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.W800, letterSpacing = (-0.5).sp)
                Text("Messaging, calls and tasks", Modifier.padding(top = 4.dp, start = 24.dp, end = 24.dp), color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
            }
            ConnectedGroupHeading("This version")
            ConnectedGroup {
                AboutRow(ChatyIconId.info, "Version ${version.name}", "Build ${version.build}", trailing = {
                    DeveloperMode.hintFor(taps)?.let { hint ->
                        Text(hint, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.W600)
                    }
                }, onTap = ::onVersionTap)
                AboutText("Chats and group chats", "They travel over a secure connection (HTTPS), but are not end-to-end encrypted in this version. The Chaty service can read them.")
                // Last problem report (owner, 2026-12-25): copy the report of the last crash or freeze any time.
                val aboutContext = androidx.compose.ui.platform.LocalContext.current
                val latestReport = remember { com.example.chat.ui.kit.ChatyCrashReport.latest(aboutContext) }
                AboutRow(ChatyIconId.copy, "Copy last problem report",
                    if (latestReport == null) "No crash or freeze recorded on this phone" else latestReport.lineSequence().drop(1).firstOrNull().orEmpty().removePrefix("Time: ")) {
                    if (latestReport != null) {
                        aboutContext.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText("Chaty problem report", latestReport))
                        android.widget.Toast.makeText(aboutContext, "Report copied", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            ConnectedGroupHeading("Legal")
            ConnectedGroup {
                AboutRow(ChatyIconId.shield, "Privacy policy", "How your information is handled", onTap = onPolicy)
                AboutRow(ChatyIconId.document, "Open-source licences", "Software, fonts and artwork used in Chaty", onTap = onLicences)
            }
            ConnectedGroupHeading("Spread the word")
            ConnectedGroup {
                AboutRow(ChatyIconId.share, "Share Chaty", "Send a friend the download link", onTap = { ChatyShareService.shareApp(context) { say(it) } })
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
        com.example.chat.ui.kit.ChatyNoticeHost(snackbar)
    }

    confirmWithPhoneLock?.let { phoneLock ->
        ChatyConfirmationDialog(
            onDismissRequest = { confirmWithPhoneLock = null },
            title = { Text("Turn on developer options?") },
            text = {
                Text(
                    "This adds advanced controls to Settings. Some affect other people or keep extra copies of messages. Nothing is switched on for you." +
                        if (phoneLock) "\n\nNext, Android will ask for your phone's screen lock." else "",
                )
            },
            dismissButton = { ChatyTextButton(onClick = { confirmWithPhoneLock = null }, label = "Cancel") },
            confirmButton = { ChatyTextButton(onClick = { unlock(phoneLock) }, label = if (phoneLock) "Continue" else "Turn on") },
        )
    }
}

@Composable
private fun AboutRow(icon: ChatyIconId, title: String, subtitle: String, trailing: (@Composable () -> Unit)? = null, onTap: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(colors.primary.copy(alpha = 0.15f), LocalChatyForm.current.wellShape(44.dp)), contentAlignment = Alignment.Center) {
            ChatyIcon(icon, size = 22.dp, color = colors.primary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.W600)
            Text(subtitle, Modifier.padding(top = 2.dp), color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) trailing() else ChatyIcon(ChatyIconId.chevronRight, size = 18.dp, color = colors.foregroundSecondary)
    }
}

/** A heading and a paragraph as one tile. */
@Composable
internal fun AboutText(title: String, body: String) {
    val colors = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(title, color = colors.foreground, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.W700)
        Text(body, Modifier.padding(top = 4.dp), color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

/** Licence files shipped next to the fonts and artwork they cover. */
private val licenceFolders = listOf("font-licenses", "licenses")

private fun bundledLicences(context: Context): List<String> = licenceFolders.flatMap { folder ->
    context.assets.list(folder).orEmpty().filter { it.endsWith(".txt") }.map { "$folder/$it" }
} + context.assets.list("emoji").orEmpty().filter { it.startsWith("LICENSE") || it.startsWith("NOTICE") }.map { "emoji/$it" }

private fun licenceTitle(id: String): String {
    if (!id.endsWith(".txt")) return id
    val name = id.substringAfterLast('/').removeSuffix(".txt").removePrefix("OFL-").removePrefix("LICENSE-").removeSuffix("-LICENSE")
        .replaceFirstChar { it.uppercaseChar() }
    return when {
        id.startsWith("font-licenses/") -> "$name font"
        id.startsWith("emoji/") -> "Emoji artwork: $name"
        else -> name
    }
}

@Composable
private fun LicencesPage(selected: String?, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    if (selected != null) {
        val text by produceState<String?>(null, selected) {
            value = withContext(Dispatchers.IO) {
                try {
                    ChatyLicenseData.entries.firstOrNull { it.packageName == selected }?.licenseTexts?.joinToString("\n\n")
                        ?: context.assets.open(selected).bufferedReader().use { it.readText() }
                } catch (_: Exception) { "This licence text could not be opened." }
            }
        }
        ChatySettingsPage(licenceTitle(selected), onBack = onBack) {
            SelectionContainer {
                Text(text ?: "Opening…", Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp), color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        return
    }
    val files by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) { try { bundledLicences(context) } catch (_: Exception) { emptyList() } }
    }
    ChatySettingsPage("Open-source licences", onBack = onBack) {
        if (files.isNotEmpty()) {
            ConnectedGroupHeading("Fonts, icons and artwork")
            ConnectedGroup { files.forEach { LicenceRow(licenceTitle(it)) { onOpen(it) } } }
        }
        ConnectedGroupHeading("Software")
        ConnectedGroup { ChatyLicenseData.entries.forEach { entry -> LicenceRow(entry.packageName) { onOpen(entry.packageName) } } }
        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
}

@Composable
private fun LicenceRow(title: String, onTap: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), color = colors.foreground, fontSize = 15.sp, lineHeight = 20.sp)
        Spacer(Modifier.width(8.dp))
        ChatyIcon(ChatyIconId.chevronRight, size = 18.dp, color = colors.foregroundSecondary)
    }
}

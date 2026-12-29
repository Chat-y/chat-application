package com.example.chat.ui.settings.backup

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.chat.ServiceLocator
import com.example.chat.data.backup.CloudBackupClient
import com.example.chat.data.backup.CloudBackupCrypto
import com.example.chat.data.backup.CloudBackupManager
import com.example.chat.data.backup.CloudBackupSettings
import com.example.chat.data.backup.CloudBackupWorker
import com.example.chat.ui.settings.SettingsPage
import com.example.chat.ui.settings.SettingsSection
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/**
 * Settings > Backup and restore > Chat backup (owner, 2026-12-29). End-to-end encrypted backup of chats to the
 * Chaty server, like WhatsApp's encrypted backup: back up now, last backup time and size, how often, videos, Wi-Fi
 * only, the password or 64-digit key, restore and delete.
 */
@Composable
fun CloudBackupScreen(onBack: () -> Unit, onMessage: (String) -> Unit = {}) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val settings = remember { CloudBackupSettings(context) }
    val ns = remember { CloudBackupManager.currentNamespace() }
    val state by CloudBackupManager.state.collectAsState()
    var rev by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") rev
    var showSetup by remember { mutableStateOf(false) }
    var showFrequency by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var restoreMeta by remember { mutableStateOf<CloudBackupClient.Meta?>(null) }
    var checking by remember { mutableStateOf(false) }
    var serverMeta by remember { mutableStateOf<CloudBackupClient.Meta?>(null) }

    LaunchedEffect(ns, rev) {
        if (ns != null) serverMeta = runCatching { CloudBackupManager.latestBackup() }.getOrNull()
    }
    LaunchedEffect(state) {
        val s = state
        if (s is CloudBackupManager.State.Finished) {
            onMessage(s.message)
            CloudBackupManager.resetFinished()
            rev++
        }
    }

    SettingsPage(title = "Chat backup", onBack = onBack) {
        if (ns == null) {
            SettingsSection(title = null, description = "Sign in to back up your chats.") {}
            return@SettingsPage
        }
        val protection = settings.protection(ns)
        val lastAt = settings.lastBackupAtMs(ns).takeIf { it > 0 }
        val serverAt = serverMeta?.completedAt
        val working = state as? CloudBackupManager.State.Working

        SettingsSection(
            title = null,
            description = "Your messages and chats are encrypted on this phone before they are uploaded, so nobody else, " +
                "not even Chaty, can read them. You need your password or 64-digit key to restore. If you lose it, " +
                "the backup cannot be opened.",
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Last backup", color = colors.foregroundSecondary, fontSize = 13.sp)
                Text(
                    when {
                        lastAt != null -> formatTime(lastAt)
                        serverAt != null -> "On the server: $serverAt"
                        else -> "Never"
                    },
                    color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.W600,
                )
                val size = settings.lastBackupBytes(ns).takeIf { it > 0 } ?: serverMeta?.sizeBytes
                if (size != null && size > 0) {
                    Text("Size: ${android.text.format.Formatter.formatShortFileSize(context, size)}",
                        color = colors.foregroundSecondary, fontSize = 13.sp)
                }
                settings.lastError(ns)?.let {
                    Spacer(Modifier.height(4.dp))
                    Text("Last attempt failed: $it", color = colors.error, fontSize = 12.sp)
                }
                if (working != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(working.stage + if (working.total > 0) " ${(working.done * 100 / working.total).coerceIn(0, 100)}%" else "…",
                        color = colors.foreground, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    if (working.total > 0) LinearProgressIndicator(progress = { working.done.toFloat() / working.total }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    enabled = protection != null && working == null,
                    onClick = {
                        CloudBackupWorker.runNow(context, ns)
                        onMessage("Backup started. It continues if you leave this screen.")
                    },
                ) { Text("Back up now") }
                if (protection == null) {
                    Spacer(Modifier.height(4.dp))
                    Text("Set up a password or key below first.", color = colors.foregroundSecondary, fontSize = 12.sp)
                }
            }
        }

        SettingsSection(title = "End-to-end encryption") {
            com.example.chat.ui.kit.GbSettingRow(
                title = if (protection == null) "Set up password or key" else "Change password or key",
                subtitle = when (protection) {
                    "password" -> "Protected with a password"
                    "key" -> "Protected with a 64-digit key"
                    else -> "Required before the first backup"
                },
                icon = Icons.Rounded.Key,
                onTap = { if (working == null) showSetup = true },
                showChevron = true,
            )
        }

        SettingsSection(title = "Settings") {
            val freq = settings.frequency(ns)
            com.example.chat.ui.kit.GbSettingRow(
                title = "Back up automatically",
                subtitle = freq.label + if (freq != CloudBackupSettings.Frequency.OFF && protection == null) " (waiting for a password or key)" else "",
                icon = Icons.Rounded.Schedule,
                onTap = { showFrequency = true },
                showChevron = true,
            )
            com.example.chat.ui.kit.GbSettingRow(
                title = "Include videos",
                subtitle = "Photos, voice messages and documents saved on this phone are always included",
                icon = Icons.Rounded.Videocam,
                switchValue = settings.includeVideos(ns),
                onSwitchChanged = { settings.setIncludeVideos(ns, it); rev++ },
            )
            com.example.chat.ui.kit.GbSettingRow(
                title = "Wi-Fi only",
                subtitle = "Automatic backups wait for Wi-Fi. \"Back up now\" uses any connection.",
                icon = Icons.Rounded.Wifi,
                switchValue = settings.wifiOnly(ns),
                onSwitchChanged = { settings.setWifiOnly(ns, it); CloudBackupWorker.schedule(context, ns); rev++ },
            )
        }

        SettingsSection(title = "On the server") {
            com.example.chat.ui.kit.GbSettingRow(
                title = "Restore chats",
                subtitle = serverMeta?.let { describe(context, it) } ?: "Brings back your chats from the newest backup",
                icon = Icons.Rounded.CloudDownload,
                onTap = {
                    if (working == null && !checking) {
                        checking = true
                        scope.launch {
                            val meta = runCatching { CloudBackupManager.latestBackup() }
                            checking = false
                            meta.onSuccess { if (it == null) onMessage("There is no backup on the server yet.") else restoreMeta = it }
                                .onFailure { onMessage("Could not check for a backup: ${it.message ?: "no connection"}") }
                        }
                    }
                },
                showChevron = true,
            )
            com.example.chat.ui.kit.GbSettingRow(
                title = "Delete backup",
                subtitle = "Removes the backup from the server. Chats on this phone are not touched.",
                icon = Icons.Rounded.DeleteForever,
                onTap = { if (working == null) showDelete = true },
            )
        }
    }

    if (showSetup && ns != null) {
        ProtectionSetupDialog(
            onDismiss = { showSetup = false },
            onSaved = { msg ->
                showSetup = false
                onMessage(msg)
                CloudBackupWorker.schedule(context, ns)
                rev++
            },
        )
    }
    if (showFrequency && ns != null) {
        AlertDialog(
            onDismissRequest = { showFrequency = false },
            title = { Text("Back up automatically") },
            text = {
                Column {
                    CloudBackupSettings.Frequency.entries.forEach { f ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                settings.setFrequency(ns, f)
                                CloudBackupWorker.schedule(context, ns)
                                showFrequency = false
                                rev++
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.frequency(ns) == f, onClick = null)
                            Spacer(Modifier.padding(start = 8.dp))
                            Text(f.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFrequency = false }) { Text("Close") } },
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete the backup?") },
            text = { Text("The backup on the server is deleted for good. Chats on this phone stay.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    scope.launch {
                        when (val r = CloudBackupManager.deleteBackup(context)) {
                            is CloudBackupManager.Outcome.Ok -> onMessage(r.message)
                            is CloudBackupManager.Outcome.Failed -> onMessage(r.message)
                            CloudBackupManager.Outcome.WrongKey -> Unit
                        }
                        rev++
                    }
                }) { Text("Delete", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } },
        )
    }
    restoreMeta?.let { meta ->
        CloudRestoreDialog(meta = meta, onDismiss = { restoreMeta = null }, onRestored = { msg -> restoreMeta = null; onMessage(msg); rev++ })
    }
}

internal fun formatTime(ms: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(ms))

internal fun describe(context: Context, meta: CloudBackupClient.Meta): String {
    val parts = mutableListOf<String>()
    meta.completedAt?.let { iso ->
        val ms = runCatching { java.time.Instant.parse(iso).toEpochMilli() }.getOrNull()
        parts += if (ms != null) formatTime(ms) else iso
    }
    parts += android.text.format.Formatter.formatShortFileSize(context, meta.sizeBytes)
    meta.messageCount?.let { parts += "$it messages" }
    return parts.joinToString(" · ")
}

/** Choose a password (twice) or generate a 64-digit key and confirm it was saved somewhere safe. */
@Composable
private fun ProtectionSetupDialog(onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var useKey by remember { mutableStateOf(false) }
    var pass1 by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    val generated = remember { CloudBackupCrypto.generateRecoveryKey() }
    var savedKey by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Protect your backup") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.clickable { useKey = false }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !useKey, onClick = { useKey = false }); Text("Password")
                    }
                    Row(Modifier.clickable { useKey = true }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = useKey, onClick = { useKey = true }); Text("64-digit key")
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (!useKey) {
                    Text("Chaty never sees this password and cannot reset it. Without it the backup cannot be restored.",
                        color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = pass1, onValueChange = { pass1 = it; error = null }, singleLine = true,
                        label = { Text("Password (8+ characters, with a letter)") },
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = pass2, onValueChange = { pass2 = it; error = null }, singleLine = true,
                        label = { Text("Repeat password") },
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                } else {
                    Text("Write this key down or keep it in a password manager. Anyone with it can open your backup; without it nobody can.",
                        color = colors.foregroundSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(CloudBackupCrypto.formatRecoveryKey(generated), fontFamily = FontFamily.Monospace, fontSize = 15.sp,
                        lineHeight = 22.sp, color = colors.foreground)
                    TextButton(onClick = { copySensitive(context, generated) }) { Text("Copy key") }
                    Row(Modifier.clickable { savedKey = !savedKey }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = savedKey, onCheckedChange = { savedKey = it })
                        Text("I saved this key somewhere safe", fontSize = 14.sp)
                    }
                }
                error?.let { Spacer(Modifier.height(6.dp)); Text(it, color = colors.error, fontSize = 12.sp) }
                if (busy) { Spacer(Modifier.height(8.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && (if (useKey) savedKey else pass1.isNotEmpty() && pass2.isNotEmpty()),
                onClick = save@{
                    val secret: CharArray
                    if (useKey) {
                        secret = generated.toCharArray()
                    } else {
                        val problem = CloudBackupCrypto.passwordProblem(pass1.toCharArray())
                        if (problem != null) { error = problem; return@save }
                        if (pass1 != pass2) { error = "The passwords do not match."; return@save }
                        secret = pass1.toCharArray()
                    }
                    busy = true
                    ServiceLocator.appScope.launch {
                        val r = CloudBackupManager.setUpProtection(context, secret, if (useKey) "key" else "password")
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            busy = false
                            when (r) {
                                is CloudBackupManager.Outcome.Ok -> { pass1 = ""; pass2 = ""; onSaved(r.message) }
                                is CloudBackupManager.Outcome.Failed -> error = r.message
                                CloudBackupManager.Outcome.WrongKey -> Unit
                            }
                        }
                    }
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun copySensitive(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText("Chaty backup key", text)
    // Keeps the key out of the clipboard preview on Android 13+.
    if (Build.VERSION.SDK_INT >= 24) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= 33) android.content.ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
    }
    cm.setPrimaryClip(clip)
}

/** Asks for the password or 64-digit key and restores [meta]. A wrong secret fails at once, before any download. */
@Composable
fun CloudRestoreDialog(meta: CloudBackupClient.Meta, onDismiss: () -> Unit, onRestored: (String) -> Unit, skipLabel: String = "Cancel") {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val state by CloudBackupManager.state.collectAsState()
    var secret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val isKey = meta.protection == "key"
    val working = state as? CloudBackupManager.State.Working
    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, dismissOnClickOutside = false),
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Restore your chats") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("Backup found: ${describe(context, meta)}", color = colors.foregroundSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = secret, onValueChange = { secret = it; error = null }, enabled = !busy,
                    singleLine = !isKey,
                    label = { Text(if (isKey) "Your 64-digit key" else "Backup password") },
                    visualTransformation = if (isKey) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (isKey) KeyboardType.Number else KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Spacer(Modifier.height(6.dp)); Text(it, color = colors.error, fontSize = 12.sp) }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    val w = working
                    Text(if (w == null) "Working…" else w.stage + if (w.total > 0) " ${(w.done * 100 / w.total).coerceIn(0, 100)}%" else "…", fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    if (w != null && w.total > 0) LinearProgressIndicator(progress = { w.done.toFloat() / w.total }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(enabled = !busy && secret.isNotBlank(), onClick = restore@{
                if (isKey && CloudBackupCrypto.normalizeRecoveryKey(secret) == null) {
                    error = "The key has 64 digits. Check it and try again."
                    return@restore
                }
                busy = true
                val typed = secret.toCharArray()
                ServiceLocator.appScope.launch {
                    val r = CloudBackupManager.restore(context, meta, typed)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        busy = false
                        when (r) {
                            is CloudBackupManager.Outcome.Ok -> { secret = ""; CloudBackupManager.resetFinished(); onRestored(r.message) }
                            CloudBackupManager.Outcome.WrongKey -> error = if (isKey) "That key is not correct. Nothing was downloaded." else "Wrong password. Try again."
                            is CloudBackupManager.Outcome.Failed -> { CloudBackupManager.resetFinished(); error = r.message }
                        }
                    }
                }
            }) { Text("Restore") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(skipLabel) } },
    )
}

/**
 * Shown once per account on this phone, on the chat list after sign-in, when the server holds a backup and the phone
 * holds fewer messages than the backup (a new phone or a fresh install). Skipping keeps the offer in Settings.
 */
@Composable
fun CloudRestorePrompt() {
    val context = LocalContext.current
    val ns = CloudBackupManager.currentNamespace() ?: return
    var meta by remember(ns) { mutableStateOf<CloudBackupClient.Meta?>(null) }
    LaunchedEffect(ns) {
        val settings = CloudBackupSettings(context)
        if (settings.restoreOffered(ns)) return@LaunchedEffect
        kotlinx.coroutines.delay(2_000)  // let the first chat list load
        if (CloudBackupManager.currentNamespace() != ns) return@LaunchedEffect
        val found = runCatching { CloudBackupManager.latestBackup() }.getOrNull() ?: return@LaunchedEffect
        if (ServiceLocator.apiBackend.localMessageCount() >= (found.messageCount ?: Int.MAX_VALUE)) {
            settings.markRestoreOffered(ns)
            return@LaunchedEffect
        }
        meta = found
    }
    meta?.let { m ->
        CloudRestoreDialog(
            meta = m,
            skipLabel = "Skip",
            onDismiss = {
                CloudBackupSettings(context).markRestoreOffered(ns)
                meta = null
                android.widget.Toast.makeText(context, "You can restore later in Settings > Backup and restore > Chat backup.",
                    android.widget.Toast.LENGTH_LONG).show()
            },
            onRestored = { msg ->
                meta = null
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
            },
        )
    }
}

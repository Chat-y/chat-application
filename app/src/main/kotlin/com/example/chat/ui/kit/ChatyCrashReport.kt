package com.example.chat.ui.kit

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/**
 * When Chaty closes unexpectedly, the reason is kept on this phone only (never sent anywhere). Next time the app
 * opens it says so once, with a button to copy the report, so the owner can pass it on and the cause can be fixed.
 */
object ChatyCrashReport {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val trace = android.util.Log.getStackTraceString(error).take(16_000)
                val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
                File(app.filesDir, KEEP).writeText(
                    "Chaty ${version ?: ""} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" +
                        "Time: ${java.util.Date()}\nThread: ${thread.name}\n\n$trace",
                )
                File(app.filesDir, FILE).writeText(
                    "Chaty ${version ?: ""} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" +
                        "Time: ${java.util.Date()}\nThread: ${thread.name}\n\n$trace",
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun pending(context: Context): String? = runCatching { File(context.filesDir, FILE).takeIf { it.exists() }?.readText() }.getOrNull()
    fun clear(context: Context) { runCatching { File(context.filesDir, FILE).delete() } }

    /** The latest report, kept after the alert is dismissed so Settings > About can copy it later. */
    fun latest(context: Context): String? = runCatching { File(context.filesDir, KEEP).takeIf { it.exists() }?.readText() }.getOrNull()
    private const val KEEP = "latest_problem.txt"

    /**
     * Freezes too (owner, 2026-12-25: the app hung and closed, and no report appeared). Android closes an app that
     * stops responding without an error reaching the app, so the crash catcher never runs. On Android 11 and later the
     * system keeps a record of why the app last ended, with the frozen threads for a freeze. This reads that record
     * on the next start and turns a freeze or a native crash into the same report.
     */
    fun collectExitReasons(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < 30) return
        runCatching {
            val app = context.applicationContext
            val prefs = app.getSharedPreferences("chaty_crash_report", Context.MODE_PRIVATE)
            val seen = prefs.getLong("lastExitSeen", 0L)
            val am = app.getSystemService(android.app.ActivityManager::class.java) ?: return
            val reasons = am.getHistoricalProcessExitReasons(app.packageName, 0, 5)
            val newest = reasons.maxOfOrNull { it.timestamp } ?: return
            prefs.edit().putLong("lastExitSeen", newest).apply()
            // First run with this code: only exits from the last 30 minutes are news (that catches the freeze that led to
            // installing this build).
            val since = if (seen == 0L) System.currentTimeMillis() - 30 * 60_000L else seen
            val exit = reasons.filter { it.timestamp > since }.firstOrNull {
                it.reason == android.app.ApplicationExitInfo.REASON_ANR || it.reason == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    (it.reason == android.app.ApplicationExitInfo.REASON_CRASH && !File(app.filesDir, FILE).exists())
            } ?: return
            val kind = when (exit.reason) {
                android.app.ApplicationExitInfo.REASON_ANR -> "Not responding (the app froze and Android closed it)"
                android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash"
                else -> "Crash"
            }
            val trace = runCatching { exit.traceInputStream?.bufferedReader()?.use { r -> r.readText() } }.getOrNull()
                ?.let { full -> // The main thread first, since a freeze is almost always there.
                    val main = full.indexOf("\"main\"")
                    (if (main >= 0) full.substring(main) else full).take(14_000)
                }.orEmpty()
            val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
            val text = "Chaty ${version ?: ""} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" +
                "Time: ${java.util.Date(exit.timestamp)}\n$kind\n${exit.description.orEmpty()}\n\n$trace"
            File(app.filesDir, FILE).writeText(text)
            File(app.filesDir, KEEP).writeText(text)
        }
    }
}

@Composable
fun ChatyCrashReportDialog() {
    val context = LocalContext.current
    var report by remember { mutableStateOf(ChatyCrashReport.pending(context)) }
    val text = report ?: return
    AlertDialog(
        onDismissRequest = { ChatyCrashReport.clear(context); report = null },
        shape = ChatyModalShape,
        title = { Text("Chaty closed unexpectedly") }, // also used for freezes
        text = {
            Column {
                Text("Here is what went wrong last time. Copy it and send it to the developer so it can be fixed. It stays on this phone unless you share it.")
                Text(text.lineSequence().take(14).joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                    modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                clip?.setPrimaryClip(android.content.ClipData.newPlainText("Chaty crash report", text))
                ChatyCrashReport.clear(context); report = null
                android.widget.Toast.makeText(context, "Report copied", android.widget.Toast.LENGTH_SHORT).show()
            }) { Text("Copy report") }
        },
        dismissButton = { TextButton(onClick = { ChatyCrashReport.clear(context); report = null }) { Text("Dismiss") } },
    )
}

package com.example.chat.ui.onboarding

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/** Remembers that Chaty has asked for notifications once. Same key and store file as before, so a person
 *  who was asked already is not asked again. */
object NotificationEducationStore {
    private const val PREFS_FILE = "FlutterSharedPreferences"
    private const val KEY = "chaty_notif_education_shown"

    fun isShown(context: Context): Boolean = try {
        context.applicationContext
            .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY, false)
    } catch (_: Exception) {
        false
    }

    fun markShown(context: Context) {
        try {
            context.applicationContext
                .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, true).apply()
        } catch (_: Exception) {
        }
    }
}

/**
 * Asks Android for the notification permission the first time someone reaches the chats, with the
 * system's own dialog and nothing of Chaty's in front of it. If the system has stopped asking, a short
 * note offers Settings. Renders nothing else.
 */
@Composable
fun NotificationPermissionRequest(
    modifier: Modifier = Modifier,
    onCompleted: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val requestPermission = rememberPermissionRequester { _, permanentlyDenied ->
        NotificationEducationStore.markShown(context)
        onCompleted()
        if (permanentlyDenied) scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "Notifications are turned off in system settings.",
                actionLabel = "Settings",
            )
            if (result == SnackbarResult.ActionPerformed) ChatyPermissions.openAppSettings(context)
        }
    }
    LaunchedEffect(Unit) {
        if (NotificationEducationStore.isShown(context)) return@LaunchedEffect
        if (ChatyPermissions.isGranted(context, ChatyPermissions.notification)) {
            NotificationEducationStore.markShown(context)
            return@LaunchedEffect
        }
        requestPermission(ChatyPermissions.notification)
    }
    Box(modifier) { com.example.chat.ui.kit.ChatyNoticeHost(snackbarHostState) }
}

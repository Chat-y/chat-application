package com.example.chat.island.core

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.chat.R
import com.example.chat.ui.kit.ChatyActionButton
import com.example.chat.ui.kit.ChatyConfirmationDialog
import com.example.chat.ui.kit.ChatyTextButton
import com.example.chat.ui.theme.LocalAppColors

/** Sensitive access that is explained in full before Android's own settings open. */
enum class IslandPermissionAccess(@StringRes val title: Int, @StringRes val explanation: Int) {
    Accessibility(R.string.isl_perm_a11y_title, R.string.isl_perm_a11y_disclosure),
    Notifications(R.string.isl_perm_listener_title, R.string.isl_perm_listener_disclosure);

    fun open(context: Context) {
        val opened = when (this) {
            Accessibility -> Perms.openAccessibilitySettings(context)
            Notifications -> Perms.openListenerSettings(context)
        }
        if (!opened) Toast.makeText(context, R.string.isl_settings_unavailable, Toast.LENGTH_LONG).show()
    }
}

@Composable
fun IslandPermissionDisclosure(access: IslandPermissionAccess, onContinue: () -> Unit, onDismiss: () -> Unit) {
    val colors = LocalAppColors.current
    ChatyConfirmationDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(access.title), color = colors.foreground) },
        text = { Text(stringResource(access.explanation), color = colors.foregroundSecondary) },
        confirmButton = { ChatyActionButton(onClick = onContinue, label = stringResource(R.string.isl_open_settings)) },
        dismissButton = { ChatyTextButton(onClick = onDismiss, label = stringResource(R.string.isl_not_now)) },
    )
}

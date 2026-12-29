package com.example.chat.ui.calls

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * System Back (button or gesture) on the full call screen keeps the call and steps back into the app, exactly like
 * the chevron at the top: to the screen you were on, or to the chats when the call was opened from a notification
 * or the lock screen. The call never closes Chaty.
 *
 * Screens behind the call register their own Back handlers, often after the call screen opened (a chat opened from
 * a notification, a page re-created on a route change). An ordinary handler is then outranked and Back moved the
 * page behind the call instead. So on Android 13 and later the call screen takes Back at overlay priority, above
 * every page handler whatever their order; earlier versions re-register it on top each time the call screen opens.
 */
@Composable
internal fun CallScreenBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val latest by rememberUpdatedState(onBack)
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val activity = remember(context) { context.findActivity() }
        if (activity != null) {
            DisposableEffect(activity, enabled) {
                if (!enabled) return@DisposableEffect onDispose { }
                val callback = OnBackInvokedCallback { latest() }
                val dispatcher = activity.onBackInvokedDispatcher
                runCatching { dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback) }
                onDispose { runCatching { dispatcher.unregisterOnBackInvokedCallback(callback) } }
            }
            return
        }
    }
    val owner = LocalOnBackPressedDispatcherOwner.current ?: return
    val lifecycle = LocalLifecycleOwner.current
    val callback = remember { object : OnBackPressedCallback(false) { override fun handleOnBackPressed() { latest() } } }
    callback.isEnabled = enabled
    // Keyed on enabled: each time the call screen opens the callback is added again, so it is the newest one.
    DisposableEffect(owner, lifecycle, enabled) {
        if (enabled) owner.onBackPressedDispatcher.addCallback(lifecycle, callback)
        onDispose { callback.remove() }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

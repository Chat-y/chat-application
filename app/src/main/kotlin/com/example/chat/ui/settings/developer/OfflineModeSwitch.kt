package com.example.chat.ui.settings.developer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.chat.ServiceLocator
import com.example.chat.data.api.OfflineMode
import com.example.chat.domain.models.PresenceState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Turns [OfflineMode] on and off in a safe order and remembers it across restarts. */
object OfflineModeSwitch {
    private const val FILE = "chaty_offline_mode"
    private const val KEY = "on"
    var on by mutableStateOf(false)
        private set
    private var job: Job? = null

    /** Before the first request of a new process, so a restart stays offline. */
    fun restore(context: Context) {
        on = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)
        OfflineMode.on = on
    }

    fun set(context: Context, value: Boolean) {
        if (value == on) return
        on = value
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
        job?.cancel()
        job = ServiceLocator.appScope.launch {
            val api = ServiceLocator.apiBackend
            if (value) {
                // Last word to the server first; without it others see "online" until the server's own timeout.
                try { withTimeoutOrNull(2_000) { ServiceLocator.presenceService.setPresence(PresenceState.offline) } }
                catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { }
                OfflineMode.on = true
                api.disconnectForOfflineMode()
            } else {
                OfflineMode.on = false
                // Reconnects once, sends the saved queue in order, then fetches what was missed.
                api.onNetworkRegained()
                try {
                    ServiceLocator.presenceService.setPresence(PresenceState.online)
                    api.loadConversationsIfNeeded(force = true)
                } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { }
            }
        }
    }
}

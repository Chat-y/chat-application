package com.example.chat.notifications

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.chat.ServiceLocator
import com.example.chat.data.demo.DemoMode
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Background catch-up for the push-only architecture (14 Dec 2026).
 *
 * This build has no always-on socket: while the app is closed the only thing that makes it fetch is
 * an FCM nudge. FCM does not guarantee delivery - a device can be over its pending-message limit, in
 * Doze, have Play Services killed, or simply lose the message - and when that happens nothing else
 * tries, so the notification waits until the app is opened. That is the gap this covers: a bounded
 * periodic sync, so a dropped push costs at most one interval instead of the whole time the app stays
 * closed.
 *
 * What it costs: one `GET /chat/rooms` plus the message fetch for rooms that changed, every 30
 * minutes, on network and only when the battery is not low. It does no work when nobody is signed in,
 * and it stands down while the app is in the foreground because the app runs its own sync loop there.
 *
 * Why 30 minutes and not less: WorkManager's floor for periodic work is 15 minutes, and a poll that
 * often for every install is a real battery cost for a gap that is rare. 30 minutes keeps the worst
 * case bounded without making the phone pay for a push that almost always arrives.
 *
 * Only the active account is caught up. Inactive accounts have their own catch-up on the push path
 * (`InactiveAccountCatchUp`); extending this worker to them is a separate decision.
 */
class MessageCatchUpWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (DemoMode.active) return@withContext Result.success()
        // A foreground app is already syncing on its own tick; this exists for when nothing is running.
        val foreground = runCatching {
            ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.getOrDefault(false)
        if (foreground) return@withContext Result.success()
        try {
            ServiceLocator.ensurePushReady(applicationContext)
            ServiceLocator.apiBackend.initialize()
            if (!ServiceLocator.apiBackend.isAuthenticated) return@withContext Result.success()
            ServiceLocator.apiBackend.syncFromPushNudge()
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // One missed interval is the next interval's job; a retry storm from a sleeping radio
            // would cost more than the catch-up is worth.
            Result.success()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "chaty_message_catchup"
        private const val INTERVAL_MINUTES = 30L

        /** Scheduled once a session exists (ApiBackendService.initialize); UPDATE keeps one job. */
        fun schedule(context: Context) {
            if (DemoMode.active) return
            val request = PeriodicWorkRequestBuilder<MessageCatchUpWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
            }
        }

        /** Sign-out: nothing to catch up for, so the job goes rather than waking a signed-out install. */
        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_NAME)
            }
        }
    }
}

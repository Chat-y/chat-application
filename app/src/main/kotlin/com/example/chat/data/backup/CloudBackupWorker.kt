package com.example.chat.data.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.chat.ServiceLocator
import java.util.concurrent.TimeUnit

/**
 * Scheduled and "Back up now" cloud chat backups (owner, 2026-12-29). Runs only for the account it was scheduled for,
 * and only while that account is the one signed in; otherwise it does nothing. Work data holds the non-secret
 * account namespace only.
 *
 * Scheduled backups wait for an unmetered network when "Wi-Fi only" is on (the default), and for a charged battery
 * and free storage. "Back up now" needs any connection.
 */
class CloudBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ns = inputData.getString(ACCOUNT) ?: return Result.failure()
        if (!ns.matches(Regex("[a-f0-9]{64}"))) return Result.failure()
        val manual = inputData.getBoolean(MANUAL, false)
        return try {
            ServiceLocator.ensurePushReady(applicationContext)
            runCatching { ServiceLocator.apiBackend.initialize() }
            if (CloudBackupManager.currentNamespace() != ns) return Result.success()
            val settings = CloudBackupSettings(applicationContext)
            if (!manual && settings.frequency(ns) == CloudBackupSettings.Frequency.OFF) return Result.success()
            if (settings.loadKey(ns) == null) return Result.success()
            when (val outcome = CloudBackupManager.backUpNow(applicationContext)) {
                is CloudBackupManager.Outcome.Ok -> Result.success()
                is CloudBackupManager.Outcome.Failed -> if (outcome.retryable && runAttemptCount < 3) Result.retry() else Result.failure()
                CloudBackupManager.Outcome.WrongKey -> Result.failure()
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val ACCOUNT = "account_ns"
        private const val MANUAL = "manual"
        private fun periodicName(ns: String) = "chaty_cloud_backup_$ns"
        private fun nowName(ns: String) = "chaty_cloud_backup_now_$ns"

        /** Applies the account's frequency and network choice: (re)schedules the periodic backup, or cancels it. */
        fun schedule(context: Context, ns: String) {
            require(ns.matches(Regex("[a-f0-9]{64}")))
            val settings = CloudBackupSettings(context)
            val wm = WorkManager.getInstance(context.applicationContext)
            val freq = settings.frequency(ns)
            if (freq == CloudBackupSettings.Frequency.OFF || settings.loadKey(ns) == null) {
                wm.cancelUniqueWork(periodicName(ns))
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (settings.wifiOnly(ns)) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .setRequiresStorageNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<CloudBackupWorker>(freq.days, TimeUnit.DAYS)
                .setInputData(workDataOf(ACCOUNT to ns, MANUAL to false))
                .setConstraints(constraints)
                .setInitialDelay(1, TimeUnit.HOURS)
                .build()
            wm.enqueueUniquePeriodicWork(periodicName(ns), ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** Starts a backup now, in the background, so leaving the screen does not stop it. */
        fun runNow(context: Context, ns: String) {
            require(ns.matches(Regex("[a-f0-9]{64}")))
            val request = OneTimeWorkRequestBuilder<CloudBackupWorker>()
                .setInputData(workDataOf(ACCOUNT to ns, MANUAL to true))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(nowName(ns), ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context, ns: String) {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(periodicName(ns))
            wm.cancelUniqueWork(nowName(ns))
        }
    }
}

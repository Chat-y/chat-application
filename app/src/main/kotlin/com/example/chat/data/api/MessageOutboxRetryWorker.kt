package com.example.chat.data.api

import android.content.Context
import androidx.work.*
import com.example.chat.ServiceLocator
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Recovery of the already persisted active-account outbox. Never logs in, switches account, or releases held messages. */
class MessageOutboxRetryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val hash = inputData.getString(ACCOUNT) ?: return Result.failure()
        if (!hash.matches(Regex("[a-f0-9]{64}"))) return Result.failure()
        return try {
            ServiceLocator.ensurePushReady(applicationContext)
            // Cold process: restore the session before reading apiBackend state;
            // an uninitialized backend makes the retry read fail and
            // Result.success() would kill the retry chain.
            runCatching { ServiceLocator.apiBackend.initialize() }
            // Owner, 2026-12-28 (offline like WhatsApp): messages written offline are kept trying until they go, with the
            // wait between tries growing (Android caps it at five hours). Previous: gave up after six tries, so
            // anything still waiting stayed unsent until the app was opened again.
            // Previous: if (retryActiveOutboxFromWorker(hash) && runAttemptCount < 6) Result.retry() else Result.success()
            if (ServiceLocator.apiBackend.retryActiveOutboxFromWorker(hash)) Result.retry() else Result.success()
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) { if (runAttemptCount < 6) Result.retry() else Result.failure() }
    }
    companion object {
        private const val ACCOUNT = "account_hash"
        fun cancel(context: Context, hash: String) {
            require(hash.matches(Regex("[a-f0-9]{64}")))
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork("chaty_message_outbox_retry_$hash")
        }
        /** Work data contains a non-secret account namespace only. Content and tokens remain in encrypted stores. */
        suspend fun schedule(context: Context, hash: String) = withContext(Dispatchers.IO) {
            require(hash.matches(Regex("[a-f0-9]{64}")))
            val request = OneTimeWorkRequestBuilder<MessageOutboxRetryWorker>()
                .setInputData(workDataOf(ACCOUNT to hash))
                .setInitialDelay(10, TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("chaty_message_outbox_retry_$hash", ExistingWorkPolicy.KEEP, request).result.get()
        }
    }
}

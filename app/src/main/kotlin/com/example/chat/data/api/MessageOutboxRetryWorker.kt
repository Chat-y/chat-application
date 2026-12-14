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
            // WorkManager's exponential backoff spaces these out; the cap is only a
            // safety stop. Six attempts stopped retrying after roughly ten minutes,
            // which left a message typed during a longer outage on the clock until the
            // user touched the app again.
            val stillQueued = ServiceLocator.apiBackend.retryActiveOutboxFromWorker(hash)
            if (stillQueued && runAttemptCount < MAX_ATTEMPTS) {
                Result.retry()
            } else {
                // 14 Dec 2026: the chain is over. Returning success with rows still queued orphaned
                // them - on the clock forever, no durable failure, nothing the user could retry.
                if (stillQueued) finishExhausted(hash)
                Result.success()
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) {
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else { finishExhausted(hash); Result.failure() }
        }
    }

    /** Last attempt, still queued: put the rows in the durable failed state the chat already renders a
     *  red mark for, so the user can retry them (retryMessage). Best effort on purpose - if the durable
     *  write fails the rows keep their current state, which is exactly what the old behaviour left them
     *  in, and this must never turn into another retry. */
    private suspend fun finishExhausted(hash: String) {
        runCatching { ServiceLocator.apiBackend.abandonOutboxRetries(hash) }
    }

    companion object {
        private const val ACCOUNT = "account_hash"
        /** The cap the chain already used; naming it keeps the worker and its message in step. */
        private const val MAX_ATTEMPTS = 40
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

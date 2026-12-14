package com.example.chat.notifications

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.chat.ServiceLocator
import com.example.chat.data.demo.DemoMode
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Recovers registration after an accepted token/login wake. Never stores a token in work data. */
class PushRegistrationRecoveryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val deadline = inputData.getLong(DEADLINE, 0L)
        if (DemoMode.active) return@withContext Result.success()
        if (System.currentTimeMillis() >= deadline) {
            // Keep the registration owed: a resume or a reconnect opens a fresh window (14 Dec 2026).
            // Previous source: if (System.currentTimeMillis() >= deadline || DemoMode.active)
            // return@withContext Result.success()
            PushRegistrationState.markPending(applicationContext)
            return@withContext Result.success()
        }
        try {
            ServiceLocator.ensurePushReady(applicationContext)
            val api = ServiceLocator.apiBackend
            api.initialize()
            if (DemoMode.active) return@withContext Result.success()
            if (api.multiAccount.accounts().none { !it.sessionExpired }) {
                // Nothing retained to register: stop waking on resume and on reconnect for this install.
                PushRegistrationState.clearPending(applicationContext)
                return@withContext Result.success()
            }
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                if (FirebaseApp.initializeApp(applicationContext) == null) {
                    PushRegistrationState.markPending(applicationContext)
                    return@withContext Result.success()
                }
            }
            // Fetch on every attempt: a queued wake cannot re-register a superseded captured platform token.
            val fetched = try {
                Tasks.await(FirebaseMessaging.getInstance().token, TOKEN_WAIT_SECONDS, TimeUnit.SECONDS)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { null }
            // Warm start with no usable Firebase answer (no Play Services, slow token, offline boot): retry
            // the last token this installation registered instead of giving up (14 Dec 2026).
            val token = fetched?.takeIf { it.isNotBlank() } ?: PushRegistrationState.lastToken(applicationContext)
            if (token.isNullOrBlank()) {
                PushRegistrationState.markPending(applicationContext)
                return@withContext Result.success()
            }
            val complete = ServiceLocator.registerRetainedPushAccounts(token, deadline)
            if (complete) {
                PushRegistrationState.markRegistered(applicationContext, token)
                Result.success()
            } else {
                PushRegistrationState.markPending(applicationContext)
                retryOrFinish(deadline)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) {
            PushRegistrationState.markPending(applicationContext)
            retryOrFinish(deadline)
        }
    }

    private fun retryOrFinish(deadline: Long): Result =
        if (runAttemptCount < MAX_RETRIES && System.currentTimeMillis() < deadline) Result.retry() else Result.success()

    companion object {
        private const val DEADLINE = "registration_deadline_ms"
        private const val MAX_RETRIES = 5
        private const val TOKEN_WAIT_SECONDS = 30L
        private const val RETENTION_HOURS = 24L
        private const val UNIQUE_NAME = "chaty_retained_push_registration"

        fun enqueue(context: Context) = enqueue(context, markPending = true)

        /** Resume and network-regained entry point (14 Dec 2026). The previous build gave up after
         *  [MAX_RETRIES] attempts and nothing enqueued again, so a registration that failed while the
         *  device was offline stayed failed until the next login or token rotation. */
        fun enqueuePending(context: Context) {
            if (DemoMode.active) return
            val app = context.applicationContext
            if (!PushRegistrationState.isPending(app)) return
            enqueue(app, markPending = true)
        }

        /** WorkManager's enqueue call blocks, so callers on the main thread use this. */
        fun enqueuePendingAsync(context: Context) {
            val app = context.applicationContext
            Thread({ runCatching { enqueuePending(app) } }, "push-registration-retry").start()
        }

        private fun enqueue(context: Context, markPending: Boolean) {
            // Previous source: fun enqueue(context: Context) { ... } with no persisted pending flag.
            if (DemoMode.active) return
            val app = context.applicationContext
            if (markPending) PushRegistrationState.markPending(app)
            val request = OneTimeWorkRequestBuilder<PushRegistrationRecoveryWorker>()
                .setInputData(workDataOf(DEADLINE to (System.currentTimeMillis() + TimeUnit.HOURS.toMillis(RETENTION_HOURS))))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                .build()
            // Serialize accepted token/login wakes; terminal exhaustion must not poison appended work.
            WorkManager.getInstance(app)
                .enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request).result.get()
        }
    }
}

/** Persisted registration state (14 Dec 2026): whether a registration is still owed, and the last token
 *  this installation registered, so a warm start can retry without Firebase. */
internal object PushRegistrationState {
    private const val PREFS = "push_registration_state_v1"
    private const val KEY_PENDING = "pending"
    private const val KEY_TOKEN = "last_registered_token"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun markPending(context: Context) { prefs(context).edit().putBoolean(KEY_PENDING, true).apply() }

    fun clearPending(context: Context) { prefs(context).edit().putBoolean(KEY_PENDING, false).apply() }

    fun isPending(context: Context): Boolean = prefs(context).getBoolean(KEY_PENDING, false)

    fun markRegistered(context: Context, token: String) {
        prefs(context).edit().putBoolean(KEY_PENDING, false).putString(KEY_TOKEN, token).apply()
    }

    fun lastToken(context: Context): String? =
        prefs(context).getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }
}

/** Re-enqueues a pending registration when the device regains a network (14 Dec 2026). Registered once
 *  per process from MainActivity; the callback holds the application context, so nothing leaks. */
internal object PushRegistrationNetworkMonitor {
    @Volatile
    private var started = false

    fun start(context: Context) {
        if (started || DemoMode.active) return
        val app = context.applicationContext
        val manager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        try {
            manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    PushRegistrationRecoveryWorker.enqueuePendingAsync(app)
                }
            })
            started = true
        } catch (_: Exception) {
            // No connectivity service, or the callback limit is reached: resume-time retry still applies.
        }
    }
}

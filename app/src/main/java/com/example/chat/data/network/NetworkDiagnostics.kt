package com.example.chat.data.network

import android.util.Log
import com.example.chat.BuildConfig

/** Rate limiter for diagnostic lines.
 *
 *  A key may be reported once per [windowMs]. Repeats inside the window are
 *  counted, and the count travels with the next line, so a support read can see
 *  "this happened 400 times" without the log carrying 400 lines during an
 *  outage. */
internal class DiagnosticThrottle(
    private val windowMs: Long = 30_000L,
    private val now: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val lock = Any()
    private val lastAt = HashMap<String, Long>()
    private val suppressed = HashMap<String, Int>()

    /** The number of repeats suppressed since this key last reported, or null
     *  when the key must stay quiet for now. */
    fun admit(key: String): Int? = synchronized(lock) {
        val at = now()
        val last = lastAt[key]
        if (last != null && at - last < windowMs) {
            suppressed[key] = (suppressed[key] ?: 0) + 1
            return@synchronized null
        }
        lastAt[key] = at
        suppressed.remove(key) ?: 0
    }
}

/** The one place a failed background operation says so.
 *
 *  Before this, twenty-two catch blocks in ApiBackendService were empty and the
 *  scope's CoroutineExceptionHandler discarded everything, so a user saying "my
 *  message will not send" left no trace anywhere. Each site reports its own key
 *  and the exception class, rate limited per key, which is enough to tell a
 *  timeout from a parse failure from an auth problem without flooding the log.
 *
 *  Never logs message text, tokens, ids, URLs or server-supplied detail: the
 *  site key and the exception class are what a support read needs, and anything
 *  else can carry content. Stack traces are DEBUG only. */
object NetworkDiagnostics {
    private const val TAG = "ChatyNet"
    private val throttle = DiagnosticThrottle()

    fun failure(where: String, error: Throwable?) {
        // Cancellation is an expected exit, not a failure.
        if (error is kotlinx.coroutines.CancellationException) return
        val kind = error?.javaClass?.simpleName ?: "none"
        val suppressed = throttle.admit("$where|$kind") ?: return
        val tail = if (suppressed > 0) " (+$suppressed similar suppressed)" else ""
        Log.w(TAG, "$where failed: $kind$tail")
        if (BuildConfig.DEBUG && error != null) Log.w(TAG, Log.getStackTraceString(error))
    }

    /** A state that should not happen but carries no exception, such as a 200
     *  with an empty page for a room we hold messages for. Same throttle. */
    fun anomaly(where: String) {
        val suppressed = throttle.admit("$where|anomaly") ?: return
        val tail = if (suppressed > 0) " (+$suppressed similar suppressed)" else ""
        Log.w(TAG, "$where: unexpected state$tail")
    }
}

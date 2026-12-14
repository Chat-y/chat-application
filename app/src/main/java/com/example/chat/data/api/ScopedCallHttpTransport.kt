package com.example.chat.data.api

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Registry lock always follows the auth transition lock. */
class CallRequestRegistry {
    private val lock = Any()
    private val cancellations = mutableSetOf<() -> Unit>()
    fun register(cancel: () -> Unit) = synchronized(lock) { cancellations.add(cancel); Unit }
    fun remove(cancel: () -> Unit) = synchronized(lock) { cancellations.remove(cancel); Unit }
    fun cancelAll() = synchronized(lock) { cancellations.toList().forEach { it() }; cancellations.clear() }
}

/** Which failures the message plane may attempt once more.
 *
 *  Only failures that prove no TCP connection was ever established: nothing can
 *  have reached the server, so the second attempt cannot duplicate a send. A
 *  read timeout, a reset after the request was written, and every HTTP status
 *  are excluded, because the request may already have been committed; the
 *  outbox retries those with the same client_id and lets the server dedupe. */
internal object MessageRetryPolicy {
    fun retryable(failure: Throwable): Boolean =
        failure is java.net.ConnectException ||
            failure is java.net.NoRouteToHostException ||
            failure is java.net.UnknownHostException
}

/** Runs [attempt], giving the message plane exactly one extra try when the
 *  failure is a connection failure. The call plane is never retried here. */
internal fun <T> withConnectionRetry(profile: TransportProfile, attempt: () -> T): T {
    var attempts = 0
    while (true) {
        attempts += 1
        try {
            return attempt()
        } catch (failure: IOException) {
            if (attempts == 1 && profile == TransportProfile.Message &&
                MessageRetryPolicy.retryable(failure)
            ) continue
            throw failure
        }
    }
}

/** Timeout profile for a scope-bound transport.
 *
 *  [Call] is the call plane: a stale SDP or ICE candidate is worthless, so
 *  failing fast is correct. [Message] is the message plane: a message is small
 *  and has to survive a slow mobile link. */
enum class TransportProfile { Call, Message }

/** Scope-bound transport. Register under auth guard BEFORE execute.
 * No redirects, no automatic retry inside the client, no shared interceptor, no room-sync client.
 *
 * Two timeout profiles share this class because both need the same auth-scope
 * fence and the same cancel-on-transition registry:
 *
 *  - [TransportProfile.Call] is the call plane: 5 s total, 3 s connect, 3 s read, no
 *    retry. A stale SDP or ICE candidate is worthless, so failing fast is the
 *    correct behaviour and is deliberately unchanged.
 *  - [TransportProfile.Message] is the message plane: 30 s total, 15 s connect, 30 s
 *    read, 30 s write, plus one extra attempt on a connection failure. A
 *    message is small and has to survive a slow mobile link; the call-plane
 *    read timeout of 3 s abandoned the POST before a cold TLS handshake on a
 *    300 ms RTT link had finished, the caller then classified it as Offline,
 *    and the user saw a clock that only resolved when the background worker
 *    ran. Ordinary history reads already get 15 s connect and 30 s read, so
 *    the message plane now matches the read plane instead of the call plane. */
class ScopedCallHttpTransport(
    private val expected: ApiAccountScope,
    private val guarded: (ApiAccountScope, () -> Unit) -> Boolean,
    private val registry: CallRequestRegistry,
    private val profile: TransportProfile = TransportProfile.Call,
) : ApiHeaderHttpTransport {

    private val client = buildClient(profile)

    override fun execute(method: String, url: String, headers: Map<String, String>, body: String?): Pair<Int, String> =
        attempt(method, url, headers, body).let { it.code to it.body }

    /** Same request and scope guards, keeping the paging cursors. */
    override fun executeWithHeaders(
        method: String, url: String, headers: Map<String, String>, body: String?,
    ): ApiHeaderResponse = attempt(method, url, headers, body)

    private fun attempt(
        method: String, url: String, headers: Map<String, String>, body: String?,
    ): ApiHeaderResponse = withConnectionRetry(profile) { singleAttempt(method, url, headers, body) }

    private fun singleAttempt(
        method: String, url: String, headers: Map<String, String>, body: String?,
    ): ApiHeaderResponse {
        val request = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }
            .method(method, if (method == "GET") null else (body ?: "").toRequestBody("application/json".toMediaType())).build()
        val call = client.newCall(request)
        val cancel: () -> Unit = { call.cancel() }
        if (!guarded(expected) { registry.register(cancel) }) { call.cancel(); throw java.io.IOException("Call scope expired") }
        try {
            return call.execute().use {
                ApiHeaderResponse(it.code, it.body?.string() ?: "", it.header("ETag"), it.header("Retry-After"),
                    it.header("X-Next-Cursor"), it.header("X-Latest-Cursor"))
            }
        } finally { registry.remove(cancel) }
    }

    companion object {
        /** Built per profile so the timeout decision lives in one place and can be
         *  asserted in a unit test without a server. */
        internal fun buildClient(profile: TransportProfile): OkHttpClient =
            ChatyOkHttp.shared.newBuilder()
                .apply {
                    when (profile) {
                        TransportProfile.Call -> callTimeout(5, TimeUnit.SECONDS)
                            .connectTimeout(3, TimeUnit.SECONDS)
                            .readTimeout(3, TimeUnit.SECONDS)
                        TransportProfile.Message -> callTimeout(30, TimeUnit.SECONDS)
                            .connectTimeout(15, TimeUnit.SECONDS)
                            .readTimeout(30, TimeUnit.SECONDS)
                            .writeTimeout(30, TimeUnit.SECONDS)
                    }
                    followRedirects(false)
                    followSslRedirects(false)
                    // Retries are counted by withConnectionRetry, never by the client.
                    retryOnConnectionFailure(false)
                }
                .build()
    }
}

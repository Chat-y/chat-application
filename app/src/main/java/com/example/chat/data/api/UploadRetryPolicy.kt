package com.example.chat.data.api

import java.io.FileNotFoundException
import java.io.IOException

/** Which upload failures may be attempted again, and how long to wait.
 *
 *  An upload is one multipart POST with no idempotency key, so a second attempt is only
 *  safe when the first produced no HTTP response at all: the transport threw IOException
 *  before a status came back, so the server either never saw the request or discarded an
 *  incomplete body. Every response, including a 5xx, is handed to the caller unchanged,
 *  because the server may already hold the bytes and a second POST would store them twice.
 *
 *  There is no resume: the server exposes no resumable-upload endpoint, so a retry sends
 *  the whole file again from byte zero. That is why the client reports each new attempt
 *  through onRetry: a visible progress bar restarts at zero, and without the signal it
 *  would look like a hang. */
internal object UploadRetryPolicy {
    const val MAX_ATTEMPTS = 3

    fun retryable(failure: Throwable): Boolean =
        failure is IOException && failure !is FileNotFoundException

    /** The file is local, so a short pause is enough to let a dropped radio come back. */
    fun backoffMillis(failedAttempt: Int): Long = if (failedAttempt <= 1) 500L else 1_500L
}

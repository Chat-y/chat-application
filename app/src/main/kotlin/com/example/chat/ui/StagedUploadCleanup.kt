package com.example.chat.ui

/**
 * Keep-rule for the staged upload source.
 *
 * The staged file is the app's copy of what the user chose or made: a picker
 * copy, an edited image, a trimmed video, a stripped photo. Deleting it after a
 * failed upload destroys work that cannot be recreated, and the user cannot
 * retry because there is nothing left to retry with. It is only safe to delete
 * once the server has returned a usable attachment, because the source is then
 * no longer needed.
 *
 * Files kept this way are bounded by the 24 hour stale sweep that already runs
 * over `chaty-outgoing-*` in MediaReviewScreen, and by the OS clearing the
 * cache directory.
 */
internal object StagedUploadCleanup {
    fun deleteOnFinish(succeeded: Boolean, inCacheDir: Boolean, outgoingPrefix: Boolean): Boolean =
        succeeded && inCacheDir && outgoingPrefix
}

package com.example.chat

import com.example.chat.ui.StagedUploadCleanup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression test for the failed-upload delete. The staged source used to be
 *  removed in a `finally`, so a network drop destroyed an edited or trimmed
 *  image that the user could not recreate. */
class StagedUploadCleanupTest {

    @Test
    fun aFailedUploadKeepsItsStagedSource() {
        assertFalse(
            StagedUploadCleanup.deleteOnFinish(succeeded = false, inCacheDir = true, outgoingPrefix = true),
        )
    }

    @Test
    fun aConfirmedUploadDeletesItsCacheCopy() {
        assertTrue(
            StagedUploadCleanup.deleteOnFinish(succeeded = true, inCacheDir = true, outgoingPrefix = true),
        )
    }

    @Test
    fun filesThatAreNotOurOutgoingCacheCopyAreNeverDeleted() {
        assertFalse(
            StagedUploadCleanup.deleteOnFinish(succeeded = true, inCacheDir = false, outgoingPrefix = true),
        )
        assertFalse(
            StagedUploadCleanup.deleteOnFinish(succeeded = true, inCacheDir = true, outgoingPrefix = false),
        )
    }
}

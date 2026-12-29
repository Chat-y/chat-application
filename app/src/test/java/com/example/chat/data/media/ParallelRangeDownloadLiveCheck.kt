package com.example.chat.data.media

import com.example.chat.data.api.ApiAccountScope
import com.example.chat.data.api.ApiEncryptedAttachmentClient
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * End-to-end check against a real Chaty backend (uvicorn), run by hand: set CHATY_PDL_E2E to a JSON file with the
 * server base, a signed-in user's token, an uploaded file and an encrypted attachment that user may read. Skipped
 * everywhere else.
 */
class ParallelRangeDownloadLiveCheck {
    private val config = System.getenv("CHATY_PDL_E2E")?.let { File(it) }?.takeIf { it.isFile }?.let { JSONObject(it.readText()) }

    private fun sha(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

    @Test fun uploadsComeDownInRangesResumeAfterAKillAndMatch() = runBlocking {
        assumeTrue(config != null); val c = config!!
        val dir = java.nio.file.Files.createTempDirectory("pdl-live").toFile()
        try {
            val url = c.getString("base") + "/uploads/" + c.getString("upload")
            val headers = mapOf("Authorization" to "Bearer " + c.getString("tokenB"), "x-tenant-id" to c.getString("tenant"))
            val dest = File(dir, "clip.part")
            val engine = ParallelRangeDownloader(OkHttpClient(), requireHttps = false)
            // First run is stopped (like the app being killed) once two parts are in.
            val first = async(Dispatchers.IO) {
                engine.download(url, dest, 100L shl 20, headers, onParts = { done, _ -> if (done >= 2) throw CancellationException("killed") })
            }
            try { first.await() } catch (_: CancellationException) {}
            assertTrue("parts saved", ParallelRangeDownloader.hasState(dest))
            var resumedFrom = -1L
            val out = ParallelRangeDownloader(OkHttpClient(), requireHttps = false).download(url, dest, 100L shl 20, headers,
                onProgress = { done, _, _ -> if (resumedFrom < 0) resumedFrom = done })
            assertTrue(out is ParallelRangeDownloader.Outcome.Done)
            assertTrue("resumed, not restarted: $resumedFrom", resumedFrom > 0)
            assertEquals(c.getLong("uploadSize"), dest.length())
            assertEquals(c.getString("uploadSha"), sha(dest))
            // Without the sign-in the server refuses, and the range path hands over to the single download.
            assertTrue(engine.download(url, File(dir, "anon.part"), 100L shl 20) is ParallelRangeDownloader.Outcome.Fallback)
        } finally { dir.deleteRecursively() }
    }

    @Test fun encryptedAttachmentComesDownInRangesAndMatches() = runBlocking {
        assumeTrue(config != null); val c = config!!
        val dir = java.nio.file.Files.createTempDirectory("pdl-live-e2ee").toFile()
        try {
            val api = ApiEncryptedAttachmentClient(baseUrl = { error("ambient") }, tenantId = { error("ambient") }, token = { error("ambient") }, client = OkHttpClient())
            val owner = ApiAccountScope("b", c.getString("tokenB"), c.getString("tenant"), c.getString("base"), "", 1)
            val out = api.forScope(owner) { true }.download(c.getString("attachment"), dir, c.getLong("attachmentSize"))
            assertEquals(c.getString("attachmentSha"), sha(out))
            assertEquals(listOf(out.name), dir.listFiles()!!.map { it.name })
        } finally { dir.deleteRecursively() }
    }
}

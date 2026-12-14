package com.example.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Release identity must follow the repository VERSION file (audit CHATY-021).
 *
 * The build shipped `versionCode 1` / `versionName 1.0.0` while VERSION said
 * 1.6.0, so a Play upload would have been rejected for a non-increasing code and
 * no bug report could be tied to the build it came from. Gradle now derives both
 * fields from VERSION; this test fails if either drifts back to a constant.
 *
 * Assumes the build was not given a version override (-PchatyVersionCode /
 * -PchatyVersionName or the CHATY_VERSION_CODE / CHATY_VERSION_NAME env vars).
 */
class ReleaseIdentityVersionTest {

    private fun versionFile(): File {
        // Unit tests run from the module directory; tolerate a root-directory run too.
        for (path in listOf("VERSION", "../VERSION", "../../VERSION")) {
            val file = File(path)
            if (file.isFile) return file
        }
        throw AssertionError("VERSION file not found from ${File(".").absolutePath}")
    }

    private fun derivedCode(name: String): Int {
        val parts = name.split(".")
        assertTrue("VERSION must be MAJOR.MINOR.PATCH, found \"$name\"", parts.size == 3)
        return parts[0].toInt() * 10000 + parts[1].toInt() * 100 + parts[2].toInt()
    }

    @Test
    fun versionNameComesFromVersionFile() {
        assertEquals(versionFile().readText().trim(), BuildConfig.VERSION_NAME)
    }

    @Test
    fun versionCodeIsDerivedFromVersionFile() {
        val expected = derivedCode(versionFile().readText().trim()).toLong()
        assertEquals(expected, BuildConfig.VERSION_CODE.toLong())
    }

    @Test
    fun everyPartOfAVersionBumpRaisesTheCode() {
        val base = derivedCode("1.6.0")
        assertTrue(derivedCode("1.6.1") > base)
        assertTrue(derivedCode("1.7.0") > base)
        assertTrue(derivedCode("2.0.0") > base)
        // The stale constant that blocked the upload.
        assertTrue(base > 1)
    }
}

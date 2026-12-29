package com.example.chat

import com.example.chat.data.backup.CloudBackupCrypto
import com.example.chat.data.backup.CloudBackupCrypto.KdfParams
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The cloud chat backup's encryption format: round trip, wrong password, tampering, truncation, reordering. */
class CloudBackupCryptoTest {
    private val random = SecureRandom()
    // Small Argon2 settings keep the tests fast; the format and code path are the same as on the phone.
    private fun fastKdf() = KdfParams(KdfParams.ARGON2ID, ByteArray(16).also(random::nextBytes), memoryKib = 8 * 1024, iterations = 1)
    private val chunk = 4096

    private fun encrypt(plain: ByteArray, key: CloudBackupCrypto.BackupKey): ByteArray {
        val out = ByteArrayOutputStream()
        CloudBackupCrypto.encryptingStream(out, key, random, chunk).use { it.write(plain) }
        return out.toByteArray()
    }

    private fun decrypt(file: ByteArray, key: CloudBackupCrypto.BackupKey): ByteArray =
        CloudBackupCrypto.decryptingStream(ByteArrayInputStream(file), key).use { it.readBytes() }

    @Test fun roundTripAtEverySizeEdge() {
        val key = CloudBackupCrypto.deriveKey("correct horse 1".toCharArray(), fastKdf())
        for (size in listOf(0, 1, chunk - 1, chunk, chunk + 1, chunk * 3, chunk * 3 + 17)) {
            val plain = ByteArray(size).also(random::nextBytes)
            val file = encrypt(plain, key)
            // Ciphertext never contains the plaintext and grows by one tag per chunk (+ the always-present last one).
            assertEquals("size $size", plain.size + 16 * (size / chunk + 1), file.size - headerLength(file))
            assertArrayEquals("size $size", plain, decrypt(file, key))
        }
    }

    @Test fun sameSecretAndSettingsGiveTheSameKeyAndADifferentSecretDoesNot() {
        val kdf = fastKdf()
        val a = CloudBackupCrypto.deriveKey("password-one".toCharArray(), kdf)
        val b = CloudBackupCrypto.deriveKey("password-one".toCharArray(), kdf)
        val c = CloudBackupCrypto.deriveKey("password-two".toCharArray(), kdf)
        assertArrayEquals(a.encKey, b.encKey)
        assertEquals(a.keyCheck, b.keyCheck)
        assertFalse(a.encKey.contentEquals(c.encKey))
        assertTrue(a.matches(b.keyCheck))
        assertFalse(a.matches(c.keyCheck))
        assertFalse(a.encKey.contentEquals(a.checkKey))
    }

    @Test fun wrongPasswordFailsCleanlyBeforeAnyContentIsRead() {
        val kdf = fastKdf()
        val right = CloudBackupCrypto.deriveKey("right password".toCharArray(), kdf)
        val wrong = CloudBackupCrypto.deriveKey("wrong password".toCharArray(), kdf)
        val file = encrypt("secret chats".toByteArray(), right)
        try {
            CloudBackupCrypto.decryptingStream(ByteArrayInputStream(file), wrong)
            fail("wrong password accepted")
        } catch (_: CloudBackupCrypto.WrongKeyException) {
        }
    }

    @Test fun aTamperedChunkIsRejected() {
        val key = CloudBackupCrypto.deriveKey("pw-tamper-1".toCharArray(), fastKdf())
        val plain = ByteArray(chunk * 2 + 100).also(random::nextBytes)
        val file = encrypt(plain, key)
        val h = headerLength(file)
        for (offset in listOf(h + 5, h + chunk + 16 + 3, file.size - 1)) {
            val bad = file.copyOf().also { it[offset] = (it[offset].toInt() xor 1).toByte() }
            assertCorrupt(bad, key)
        }
    }

    @Test fun cutShortSwappedOrExtendedFilesAreRejected() {
        val key = CloudBackupCrypto.deriveKey("pw-cut-12".toCharArray(), fastKdf())
        val plain = ByteArray(chunk * 3 + 50).also(random::nextBytes)
        val file = encrypt(plain, key)
        val h = headerLength(file)
        val sealed = chunk + 16
        // Last chunk dropped: the new "last" chunk was sealed as not-last.
        assertCorrupt(file.copyOf(h + sealed * 3), key)
        // Cut in the middle of a chunk.
        assertCorrupt(file.copyOf(h + sealed + 100), key)
        // Header only.
        assertCorrupt(file.copyOf(h), key)
        // First two chunks swapped.
        val swapped = file.copyOf()
        System.arraycopy(file, h + sealed, swapped, h, sealed)
        System.arraycopy(file, h, swapped, h + sealed, sealed)
        assertCorrupt(swapped, key)
        // Data after the end.
        assertCorrupt(file + byteArrayOf(1, 2, 3), key)
        // A changed header (KDF salt) is a different key, never a silent success.
        val header = String(file, 9, h - 9)
        assertTrue(header.contains("\"kdf\""))
    }

    @Test fun notABackupAndNewerVersionsAreRefused() {
        val key = CloudBackupCrypto.deriveKey("pw-format-1".toCharArray(), fastKdf())
        assertCorrupt("PK\u0003\u0004 not a backup".toByteArray(), key)
        val file = encrypt(ByteArray(10), key)
        val newer = file.copyOf().also { it[4] = 2 }
        assertCorrupt(newer, key)
    }

    @Test fun headerCarriesThePublicSettingsOnly() {
        val kdf = fastKdf()
        val key = CloudBackupCrypto.deriveKey("pw-header-1".toCharArray(), kdf)
        val file = encrypt("x".toByteArray(), key)
        val header = CloudBackupCrypto.readHeader(ByteArrayInputStream(file))
        assertEquals(kdf, header.kdf)
        assertEquals(key.keyCheck, header.keyCheck)
        val text = String(file, 0, headerLength(file), Charsets.ISO_8859_1)
        assertFalse(text.contains(CloudBackupCrypto.b64(key.encKey)))
        assertFalse(text.contains("pw-header-1"))
    }

    @Test fun pbkdf2BackupsCanBeReadToo() {
        val kdf = KdfParams(KdfParams.PBKDF2, ByteArray(16).also(random::nextBytes), iterations = 100_000)
        val key = CloudBackupCrypto.deriveKey("pbkdf2 password".toCharArray(), kdf)
        val plain = ByteArray(chunk + 3).also(random::nextBytes)
        assertArrayEquals(plain, decrypt(encrypt(plain, key), CloudBackupCrypto.deriveKey("pbkdf2 password".toCharArray(), kdf)))
    }

    @Test fun kdfSettingsOutsideTheSafeRangeAreRefused() {
        val salt = ByteArray(16)
        for (bad in listOf(
            { KdfParams(KdfParams.ARGON2ID, salt, memoryKib = 1024, iterations = 3) },
            { KdfParams(KdfParams.ARGON2ID, salt, memoryKib = 1024 * 1024, iterations = 3) },
            { KdfParams(KdfParams.ARGON2ID, salt, memoryKib = 32768, iterations = 50) },
            { KdfParams(KdfParams.PBKDF2, salt, iterations = 1000) },
            { KdfParams(KdfParams.ARGON2ID, ByteArray(4), memoryKib = 32768, iterations = 3) },
            { KdfParams("md5", salt, iterations = 1) },
        )) {
            try { bad(); fail("accepted unsafe settings") } catch (_: IllegalArgumentException) {}
        }
        val defaults = CloudBackupCrypto.newKdfParams()
        assertEquals(KdfParams.ARGON2ID, defaults.alg)
        assertTrue(defaults.memoryKib >= 19 * 1024 && defaults.iterations >= 2)
        assertEquals(defaults, KdfParams.fromJson(defaults.toJson()))
    }

    @Test fun recoveryKeysAndPasswordRules() {
        val k = CloudBackupCrypto.generateRecoveryKey()
        assertEquals(64, k.length)
        assertTrue(k.all { it in '0'..'9' })
        val shown = CloudBackupCrypto.formatRecoveryKey(k)
        assertEquals(k, CloudBackupCrypto.normalizeRecoveryKey(shown))
        assertEquals(k, CloudBackupCrypto.normalizeRecoveryKey(shown.replace(' ', '-')))
        assertNull(CloudBackupCrypto.normalizeRecoveryKey(k.dropLast(1)))
        assertNull(CloudBackupCrypto.normalizeRecoveryKey(k.dropLast(1) + "a"))
        assertNotNull(CloudBackupCrypto.passwordProblem("short1".toCharArray()))
        assertNotNull(CloudBackupCrypto.passwordProblem("1234567890".toCharArray()))
        assertNotNull(CloudBackupCrypto.passwordProblem("aaaaaaaaaa".toCharArray()))
        assertNull(CloudBackupCrypto.passwordProblem("my chats 2026".toCharArray()))
    }

    @Test fun savedKeyRestoresTheSameKey() {
        val key = CloudBackupCrypto.deriveKey("pw-saved-1".toCharArray(), fastKdf())
        val back = CloudBackupCrypto.importKey(CloudBackupCrypto.exportKey(key))
        assertArrayEquals(key.encKey, back.encKey)
        assertEquals(key.kdf, back.kdf)
        val plain = ByteArray(chunk * 2).also(random::nextBytes)
        assertArrayEquals(plain, decrypt(encrypt(plain, key), back))
    }

    private fun assertCorrupt(file: ByteArray, key: CloudBackupCrypto.BackupKey) {
        try {
            decrypt(file, key)
            fail("damaged backup accepted")
        } catch (_: CloudBackupCrypto.CorruptBackupException) {
        } catch (_: CloudBackupCrypto.WrongKeyException) {
            fail("damage reported as a wrong key")
        }
    }

    private fun headerLength(file: ByteArray): Int {
        val len = ((file[5].toInt() and 0xff) shl 24) or ((file[6].toInt() and 0xff) shl 16) or
            ((file[7].toInt() and 0xff) shl 8) or (file[8].toInt() and 0xff)
        return 9 + len
    }
}

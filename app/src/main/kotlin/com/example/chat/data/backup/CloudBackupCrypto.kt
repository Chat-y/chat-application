package com.example.chat.data.backup

import java.io.DataInputStream
import java.io.EOFException
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.json.JSONObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * End-to-end encryption for the cloud chat backup (owner, 2026-12-29: back up chats like WhatsApp's encrypted backup).
 *
 * The user protects the backup with a password or a generated 64-digit key. Only the phone ever sees either:
 *
 *  - Key derivation: Argon2id (BouncyCastle, already in the app) over the password or key with a random 16-byte salt,
 *    32 MiB of memory, 3 passes. PBKDF2-HMAC-SHA256 is understood for reading too. The 32-byte result is split with
 *    HKDF-SHA256 into an encryption key and a separate key-check key.
 *  - Key check value: HMAC-SHA256(check key, fixed label). Stored with the backup on the server, so a wrong password is
 *    reported before anything is downloaded. It says nothing about the encryption key.
 *  - Content: AES-256-GCM in 1 MiB chunks. Chunk i uses nonce = 8 random bytes chosen per backup || i (big endian),
 *    and its associated data binds the header hash, i and whether it is the last chunk, so chunks cannot be changed,
 *    swapped, dropped or cut off without the restore failing. Every chunk is authenticated before any of its bytes are
 *    released, so a restore never acts on forged data.
 *
 * File layout: "CHBK", version byte 1, header length (u32 big endian), header JSON, then the chunks. Each chunk is its
 * ciphertext plus the 16-byte tag. Every chunk except the last holds exactly [CHUNK_BYTES] of plaintext; the last holds
 * 0 to [CHUNK_BYTES] and is always present, so a file that ends early is detected.
 *
 * Pure JVM so the unit tests cover the whole format.
 */
@OptIn(ExperimentalEncodingApi::class)
object CloudBackupCrypto {
    const val FORMAT_VERSION = 1
    const val CHUNK_BYTES = 1 shl 20
    private const val TAG_BYTES = 16
    private const val NONCE_PREFIX_BYTES = 8
    private val MAGIC = byteArrayOf('C'.code.toByte(), 'H'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    private const val MAX_HEADER_BYTES = 16 * 1024
    private val KEY_CHECK_LABEL = "chaty-backup-key-check-v1".toByteArray(Charsets.UTF_8)
    const val RECOVERY_KEY_DIGITS = 64
    const val MIN_PASSWORD_LENGTH = 8

    /** The secret is wrong: the key check value does not match. Nothing was decrypted. */
    class WrongKeyException : Exception("The password or key is not correct.")

    /** The backup is damaged, cut short or was changed. Nothing from the damaged part was used. */
    class CorruptBackupException(message: String, cause: Throwable? = null) : IOException(message, cause)

    /** Public KDF settings, stored next to the backup. Bounds match the server's, so neither side accepts a setting
     *  that is weak or that would make a phone run out of memory. */
    data class KdfParams(
        val alg: String,
        val salt: ByteArray,
        val memoryKib: Int = 0,
        val iterations: Int,
        val parallelism: Int = 1,
    ) {
        init {
            require(salt.size in 16..64) { "Salt must be 16 to 64 bytes." }
            when (alg) {
                ARGON2ID -> {
                    require(memoryKib in 8 * 1024..256 * 1024) { "Argon2 memory out of range." }
                    require(iterations in 1..10) { "Argon2 passes out of range." }
                    require(parallelism in 1..4) { "Argon2 lanes out of range." }
                }
                PBKDF2 -> require(iterations in 100_000..5_000_000) { "PBKDF2 iterations out of range." }
                else -> throw IllegalArgumentException("Unknown key derivation: $alg")
            }
        }

        fun toJson(): JSONObject = JSONObject().put("alg", alg).put("salt", b64(salt)).apply {
            if (alg == ARGON2ID) {
                put("memory_kib", memoryKib); put("iterations", iterations); put("parallelism", parallelism)
            } else {
                put("iterations", iterations)
            }
        }

        override fun equals(other: Any?): Boolean = other is KdfParams && alg == other.alg && salt.contentEquals(other.salt) &&
            memoryKib == other.memoryKib && iterations == other.iterations && parallelism == other.parallelism

        override fun hashCode(): Int = (alg.hashCode() * 31 + salt.contentHashCode()) * 31 + iterations

        companion object {
            const val ARGON2ID = "argon2id"
            const val PBKDF2 = "pbkdf2-sha256"

            fun fromJson(json: JSONObject): KdfParams {
                val alg = json.optString("alg")
                val salt = unb64(json.optString("salt"))
                return if (alg == ARGON2ID) KdfParams(alg, salt, json.optInt("memory_kib"), json.optInt("iterations"),
                    json.optInt("parallelism", 1))
                else KdfParams(alg, salt, 0, json.optInt("iterations"), 1)
            }
        }
    }

    /** Keys derived from the user's secret. [encKey] encrypts; [checkKey] only produces the key check value. */
    class BackupKey(val encKey: ByteArray, val checkKey: ByteArray, val kdf: KdfParams) {
        init { require(encKey.size == 32 && checkKey.size == 32) }
        val keyCheck: String get() = b64(hmac(checkKey, KEY_CHECK_LABEL))
        fun matches(keyCheckB64: String?): Boolean {
            val given = keyCheckB64?.let { runCatching { unb64(it) }.getOrNull() } ?: return false
            return MessageDigest.isEqual(given, hmac(checkKey, KEY_CHECK_LABEL))
        }
    }

    fun newKdfParams(random: SecureRandom = SecureRandom()): KdfParams =
        KdfParams(KdfParams.ARGON2ID, ByteArray(16).also(random::nextBytes), memoryKib = 32 * 1024, iterations = 3, parallelism = 1)

    /** Derives the backup keys. Slow on purpose (Argon2id); call off the main thread. */
    fun deriveKey(secret: CharArray, kdf: KdfParams): BackupKey {
        val secretBytes = String(secret).toByteArray(Charsets.UTF_8)
        val master = ByteArray(32)
        try {
            when (kdf.alg) {
                KdfParams.ARGON2ID -> {
                    val gen = Argon2BytesGenerator()
                    gen.init(
                        Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                            .withSalt(kdf.salt)
                            .withMemoryAsKB(kdf.memoryKib)
                            .withIterations(kdf.iterations)
                            .withParallelism(kdf.parallelism)
                            .build(),
                    )
                    gen.generateBytes(secretBytes, master)
                }
                KdfParams.PBKDF2 -> {
                    val spec = javax.crypto.spec.PBEKeySpec(secret, kdf.salt, kdf.iterations, 256)
                    try {
                        javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.copyInto(master)
                    } finally {
                        spec.clearPassword()
                    }
                }
            }
            val prk = hmac("chaty-backup-v1".toByteArray(Charsets.UTF_8), master)
            return BackupKey(hmac(prk, "enc".toByteArray() + byteArrayOf(1)), hmac(prk, "check".toByteArray() + byteArrayOf(1)), kdf)
        } finally {
            secretBytes.fill(0)
            master.fill(0)
        }
    }

    /** A fresh 64-digit recovery key, like WhatsApp's encrypted backup key. About 212 bits. */
    fun generateRecoveryKey(random: SecureRandom = SecureRandom()): String =
        buildString { repeat(RECOVERY_KEY_DIGITS) { append(random.nextInt(10)) } }

    /** Accepts the key with any spaces or dashes; null when it is not exactly 64 digits. */
    fun normalizeRecoveryKey(input: String): String? {
        val digits = input.filterNot { it == ' ' || it == '-' || it == '\n' || it == '\t' }
        return digits.takeIf { it.length == RECOVERY_KEY_DIGITS && it.all { c -> c in '0'..'9' } }
    }

    /** Shows the key in groups of four for writing down. */
    fun formatRecoveryKey(key: String): String = key.chunked(4).joinToString(" ")

    /** Null when the password is acceptable, otherwise what is wrong with it. */
    fun passwordProblem(password: CharArray): String? = when {
        password.size < MIN_PASSWORD_LENGTH -> "Use at least $MIN_PASSWORD_LENGTH characters."
        password.none { it.isLetter() } -> "Use at least one letter."
        password.all { it == password[0] } -> "Choose a less predictable password."
        else -> null
    }

    /** Header written at the start of every backup file. */
    data class Header(val kdf: KdfParams, val keyCheck: String, val noncePrefix: ByteArray, val chunkBytes: Int) {
        fun toBytes(): ByteArray = JSONObject()
            .put("format", "chaty-cloud-backup")
            .put("v", FORMAT_VERSION)
            .put("kdf", kdf.toJson())
            .put("key_check", keyCheck)
            .put("nonce_prefix", b64(noncePrefix))
            .put("chunk_bytes", chunkBytes)
            .toString().toByteArray(Charsets.UTF_8)
    }

    /** Reads only the header (KDF settings and key check), for a file whose metadata is not at hand. */
    fun readHeader(input: InputStream): Header = readHeaderWithBytes(DataInputStream(input)).first

    private fun readHeaderWithBytes(input: DataInputStream): Pair<Header, ByteArray> {
        try {
            val magic = ByteArray(4).also { input.readFully(it) }
            if (!magic.contentEquals(MAGIC)) throw CorruptBackupException("This is not a Chaty backup.")
            val version = input.readUnsignedByte()
            if (version != FORMAT_VERSION) throw CorruptBackupException("This backup was made by a newer Chaty. Update the app.")
            val length = input.readInt()
            if (length !in 2..MAX_HEADER_BYTES) throw CorruptBackupException("The backup header is damaged.")
            val bytes = ByteArray(length).also { input.readFully(it) }
            val json = try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (e: Exception) {
                throw CorruptBackupException("The backup header is damaged.", e)
            }
            val header = try {
                Header(
                    kdf = KdfParams.fromJson(json.getJSONObject("kdf")),
                    keyCheck = json.getString("key_check"),
                    noncePrefix = unb64(json.getString("nonce_prefix")),
                    chunkBytes = json.getInt("chunk_bytes"),
                )
            } catch (e: Exception) {
                throw CorruptBackupException("The backup header is damaged.", e)
            }
            if (header.noncePrefix.size != NONCE_PREFIX_BYTES || header.chunkBytes !in 4096..(8 shl 20)) {
                throw CorruptBackupException("The backup header is damaged.")
            }
            return header to bytes
        } catch (e: EOFException) {
            throw CorruptBackupException("The backup is cut short.", e)
        }
    }

    /** Encrypts everything written to the returned stream into [sink]. [close] writes the final chunk and closes
     *  [sink]; until then the file is not a complete backup. */
    fun encryptingStream(sink: OutputStream, key: BackupKey, random: SecureRandom = SecureRandom(),
                         chunkBytes: Int = CHUNK_BYTES): OutputStream {
        val header = Header(key.kdf, key.keyCheck, ByteArray(NONCE_PREFIX_BYTES).also(random::nextBytes), chunkBytes)
        val headerBytes = header.toBytes()
        sink.write(MAGIC)
        sink.write(FORMAT_VERSION)
        sink.write(int32(headerBytes.size))
        sink.write(headerBytes)
        return EncryptingStream(sink, key.encKey, header, sha256(headerBytes))
    }

    /** Authenticated plaintext of a backup made by [encryptingStream]. Throws [WrongKeyException] before reading any
     *  content when [key] is not the one the backup was made with, and [CorruptBackupException] on any damage,
     *  including a file that ends early. */
    fun decryptingStream(source: InputStream, key: BackupKey): InputStream {
        val data = DataInputStream(source)
        val (header, headerBytes) = readHeaderWithBytes(data)
        if (header.kdf != key.kdf || !key.matches(header.keyCheck)) throw WrongKeyException()
        return DecryptingStream(data, key.encKey, header, sha256(headerBytes))
    }

    private class EncryptingStream(
        private val sink: OutputStream,
        encKey: ByteArray,
        private val header: Header,
        private val headerHash: ByteArray,
    ) : FilterOutputStream(sink) {
        private val keySpec = SecretKeySpec(encKey.copyOf(), "AES")
        private val buffer = ByteArray(header.chunkBytes)
        private var filled = 0
        private var index = 0L
        private var closed = false

        override fun write(b: Int) { write(byteArrayOf(b.toByte()), 0, 1) }

        override fun write(b: ByteArray, off: Int, len: Int) {
            check(!closed) { "Backup stream closed." }
            var o = off
            var left = len
            while (left > 0) {
                if (filled == buffer.size) flushChunk(final = false)
                val n = minOf(left, buffer.size - filled)
                System.arraycopy(b, o, buffer, filled, n)
                filled += n; o += n; left -= n
            }
        }

        private fun flushChunk(final: Boolean) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(TAG_BYTES * 8, nonce(header.noncePrefix, index)))
            cipher.updateAAD(aad(headerHash, index, final))
            sink.write(cipher.doFinal(buffer, 0, filled))
            filled = 0
            index++
        }

        override fun flush() { sink.flush() }

        override fun close() {
            if (closed) return
            // A full buffer is never the last chunk: the last chunk is the one holding fewer than chunkBytes (maybe 0).
            if (filled == buffer.size) flushChunk(final = false)
            flushChunk(final = true)
            closed = true
            buffer.fill(0)
            sink.flush()
            sink.close()
        }
    }

    private class DecryptingStream(
        private val source: DataInputStream,
        encKey: ByteArray,
        private val header: Header,
        private val headerHash: ByteArray,
    ) : InputStream() {
        private val keySpec = SecretKeySpec(encKey.copyOf(), "AES")
        private val sealedSize = header.chunkBytes + TAG_BYTES
        private val sealed = ByteArray(sealedSize)
        private var plain = ByteArray(0)
        private var pos = 0
        private var index = 0L
        private var finished = false

        private fun readSealed(): Int {
            var total = 0
            while (total < sealedSize) {
                val n = source.read(sealed, total, sealedSize - total)
                if (n < 0) break
                total += n
            }
            return total
        }

        private fun nextChunk(): Boolean {
            if (finished) return false
            val got = readSealed()
            if (got < TAG_BYTES) throw CorruptBackupException("The backup is cut short.")
            val final = got < sealedSize
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(TAG_BYTES * 8, nonce(header.noncePrefix, index)))
            cipher.updateAAD(aad(headerHash, index, final))
            plain = try {
                cipher.doFinal(sealed, 0, got)
            } catch (e: AEADBadTagException) {
                // A full-size chunk followed by the end of the file fails here too: it was sealed as "not last".
                throw CorruptBackupException("The backup is damaged or was changed (part ${index + 1}).", e)
            }
            pos = 0
            index++
            if (final) {
                if (source.read() >= 0) throw CorruptBackupException("The backup has extra data after its end.")
                finished = true
            }
            return true
        }

        override fun read(): Int {
            while (pos >= plain.size) { if (!nextChunk()) return -1 }
            return plain[pos++].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= plain.size) { if (!nextChunk()) return -1 }
            val n = minOf(len, plain.size - pos)
            System.arraycopy(plain, pos, b, off, n)
            pos += n
            return n
        }

        override fun close() { source.close() }
    }

    // ---- helpers ----

    private fun nonce(prefix: ByteArray, index: Long): ByteArray {
        require(index in 0..0xFFFF_FFFFL) { "Backup too large." }
        return prefix + int32(index.toInt())
    }

    private fun aad(headerHash: ByteArray, index: Long, final: Boolean): ByteArray =
        headerHash + int32(index.toInt()) + byteArrayOf(if (final) 1 else 0)

    private fun int32(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

    internal fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

    private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun b64(bytes: ByteArray): String = Base64.Default.encode(bytes)
    fun unb64(text: String): ByteArray = Base64.Default.decode(text)

    /** Serialised derived key for keeping on the phone (in encrypted storage) so scheduled backups need no typing. */
    fun exportKey(key: BackupKey): String = JSONObject()
        .put("enc", b64(key.encKey)).put("check", b64(key.checkKey)).put("kdf", key.kdf.toJson()).toString()

    fun importKey(text: String): BackupKey {
        val json = JSONObject(text)
        return BackupKey(unb64(json.getString("enc")), unb64(json.getString("check")), KdfParams.fromJson(json.getJSONObject("kdf")))
    }
}

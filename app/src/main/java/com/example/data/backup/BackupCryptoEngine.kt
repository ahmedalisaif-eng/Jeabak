package com.example.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class BackupCryptoError {
    EMPTY_OR_CORRUPT_HEADER,
    UNSUPPORTED_VERSION,
    PASSPHRASE_REQUIRED,
    PASSPHRASE_TOO_SHORT,
    WRONG_PASSPHRASE_OR_TAMPERED,
    CHECKSUM_MISMATCH,
    PAYLOAD_TOO_LARGE
}

class BackupCryptoException(
    val error: BackupCryptoError,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

data class DecodedBackupEnvelope(
    val payloadJson: String,
    val wasEncrypted: Boolean,
    val sha256Checksum: String
)

/**
 * Authenticated, compressed backup container format:
 *   [0..3]  Magic "JBBK"
 *   [4]     Format version (0x02)
 *   [5]     Flags (0x01 = AES-256-GCM + PBKDF2-HMAC-SHA256, 0x00 = GZIP JSON only)
 *   If encrypted:
 *     [6..9]    PBKDF2 iteration count (big-endian int)
 *     [10..25]  Random 16-byte salt
 *     [26..37]  Random 12-byte GCM IV
 *     [38..end] AES-256-GCM ciphertext + 128-bit tag over GZIP(UTF-8 JSON)
 *   If unencrypted:
 *     [6..end]  GZIP(UTF-8 JSON)
 */
object BackupCryptoEngine {
    private val MAGIC = byteArrayOf('J'.code.toByte(), 'B'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    const val FORMAT_VERSION: Byte = 0x02
    const val FLAG_UNENCRYPTED: Byte = 0x00
    const val FLAG_ENCRYPTED: Byte = 0x01
    const val MIN_PASSPHRASE_LENGTH = 6
    const val DEFAULT_ITERATIONS = 120_000
    const val MAX_COMPRESSED_BYTES = 30 * 1024 * 1024 // 30 MB
    const val MAX_DECOMPRESSED_BYTES = 60 * 1024 * 1024 // 60 MB zip-bomb defense

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val KEY_BITS = 256
    private val random = SecureRandom()

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun encode(
        payloadJson: String,
        passphrase: CharArray?,
        iterations: Int = DEFAULT_ITERATIONS
    ): Pair<ByteArray, String> {
        val rawBytes = payloadJson.toByteArray(Charsets.UTF_8)
        if (rawBytes.size > MAX_DECOMPRESSED_BYTES) {
            throw BackupCryptoException(BackupCryptoError.PAYLOAD_TOO_LARGE, "Backup payload exceeds maximum size limit.")
        }
        val checksum = sha256Hex(rawBytes)
        val compressed = gzipCompress(rawBytes)
        if (compressed.size > MAX_COMPRESSED_BYTES) {
            throw BackupCryptoException(BackupCryptoError.PAYLOAD_TOO_LARGE, "Compressed backup exceeds 30 MB limit.")
        }

        val encrypted = passphrase != null && passphrase.isNotEmpty()
        if (!encrypted) {
            val out = ByteArrayOutputStream(6 + compressed.size)
            out.write(MAGIC)
            out.write(FORMAT_VERSION.toInt())
            out.write(FLAG_UNENCRYPTED.toInt())
            out.write(compressed)
            return out.toByteArray() to checksum
        }

        if (passphrase.size < MIN_PASSPHRASE_LENGTH) {
            throw BackupCryptoException(
                BackupCryptoError.PASSPHRASE_TOO_SHORT,
                "Backup passphrase must be at least $MIN_PASSPHRASE_LENGTH characters."
            )
        }

        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val header = ByteBuffer.allocate(MAGIC.size + 2 + 4 + SALT_BYTES + IV_BYTES)
            .put(MAGIC)
            .put(FORMAT_VERSION)
            .put(FLAG_ENCRYPTED)
            .putInt(iterations)
            .put(salt)
            .put(iv)
            .array()

        val keyBytes = deriveAesKey(passphrase, salt, iterations)
        val cipherBytes = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)
            cipher.doFinal(compressed)
        } finally {
            keyBytes.fill(0)
        }

        val out = ByteArrayOutputStream(header.size + cipherBytes.size)
        out.write(header)
        out.write(cipherBytes)
        return out.toByteArray() to checksum
    }

    fun isEncryptedBackup(fileBytes: ByteArray): Boolean {
        if (fileBytes.size < 6) return false
        for (i in MAGIC.indices) {
            if (fileBytes[i] != MAGIC[i]) return false
        }
        return fileBytes[5] == FLAG_ENCRYPTED
    }

    fun decode(
        fileBytes: ByteArray,
        passphrase: CharArray?
    ): DecodedBackupEnvelope {
        if (fileBytes.size < 6 || fileBytes.size > MAX_COMPRESSED_BYTES + 1024) {
            throw BackupCryptoException(BackupCryptoError.EMPTY_OR_CORRUPT_HEADER, "Invalid or oversized backup file.")
        }
        for (i in MAGIC.indices) {
            if (fileBytes[i] != MAGIC[i]) {
                throw BackupCryptoException(BackupCryptoError.EMPTY_OR_CORRUPT_HEADER, "Unrecognized backup format header.")
            }
        }
        val version = fileBytes[4]
        if (version != FORMAT_VERSION) {
            throw BackupCryptoException(BackupCryptoError.UNSUPPORTED_VERSION, "Unsupported backup format version: $version")
        }
        val flags = fileBytes[5]
        return when (flags) {
            FLAG_UNENCRYPTED -> {
                val compressed = fileBytes.copyOfRange(6, fileBytes.size)
                val raw = gzipDecompressBounded(compressed)
                DecodedBackupEnvelope(
                    payloadJson = String(raw, Charsets.UTF_8),
                    wasEncrypted = false,
                    sha256Checksum = sha256Hex(raw)
                )
            }
            FLAG_ENCRYPTED -> {
                val headerSize = MAGIC.size + 2 + 4 + SALT_BYTES + IV_BYTES
                if (fileBytes.size <= headerSize + 16) {
                    throw BackupCryptoException(BackupCryptoError.EMPTY_OR_CORRUPT_HEADER, "Encrypted backup file is truncated.")
                }
                if (passphrase == null || passphrase.isEmpty()) {
                    throw BackupCryptoException(BackupCryptoError.PASSPHRASE_REQUIRED, "Passphrase is required to decrypt this backup.")
                }
                val buffer = ByteBuffer.wrap(fileBytes, 6, headerSize - 6)
                val iterations = buffer.int
                if (iterations < 10_000 || iterations > 1_000_000) {
                    throw BackupCryptoException(BackupCryptoError.EMPTY_OR_CORRUPT_HEADER, "Invalid encryption parameters.")
                }
                val salt = ByteArray(SALT_BYTES).also { buffer.get(it) }
                val iv = ByteArray(IV_BYTES).also { buffer.get(it) }
                val header = fileBytes.copyOfRange(0, headerSize)
                val ciphertext = fileBytes.copyOfRange(headerSize, fileBytes.size)
                val keyBytes = deriveAesKey(passphrase, salt, iterations)
                val compressed = try {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
                    cipher.updateAAD(header)
                    cipher.doFinal(ciphertext)
                } catch (e: AEADBadTagException) {
                    throw BackupCryptoException(
                        BackupCryptoError.WRONG_PASSPHRASE_OR_TAMPERED,
                        "Wrong passphrase or backup file was modified.",
                        e
                    )
                } finally {
                    keyBytes.fill(0)
                }
                val raw = gzipDecompressBounded(compressed)
                DecodedBackupEnvelope(
                    payloadJson = String(raw, Charsets.UTF_8),
                    wasEncrypted = true,
                    sha256Checksum = sha256Hex(raw)
                )
            }
            else -> throw BackupCryptoException(BackupCryptoError.EMPTY_OR_CORRUPT_HEADER, "Unknown backup flags byte.")
        }
    }

    private fun deriveAesKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun gzipCompress(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { gzip ->
            gzip.write(data)
        }
        return bos.toByteArray()
    }

    private fun gzipDecompressBounded(compressed: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = gzip.read(buf)
                if (read == -1) break
                total += read
                if (total > MAX_DECOMPRESSED_BYTES) {
                    throw BackupCryptoException(BackupCryptoError.PAYLOAD_TOO_LARGE, "Expanded backup exceeds safety cap.")
                }
                bos.write(buf, 0, read)
            }
        }
        return bos.toByteArray()
    }
}

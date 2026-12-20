package com.example.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.security.PinSecurityPolicy
import com.example.domain.security.PinVerificationOutcome
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encryption abstraction so production uses hardware-backed Android Keystore AES-256-GCM
 * while local JVM unit tests can supply a deterministic in-memory test cipher.
 */
interface LocalSecretCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String?
}

class AndroidKeyStoreCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : LocalSecretCipher {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    override fun decrypt(ciphertext: String): String? {
        return runCatching {
            val parts = ciphertext.split(':')
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrNull()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "jeebak_secure_storage_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/**
 * Hardware-backed secure storage for device-bound security metadata (never synced, never backed up
 * by Android Auto Backup, excluded in backup_rules.xml & data_extraction_rules.xml).
 *
 * Stores ONLY salted PBKDF2 PIN verifiers and lockout counters encrypted under AES-256-GCM.
 */
class SecureStorageManager(
    private val prefs: SharedPreferences,
    private val cipher: LocalSecretCipher
) {
    constructor(context: Context) : this(
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        cipher = AndroidKeyStoreCipher()
    )

    private fun putEncrypted(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) {
            editor.remove(key)
        } else {
            editor.putString(key, cipher.encrypt(value))
        }
        editor.apply()
    }

    private fun getDecrypted(key: String): String? {
        return runCatching {
            val raw = prefs.getString(key, null) ?: return null
            cipher.decrypt(raw)
        }.getOrNull()
    }

    fun hasPinConfigured(): Boolean = runCatching {
        !getDecrypted(KEY_PIN_VERIFIER).isNullOrBlank()
    }.getOrDefault(false)

    fun saveNewPin(pinChars: CharArray): Result<Unit> {
        val raw = String(pinChars)
        val validation = PinSecurityPolicy.validateNewPin(raw)
        if (validation is com.example.domain.security.PinValidationResult.Invalid) {
            pinChars.fill('\u0000')
            return Result.failure(IllegalArgumentException(validation.error.name))
        }
        return try {
            val verifier = PinSecurityPolicy.hashPin(pinChars)
            putEncrypted(KEY_PIN_VERIFIER, verifier)
            resetLockout()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            pinChars.fill('\u0000')
        }
    }

    fun clearPin() {
        runCatching {
            putEncrypted(KEY_PIN_VERIFIER, null)
            resetLockout()
        }
    }

    fun getFailedAttempts(): Int = getDecrypted(KEY_FAILED_ATTEMPTS)?.toIntOrNull() ?: 0

    fun getLockoutUntilMillis(): Long = getDecrypted(KEY_LOCKOUT_UNTIL)?.toLongOrNull() ?: 0L

    fun isCurrentlyLockedOut(nowMillis: Long = System.currentTimeMillis()): Boolean =
        getLockoutUntilMillis() > nowMillis

    fun resetLockout() {
        putEncrypted(KEY_FAILED_ATTEMPTS, "0")
        putEncrypted(KEY_LOCKOUT_UNTIL, "0")
    }

    fun verifyPin(
        pinChars: CharArray,
        nowMillis: Long = System.currentTimeMillis()
    ): PinVerificationOutcome {
        return try {
            val currentLockout = getLockoutUntilMillis()
            if (currentLockout > nowMillis) {
                return PinVerificationOutcome(
                    success = false,
                    remainingAttemptsBeforeLock = 0,
                    lockoutUntilMillis = currentLockout,
                    lockedOut = true
                )
            }
            val verifier = getDecrypted(KEY_PIN_VERIFIER)
            val matched = PinSecurityPolicy.verifyPin(pinChars, verifier)
            if (matched) {
                resetLockout()
                PinVerificationOutcome(
                    success = true,
                    remainingAttemptsBeforeLock = PinSecurityPolicy.MAX_FREE_ATTEMPTS,
                    lockoutUntilMillis = 0L,
                    lockedOut = false
                )
            } else {
                val nextAttempts = getFailedAttempts() + 1
                val cooldown = PinSecurityPolicy.computeLockoutDurationMillis(nextAttempts)
                val nextLockoutUntil = if (cooldown > 0L) nowMillis + cooldown else 0L
                putEncrypted(KEY_FAILED_ATTEMPTS, nextAttempts.toString())
                putEncrypted(KEY_LOCKOUT_UNTIL, nextLockoutUntil.toString())
                val remaining = (PinSecurityPolicy.MAX_FREE_ATTEMPTS - nextAttempts).coerceAtLeast(0)
                PinVerificationOutcome(
                    success = false,
                    remainingAttemptsBeforeLock = remaining,
                    lockoutUntilMillis = nextLockoutUntil,
                    lockedOut = nextLockoutUntil > nowMillis
                )
            }
        } finally {
            pinChars.fill('\u0000')
        }
    }

    fun saveLastBackupChecksum(checksumSha256: String?) {
        putEncrypted(KEY_LAST_BACKUP_CHECKSUM, checksumSha256)
    }

    fun getLastBackupChecksum(): String? = getDecrypted(KEY_LAST_BACKUP_CHECKSUM)

    companion object {
        const val PREFS_NAME = "jeebak_secure_prefs"
        private const val KEY_PIN_VERIFIER = "pin_verifier"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val KEY_LAST_BACKUP_CHECKSUM = "last_backup_checksum"
    }
}

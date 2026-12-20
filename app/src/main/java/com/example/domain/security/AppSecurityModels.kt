package com.example.domain.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class AppLockTimeout(val durationMillis: Long) {
    IMMEDIATE(0L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(300_000L),
    FIFTEEN_MINUTES(900_000L);

    companion object {
        fun fromRaw(raw: String?): AppLockTimeout =
            entries.firstOrNull { it.name == raw } ?: ONE_MINUTE
    }
}

enum class PinValidationError {
    INVALID_LENGTH,
    NON_DIGITS_ONLY,
    WEAK_REPEATED,
    WEAK_SEQUENTIAL
}

sealed interface PinValidationResult {
    data object Valid : PinValidationResult
    data class Invalid(val error: PinValidationError) : PinValidationResult
}

data class PinVerificationOutcome(
    val success: Boolean,
    val remainingAttemptsBeforeLock: Int,
    val lockoutUntilMillis: Long,
    val lockedOut: Boolean
)

/**
 * Pure-Kotlin PIN policy, PBKDF2-HMAC-SHA256 hashing, lockout backoff, and session timeout rules.
 * Never stores, compares, or logs plaintext PINs.
 */
object PinSecurityPolicy {
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 6
    const val PBKDF2_ITERATIONS = 120_000
    const val SALT_BYTES = 16
    const val DERIVED_KEY_BITS = 256
    const val MAX_FREE_ATTEMPTS = 5

    private val random = SecureRandom()

    fun validateNewPin(rawPin: String): PinValidationResult {
        if (rawPin.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) {
            return PinValidationResult.Invalid(PinValidationError.INVALID_LENGTH)
        }
        if (!rawPin.all { it in '0'..'9' }) {
            return PinValidationResult.Invalid(PinValidationError.NON_DIGITS_ONLY)
        }
        if (rawPin.toSet().size == 1) {
            return PinValidationResult.Invalid(PinValidationError.WEAK_REPEATED)
        }
        if (isSequential(rawPin)) {
            return PinValidationResult.Invalid(PinValidationError.WEAK_SEQUENTIAL)
        }
        return PinValidationResult.Valid
    }

    private fun isSequential(pin: String): Boolean {
        val diffs = pin.zipWithNext { a, b -> (b - a) }
        return diffs.all { it == 1 } || diffs.all { it == -1 }
    }

    /**
     * Produces an encoded verifier string: "v1$<iterations>$<saltHex>$<hashHex>".
     */
    fun hashPin(pinChars: CharArray, iterations: Int = PBKDF2_ITERATIONS): String {
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        val derived = deriveKey(pinChars, salt, iterations)
        return try {
            "v1$$iterations$${salt.toHexStringLower()}$${derived.toHexStringLower()}"
        } finally {
            derived.fill(0)
        }
    }

    /**
     * Constant-time verification against a stored verifier string.
     */
    fun verifyPin(pinChars: CharArray, storedVerifier: String?): Boolean {
        if (storedVerifier.isNullOrBlank()) return false
        val parts = storedVerifier.split('$')
        if (parts.size != 4 || parts[0] != "v1") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations < 10_000 || iterations > 1_000_000) return false
        val salt = parts[2].hexToByteArrayOrNull() ?: return false
        val expectedHash = parts[3].hexToByteArrayOrNull() ?: return false
        if (salt.size < 8 || expectedHash.isEmpty()) return false
        val candidateHash = deriveKey(pinChars, salt, iterations)
        return try {
            MessageDigest.isEqual(expectedHash, candidateHash)
        } finally {
            candidateHash.fill(0)
        }
    }

    private fun ByteArray.toHexStringLower(): String {
        val chars = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = chars[v ushr 4]
            out[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(out)
    }

    private fun String.hexToByteArrayOrNull(): ByteArray? {
        if (length == 0 || length % 2 != 0) return null
        val out = ByteArray(length / 2)
        for (i in out.indices) {
            val hi = Character.digit(this[i * 2], 16)
            val lo = Character.digit(this[i * 2 + 1], 16)
            if (hi == -1 || lo == -1) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun deriveKey(pinChars: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pinChars, salt, iterations, DERIVED_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun computeLockoutDurationMillis(failedAttempts: Int): Long {
        return when {
            failedAttempts < MAX_FREE_ATTEMPTS -> 0L
            failedAttempts == MAX_FREE_ATTEMPTS -> 30_000L
            failedAttempts == MAX_FREE_ATTEMPTS + 1 -> 60_000L
            failedAttempts == MAX_FREE_ATTEMPTS + 2 -> 120_000L
            else -> 300_000L
        }
    }

    fun shouldLockOnResume(
        hasAuthFactor: Boolean,
        lastBackgroundAtMillis: Long,
        nowMillis: Long,
        timeout: AppLockTimeout
    ): Boolean {
        if (!hasAuthFactor) return false
        if (lastBackgroundAtMillis <= 0L) return true
        val elapsed = (nowMillis - lastBackgroundAtMillis).coerceAtLeast(0L)
        return elapsed >= timeout.durationMillis
    }
}

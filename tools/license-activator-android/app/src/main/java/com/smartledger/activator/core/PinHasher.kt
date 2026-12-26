package com.smartledger.activator.core

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Local owner PIN hashing using PBKDF2WithHmacSHA256 + random salt + constant-time verification.
 */
object PinHasher {
    private const val ALGO = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private val secureRandom = SecureRandom()

    data class PinRecord(val saltBase64: String, val hashBase64: String)

    fun hash(pin: String): PinRecord {
        require(pin.length in 4..8 && pin.all { it in '0'..'9' }) {
            "رمز PIN يجب أن يتكون من 4 إلى 8 أرقام"
        }
        val salt = ByteArray(16).also(secureRandom::nextBytes)
        val derived = derive(pin, salt)
        val b64 = Base64.getEncoder()
        return PinRecord(b64.encodeToString(salt), b64.encodeToString(derived))
    }

    fun verify(pin: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (pin.isEmpty() || saltBase64.isBlank() || expectedHashBase64.isBlank()) return false
        val b64 = Base64.getDecoder()
        val salt = runCatching { b64.decode(saltBase64) }.getOrNull() ?: return false
        val expected = runCatching { b64.decode(expectedHashBase64) }.getOrNull() ?: return false
        val actual = derive(pin, salt)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}

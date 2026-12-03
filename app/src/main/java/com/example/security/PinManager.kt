package com.example.security

import com.example.crypto.AesGcmCipher
import com.example.crypto.Base64Codec

data class PinCredential(
  val hashBase64: String,
  val saltBase64: String,
)

/**
 * Handles PBKDF2-SHA256 salted PIN hashing and constant-time verification.
 * Plaintext PINs are never persisted or logged.
 */
object PinManager {
  private const val SALT_BYTES = 16
  private const val ITERATIONS = 120_000
  const val MIN_PIN_LENGTH = 4
  const val MAX_PIN_LENGTH = 8

  fun isValidPinFormat(pin: String): Boolean {
    return pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }
  }

  fun createCredential(pin: String): PinCredential {
    require(isValidPinFormat(pin)) { "PIN must be $MIN_PIN_LENGTH to $MAX_PIN_LENGTH digits" }
    val salt = AesGcmCipher.randomBytes(SALT_BYTES)
    val chars = pin.toCharArray()
    val hash = try {
      AesGcmCipher.deriveHashPbkdf2(chars, salt, ITERATIONS)
    } finally {
      chars.fill('\u0000')
    }
    return PinCredential(
      hashBase64 = Base64Codec.encode(hash),
      saltBase64 = Base64Codec.encode(salt),
    )
  }

  fun verify(pin: String, stored: PinCredential): Boolean {
    if (!isValidPinFormat(pin)) return false
    val salt = runCatching { Base64Codec.decode(stored.saltBase64) }.getOrNull() ?: return false
    val expectedHash = runCatching { Base64Codec.decode(stored.hashBase64) }.getOrNull() ?: return false
    val chars = pin.toCharArray()
    val actualHash = try {
      AesGcmCipher.deriveHashPbkdf2(chars, salt, ITERATIONS)
    } finally {
      chars.fill('\u0000')
    }
    return AesGcmCipher.constantTimeEquals(actualHash, expectedHash)
  }
}

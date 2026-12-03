package com.example.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedBlob(
  val ciphertext: ByteArray,
  val iv: ByteArray,
)

/**
 * Authenticated AES-256-GCM encryption, PBKDF2-HMAC-SHA256, RFC 5869 HKDF-SHA256 domain key
 * separation, HMAC-SHA256 integrity verification, and zeroization utilities.
 */
object AesGcmCipher {
  private const val TRANSFORMATION = "AES/GCM/NoPadding"
  private const val GCM_TAG_BITS = 128
  const val GCM_IV_BYTES = 12
  const val AES_256_KEY_BYTES = 32
  const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
  private const val HMAC_SHA256 = "HmacSHA256"
  private const val SHA256_HASH_LEN = 32

  private val secureRandom = SecureRandom()

  fun randomBytes(length: Int): ByteArray {
    val bytes = ByteArray(length)
    secureRandom.nextBytes(bytes)
    return bytes
  }

  fun generateAes256Key(): SecretKey {
    return SecretKeySpec(randomBytes(AES_256_KEY_BYTES), "AES")
  }

  fun encrypt(
    plaintext: ByteArray,
    key: SecretKey,
    aad: ByteArray? = null,
  ): EncryptedBlob {
    val iv = randomBytes(GCM_IV_BYTES)
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    if (aad != null && aad.isNotEmpty()) {
      cipher.updateAAD(aad)
    }
    val ciphertext = cipher.doFinal(plaintext)
    return EncryptedBlob(ciphertext = ciphertext, iv = iv)
  }

  fun decrypt(
    ciphertext: ByteArray,
    iv: ByteArray,
    key: SecretKey,
    aad: ByteArray? = null,
  ): ByteArray {
    require(iv.size == GCM_IV_BYTES) { "Invalid GCM IV length" }
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    if (aad != null && aad.isNotEmpty()) {
      cipher.updateAAD(aad)
    }
    return cipher.doFinal(ciphertext)
  }

  fun deriveKeyPbkdf2(
    password: CharArray,
    salt: ByteArray,
    iterations: Int = 310_000,
    keyLengthBits: Int = 256,
  ): SecretKey {
    val spec = PBEKeySpec(password, salt, iterations, keyLengthBits)
    return try {
      val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
      val keyBytes = factory.generateSecret(spec).encoded
      SecretKeySpec(keyBytes, "AES")
    } finally {
      spec.clearPassword()
    }
  }

  fun deriveHashPbkdf2(
    secretChars: CharArray,
    salt: ByteArray,
    iterations: Int = 120_000,
    hashLengthBits: Int = 256,
  ): ByteArray {
    val spec = PBEKeySpec(secretChars, salt, iterations, hashLengthBits)
    return try {
      val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
      factory.generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
    }
  }

  /**
   * RFC 5869 HKDF-SHA256 Extract-and-Expand for cryptographic domain separation.
   */
  fun hkdfSha256(
    ikm: ByteArray,
    salt: ByteArray = ByteArray(SHA256_HASH_LEN),
    info: ByteArray = ByteArray(0),
    outputLengthBytes: Int = AES_256_KEY_BYTES,
  ): ByteArray {
    require(ikm.isNotEmpty()) { "Input keying material must not be empty" }
    require(outputLengthBytes in 1..(255 * SHA256_HASH_LEN)) { "Invalid HKDF output length" }

    val effectiveSalt = if (salt.isEmpty()) ByteArray(SHA256_HASH_LEN) else salt
    val prk = hmacSha256(effectiveSalt, ikm)
    val okm = ByteArray(outputLengthBytes)
    var previousBlock = ByteArray(0)
    try {
      var offset = 0
      var counter = 1
      val mac = Mac.getInstance(HMAC_SHA256)
      mac.init(SecretKeySpec(prk, HMAC_SHA256))
      while (offset < outputLengthBytes) {
        mac.reset()
        if (previousBlock.isNotEmpty()) {
          mac.update(previousBlock)
        }
        if (info.isNotEmpty()) {
          mac.update(info)
        }
        mac.update(counter.toByte())
        val currentBlock = mac.doFinal()
        val toCopy = minOf(currentBlock.size, outputLengthBytes - offset)
        System.arraycopy(currentBlock, 0, okm, offset, toCopy)
        previousBlock.fill(0)
        previousBlock = currentBlock
        offset += toCopy
        counter++
      }
      return okm
    } finally {
      prk.fill(0)
      previousBlock.fill(0)
    }
  }

  fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
    require(key.isNotEmpty()) { "HMAC key must not be empty" }
    val mac = Mac.getInstance(HMAC_SHA256)
    mac.init(SecretKeySpec(key, HMAC_SHA256))
    return mac.doFinal(data)
  }

  fun verifyHmacSha256(key: ByteArray, data: ByteArray, expectedTag: ByteArray): Boolean {
    if (expectedTag.size != SHA256_HASH_LEN) return false
    val actual = hmacSha256(key, data)
    return try {
      MessageDigest.isEqual(actual, expectedTag)
    } finally {
      actual.fill(0)
    }
  }

  fun sha256Hex(data: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(data)
    return digest.joinToString(separator = "") { "%02x".format(it) }
  }

  fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
    return MessageDigest.isEqual(a, b)
  }

  fun wipe(bytes: ByteArray?) {
    bytes?.fill(0)
  }

  fun wipe(chars: CharArray?) {
    chars?.fill('\u0000')
  }
}

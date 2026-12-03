package com.example.crypto

import com.example.domain.model.HashAlgorithm
import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * RFC 4226 (HOTP) and RFC 6238 (TOTP) cryptographic OTP engine.
 * Supports SHA-1, SHA-256, and SHA-512 with configurable digits (6, 7, 8) and period.
 */
object OtpEngine {
  private val DIGITS_POWER = longArrayOf(
    1L,
    10L,
    100L,
    1_000L,
    10_000L,
    100_000L,
    1_000_000L,
    10_000_000L,
    100_000_000L,
    1_000_000_000L,
  )

  /**
   * Generates an RFC 4226 HOTP code for the given [secret] bytes and 64-bit [counter].
   */
  fun generateHotp(
    secret: ByteArray,
    counter: Long,
    digits: Int = 6,
    algorithm: HashAlgorithm = HashAlgorithm.SHA1,
  ): String {
    require(secret.isNotEmpty()) { "Secret key must not be empty" }
    require(counter >= 0L) { "HOTP counter must be non-negative" }
    require(digits in 6..9) { "Digits must be between 6 and 9" }

    val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
    val mac = Mac.getInstance(algorithm.jcaName)
    mac.init(SecretKeySpec(secret, algorithm.jcaName))
    val hash = mac.doFinal(counterBytes)

    // RFC 4226 Section 5.3 Dynamic Truncation
    val offset = hash[hash.lastIndex].toInt() and 0x0F
    val binary =
      ((hash[offset].toInt() and 0x7F) shl 24) or
        ((hash[offset + 1].toInt() and 0xFF) shl 16) or
        ((hash[offset + 2].toInt() and 0xFF) shl 8) or
        (hash[offset + 3].toInt() and 0xFF)

    val otp = (binary.toLong() and 0x7FFFFFFFL) % DIGITS_POWER[digits]
    return otp.toString().padStart(digits, '0')
  }

  /**
   * Generates an RFC 6238 TOTP code for [epochSeconds] with optional [clockDriftSeconds].
   */
  fun generateTotp(
    secret: ByteArray,
    epochSeconds: Long,
    periodSeconds: Int = 30,
    digits: Int = 6,
    algorithm: HashAlgorithm = HashAlgorithm.SHA1,
    t0Seconds: Long = 0L,
    clockDriftSeconds: Long = 0L,
  ): String {
    require(periodSeconds in 1..300) { "TOTP period must be between 1 and 300 seconds" }
    val adjustedTime = epochSeconds + clockDriftSeconds
    val timeStep = Math.floorDiv(adjustedTime - t0Seconds, periodSeconds.toLong())
    require(timeStep >= 0L) { "Computed time step must be non-negative" }
    return generateHotp(
      secret = secret,
      counter = timeStep,
      digits = digits,
      algorithm = algorithm,
    )
  }

  /**
   * Generates the upcoming TOTP code for the next time window.
   */
  fun generateNextTotp(
    secret: ByteArray,
    epochSeconds: Long,
    periodSeconds: Int = 30,
    digits: Int = 6,
    algorithm: HashAlgorithm = HashAlgorithm.SHA1,
    clockDriftSeconds: Long = 0L,
  ): String {
    return generateTotp(
      secret = secret,
      epochSeconds = epochSeconds + periodSeconds,
      periodSeconds = periodSeconds,
      digits = digits,
      algorithm = algorithm,
      clockDriftSeconds = clockDriftSeconds,
    )
  }

  /**
   * Verifies a candidate TOTP code across `[-windowSteps, +windowSteps]` for clock drift tolerance.
   */
  fun verifyTotpWithDrift(
    secret: ByteArray,
    candidateCode: String,
    epochSeconds: Long,
    periodSeconds: Int = 30,
    digits: Int = 6,
    algorithm: HashAlgorithm = HashAlgorithm.SHA1,
    windowSteps: Int = 1,
    clockDriftSeconds: Long = 0L,
  ): Boolean {
    val sanitized = candidateCode.filter { it.isDigit() }
    if (sanitized.length != digits) return false
    val adjustedTime = epochSeconds + clockDriftSeconds
    val baseStep = Math.floorDiv(adjustedTime, periodSeconds.toLong())
    for (delta in -windowSteps..windowSteps) {
      val step = baseStep + delta
      if (step < 0L) continue
      val expected = generateHotp(secret, step, digits, algorithm)
      if (AesGcmCipher.constantTimeEquals(expected.toByteArray(), sanitized.toByteArray())) {
        return true
      }
    }
    return false
  }

  /**
   * Returns how many seconds remain in the current TOTP period (`1..periodSeconds`).
   */
  fun remainingSeconds(
    epochMillis: Long,
    periodSeconds: Int = 30,
    clockDriftSeconds: Long = 0L,
  ): Int {
    val periodMillis = periodSeconds * 1000L
    val adjustedMillis = epochMillis + (clockDriftSeconds * 1000L)
    val elapsedInStep = Math.floorMod(adjustedMillis, periodMillis)
    val remainingMillis = periodMillis - elapsedInStep
    return ((remainingMillis + 999L) / 1000L).toInt().coerceIn(1, periodSeconds)
  }

  /**
   * Returns smooth progress fraction in `[0f, 1f]` representing remaining time in the current window.
   */
  fun remainingProgress(
    epochMillis: Long,
    periodSeconds: Int = 30,
    clockDriftSeconds: Long = 0L,
  ): Float {
    val periodMillis = periodSeconds * 1000L
    val adjustedMillis = epochMillis + (clockDriftSeconds * 1000L)
    val elapsedInStep = Math.floorMod(adjustedMillis, periodMillis)
    val remainingMillis = periodMillis - elapsedInStep
    return (remainingMillis.toFloat() / periodMillis.toFloat()).coerceIn(0f, 1f)
  }

  /**
   * Formats a numeric OTP code with clean visual grouping (e.g. `482 193`, `482 1937`, `4821 9374`).
   */
  fun formatCode(code: String): String {
    return when (code.length) {
      6 -> "${code.substring(0, 3)} ${code.substring(3)}"
      7 -> "${code.substring(0, 3)} ${code.substring(3)}"
      8 -> "${code.substring(0, 4)} ${code.substring(4)}"
      else -> code
    }
  }
}

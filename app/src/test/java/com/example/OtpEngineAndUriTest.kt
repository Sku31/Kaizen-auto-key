package com.example

import com.example.crypto.Base32Codec
import com.example.crypto.OtpEngine
import com.example.domain.model.HashAlgorithm
import com.example.domain.model.OtpAuthUriParser
import com.example.domain.model.OtpType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpEngineAndUriTest {

  private val rfcSha1Secret = "12345678901234567890".toByteArray(Charsets.US_ASCII)
  private val rfcSha256Secret = "12345678901234567890123456789012".toByteArray(Charsets.US_ASCII)
  private val rfcSha512Secret =
    "1234567890123456789012345678901234567890123456789012345678901234".toByteArray(Charsets.US_ASCII)

  @Test
  fun `RFC 4226 official HOTP test vectors counters 0 through 9`() {
    val expected = listOf(
      "755224",
      "287082",
      "359152",
      "969429",
      "338314",
      "254676",
      "287922",
      "162583",
      "399871",
      "520489",
    )
    expected.forEachIndexed { counter, expectedCode ->
      val actual = OtpEngine.generateHotp(
        secret = rfcSha1Secret,
        counter = counter.toLong(),
        digits = 6,
        algorithm = HashAlgorithm.SHA1,
      )
      assertEquals("HOTP mismatch at counter $counter", expectedCode, actual)
    }
  }

  @Test
  fun `RFC 6238 official TOTP SHA-1, SHA-256, and SHA-512 8-digit test vectors`() {
    data class Vector(val time: Long, val sha1: String, val sha256: String, val sha512: String)

    val vectors = listOf(
      Vector(59L, "94287082", "46119246", "90693936"),
      Vector(1111111109L, "07081804", "68084774", "25091201"),
      Vector(1111111111L, "14050471", "67062674", "99943326"),
      Vector(1234567890L, "89005924", "91819424", "93441116"),
      Vector(2000000000L, "69279037", "90698825", "38618901"),
      Vector(20000000000L, "65353130", "77737706", "47863826"),
    )

    for (v in vectors) {
      assertEquals(
        "SHA-1 mismatch at t=${v.time}",
        v.sha1,
        OtpEngine.generateTotp(rfcSha1Secret, v.time, 30, 8, HashAlgorithm.SHA1),
      )
      assertEquals(
        "SHA-256 mismatch at t=${v.time}",
        v.sha256,
        OtpEngine.generateTotp(rfcSha256Secret, v.time, 30, 8, HashAlgorithm.SHA256),
      )
      assertEquals(
        "SHA-512 mismatch at t=${v.time}",
        v.sha512,
        OtpEngine.generateTotp(rfcSha512Secret, v.time, 30, 8, HashAlgorithm.SHA512),
      )
    }
  }

  @Test
  fun `TOTP preserves leading zeros accurately`() {
    // At t = 1111111109, RFC 6238 SHA-1 8-digit code is "07081804" (leading zero!)
    val code = OtpEngine.generateTotp(rfcSha1Secret, 1111111109L, 30, 8, HashAlgorithm.SHA1)
    assertTrue(code.startsWith("0"))
    assertEquals(8, code.length)
    assertEquals("0708 1804", OtpEngine.formatCode(code))
  }

  @Test
  fun `Base32 codec decodes RFC 4648 vectors and rejects invalid keys`() {
    assertEquals("Hello!", Base32Codec.decode("JBSWY3DPEHPK3PXP").take(6).toByteArray().toString(Charsets.US_ASCII))
    assertEquals("12345678901234567890", Base32Codec.decode("GEZD GN-BV GY3T QOJQ GEZD GNBV GY3T QOJQ====").toString(Charsets.US_ASCII))
    assertFalse(Base32Codec.isValid("INVALID_0189!@#"))
    assertFalse(Base32Codec.isValid("   "))
  }

  @Test
  fun `GitHub otpauth URI parses with full RFC 6238 parameters`() {
    val uri = "otpauth://totp/GitHub:octocat?secret=JBSWY3DPEHPK3PXP&issuer=GitHub&algorithm=SHA1&digits=6&period=30"
    val draft = OtpAuthUriParser.parse(uri).getOrThrow()

    assertEquals("GitHub", draft.issuer)
    assertEquals("octocat", draft.accountName)
    assertEquals("JBSWY3DPEHPK3PXP", draft.base32Secret)
    assertEquals(OtpType.TOTP, draft.type)
    assertEquals(HashAlgorithm.SHA1, draft.algorithm)
    assertEquals(6, draft.digits)
    assertEquals(30, draft.period)
    assertEquals("github", draft.iconKey)
  }

  @Test
  fun `HOTP otpauth URI parses counter and rejects missing counter`() {
    val validHotp = "otpauth://hotp/HardwareKey:admin?secret=GEZDGNBVGY3TQOJQ&counter=42&digits=7&algorithm=SHA256"
    val parsed = OtpAuthUriParser.parse(validHotp).getOrThrow()
    assertEquals(OtpType.HOTP, parsed.type)
    assertEquals(42L, parsed.counter)
    assertEquals(7, parsed.digits)
    assertEquals(HashAlgorithm.SHA256, parsed.algorithm)

    val missingCounter = "otpauth://hotp/HardwareKey:admin?secret=GEZDGNBVGY3TQOJQ"
    assertTrue(OtpAuthUriParser.parse(missingCounter).isFailure)
  }

  @Test
  fun `clock drift tolerance and countdown calculations are accurate`() {
    val nowSeconds = 1_700_000_010L
    val previousWindowCode = OtpEngine.generateTotp(rfcSha1Secret, nowSeconds - 30L, 30, 6, HashAlgorithm.SHA1)
    assertTrue(
      OtpEngine.verifyTotpWithDrift(
        secret = rfcSha1Secret,
        candidateCode = previousWindowCode,
        epochSeconds = nowSeconds,
        windowSteps = 1,
      ),
    )

    // At 12 seconds into a 30s period, 18 seconds remain
    assertEquals(18, OtpEngine.remainingSeconds(epochMillis = 12_000L, periodSeconds = 30))
    assertEquals(30, OtpEngine.remainingSeconds(epochMillis = 0L, periodSeconds = 30))
    assertEquals(1, OtpEngine.remainingSeconds(epochMillis = 29_500L, periodSeconds = 30))
  }
}

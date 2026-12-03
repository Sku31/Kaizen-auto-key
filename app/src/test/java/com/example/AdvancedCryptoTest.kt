package com.example

import com.example.crypto.AesGcmCipher
import com.example.security.EncryptionManager
import com.example.security.HardwareSecurityLevel
import com.example.security.InMemoryVaultKeyProvider
import com.example.security.LockoutStateSeal
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedCryptoTest {

  private fun hexToBytes(hex: String): ByteArray {
    return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
  }

  private fun bytesToHex(bytes: ByteArray): String {
    return bytes.joinToString("") { "%02x".format(it) }
  }

  @Test
  fun `hkdfSha256 matches official RFC 5869 Case 1 test vector`() {
    val ikm = hexToBytes("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b")
    val salt = hexToBytes("000102030405060708090a0b0c")
    val info = hexToBytes("f0f1f2f3f4f5f6f7f8f9")

    val okm = AesGcmCipher.hkdfSha256(
      ikm = ikm,
      salt = salt,
      info = info,
      outputLengthBytes = 42,
    )

    assertEquals(
      "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
      bytesToHex(okm),
    )
  }

  @Test
  fun `domain key derivation produces deterministic isolated subkeys`() = runTest {
    val provider = InMemoryVaultKeyProvider(reportedSecurityLevel = HardwareSecurityLevel.STRONGBOX)
    val manager = EncryptionManager.withKeyProvider(provider)

    val keySecretsA = provider.deriveDomainKey("kaizen:vault:secrets:v2")
    val keySecretsB = provider.deriveDomainKey("kaizen:vault:secrets:v2")
    val keyLockout = manager.deriveIntegritySubkey("kaizen:vault:pin-lockout:v1")

    assertArrayEquals(keySecretsA.encoded, keySecretsB.encoded)
    assertNotEquals(bytesToHex(keySecretsA.encoded), bytesToHex(keyLockout.encoded))
    assertEquals(HardwareSecurityLevel.STRONGBOX, manager.hardwareSecurityLevel())
    assertTrue(manager.isHardwareKeystoreBacked())
  }

  @Test
  fun `LockoutStateSeal detects tampered attempt counters and enforces exponential backoff`() = runTest {
    val manager = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())
    val integrityKey = manager.deriveIntegritySubkey("kaizen:vault:pin-lockout:v1")

    val tag = LockoutStateSeal.computeTag(
      integrityKey = integrityKey,
      failedAttempts = 5,
      lockoutUntilMillis = 1_750_000_030_000L,
    )

    assertTrue(
      LockoutStateSeal.verify(
        integrityKey = integrityKey,
        failedAttempts = 5,
        lockoutUntilMillis = 1_750_000_030_000L,
        storedTagBase64 = tag,
      ),
    )

    // Simulated root filesystem tampering attempting to reset failedAttempts to 0
    assertFalse(
      LockoutStateSeal.verify(
        integrityKey = integrityKey,
        failedAttempts = 0,
        lockoutUntilMillis = 1_750_000_030_000L,
        storedTagBase64 = tag,
      ),
    )

    // Simulated tampering trying to shorten lockoutUntilMillis
    assertFalse(
      LockoutStateSeal.verify(
        integrityKey = integrityKey,
        failedAttempts = 5,
        lockoutUntilMillis = 0L,
        storedTagBase64 = tag,
      ),
    )

    assertEquals(0L, LockoutStateSeal.nextLockoutDurationMillis(4))
    assertEquals(30_000L, LockoutStateSeal.nextLockoutDurationMillis(5))
    assertEquals(120_000L, LockoutStateSeal.nextLockoutDurationMillis(6))
    assertEquals(300_000L, LockoutStateSeal.nextLockoutDurationMillis(8))
  }

  @Test
  fun `wipe zeroes sensitive byte and char arrays`() {
    val bytes = "SecretKeyMaterial".toByteArray()
    val chars = "482913".toCharArray()

    AesGcmCipher.wipe(bytes)
    AesGcmCipher.wipe(chars)

    assertTrue(bytes.all { it == 0.toByte() })
    assertTrue(chars.all { it == '\u0000' })
  }
}

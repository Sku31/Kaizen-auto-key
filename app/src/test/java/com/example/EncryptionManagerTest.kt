package com.example

import com.example.crypto.Base64Codec
import com.example.security.EncryptedSecret
import com.example.security.EncryptionManager
import com.example.security.InMemoryVaultKeyProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException

class EncryptionManagerTest {

  @Test
  fun `encryptSecret and decryptSecret round trip preserves secret bytes`() = runTest {
    val manager = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())
    val secret = "JBSWY3DPEHPK3PXP".toByteArray(Charsets.UTF_8)

    val encrypted = manager.encryptSecret("acc-github-1", secret)
    val decrypted = manager.decryptSecret("acc-github-1", encrypted)

    assertArrayEquals(secret, decrypted)
    assertFalse(encrypted.ciphertextBase64.contains("JBSWY3DPEHPK3PXP"))
  }

  @Test
  fun `encrypting same plaintext twice produces distinct IVs and ciphertexts`() = runTest {
    val manager = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())
    val secret = "SUPERSECRETKEY123".toByteArray(Charsets.UTF_8)

    val first = manager.encryptSecret("acc-1", secret)
    val second = manager.encryptSecret("acc-1", secret)

    assertNotEquals(first.ivBase64, second.ivBase64)
    assertNotEquals(first.ciphertextBase64, second.ciphertextBase64)
    assertEquals(12, Base64Codec.decode(first.ivBase64).size)
  }

  @Test(expected = GeneralSecurityException::class)
  fun `decryptSecret rejects ciphertext swapped to another account ID (AAD mismatch)`() = runTest {
    val manager = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())
    val encrypted = manager.encryptString("acc-owner-a", "JBSWY3DPEHPK3PXP")

    // Attempting to decrypt under a different account ID must fail GCM AAD authentication
    manager.decryptString("acc-owner-b", encrypted)
  }

  @Test(expected = GeneralSecurityException::class)
  fun `decryptSecret rejects tampered ciphertext`() = runTest {
    val manager = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())
    val encrypted = manager.encryptString("acc-tamper", "JBSWY3DPEHPK3PXP")

    val rawBytes = Base64Codec.decode(encrypted.ciphertextBase64)
    rawBytes[0] = (rawBytes[0].toInt() xor 0xFF).toByte()
    val tampered = EncryptedSecret(
      ciphertextBase64 = Base64Codec.encode(rawBytes),
      ivBase64 = encrypted.ivBase64,
    )

    manager.decryptString("acc-tamper", tampered)
  }

  @Test(expected = GeneralSecurityException::class)
  fun `decryptSecret rejects decryption with a different AES key`() = runTest {
    val managerA = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())
    val managerB = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())

    val encrypted = managerA.encryptString("acc-key", "GEZDGNBVGY3TQOJQ")
    managerB.decryptString("acc-key", encrypted)
  }

  @Test
  fun `encryptString and decryptString round trip works cleanly`() = runTest {
    val manager = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())
    val expected = "MZXW6YTBOI======"

    val encrypted = manager.encryptString("acc-utf8", expected)
    val actual = manager.decryptString("acc-utf8", encrypted)

    assertEquals(expected, actual)
    assertTrue(manager.hasKey())
  }
}

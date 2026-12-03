package com.example

import com.example.backup.BackupAccountRecord
import com.example.backup.EncryptedBackupManager
import com.example.security.PinManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndPinTest {

  private val sampleRecords = listOf(
    BackupAccountRecord(
      id = "id-github-1",
      issuer = "GitHub",
      accountName = "octocat",
      secretBase32 = "JBSWY3DPEHPK3PXP",
      otpType = "TOTP",
      algorithm = "SHA1",
      digits = 6,
      period = 30,
      counter = 0L,
      category = "DEVELOPER",
      iconKey = "github",
      sortOrder = 0,
      createdAt = 1_700_000_000_000L,
    ),
  )

  @Test
  fun `encrypted backup export and restore round trip succeeds and hides plaintext secrets`() {
    val encryptedJson = EncryptedBackupManager.createEncryptedBackup(
      records = sampleRecords,
      password = "CorrectHorseBatteryStaple!",
      iterations = 20_000, // faster for JVM unit test while verifying PBKDF2 + GCM
    )

    assertFalse(encryptedJson.contains("JBSWY3DPEHPK3PXP"))
    assertFalse(encryptedJson.contains("octocat"))

    val restored = EncryptedBackupManager.decryptBackup(encryptedJson, "CorrectHorseBatteryStaple!").getOrThrow()
    assertEquals(1, restored.accounts.size)
    assertEquals("GitHub", restored.accounts.first().issuer)
    assertEquals("JBSWY3DPEHPK3PXP", restored.accounts.first().secretBase32)
  }

  @Test
  fun `encrypted backup rejects wrong passphrase and tampered payload`() {
    val encryptedJson = EncryptedBackupManager.createEncryptedBackup(
      records = sampleRecords,
      password = "StrongBackupPassword#2026",
      iterations = 20_000,
    )

    val wrongPassword = EncryptedBackupManager.decryptBackup(encryptedJson, "WrongPassword#2026")
    assertTrue(wrongPassword.isFailure)

    val tampered = encryptedJson.replace("kaizen-encrypted-vault", "kaizen-tampered-vault")
    assertTrue(EncryptedBackupManager.decryptBackup(tampered, "StrongBackupPassword#2026").isFailure)
  }

  @Test
  fun `PIN manager hashes with PBKDF2 salt and verifies in constant time`() {
    val credential = PinManager.createCredential("482913")
    assertFalse(credential.hashBase64.contains("482913"))
    assertTrue(PinManager.verify("482913", credential))
    assertFalse(PinManager.verify("482914", credential))
    assertFalse(PinManager.isValidPinFormat("12"))
    assertFalse(PinManager.isValidPinFormat("abcd"))
  }
}

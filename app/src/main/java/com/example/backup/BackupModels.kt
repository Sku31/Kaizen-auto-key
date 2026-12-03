package com.example.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupAccountRecord(
  val id: String,
  val issuer: String,
  val accountName: String,
  val secretBase32: String,
  val otpType: String,
  val algorithm: String,
  val digits: Int,
  val period: Int,
  val counter: Long,
  val category: String,
  val iconKey: String,
  val sortOrder: Int,
  val createdAt: Long,
)

@Serializable
data class BackupPayload(
  val schemaVersion: Int = 1,
  val exportedAtMillis: Long,
  val appName: String = "Kaizen Authenticator",
  val accounts: List<BackupAccountRecord>,
)

@Serializable
data class EncryptedBackupEnvelope(
  val format: String = FORMAT_ID,
  val version: Int = CURRENT_VERSION,
  val kdf: String = "PBKDF2WithHmacSHA256",
  val kdfIterations: Int = DEFAULT_ITERATIONS,
  val cipher: String = "AES-256-GCM",
  val saltBase64: String,
  val ivBase64: String,
  val ciphertextBase64: String,
  val integritySha256: String,
  val createdAtMillis: Long,
) {
  companion object {
    const val FORMAT_ID = "kaizen-encrypted-vault"
    const val CURRENT_VERSION = 1
    const val DEFAULT_ITERATIONS = 310_000
  }
}

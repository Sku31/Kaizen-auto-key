package com.example.backup

import com.example.crypto.AesGcmCipher
import com.example.crypto.Base64Codec
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Password-protected encrypted vault backup & restore engine.
 * Always enforces PBKDF2-HMAC-SHA256 key derivation, AES-256-GCM authenticated encryption,
 * header AAD binding, and explicit SHA-256 integrity verification.
 * Plaintext backups are never generated.
 */
object EncryptedBackupManager {
  const val MIN_PASSWORD_LENGTH = 8
  private const val SALT_BYTES = 16
  private val AAD_BYTES = "kaizen-encrypted-vault-v1".toByteArray(Charsets.UTF_8)

  private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun createEncryptedBackup(
    records: List<BackupAccountRecord>,
    password: String,
    iterations: Int = EncryptedBackupEnvelope.DEFAULT_ITERATIONS,
  ): String {
    require(password.length >= MIN_PASSWORD_LENGTH) {
      "Backup passphrase must be at least $MIN_PASSWORD_LENGTH characters"
    }
    require(records.isNotEmpty()) {
      "Add at least one account before exporting an encrypted backup"
    }

    val now = System.currentTimeMillis()
    val payload = BackupPayload(
      exportedAtMillis = now,
      accounts = records,
    )
    val payloadBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
    val salt = AesGcmCipher.randomBytes(SALT_BYTES)
    val passwordChars = password.toCharArray()
    val key = try {
      AesGcmCipher.deriveKeyPbkdf2(passwordChars, salt, iterations)
    } finally {
      passwordChars.fill('\u0000')
    }

    val encrypted = AesGcmCipher.encrypt(
      plaintext = payloadBytes,
      key = key,
      aad = AAD_BYTES,
    )
    payloadBytes.fill(0)

    val integrityInput = salt + encrypted.iv + encrypted.ciphertext
    val integrityHash = AesGcmCipher.sha256Hex(integrityInput)

    val envelope = EncryptedBackupEnvelope(
      kdfIterations = iterations,
      saltBase64 = Base64Codec.encode(salt),
      ivBase64 = Base64Codec.encode(encrypted.iv),
      ciphertextBase64 = Base64Codec.encode(encrypted.ciphertext),
      integritySha256 = integrityHash,
      createdAtMillis = now,
    )
    return json.encodeToString(envelope)
  }

  fun decryptBackup(
    envelopeJson: String,
    password: String,
  ): Result<BackupPayload> = runCatching {
    require(password.isNotEmpty()) { "Enter your backup passphrase" }

    val envelope = json.decodeFromString<EncryptedBackupEnvelope>(envelopeJson.trim())
    require(envelope.format == EncryptedBackupEnvelope.FORMAT_ID) {
      "Unrecognized backup file format"
    }
    require(envelope.version == EncryptedBackupEnvelope.CURRENT_VERSION) {
      "Unsupported backup version: ${envelope.version}"
    }
    require(envelope.kdfIterations in 10_000..1_000_000) {
      "Invalid KDF iteration count"
    }

    val salt = Base64Codec.decode(envelope.saltBase64)
    val iv = Base64Codec.decode(envelope.ivBase64)
    val ciphertext = Base64Codec.decode(envelope.ciphertextBase64)

    val computedIntegrity = AesGcmCipher.sha256Hex(salt + iv + ciphertext)
    require(
      AesGcmCipher.constantTimeEquals(
        computedIntegrity.toByteArray(Charsets.UTF_8),
        envelope.integritySha256.lowercase().toByteArray(Charsets.UTF_8),
      ),
    ) {
      "Backup integrity verification failed. The file may be corrupted or modified."
    }

    val passwordChars = password.toCharArray()
    val key = try {
      AesGcmCipher.deriveKeyPbkdf2(passwordChars, salt, envelope.kdfIterations)
    } finally {
      passwordChars.fill('\u0000')
    }

    val plaintextBytes = try {
      AesGcmCipher.decrypt(
        ciphertext = ciphertext,
        iv = iv,
        key = key,
        aad = AAD_BYTES,
      )
    } catch (_: Exception) {
      throw IllegalArgumentException("Incorrect passphrase or corrupted backup")
    }

    try {
      json.decodeFromString<BackupPayload>(plaintextBytes.toString(Charsets.UTF_8))
    } finally {
      plaintextBytes.fill(0)
    }
  }
}

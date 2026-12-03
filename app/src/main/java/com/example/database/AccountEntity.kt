package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity for an authenticator account.
 * The OTP shared secret is strictly stored as an AES-256-GCM ciphertext (`encryptedSecret`)
 * with its unique 96-bit random IV (`secretIv`), authenticated with the account [id] as AAD.
 */
@Entity(tableName = "otp_accounts")
data class AccountEntity(
  @PrimaryKey val id: String,
  val issuer: String,
  val accountName: String,
  val encryptedSecret: String,
  val secretIv: String,
  val otpType: String,
  val algorithm: String,
  val digits: Int,
  val period: Int,
  val counter: Long,
  val category: String,
  val iconKey: String,
  val sortOrder: Int,
  val createdAt: Long,
  val updatedAt: Long,
)

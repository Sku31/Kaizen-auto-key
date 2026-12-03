package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class OtpType {
  TOTP,
  HOTP,
}

@Serializable
enum class HashAlgorithm(val jcaName: String, val uriValue: String, val displayLabel: String) {
  SHA1(jcaName = "HmacSHA1", uriValue = "SHA1", displayLabel = "SHA-1"),
  SHA256(jcaName = "HmacSHA256", uriValue = "SHA256", displayLabel = "SHA-256"),
  SHA512(jcaName = "HmacSHA512", uriValue = "SHA512", displayLabel = "SHA-512");

  companion object {
    fun fromUriValue(value: String?): HashAlgorithm {
      return when (value?.trim()?.uppercase()?.replace("-", "")) {
        null, "", "SHA1" -> SHA1
        "SHA256" -> SHA256
        "SHA512" -> SHA512
        else -> throw IllegalArgumentException("Unsupported OTP hash algorithm: $value")
      }
    }
  }
}

@Serializable
enum class AccountCategory(val displayLabel: String) {
  ALL("All"),
  DEVELOPER("Developer"),
  WORK("Work"),
  PERSONAL("Personal"),
  FINANCE("Finance"),
  CLOUD("Cloud"),
}

enum class ThemeMode(val label: String) {
  DARK("Dark"),
  LIGHT("Light"),
  SYSTEM("System"),
}

enum class AutoLockTimeout(val label: String, val millis: Long) {
  IMMEDIATELY("Immediately", 0L),
  THIRTY_SECONDS("30 s", 30_000L),
  ONE_MINUTE("1 min", 60_000L),
  FIVE_MINUTES("5 min", 300_000L),
  NEVER("Off", Long.MAX_VALUE),
}

enum class ClipboardClearDelay(val label: String, val seconds: Int) {
  FIFTEEN_SECONDS("15 s", 15),
  THIRTY_SECONDS("30 s", 30),
  SIXTY_SECONDS("60 s", 60),
  NEVER("Manual", 0),
}

/**
 * Metadata representation of an authenticator account (never exposes raw secret bytes in UI models).
 */
data class OtpAccount(
  val id: String,
  val issuer: String,
  val accountName: String,
  val type: OtpType,
  val algorithm: HashAlgorithm,
  val digits: Int,
  val period: Int,
  val counter: Long,
  val category: AccountCategory,
  val iconKey: String,
  val sortOrder: Int,
  val createdAt: Long,
  val updatedAt: Long,
)

/**
 * Input draft used during account creation (QR scan or manual entry).
 */
data class OtpAccountDraft(
  val issuer: String,
  val accountName: String,
  val base32Secret: String,
  val type: OtpType = OtpType.TOTP,
  val algorithm: HashAlgorithm = HashAlgorithm.SHA1,
  val digits: Int = 6,
  val period: Int = 30,
  val counter: Long = 0L,
  val category: AccountCategory = AccountCategory.PERSONAL,
  val iconKey: String = "",
)

/**
 * Live rendered code snapshot for an account on the Vault dashboard.
 */
data class OtpCodeItem(
  val account: OtpAccount,
  val rawCode: String,
  val formattedCode: String,
  val nextFormattedCode: String?,
  val remainingSeconds: Int,
  val progress: Float,
)

data class SecuritySettings(
  val biometricEnabled: Boolean = false,
  val pinEnabled: Boolean = false,
  val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.ONE_MINUTE,
  val screenshotProtectionEnabled: Boolean = false,
  val clipboardClearDelay: ClipboardClearDelay = ClipboardClearDelay.THIRTY_SECONDS,
  val themeMode: ThemeMode = ThemeMode.DARK,
  val showNextCode: Boolean = true,
  val clockDriftSeconds: Long = 0L,
  val lastBackupTimestamp: Long = 0L,
  val backupReminderDays: Int = 30,
  val threatDefensePolicy: com.example.security.ThreatDefensePolicy =
    com.example.security.ThreatDefensePolicy.REQUIRE_REAUTH_ON_THREAT,
) {
  val isVaultLockConfigured: Boolean
    get() = biometricEnabled || pinEnabled
}

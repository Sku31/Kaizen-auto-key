package com.example.domain.model

import com.example.crypto.Base32Codec
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Parser and serializer for standard Key URI Format (`otpauth://totp/...` and `otpauth://hotp/...`),
 * including full compatibility with GitHub 2FA provisioning URIs.
 */
object OtpAuthUriParser {

  fun parse(rawUri: String): Result<OtpAccountDraft> = runCatching {
    val trimmed = rawUri.trim()
    require(trimmed.startsWith("otpauth://", ignoreCase = true)) {
      "URI must start with otpauth://"
    }

    val uri = URI(trimmed)
    val type = when (uri.host?.lowercase()) {
      "totp" -> OtpType.TOTP
      "hotp" -> OtpType.HOTP
      else -> throw IllegalArgumentException("Unsupported OTP type. Expected totp or hotp.")
    }

    val params = parseQueryParams(uri.rawQuery)
    val rawSecret = params["secret"]?.trim()
      ?: throw IllegalArgumentException("Missing required secret parameter")
    val normalizedSecret = Base32Codec.normalize(rawSecret)
    // Validate decodability without echoing secret
    Base32Codec.decode(normalizedSecret)

    val rawLabel = uri.rawPath?.removePrefix("/")?.let { decodeUrl(it) }.orEmpty().trim()
    val colonIndex = rawLabel.indexOf(':')
    val labelIssuer = if (colonIndex > 0) rawLabel.substring(0, colonIndex).trim() else ""
    val labelAccount = if (colonIndex >= 0) {
      rawLabel.substring(colonIndex + 1).trim()
    } else {
      rawLabel
    }

    val paramIssuer = params["issuer"]?.trim().orEmpty()
    val resolvedIssuer = when {
      paramIssuer.isNotEmpty() -> paramIssuer
      labelIssuer.isNotEmpty() -> labelIssuer
      else -> "Account"
    }
    val resolvedAccount = when {
      labelAccount.isNotEmpty() -> labelAccount
      resolvedIssuer.isNotEmpty() -> resolvedIssuer
      else -> "default"
    }

    val algorithm = HashAlgorithm.fromUriValue(params["algorithm"])

    val digits = params["digits"]?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()?.also {
      require(it in 6..8) { "Digits must be 6, 7, or 8" }
    } ?: 6

    val period = params["period"]?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()?.also {
      require(it in 1..300) { "Period must be between 1 and 300 seconds" }
    } ?: 30

    val counter = if (type == OtpType.HOTP) {
      val parsedCounter = params["counter"]?.trim()?.toLongOrNull()
        ?: throw IllegalArgumentException("HOTP URI requires a valid counter parameter")
      require(parsedCounter >= 0L) { "HOTP counter must be non-negative" }
      parsedCounter
    } else {
      0L
    }

    val detectedCategory = inferCategory(resolvedIssuer)
    val detectedIcon = inferIconKey(resolvedIssuer)

    OtpAccountDraft(
      issuer = resolvedIssuer,
      accountName = resolvedAccount,
      base32Secret = normalizedSecret,
      type = type,
      algorithm = algorithm,
      digits = digits,
      period = period,
      counter = counter,
      category = detectedCategory,
      iconKey = detectedIcon,
    )
  }

  /**
   * Builds a standard `otpauth://` URI for single-account QR migration.
   */
  fun buildUri(account: OtpAccount, base32Secret: String): String {
    val typeSegment = if (account.type == OtpType.TOTP) "totp" else "hotp"
    val cleanIssuer = account.issuer.trim()
    val cleanAccount = account.accountName.trim()
    val label = if (cleanIssuer.isNotEmpty()) {
      "${encodeUrl(cleanIssuer)}:${encodeUrl(cleanAccount)}"
    } else {
      encodeUrl(cleanAccount)
    }

    val queryParts = mutableListOf(
      "secret=${Base32Codec.normalize(base32Secret)}",
      "issuer=${encodeUrl(cleanIssuer)}",
      "algorithm=${account.algorithm.uriValue}",
      "digits=${account.digits}",
    )
    if (account.type == OtpType.TOTP) {
      queryParts.add("period=${account.period}")
    } else {
      queryParts.add("counter=${account.counter}")
    }
    return "otpauth://$typeSegment/$label?${queryParts.joinToString("&")}"
  }

  fun inferIconKey(issuer: String): String {
    val lower = issuer.trim().lowercase()
    return when {
      "github" in lower -> "github"
      "gitlab" in lower -> "gitlab"
      "whatsapp" in lower -> "whatsapp"
      "signal" in lower -> "signal"
      "telegram" in lower -> "telegram"
      "google" in lower || "gmail" in lower -> "google"
      "microsoft" in lower || "azure" in lower || "outlook" in lower -> "microsoft"
      "aws" in lower || "amazon" in lower -> "aws"
      "cloudflare" in lower -> "cloudflare"
      "proton" in lower -> "proton"
      "discord" in lower -> "discord"
      "stripe" in lower -> "stripe"
      "bitwarden" in lower -> "bitwarden"
      "fastmail" in lower -> "fastmail"
      "nextdns" in lower -> "nextdns"
      "slack" in lower -> "slack"
      "npm" in lower || "docker" in lower || "vercel" in lower -> "developer"
      else -> "shield"
    }
  }

  fun inferCategory(issuer: String): AccountCategory {
    val lower = issuer.trim().lowercase()
    return when {
      "github" in lower || "gitlab" in lower || "npm" in lower || "docker" in lower || "bitbucket" in lower -> AccountCategory.DEVELOPER
      "aws" in lower || "cloudflare" in lower || "azure" in lower || "gcp" in lower || "digitalocean" in lower -> AccountCategory.CLOUD
      "stripe" in lower || "paypal" in lower || "bank" in lower || "coinbase" in lower || "wise" in lower -> AccountCategory.FINANCE
      "slack" in lower || "microsoft" in lower || "okta" in lower || "atlassian" in lower || "jira" in lower -> AccountCategory.WORK
      else -> AccountCategory.PERSONAL
    }
  }

  private fun parseQueryParams(rawQuery: String?): Map<String, String> {
    if (rawQuery.isNullOrBlank()) return emptyMap()
    val result = LinkedHashMap<String, String>()
    for (pair in rawQuery.split('&')) {
      if (pair.isBlank()) continue
      val eqIndex = pair.indexOf('=')
      if (eqIndex <= 0) continue
      val key = decodeUrl(pair.substring(0, eqIndex)).lowercase()
      val value = decodeUrl(pair.substring(eqIndex + 1))
      result[key] = value
    }
    return result
  }

  private fun decodeUrl(value: String): String {
    return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())
  }

  private fun encodeUrl(value: String): String {
    return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
  }
}

package com.example.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation Compose destination keys.
 */
sealed interface KaizenRoute {
  @Serializable
  data object Vault : KaizenRoute

  @Serializable
  data object QrScanner : KaizenRoute

  @Serializable
  data class ManualEntry(val prefilledUri: String? = null) : KaizenRoute

  @Serializable
  data class EditAccount(val accountId: String) : KaizenRoute

  @Serializable
  data object SecurityCenter : KaizenRoute

  @Serializable
  data object BackupCenter : KaizenRoute

  @Serializable
  data object PrivacyDashboard : KaizenRoute
}

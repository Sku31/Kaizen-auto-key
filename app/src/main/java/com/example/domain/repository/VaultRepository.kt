package com.example.domain.repository

import com.example.backup.BackupAccountRecord
import com.example.domain.model.AccountCategory
import com.example.domain.model.OtpAccount
import com.example.domain.model.OtpAccountDraft
import com.example.domain.model.OtpCodeItem
import kotlinx.coroutines.flow.Flow

interface VaultRepository {
  val accountsFlow: Flow<List<OtpAccount>>

  suspend fun addAccount(draft: OtpAccountDraft): OtpAccount

  suspend fun updateAccountMetadata(
    id: String,
    issuer: String,
    accountName: String,
    category: AccountCategory,
    iconKey: String,
  )

  suspend fun deleteAccount(id: String)

  suspend fun reorderAccounts(orderedIds: List<String>)

  suspend fun incrementHotpCounter(id: String)

  suspend fun generateCodeItems(
    epochMillis: Long,
    clockDriftSeconds: Long = 0L,
    includeNextCode: Boolean = true,
  ): List<OtpCodeItem>

  suspend fun buildExportUri(accountId: String): String?

  suspend fun exportRecordsForBackup(): List<BackupAccountRecord>

  suspend fun importRecordsFromBackup(
    records: List<BackupAccountRecord>,
    replaceExisting: Boolean,
  ): Int

  fun isHardwareKeystoreBacked(): Boolean
}

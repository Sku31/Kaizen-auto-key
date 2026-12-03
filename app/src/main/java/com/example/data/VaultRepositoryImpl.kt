package com.example.data

import com.example.backup.BackupAccountRecord
import com.example.crypto.Base32Codec
import com.example.crypto.OtpEngine
import com.example.database.AccountDao
import com.example.database.AccountEntity
import com.example.domain.model.AccountCategory
import com.example.domain.model.HashAlgorithm
import com.example.domain.model.OtpAccount
import com.example.domain.model.OtpAccountDraft
import com.example.domain.model.OtpAuthUriParser
import com.example.domain.model.OtpCodeItem
import com.example.domain.model.OtpType
import com.example.domain.repository.VaultRepository
import com.example.security.EncryptedSecret
import com.example.security.EncryptionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Room-backed encrypted repository.
 * Every secret is AES-256-GCM encrypted at rest via [EncryptionManager] and decrypted only
 * momentarily inside memory for OTP calculation, then wiped with zeros in a finally block.
 */
class VaultRepositoryImpl(
  private val dao: AccountDao,
  private val encryptionManager: EncryptionManager,
) : VaultRepository {

  override val accountsFlow: Flow<List<OtpAccount>> = dao.observeAllAccounts().map { entities ->
    entities.map { it.toDomain() }
  }

  override suspend fun addAccount(draft: OtpAccountDraft): OtpAccount = withContext(Dispatchers.IO) {
    val rawSecret = Base32Codec.decode(draft.base32Secret)
    val now = System.currentTimeMillis()
    val id = UUID.randomUUID().toString()
    val nextOrder = dao.getMaxSortOrder() + 1

    try {
      val encrypted = encryptionManager.encryptSecret(id, rawSecret)
      val resolvedIcon = draft.iconKey.ifBlank { OtpAuthUriParser.inferIconKey(draft.issuer) }
      val entity = AccountEntity(
        id = id,
        issuer = draft.issuer.trim().ifBlank { "Account" },
        accountName = draft.accountName.trim().ifBlank { "default" },
        encryptedSecret = encrypted.ciphertextBase64,
        secretIv = encrypted.ivBase64,
        otpType = draft.type.name,
        algorithm = draft.algorithm.name,
        digits = draft.digits.coerceIn(6, 8),
        period = draft.period.coerceIn(1, 300),
        counter = draft.counter.coerceAtLeast(0L),
        category = draft.category.name,
        iconKey = resolvedIcon,
        sortOrder = nextOrder,
        createdAt = now,
        updatedAt = now,
      )
      dao.insertAccount(entity)
      entity.toDomain()
    } finally {
      rawSecret.fill(0)
    }
  }

  override suspend fun updateAccountMetadata(
    id: String,
    issuer: String,
    accountName: String,
    category: AccountCategory,
    iconKey: String,
  ) = withContext(Dispatchers.IO) {
    val existing = dao.getAccountById(id) ?: return@withContext
    val updated = existing.copy(
      issuer = issuer.trim().ifBlank { existing.issuer },
      accountName = accountName.trim().ifBlank { existing.accountName },
      category = category.name,
      iconKey = iconKey.ifBlank { existing.iconKey },
      updatedAt = System.currentTimeMillis(),
    )
    dao.updateAccount(updated)
  }

  override suspend fun deleteAccount(id: String) = withContext(Dispatchers.IO) {
    dao.deleteAccountById(id)
  }

  override suspend fun reorderAccounts(orderedIds: List<String>) = withContext(Dispatchers.IO) {
    dao.updateSortOrders(orderedIds, System.currentTimeMillis())
  }

  override suspend fun incrementHotpCounter(id: String) = withContext(Dispatchers.IO) {
    dao.incrementHotpCounter(id, System.currentTimeMillis())
  }

  override suspend fun generateCodeItems(
    epochMillis: Long,
    clockDriftSeconds: Long,
    includeNextCode: Boolean,
  ): List<OtpCodeItem> = withContext(Dispatchers.Default) {
    val entities = dao.getAllAccountsSnapshot()
    val epochSeconds = epochMillis / 1000L

    entities.mapNotNull { entity ->
      val account = entity.toDomain()
      var secretBytes: ByteArray? = null
      try {
        secretBytes = encryptionManager.decryptSecret(
          accountId = entity.id,
          encrypted = EncryptedSecret(entity.encryptedSecret, entity.secretIv),
        )
        val rawCode = when (account.type) {
          OtpType.TOTP -> OtpEngine.generateTotp(
            secret = secretBytes,
            epochSeconds = epochSeconds,
            periodSeconds = account.period,
            digits = account.digits,
            algorithm = account.algorithm,
            clockDriftSeconds = clockDriftSeconds,
          )
          OtpType.HOTP -> OtpEngine.generateHotp(
            secret = secretBytes,
            counter = account.counter,
            digits = account.digits,
            algorithm = account.algorithm,
          )
        }

        val nextCode = if (account.type == OtpType.TOTP && includeNextCode) {
          val nextRaw = OtpEngine.generateNextTotp(
            secret = secretBytes,
            epochSeconds = epochSeconds,
            periodSeconds = account.period,
            digits = account.digits,
            algorithm = account.algorithm,
            clockDriftSeconds = clockDriftSeconds,
          )
          OtpEngine.formatCode(nextRaw)
        } else {
          null
        }

        val remaining = if (account.type == OtpType.TOTP) {
          OtpEngine.remainingSeconds(epochMillis, account.period, clockDriftSeconds)
        } else {
          0
        }

        val progress = if (account.type == OtpType.TOTP) {
          OtpEngine.remainingProgress(epochMillis, account.period, clockDriftSeconds)
        } else {
          1f
        }

        OtpCodeItem(
          account = account,
          rawCode = rawCode,
          formattedCode = OtpEngine.formatCode(rawCode),
          nextFormattedCode = nextCode,
          remainingSeconds = remaining,
          progress = progress,
        )
      } catch (_: Exception) {
        null
      } finally {
        secretBytes?.fill(0)
      }
    }
  }

  override suspend fun buildExportUri(accountId: String): String? = withContext(Dispatchers.IO) {
    val entity = dao.getAccountById(accountId) ?: return@withContext null
    var secretBytes: ByteArray? = null
    try {
      secretBytes = encryptionManager.decryptSecret(
        accountId = entity.id,
        encrypted = EncryptedSecret(entity.encryptedSecret, entity.secretIv),
      )
      val base32 = Base32Codec.encode(secretBytes)
      OtpAuthUriParser.buildUri(entity.toDomain(), base32)
    } finally {
      secretBytes?.fill(0)
    }
  }

  override suspend fun exportRecordsForBackup(): List<BackupAccountRecord> = withContext(Dispatchers.IO) {
    val entities = dao.getAllAccountsSnapshot()
    entities.map { entity ->
      var secretBytes: ByteArray? = null
      try {
        secretBytes = encryptionManager.decryptSecret(
          accountId = entity.id,
          encrypted = EncryptedSecret(entity.encryptedSecret, entity.secretIv),
        )
        BackupAccountRecord(
          id = entity.id,
          issuer = entity.issuer,
          accountName = entity.accountName,
          secretBase32 = Base32Codec.encode(secretBytes),
          otpType = entity.otpType,
          algorithm = entity.algorithm,
          digits = entity.digits,
          period = entity.period,
          counter = entity.counter,
          category = entity.category,
          iconKey = entity.iconKey,
          sortOrder = entity.sortOrder,
          createdAt = entity.createdAt,
        )
      } finally {
        secretBytes?.fill(0)
      }
    }
  }

  override suspend fun importRecordsFromBackup(
    records: List<BackupAccountRecord>,
    replaceExisting: Boolean,
  ): Int = withContext(Dispatchers.IO) {
    if (replaceExisting) {
      dao.deleteAllAccounts()
    }
    val existingKeys = dao.getAllAccountsSnapshot()
      .map { "${it.issuer.lowercase()}|${it.accountName.lowercase()}|${it.otpType}" }
      .toMutableSet()

    var nextSort = dao.getMaxSortOrder() + 1
    val now = System.currentTimeMillis()
    var importedCount = 0

    for (record in records) {
      val dedupKey = "${record.issuer.lowercase()}|${record.accountName.lowercase()}|${record.otpType}"
      if (!replaceExisting && dedupKey in existingKeys) continue

      val rawSecret = Base32Codec.decode(record.secretBase32)
      val id = UUID.randomUUID().toString()
      try {
        val encrypted = encryptionManager.encryptSecret(id, rawSecret)
        val otpType = runCatching { OtpType.valueOf(record.otpType) }.getOrDefault(OtpType.TOTP)
        val algorithm = runCatching { HashAlgorithm.valueOf(record.algorithm) }.getOrDefault(HashAlgorithm.SHA1)
        val category = runCatching { AccountCategory.valueOf(record.category) }.getOrDefault(AccountCategory.PERSONAL)
        val entity = AccountEntity(
          id = id,
          issuer = record.issuer.trim().ifBlank { "Account" },
          accountName = record.accountName.trim().ifBlank { "default" },
          encryptedSecret = encrypted.ciphertextBase64,
          secretIv = encrypted.ivBase64,
          otpType = otpType.name,
          algorithm = algorithm.name,
          digits = record.digits.coerceIn(6, 8),
          period = record.period.coerceIn(1, 300),
          counter = record.counter.coerceAtLeast(0L),
          category = category.name,
          iconKey = record.iconKey.ifBlank { OtpAuthUriParser.inferIconKey(record.issuer) },
          sortOrder = nextSort++,
          createdAt = if (record.createdAt > 0L) record.createdAt else now,
          updatedAt = now,
        )
        dao.insertAccount(entity)
        existingKeys.add(dedupKey)
        importedCount++
      } finally {
        rawSecret.fill(0)
      }
    }
    importedCount
  }

  override fun isHardwareKeystoreBacked(): Boolean = encryptionManager.isHardwareKeystoreBacked()

  private fun AccountEntity.toDomain(): OtpAccount {
    val parsedType = runCatching { OtpType.valueOf(otpType) }.getOrDefault(OtpType.TOTP)
    val parsedAlgo = runCatching { HashAlgorithm.valueOf(algorithm) }.getOrDefault(HashAlgorithm.SHA1)
    val parsedCat = runCatching { AccountCategory.valueOf(category) }.getOrDefault(AccountCategory.PERSONAL)
    return OtpAccount(
      id = id,
      issuer = issuer,
      accountName = accountName,
      type = parsedType,
      algorithm = parsedAlgo,
      digits = digits,
      period = period,
      counter = counter,
      category = parsedCat,
      iconKey = iconKey,
      sortOrder = sortOrder,
      createdAt = createdAt,
      updatedAt = updatedAt,
    )
  }
}

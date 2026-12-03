package com.example

import com.example.data.VaultRepositoryImpl
import com.example.database.AccountDao
import com.example.database.AccountEntity
import com.example.domain.model.AccountCategory
import com.example.domain.model.HashAlgorithm
import com.example.domain.model.OtpAccountDraft
import com.example.domain.model.OtpType
import com.example.security.EncryptionManager
import com.example.security.InMemoryVaultKeyProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class InMemoryAccountDao : AccountDao {
  private val rows = MutableStateFlow<Map<String, AccountEntity>>(emptyMap())

  override fun observeAllAccounts(): Flow<List<AccountEntity>> = rows.map { map ->
    map.values.sortedWith(compareBy<AccountEntity> { it.sortOrder }.thenBy { it.createdAt })
  }

  override suspend fun getAllAccountsSnapshot(): List<AccountEntity> {
    return rows.value.values.sortedWith(compareBy<AccountEntity> { it.sortOrder }.thenBy { it.createdAt })
  }

  override suspend fun getAccountById(id: String): AccountEntity? = rows.value[id]

  override suspend fun getMaxSortOrder(): Int = rows.value.values.maxOfOrNull { it.sortOrder } ?: -1

  override suspend fun insertAccount(entity: AccountEntity) {
    rows.value = rows.value + (entity.id to entity)
  }

  override suspend fun insertAll(entities: List<AccountEntity>) {
    rows.value = rows.value + entities.associateBy { it.id }
  }

  override suspend fun updateAccount(entity: AccountEntity) {
    rows.value = rows.value + (entity.id to entity)
  }

  override suspend fun incrementHotpCounter(id: String, updatedAt: Long) {
    val existing = rows.value[id] ?: return
    rows.value = rows.value + (id to existing.copy(counter = existing.counter + 1L, updatedAt = updatedAt))
  }

  override suspend fun updateSortOrder(id: String, sortOrder: Int, updatedAt: Long) {
    val existing = rows.value[id] ?: return
    rows.value = rows.value + (id to existing.copy(sortOrder = sortOrder, updatedAt = updatedAt))
  }

  override suspend fun deleteAccountById(id: String) {
    rows.value = rows.value - id
  }

  override suspend fun deleteAllAccounts() {
    rows.value = emptyMap()
  }
}

class VaultRepositoryTest {

  private lateinit var dao: InMemoryAccountDao
  private lateinit var repository: VaultRepositoryImpl

  @Before
  fun setUp() {
    dao = InMemoryAccountDao()
    val encryptionManager = EncryptionManager.withKeyProvider(InMemoryVaultKeyProvider())
    repository = VaultRepositoryImpl(dao, encryptionManager)
  }

  @Test
  fun `accounts persist encrypted and never store plaintext secrets`() = runTest {
    val rawSecret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
    val added = repository.addAccount(
      OtpAccountDraft(
        issuer = "GitHub",
        accountName = "devuser",
        base32Secret = rawSecret,
        type = OtpType.TOTP,
        algorithm = HashAlgorithm.SHA1,
        digits = 6,
        period = 30,
        category = AccountCategory.DEVELOPER,
      ),
    )

    val storedEntity = dao.getAccountById(added.id)!!
    assertNotEquals(rawSecret, storedEntity.encryptedSecret)
    assertFalse(storedEntity.encryptedSecret.contains("GEZDGNBV"))

    // RFC 6238 t=59 SHA-1 6-digit tail of 94287082 -> 287082
    val items = repository.generateCodeItems(epochMillis = 59_000L, includeNextCode = true)
    assertEquals(1, items.size)
    assertEquals("287082", items.first().rawCode)
    assertEquals("287 082", items.first().formattedCode)
    assertTrue(items.first().nextFormattedCode != null)
  }

  @Test
  fun `HOTP counter increments atomically and follows RFC 4226 sequence`() = runTest {
    val added = repository.addAccount(
      OtpAccountDraft(
        issuer = "HardwareToken",
        accountName = "ops",
        base32Secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ",
        type = OtpType.HOTP,
        algorithm = HashAlgorithm.SHA1,
        digits = 6,
        counter = 0L,
      ),
    )

    assertEquals("755224", repository.generateCodeItems(epochMillis = 0L).first().rawCode)
    repository.incrementHotpCounter(added.id)
    assertEquals("287082", repository.generateCodeItems(epochMillis = 0L).first().rawCode)
  }

  @Test
  fun `reordering and backup export import preserve encrypted vault integrity`() = runTest {
    val first = repository.addAccount(
      OtpAccountDraft(issuer = "GitHub", accountName = "a", base32Secret = "JBSWY3DPEHPK3PXP"),
    )
    val second = repository.addAccount(
      OtpAccountDraft(issuer = "Google", accountName = "b", base32Secret = "GEZDGNBVGY3TQOJQ"),
    )

    repository.reorderAccounts(listOf(second.id, first.id))
    val ordered = repository.generateCodeItems(epochMillis = 60_000L)
    assertEquals(listOf("Google", "GitHub"), ordered.map { it.account.issuer })

    val exported = repository.exportRecordsForBackup()
    val imported = repository.importRecordsFromBackup(exported, replaceExisting = true)
    assertEquals(2, imported)
  }
}

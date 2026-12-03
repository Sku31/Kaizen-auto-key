package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
  @Query("SELECT * FROM otp_accounts ORDER BY sortOrder ASC, createdAt ASC")
  fun observeAllAccounts(): Flow<List<AccountEntity>>

  @Query("SELECT * FROM otp_accounts ORDER BY sortOrder ASC, createdAt ASC")
  suspend fun getAllAccountsSnapshot(): List<AccountEntity>

  @Query("SELECT * FROM otp_accounts WHERE id = :id LIMIT 1")
  suspend fun getAccountById(id: String): AccountEntity?

  @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM otp_accounts")
  suspend fun getMaxSortOrder(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAccount(entity: AccountEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(entities: List<AccountEntity>)

  @Update
  suspend fun updateAccount(entity: AccountEntity)

  @Query("UPDATE otp_accounts SET counter = counter + 1, updatedAt = :updatedAt WHERE id = :id")
  suspend fun incrementHotpCounter(id: String, updatedAt: Long)

  @Query("UPDATE otp_accounts SET sortOrder = :sortOrder, updatedAt = :updatedAt WHERE id = :id")
  suspend fun updateSortOrder(id: String, sortOrder: Int, updatedAt: Long)

  @Transaction
  suspend fun updateSortOrders(orderedIds: List<String>, updatedAt: Long) {
    orderedIds.forEachIndexed { index, id ->
      updateSortOrder(id = id, sortOrder = index, updatedAt = updatedAt)
    }
  }

  @Query("DELETE FROM otp_accounts WHERE id = :id")
  suspend fun deleteAccountById(id: String)

  @Query("DELETE FROM otp_accounts")
  suspend fun deleteAllAccounts()
}

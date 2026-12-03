package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [AccountEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class KaizenDatabase : RoomDatabase() {
  abstract fun accountDao(): AccountDao

  companion object {
    private const val DATABASE_NAME = "kaizen_vault.db"

    @Volatile
    private var instance: KaizenDatabase? = null

    fun getInstance(context: Context): KaizenDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          KaizenDatabase::class.java,
          DATABASE_NAME,
        ).build().also { instance = it }
      }
    }
  }
}

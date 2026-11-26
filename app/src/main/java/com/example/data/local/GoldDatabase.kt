package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [CalculationRecordEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class GoldDatabase : RoomDatabase() {
  abstract fun calculationRecordDao(): CalculationRecordDao

  companion object {
    @Volatile
    private var INSTANCE: GoldDatabase? = null

    fun getInstance(context: Context): GoldDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          GoldDatabase::class.java,
          "gold_calculator.db",
        ).build().also { INSTANCE = it }
      }
    }
  }
}

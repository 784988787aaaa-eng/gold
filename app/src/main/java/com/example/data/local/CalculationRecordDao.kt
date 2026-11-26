package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CalculationRecordDao {

  @Query("SELECT * FROM calculation_records ORDER BY updatedAtMillis DESC")
  fun observeAllRecords(): Flow<List<CalculationRecordEntity>>

  @Query("SELECT * FROM calculation_records WHERE id = :id LIMIT 1")
  suspend fun getRecordById(id: Long): CalculationRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRecord(record: CalculationRecordEntity): Long

  @Update
  suspend fun updateRecord(record: CalculationRecordEntity)

  @Query("DELETE FROM calculation_records WHERE id = :id")
  suspend fun deleteRecordById(id: Long)
}

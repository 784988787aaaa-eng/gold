package com.example.data

import com.example.data.local.CalculationRecordDao
import com.example.data.local.CalculationRecordEntity
import kotlinx.coroutines.flow.Flow

class RecordsRepository(private val dao: CalculationRecordDao) {

  val allRecords: Flow<List<CalculationRecordEntity>> = dao.observeAllRecords()

  suspend fun getById(id: Long): CalculationRecordEntity? = dao.getRecordById(id)

  suspend fun saveRecord(record: CalculationRecordEntity): Long {
    return if (record.id == 0L) {
      dao.insertRecord(record)
    } else {
      dao.updateRecord(record)
      record.id
    }
  }

  suspend fun deleteById(id: Long) = dao.deleteRecordById(id)
}

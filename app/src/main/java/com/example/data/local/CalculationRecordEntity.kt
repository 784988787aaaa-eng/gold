package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calculation_records")
data class CalculationRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val ouncePriceUsd: String,
  val usdRateLocal: String,
  val makingFeePerGram: String,
  val karat: Int,
  val conversionMode: String,
  val weightGrams: String,
  val rawGramPriceLocal: String,
  val gramPriceWithFeeLocal: String,
  val rawTotalLocal: String,
  val finalTotalLocal: String,
  val oldPurchasePriceLocal: String,
  val profitLossLocal: String?,
  val profitLossPercent: String?,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)

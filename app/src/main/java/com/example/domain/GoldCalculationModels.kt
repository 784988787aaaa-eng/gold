package com.example.domain

import java.math.BigDecimal

enum class ConversionMode {
  WEIGHT_TO_AMOUNT,
  AMOUNT_TO_WEIGHT,
}

data class GoldCalculationInput(
  val ouncePriceUsd: BigDecimal,
  val usdRateLocal: BigDecimal,
  val makingFeePerGram: BigDecimal,
  val karat: Int = GoldConstants.DEFAULT_KARAT,
  val conversionMode: ConversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
  val weightGramsInput: BigDecimal,
  val amountLocalInput: BigDecimal,
  val oldPurchasePriceLocal: BigDecimal?,
)

data class ProfitLossResult(
  val netCurrentValueLocal: BigDecimal,
  val oldPurchasePriceLocal: BigDecimal,
  val differenceLocal: BigDecimal,
  val percentChange: BigDecimal,
)

data class GoldCalculationResult(
  val karat: Int,
  val conversionMode: ConversionMode,
  val gram24Usd: BigDecimal,
  val rawGramPriceLocal: BigDecimal,
  val gramPriceWithFeeLocal: BigDecimal,
  val effectiveWeightGrams: BigDecimal,
  val rawTotalLocal: BigDecimal,
  val finalTotalLocal: BigDecimal,
  val profitLoss: ProfitLossResult?,
)

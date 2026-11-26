package com.example.domain

import java.math.BigDecimal

object GoldCalculatorEngine {

  fun calculate(input: GoldCalculationInput): GoldCalculationResult {
    val scale = GoldConstants.INTERMEDIATE_SCALE
    val rounding = GoldConstants.ROUNDING_MODE

    val validKarat =
      if (input.karat in GoldConstants.SUPPORTED_KARATS) {
        input.karat
      } else {
        GoldConstants.DEFAULT_KARAT
      }

    val gram24Usd =
      if (input.ouncePriceUsd > BigDecimal.ZERO) {
        input.ouncePriceUsd.divide(GoldConstants.OUNCE_TO_GRAMS, scale, rounding)
      } else {
        BigDecimal.ZERO
      }

    val karatFactor =
      BigDecimal(validKarat).divide(GoldConstants.KARAT_BASE, scale, rounding)

    val rawGramPriceLocal =
      if (gram24Usd > BigDecimal.ZERO && input.usdRateLocal > BigDecimal.ZERO) {
        gram24Usd.multiply(karatFactor).multiply(input.usdRateLocal)
      } else {
        BigDecimal.ZERO
      }

    val safeFee =
      if (input.makingFeePerGram > BigDecimal.ZERO) input.makingFeePerGram else BigDecimal.ZERO

    val gramPriceWithFeeLocal = rawGramPriceLocal.add(safeFee)

    val effectiveWeightGrams: BigDecimal
    val rawTotalLocal: BigDecimal
    val finalTotalLocal: BigDecimal

    when (input.conversionMode) {
      ConversionMode.WEIGHT_TO_AMOUNT -> {
        val safeWeight =
          if (input.weightGramsInput > BigDecimal.ZERO) input.weightGramsInput else BigDecimal.ZERO
        effectiveWeightGrams = safeWeight
        if (rawGramPriceLocal > BigDecimal.ZERO) {
          rawTotalLocal = safeWeight.multiply(rawGramPriceLocal)
          finalTotalLocal = safeWeight.multiply(gramPriceWithFeeLocal)
        } else {
          rawTotalLocal = BigDecimal.ZERO
          finalTotalLocal = BigDecimal.ZERO
        }
      }

      ConversionMode.AMOUNT_TO_WEIGHT -> {
        val safeAmount =
          if (input.amountLocalInput > BigDecimal.ZERO) input.amountLocalInput else BigDecimal.ZERO
        if (rawGramPriceLocal > BigDecimal.ZERO && gramPriceWithFeeLocal > BigDecimal.ZERO) {
          effectiveWeightGrams = safeAmount.divide(gramPriceWithFeeLocal, scale, rounding)
          rawTotalLocal = effectiveWeightGrams.multiply(rawGramPriceLocal)
          finalTotalLocal = safeAmount
        } else {
          effectiveWeightGrams = BigDecimal.ZERO
          rawTotalLocal = BigDecimal.ZERO
          finalTotalLocal = safeAmount
        }
      }
    }

    val oldPurchase = input.oldPurchasePriceLocal
    val profitLoss =
      if (
        oldPurchase != null &&
          oldPurchase > BigDecimal.ZERO &&
          effectiveWeightGrams > BigDecimal.ZERO &&
          rawTotalLocal > BigDecimal.ZERO
      ) {
        val diff = rawTotalLocal.subtract(oldPurchase)
        val pct =
          diff.divide(oldPurchase, scale, rounding).multiply(GoldConstants.HUNDRED)
        ProfitLossResult(
          netCurrentValueLocal = rawTotalLocal,
          oldPurchasePriceLocal = oldPurchase,
          differenceLocal = diff,
          percentChange = pct,
        )
      } else {
        null
      }

    return GoldCalculationResult(
      karat = validKarat,
      conversionMode = input.conversionMode,
      gram24Usd = gram24Usd,
      rawGramPriceLocal = rawGramPriceLocal,
      gramPriceWithFeeLocal = gramPriceWithFeeLocal,
      effectiveWeightGrams = effectiveWeightGrams,
      rawTotalLocal = rawTotalLocal,
      finalTotalLocal = finalTotalLocal,
      profitLoss = profitLoss,
    )
  }
}

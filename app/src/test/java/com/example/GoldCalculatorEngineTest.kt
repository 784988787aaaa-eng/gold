package com.example

import com.example.domain.ArabicNumberNormalizer
import com.example.domain.ConversionMode
import com.example.domain.GoldCalculationInput
import com.example.domain.GoldCalculatorEngine
import com.example.domain.GoldConstants
import java.math.BigDecimal
import java.math.RoundingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldCalculatorEngineTest {

  @Test
  fun defaultKarat_is21_andOunceConstantIsExact() {
    assertEquals(21, GoldConstants.DEFAULT_KARAT)
    assertEquals(BigDecimal("31.1035"), GoldConstants.OUNCE_TO_GRAMS)
  }

  @Test
  fun arabicAndHindiDigits_andDecimalSeparators_normalizeCorrectly() {
    assertEquals("1234.56", ArabicNumberNormalizer.normalizeDecimalInput("١٢٣٤٫٥٦"))
    assertEquals("789.05", ArabicNumberNormalizer.normalizeDecimalInput("۷۸۹،۰۵"))
    assertEquals("2650.75", ArabicNumberNormalizer.normalizeDecimalInput("2,650.75"))
    assertEquals("48.5", ArabicNumberNormalizer.normalizeDecimalInput("48,5"))
    assertEquals("10.2", ArabicNumberNormalizer.normalizeDecimalInput("10..2"))
  }

  @Test
  fun weightToAmount_karat21_calculatesWithHighPrecision() {
    // Ounce = 3110.35 USD -> gram24Usd = 100.00 USD
    // Karat 21 -> 100 * (21 / 24) = 87.50 USD
    // USD Rate = 50 -> rawGramLocal = 4375.00
    // Making Fee = 125 -> gramWithFeeLocal = 4500.00
    // Weight = 10g -> rawTotal = 43750.00, finalTotal = 45000.00
    val input =
      GoldCalculationInput(
        ouncePriceUsd = BigDecimal("3110.35"),
        usdRateLocal = BigDecimal("50"),
        makingFeePerGram = BigDecimal("125"),
        karat = 21,
        conversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
        weightGramsInput = BigDecimal("10"),
        amountLocalInput = BigDecimal.ZERO,
        oldPurchasePriceLocal = null,
      )

    val result = GoldCalculatorEngine.calculate(input)

    assertEquals(0, result.gram24Usd.compareTo(BigDecimal("100")))
    assertEquals(0, result.rawGramPriceLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("4375.00")))
    assertEquals(0, result.gramPriceWithFeeLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("4500.00")))
    assertEquals(0, result.rawTotalLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("43750.00")))
    assertEquals(0, result.finalTotalLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("45000.00")))
    assertNull(result.profitLoss)
  }

  @Test
  fun amountToWeight_isInverseOfWeightToAmount() {
    val input =
      GoldCalculationInput(
        ouncePriceUsd = BigDecimal("3110.35"),
        usdRateLocal = BigDecimal("50"),
        makingFeePerGram = BigDecimal("125"),
        karat = 21,
        conversionMode = ConversionMode.AMOUNT_TO_WEIGHT,
        weightGramsInput = BigDecimal.ZERO,
        amountLocalInput = BigDecimal("45000"),
        oldPurchasePriceLocal = null,
      )

    val result = GoldCalculatorEngine.calculate(input)

    assertEquals(
      0,
      result.effectiveWeightGrams.setScale(6, RoundingMode.HALF_UP).compareTo(BigDecimal("10.000000")),
    )
    assertEquals(
      0,
      result.rawTotalLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("43750.00")),
    )
  }

  @Test
  fun profitAndLoss_calculatesUsingNetCurrentRawValue() {
    val input =
      GoldCalculationInput(
        ouncePriceUsd = BigDecimal("3110.35"),
        usdRateLocal = BigDecimal("50"),
        makingFeePerGram = BigDecimal("125"),
        karat = 21,
        conversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
        weightGramsInput = BigDecimal("10"),
        amountLocalInput = BigDecimal.ZERO,
        oldPurchasePriceLocal = BigDecimal("40000"),
      )

    val result = GoldCalculatorEngine.calculate(input)
    val profit = result.profitLoss
    assertNotNull(profit)
    // Net raw value = 43750, old purchase = 40000 -> profit = +3750 (+9.375%)
    assertEquals(0, profit!!.differenceLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("3750.00")))
    assertEquals(0, profit.percentChange.setScale(3, RoundingMode.HALF_UP).compareTo(BigDecimal("9.375")))
    assertTrue(profit.differenceLocal > BigDecimal.ZERO)
  }

  @Test
  fun karatSwitching_supports24_22_21_18_precisely() {
    val base =
      GoldCalculationInput(
        ouncePriceUsd = BigDecimal("3110.35"),
        usdRateLocal = BigDecimal("10"),
        makingFeePerGram = BigDecimal.ZERO,
        karat = 24,
        conversionMode = ConversionMode.WEIGHT_TO_AMOUNT,
        weightGramsInput = BigDecimal("1"),
        amountLocalInput = BigDecimal.ZERO,
        oldPurchasePriceLocal = null,
      )

    val r24 = GoldCalculatorEngine.calculate(base.copy(karat = 24))
    val r22 = GoldCalculatorEngine.calculate(base.copy(karat = 22))
    val r21 = GoldCalculatorEngine.calculate(base.copy(karat = 21))
    val r18 = GoldCalculatorEngine.calculate(base.copy(karat = 18))

    assertEquals(0, r24.rawGramPriceLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("1000.00")))
    assertEquals(0, r22.rawGramPriceLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("916.67")))
    assertEquals(0, r21.rawGramPriceLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("875.00")))
    assertEquals(0, r18.rawGramPriceLocal.setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal("750.00")))
  }
}

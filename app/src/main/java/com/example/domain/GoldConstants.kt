package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode

object GoldConstants {
  val OUNCE_TO_GRAMS: BigDecimal = BigDecimal("31.1035")
  val KARAT_BASE: BigDecimal = BigDecimal("24")
  val HUNDRED: BigDecimal = BigDecimal("100")

  val SUPPORTED_KARATS: List<Int> = listOf(24, 22, 21, 18)
  const val DEFAULT_KARAT: Int = 21

  const val INTERMEDIATE_SCALE: Int = 12
  val ROUNDING_MODE: RoundingMode = RoundingMode.HALF_UP
}

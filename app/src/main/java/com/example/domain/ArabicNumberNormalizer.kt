package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object ArabicNumberNormalizer {

  /**
   * Normalizes Eastern Arabic (٠-٩), Extended Arabic-Indic (۰-۹),
   * and Arabic/comma decimal separators (٫ ، ,) into standard ASCII digits and '.'.
   */
  fun normalizeDecimalInput(raw: String): String {
    if (raw.isEmpty()) return ""

    val mapped = buildString(raw.length) {
      for (ch in raw) {
        when (ch) {
          in '\u0660'..'\u0669' -> append(('0'.code + (ch.code - '\u0660'.code)).toChar())
          in '\u06F0'..'\u06F9' -> append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
          '\u066B', '\u060C' -> append('.')
          ',', '.' -> append(ch)
          in '0'..'9' -> append(ch)
          else -> Unit
        }
      }
    }

    // If both '.' and ',' exist (e.g. pasted "1,250.75"), treat ',' as grouping separator and strip it.
    // Otherwise convert ',' to '.' as decimal separator.
    val withCanonicalDot =
      if (mapped.contains('.')) {
        mapped.replace(",", "")
      } else {
        mapped.replace(',', '.')
      }

    // Keep at most one decimal point.
    var seenDot = false
    return buildString(withCanonicalDot.length) {
      for (ch in withCanonicalDot) {
        if (ch == '.') {
          if (!seenDot) {
            seenDot = true
            append('.')
          }
        } else {
          append(ch)
        }
      }
    }
  }

  fun parseNonNegative(input: String): BigDecimal? {
    val normalized = normalizeDecimalInput(input)
    if (normalized.isEmpty() || normalized == ".") return null
    return try {
      val value = BigDecimal(normalized)
      if (value < BigDecimal.ZERO) BigDecimal.ZERO else value
    } catch (_: NumberFormatException) {
      null
    }
  }

  fun toPlainEditable(value: BigDecimal, maxScale: Int = 4): String {
    val scaled = value.setScale(maxScale, RoundingMode.HALF_UP).stripTrailingZeros()
    return if (scaled.compareTo(BigDecimal.ZERO) == 0) {
      "0"
    } else {
      scaled.toPlainString()
    }
  }

  fun formatCurrency(value: BigDecimal): String {
    val symbols = DecimalFormatSymbols(Locale.US)
    val df = DecimalFormat("#,##0.00", symbols)
    df.roundingMode = RoundingMode.HALF_UP
    return df.format(value)
  }

  fun formatWeight(value: BigDecimal): String {
    val symbols = DecimalFormatSymbols(Locale.US)
    val df = DecimalFormat("#,##0.####", symbols)
    df.roundingMode = RoundingMode.HALF_UP
    return df.format(value)
  }

  fun formatPercent(value: BigDecimal): String {
    val symbols = DecimalFormatSymbols(Locale.US)
    val df = DecimalFormat("0.00", symbols)
    df.roundingMode = RoundingMode.HALF_UP
    return df.format(value)
  }
}

package com.smartledger.activator.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WesternDigits {
    private val WESTERN_ARABIC_LOCALE: Locale = Locale.forLanguageTag("ar-u-nu-latn")

    fun normalize(input: String): String {
        val out = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> out.append(('0' + (ch - '\u0660')))
                in '\u06F0'..'\u06F9' -> out.append(('0' + (ch - '\u06F0')))
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    fun applyWesternLocale() {
        Locale.setDefault(WESTERN_ARABIC_LOCALE)
    }

    fun formatDateTime(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return normalize(fmt.format(Date(epochMs)))
    }
}

package com.example.core.utils

import com.example.core.constants.AppConstants
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Exact integer-paise monetary, quantity, and Indian Amount-in-Words utilities.
 * Never uses floating-point Double/Float arithmetic for financial storage.
 */
object MoneyFormatter {
  private val indiaLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()

  fun formatPaise(paise: Long, includeSymbol: Boolean = true): String {
    val isNegative = paise < 0
    val absPaise = kotlin.math.abs(paise)
    val rupees = absPaise / 100
    val remainderPaise = absPaise % 100
    val formattedRupees = formatIndianInteger(rupees)
    val paddedPaise = remainderPaise.toString().padStart(2, '0')
    val prefix =
      buildString {
        if (isNegative) append("-")
        if (includeSymbol) append(AppConstants.DEFAULT_CURRENCY_SYMBOL)
      }
    return "$prefix$formattedRupees.$paddedPaise"
  }

  fun parseRupeesToPaise(input: String): Long? {
    val cleaned =
      input.trim().replace(",", "").removePrefix(AppConstants.DEFAULT_CURRENCY_SYMBOL).trim()
    if (cleaned.isEmpty()) return null
    return try {
      val bd = BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP)
      bd.movePointRight(2).longValueExact()
    } catch (_: Exception) {
      null
    }
  }

  fun formatMilliQty(milli: Long): String {
    val isNegative = milli < 0
    val absVal = kotlin.math.abs(milli)
    val whole = absVal / 1000L
    val frac = absVal % 1000L
    val sign = if (isNegative) "-" else ""
    return if (frac == 0L) {
      "$sign$whole"
    } else {
      val trimmed = frac.toString().padStart(3, '0').trimEnd('0')
      "$sign$whole.$trimmed"
    }
  }

  fun parseQtyToMilli(input: String): Long? {
    val cleaned = input.trim().replace(",", "")
    if (cleaned.isEmpty()) return null
    return try {
      val bd = BigDecimal(cleaned).setScale(3, RoundingMode.HALF_UP)
      bd.movePointRight(3).longValueExact()
    } catch (_: Exception) {
      null
    }
  }

  fun formatBpsPercent(bps: Int): String {
    val whole = bps / 100
    val frac = bps % 100
    return if (frac == 0) "$whole%" else "$whole.${frac.toString().padStart(2, '0').trimEnd('0')}%"
  }

  fun amountInWordsIndian(paise: Long): String {
    val absPaise = kotlin.math.abs(paise)
    val rupees = absPaise / 100L
    val remPaise = (absPaise % 100L).toInt()
    val rupeeWords = if (rupees == 0L) "Zero" else numberToIndianWords(rupees)
    val prefix = if (paise < 0) "Minus " else ""
    return if (remPaise > 0) {
      "${prefix}Rupees $rupeeWords and ${numberToIndianWords(remPaise.toLong())} Paise Only"
    } else {
      "${prefix}Rupees $rupeeWords Only"
    }
  }

  private fun numberToIndianWords(n: Long): String {
    if (n == 0L) return "Zero"
    val parts = mutableListOf<String>()
    var rem = n
    val crores = rem / 10_000_000L
    rem %= 10_000_000L
    val lakhs = rem / 100_000L
    rem %= 100_000L
    val thousands = rem / 1_000L
    rem %= 1_000L
    val hundreds = rem / 100L
    val tensUnits = (rem % 100L).toInt()

    if (crores > 0) parts += "${numberToIndianWords(crores)} Crore"
    if (lakhs > 0) parts += "${twoDigitsToWords(lakhs.toInt())} Lakh"
    if (thousands > 0) parts += "${twoDigitsToWords(thousands.toInt())} Thousand"
    if (hundreds > 0) parts += "${UNITS[hundreds.toInt()]} Hundred"
    if (tensUnits > 0) parts += twoDigitsToWords(tensUnits)
    return parts.joinToString(" ")
  }

  private fun twoDigitsToWords(n: Int): String {
    return if (n < 20) {
      UNITS[n]
    } else {
      val t = TENS[n / 10]
      val u = n % 10
      if (u == 0) t else "$t ${UNITS[u]}"
    }
  }

  private fun formatIndianInteger(value: Long): String {
    val digits = value.toString()
    if (digits.length <= 3) return digits
    val lastThree = digits.takeLast(3)
    val prefix = digits.dropLast(3)
    val groupedPrefix =
      prefix.reversed().chunked(2).joinToString(",").reversed()
    return "$groupedPrefix,$lastThree"
  }

  private val UNITS =
    arrayOf(
      "",
      "One",
      "Two",
      "Three",
      "Four",
      "Five",
      "Six",
      "Seven",
      "Eight",
      "Nine",
      "Ten",
      "Eleven",
      "Twelve",
      "Thirteen",
      "Fourteen",
      "Fifteen",
      "Sixteen",
      "Seventeen",
      "Eighteen",
      "Nineteen",
    )

  private val TENS =
    arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")
}

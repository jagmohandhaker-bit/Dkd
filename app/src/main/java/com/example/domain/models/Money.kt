package com.example.domain.models

import com.example.core.utils.MoneyFormatter

/**
 * Exact integer-paise monetary value class (1 INR = 100 paise).
 * Eliminates floating-point precision errors in billing and tax math.
 */
@JvmInline
value class Money(val paise: Long) {
  operator fun plus(other: Money): Money = Money(paise + other.paise)

  operator fun minus(other: Money): Money = Money(paise - other.paise)

  fun formatted(includeSymbol: Boolean = true): String =
    MoneyFormatter.formatPaise(paise, includeSymbol)

  companion object {
    val Zero = Money(0L)
  }
}

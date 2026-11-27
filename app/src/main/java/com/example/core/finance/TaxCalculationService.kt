package com.example.core.finance

import java.math.BigDecimal
import java.math.RoundingMode

enum class TaxSupplyType {
  INTRA_STATE, // CGST + SGST
  INTER_STATE, // IGST
  EXEMPT, // 0%
}

data class GstSplit(
  val taxableAmountPaise: Long,
  val gstRateBps: Int,
  val cgstPaise: Long,
  val sgstPaise: Long,
  val igstPaise: Long,
  val cessPaise: Long,
  val totalTaxPaise: Long,
)

/**
 * Pure integer-paise + BigDecimal GST calculation engine.
 * - gstRateBps: basis points where 1800 = 18.00%
 * - cessRateBps: basis points where 100 = 1.00%
 * Uses HALF_UP rounding on every tax component so CGST + SGST + IGST + Cess sums deterministically.
 */
class TaxCalculationService {

  fun determineSupplyType(
    businessGstinOrStateCode: String?,
    partyGstinOrStateCode: String?,
    isGstRegistered: Boolean,
  ): TaxSupplyType {
    if (!isGstRegistered) return TaxSupplyType.EXEMPT
    val businessCode = extractStateCode(businessGstinOrStateCode)
    val partyCode = extractStateCode(partyGstinOrStateCode)
    return if (businessCode != null && partyCode != null && businessCode != partyCode) {
      TaxSupplyType.INTER_STATE
    } else {
      TaxSupplyType.INTRA_STATE
    }
  }

  fun calculateGstSplit(
    taxableAmountPaise: Long,
    gstRateBps: Int,
    supplyType: TaxSupplyType,
    cessRateBps: Int = 0,
  ): GstSplit {
    require(taxableAmountPaise >= 0) { "Taxable amount cannot be negative" }
    require(gstRateBps >= 0) { "GST rate cannot be negative" }
    require(cessRateBps >= 0) { "Cess rate cannot be negative" }

    if (supplyType == TaxSupplyType.EXEMPT || (gstRateBps == 0 && cessRateBps == 0)) {
      return GstSplit(
        taxableAmountPaise = taxableAmountPaise,
        gstRateBps = gstRateBps,
        cgstPaise = 0L,
        sgstPaise = 0L,
        igstPaise = 0L,
        cessPaise = 0L,
        totalTaxPaise = 0L,
      )
    }

    val taxableBd = BigDecimal.valueOf(taxableAmountPaise)
    val cessPaise =
      if (cessRateBps > 0) {
        taxableBd
          .multiply(BigDecimal.valueOf(cessRateBps.toLong()))
          .divide(BPS_DIVISOR, 0, RoundingMode.HALF_UP)
          .longValueExact()
      } else {
        0L
      }

    val totalGstPaise =
      taxableBd
        .multiply(BigDecimal.valueOf(gstRateBps.toLong()))
        .divide(BPS_DIVISOR, 0, RoundingMode.HALF_UP)
        .longValueExact()

    return when (supplyType) {
      TaxSupplyType.INTRA_STATE -> {
        val cgst = totalGstPaise / 2L
        val sgst = totalGstPaise - cgst
        GstSplit(
          taxableAmountPaise = taxableAmountPaise,
          gstRateBps = gstRateBps,
          cgstPaise = cgst,
          sgstPaise = sgst,
          igstPaise = 0L,
          cessPaise = cessPaise,
          totalTaxPaise = cgst + sgst + cessPaise,
        )
      }
      TaxSupplyType.INTER_STATE -> {
        GstSplit(
          taxableAmountPaise = taxableAmountPaise,
          gstRateBps = gstRateBps,
          cgstPaise = 0L,
          sgstPaise = 0L,
          igstPaise = totalGstPaise,
          cessPaise = cessPaise,
          totalTaxPaise = totalGstPaise + cessPaise,
        )
      }
      TaxSupplyType.EXEMPT ->
        GstSplit(taxableAmountPaise, gstRateBps, 0L, 0L, 0L, 0L, 0L)
    }
  }

  /**
   * Extracts base taxable paise from a tax-inclusive price using HALF_UP rounding.
   */
  fun extractTaxableFromInclusive(inclusiveAmountPaise: Long, gstRateBps: Int): Long {
    require(inclusiveAmountPaise >= 0) { "Inclusive amount cannot be negative" }
    require(gstRateBps >= 0) { "GST rate cannot be negative" }
    if (gstRateBps == 0) return inclusiveAmountPaise
    val numerator = BigDecimal.valueOf(inclusiveAmountPaise).multiply(BPS_DIVISOR)
    val denominator = BPS_DIVISOR.add(BigDecimal.valueOf(gstRateBps.toLong()))
    return numerator.divide(denominator, 0, RoundingMode.HALF_UP).longValueExact()
  }

  fun extractStateCode(gstinOrCode: String?): String? {
    val clean = gstinOrCode?.trim()?.uppercase() ?: return null
    if (clean.length >= 2 && clean[0].isDigit() && clean[1].isDigit()) {
      return clean.substring(0, 2)
    }
    return null
  }

  companion object {
    private val BPS_DIVISOR = BigDecimal.valueOf(10000L)
  }
}

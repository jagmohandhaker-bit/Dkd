package com.example

import com.example.core.finance.FinancialCalculationService
import com.example.core.finance.LineCalculationInput
import com.example.core.finance.TaxCalculationService
import com.example.core.finance.TaxSupplyType
import com.example.domain.models.PaymentStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class FinancialEngineUnitTest {

  private val taxService = TaxCalculationService()
  private val financeService = FinancialCalculationService(taxService)

  @Test
  fun `intra-state GST splits equally into CGST and SGST with odd-paise deterministic split`() {
    val split =
      taxService.calculateGstSplit(
        taxableAmountPaise = 10050L, // ₹100.50
        gstRateBps = 500, // 5% -> 502.5 paise -> HALF_UP = 503 paise
        supplyType = TaxSupplyType.INTRA_STATE,
        cessRateBps = 100, // 1% -> 100.5 paise -> HALF_UP = 101 paise
      )
    assertEquals(251L, split.cgstPaise)
    assertEquals(252L, split.sgstPaise)
    assertEquals(0L, split.igstPaise)
    assertEquals(101L, split.cessPaise)
    assertEquals(604L, split.totalTaxPaise)
  }

  @Test
  fun `inter-state GST routes full tax to IGST based on GSTIN state codes`() {
    val supplyType =
      taxService.determineSupplyType(
        businessGstinOrStateCode = "08ABCDE1234F1Z5",
        partyGstinOrStateCode = "27ABCDE1234F1Z5",
        isGstRegistered = true,
      )
    assertEquals(TaxSupplyType.INTER_STATE, supplyType)

    val line =
      financeService.calculateLine(
        LineCalculationInput(
          quantityMilli = 2000L, // 2.000 units
          unitPricePaise = 15000L, // ₹150.00
          discountPaise = 0L,
          gstRateBps = 1800, // 18%
        ),
        supplyType = supplyType,
      )
    assertEquals(30000L, line.taxableAmountPaise)
    assertEquals(0L, line.cgstPaise)
    assertEquals(0L, line.sgstPaise)
    assertEquals(5400L, line.igstPaise)
    assertEquals(35400L, line.totalAmountPaise)
  }

  @Test
  fun `tax-inclusive pricing extracts exact taxable base and preserves total`() {
    val line =
      financeService.calculateLine(
        LineCalculationInput(
          quantityMilli = 1000L,
          unitPricePaise = 11800L, // ₹118.00 inclusive of 18% GST
          gstRateBps = 1800,
          isTaxInclusive = true,
        ),
        supplyType = TaxSupplyType.INTRA_STATE,
      )
    assertEquals(10000L, line.taxableAmountPaise)
    assertEquals(900L, line.cgstPaise)
    assertEquals(900L, line.sgstPaise)
    assertEquals(11800L, line.totalAmountPaise)
  }

  @Test
  fun `financial rounding rounds half-up to nearest rupee and adjusts invoice discount taxes`() {
    assertEquals(50L, financeService.calculateNearestRupeeRoundOff(10050L))
    assertEquals(-49L, financeService.calculateNearestRupeeRoundOff(10049L))
    assertEquals(0L, financeService.calculateNearestRupeeRoundOff(10000L))

    val line =
      financeService.calculateLine(
        LineCalculationInput(
          quantityMilli = 1000L,
          unitPricePaise = 10000L, // ₹100.00
          gstRateBps = 1800,
        ),
        supplyType = TaxSupplyType.INTRA_STATE,
      )
    val totals =
      financeService.calculateInvoiceTotals(
        lines = listOf(line),
        invoiceDiscountPaise = 1000L, // ₹10 discount -> taxable ₹90.00 -> tax ₹16.20 (₹8.10 + ₹8.10) -> ₹106.20 -> round-off -20 -> ₹106.00
        paidAmountPaise = 5000L,
        enableRoundOff = true,
      )
    assertEquals(9000L, totals.taxableAmountPaise)
    assertEquals(810L, totals.cgstPaise)
    assertEquals(810L, totals.sgstPaise)
    assertEquals(-20L, totals.roundOffPaise)
    assertEquals(10600L, totals.grandTotalPaise)
    assertEquals(5000L, totals.paidAmountPaise)
    assertEquals(5600L, totals.dueAmountPaise)
    assertEquals(PaymentStatus.PARTIAL, totals.paymentStatus)
  }
}

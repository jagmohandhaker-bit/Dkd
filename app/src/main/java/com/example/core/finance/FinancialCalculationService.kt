package com.example.core.finance

import com.example.domain.models.PaymentStatus
import java.math.BigDecimal
import java.math.RoundingMode

data class LineCalculationInput(
  val quantityMilli: Long,
  val unitPricePaise: Long,
  val discountPaise: Long = 0L,
  val gstRateBps: Int = 0,
  val cessRateBps: Int = 0,
  val isTaxInclusive: Boolean = false,
)

data class LineCalculationResult(
  val grossAmountPaise: Long,
  val discountPaise: Long,
  val taxableAmountPaise: Long,
  val cgstPaise: Long,
  val sgstPaise: Long,
  val igstPaise: Long,
  val cessPaise: Long,
  val totalTaxPaise: Long,
  val totalAmountPaise: Long,
)

data class InvoiceTotalsResult(
  val subtotalPaise: Long,
  val itemDiscountPaise: Long,
  val invoiceDiscountPaise: Long,
  val taxableAmountPaise: Long,
  val cgstPaise: Long,
  val sgstPaise: Long,
  val igstPaise: Long,
  val cessPaise: Long,
  val roundOffPaise: Long,
  val grandTotalPaise: Long,
  val paidAmountPaise: Long,
  val dueAmountPaise: Long,
  val paymentStatus: PaymentStatus,
)

/**
 * Reusable exact-integer financial engine.
 * - Quantities use milli-units (1000 = 1.000)
 * - Monetary amounts use integer paise (100 = ₹1.00)
 * - No Double/Float math is ever used.
 */
class FinancialCalculationService(
  private val taxCalculationService: TaxCalculationService = TaxCalculationService(),
) {

  fun calculateLine(
    input: LineCalculationInput,
    supplyType: TaxSupplyType,
  ): LineCalculationResult {
    require(input.quantityMilli > 0) { "Quantity must be greater than zero" }
    require(input.unitPricePaise >= 0) { "Unit price cannot be negative" }
    require(input.discountPaise >= 0) { "Discount cannot be negative" }

    val grossAmountPaise =
      BigDecimal.valueOf(input.quantityMilli)
        .multiply(BigDecimal.valueOf(input.unitPricePaise))
        .divide(MILLI_DIVISOR, 0, RoundingMode.HALF_UP)
        .longValueExact()

    require(input.discountPaise <= grossAmountPaise) {
      "Item discount cannot exceed gross item amount"
    }

    val netBeforeTaxSplit = grossAmountPaise - input.discountPaise
    val taxablePaise =
      if (input.isTaxInclusive && supplyType != TaxSupplyType.EXEMPT) {
        taxCalculationService.extractTaxableFromInclusive(netBeforeTaxSplit, input.gstRateBps)
      } else {
        netBeforeTaxSplit
      }

    val split =
      taxCalculationService.calculateGstSplit(
        taxableAmountPaise = taxablePaise,
        gstRateBps = input.gstRateBps,
        supplyType = supplyType,
        cessRateBps = input.cessRateBps,
      )

    val lineTotal =
      if (input.isTaxInclusive && supplyType != TaxSupplyType.EXEMPT) {
        netBeforeTaxSplit + split.cessPaise
      } else {
        split.taxableAmountPaise + split.totalTaxPaise
      }

    return LineCalculationResult(
      grossAmountPaise = grossAmountPaise,
      discountPaise = input.discountPaise,
      taxableAmountPaise = split.taxableAmountPaise,
      cgstPaise = split.cgstPaise,
      sgstPaise = split.sgstPaise,
      igstPaise = split.igstPaise,
      cessPaise = split.cessPaise,
      totalTaxPaise = split.totalTaxPaise,
      totalAmountPaise = lineTotal,
    )
  }

  fun calculateInvoiceTotals(
    lines: List<LineCalculationResult>,
    invoiceDiscountPaise: Long = 0L,
    paidAmountPaise: Long = 0L,
    enableRoundOff: Boolean = true,
  ): InvoiceTotalsResult {
    require(lines.isNotEmpty()) { "Invoice must contain at least one line item" }
    require(invoiceDiscountPaise >= 0) { "Invoice discount cannot be negative" }
    require(paidAmountPaise >= 0) { "Paid amount cannot be negative" }

    val subtotal = lines.sumOf { it.grossAmountPaise }
    val itemDiscount = lines.sumOf { it.discountPaise }
    val rawTaxable = lines.sumOf { it.taxableAmountPaise }
    val rawCgst = lines.sumOf { it.cgstPaise }
    val rawSgst = lines.sumOf { it.sgstPaise }
    val rawIgst = lines.sumOf { it.igstPaise }
    val rawCess = lines.sumOf { it.cessPaise }

    require(invoiceDiscountPaise <= rawTaxable) {
      "Invoice discount cannot exceed taxable subtotal"
    }

    // Proportionally scale taxes if an invoice-level discount is applied
    val (finalTaxable, cgst, sgst, igst, cess) =
      if (invoiceDiscountPaise == 0L || rawTaxable == 0L) {
        TaxAdjustment(rawTaxable, rawCgst, rawSgst, rawIgst, rawCess)
      } else {
        val ratio =
          BigDecimal.valueOf(rawTaxable - invoiceDiscountPaise)
            .divide(BigDecimal.valueOf(rawTaxable), 10, RoundingMode.HALF_UP)
        TaxAdjustment(
          taxable = rawTaxable - invoiceDiscountPaise,
          cgst = BigDecimal.valueOf(rawCgst).multiply(ratio).setScale(0, RoundingMode.HALF_UP).longValueExact(),
          sgst = BigDecimal.valueOf(rawSgst).multiply(ratio).setScale(0, RoundingMode.HALF_UP).longValueExact(),
          igst = BigDecimal.valueOf(rawIgst).multiply(ratio).setScale(0, RoundingMode.HALF_UP).longValueExact(),
          cess = BigDecimal.valueOf(rawCess).multiply(ratio).setScale(0, RoundingMode.HALF_UP).longValueExact(),
        )
      }

    val preRoundTotal = finalTaxable + cgst + sgst + igst + cess
    val roundOff =
      if (enableRoundOff) calculateNearestRupeeRoundOff(preRoundTotal) else 0L
    val grandTotal = preRoundTotal + roundOff
    val effectivePaid = paidAmountPaise.coerceAtMost(grandTotal)
    val dueAmount = (grandTotal - effectivePaid).coerceAtLeast(0L)
    val paymentStatus =
      when {
        dueAmount == 0L -> PaymentStatus.PAID
        effectivePaid > 0L -> PaymentStatus.PARTIAL
        else -> PaymentStatus.UNPAID
      }

    return InvoiceTotalsResult(
      subtotalPaise = subtotal,
      itemDiscountPaise = itemDiscount,
      invoiceDiscountPaise = invoiceDiscountPaise,
      taxableAmountPaise = finalTaxable,
      cgstPaise = cgst,
      sgstPaise = sgst,
      igstPaise = igst,
      cessPaise = cess,
      roundOffPaise = roundOff,
      grandTotalPaise = grandTotal,
      paidAmountPaise = effectivePaid,
      dueAmountPaise = dueAmount,
      paymentStatus = paymentStatus,
    )
  }

  /**
   * Rounds paise to nearest ₹1 (100 paise) using standard half-up convention (e.g. 50 paise -> +50).
   */
  fun calculateNearestRupeeRoundOff(totalPaise: Long): Long {
    val remainder = totalPaise % 100L
    return when {
      remainder == 0L -> 0L
      remainder >= 50L -> 100L - remainder
      else -> -remainder
    }
  }

  private data class TaxAdjustment(
    val taxable: Long,
    val cgst: Long,
    val sgst: Long,
    val igst: Long,
    val cess: Long,
  )

  companion object {
    private val MILLI_DIVISOR = BigDecimal.valueOf(1000L)
  }
}

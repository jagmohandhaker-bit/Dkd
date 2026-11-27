# DKD Billing — Financial & Tax Calculations

Implemented in `TaxCalculationService` and `FinancialCalculationService` (`com.example.core.finance`).

---

## 1. Exact Arithmetic Rules

1. **Zero Floating-Point Money Math:** No `Double` or `Float` arithmetic is ever performed for prices, discounts, taxes, or totals.
2. **Storage Units:**
   - **Money:** Integer paise (`Long`, ₹1.00 = `100L`).
   - **Quantity:** Milli-units (`Long`, `1.000` = `1000L`, allowing exact fractional weights/volumes like `1.250 kg` = `1250L`).
   - **Tax Rates:** Basis points (`Int`, `18.00%` = `1800`).
3. **Deterministic Rounding (`RoundingMode.HALF_UP`):** All division steps use `java.math.BigDecimal` with `RoundingMode.HALF_UP`.

---

## 2. Line Calculation Formulas

### Tax-Exclusive Pricing (`isTaxInclusive = false`)
1. `grossAmountPaise = roundHalfUp(quantityMilli * unitPricePaise / 1000)`
2. `taxableAmountPaise = grossAmountPaise - discountPaise`
3. `totalGstPaise = roundHalfUp(taxableAmountPaise * gstRateBps / 10000)`
4. `cessPaise = roundHalfUp(taxableAmountPaise * cessRateBps / 10000)`
5. **GST Split:**
   - **Intra-State (`INTRA_STATE`):** `cgst = totalGstPaise / 2`, `sgst = totalGstPaise - cgst`, `igst = 0` (ensuring `cgst + sgst == totalGstPaise` even for odd paise totals).
   - **Inter-State (`INTER_STATE`):** `cgst = 0`, `sgst = 0`, `igst = totalGstPaise`.
   - **Exempt (`EXEMPT`):** `cgst = sgst = igst = cess = 0`.
6. `lineTotalPaise = taxableAmountPaise + cgst + sgst + igst + cess`

### Tax-Inclusive Pricing (`isTaxInclusive = true`)
1. `netBeforeTaxSplit = grossAmountPaise - discountPaise`
2. `taxableAmountPaise = roundHalfUp((netBeforeTaxSplit * 10000) / (10000 + gstRateBps))`
3. Tax split is computed on `taxableAmountPaise`.
4. `lineTotalPaise = netBeforeTaxSplit + cessPaise`

---

## 3. Invoice-Level Discount & Round-Off

1. If an `invoiceDiscountPaise > 0` is applied across items, taxable subtotal and each tax bucket (`CGST`, `SGST`, `IGST`, `Cess`) are scaled proportionally by `(rawTaxable - invoiceDiscountPaise) / rawTaxable` with `HALF_UP` rounding.
2. **Nearest-Rupee Round-Off (`enableRoundOff = true`):**
   - `remainder = preRoundTotal % 100`
   - If `remainder >= 50`: `roundOff = 100 - remainder` (rounds up to next ₹1)
   - If `remainder < 50`: `roundOff = -remainder` (rounds down to nearest ₹1)
3. **Grand Total & Payment Status:**
   - `grandTotal = preRoundTotal + roundOff`
   - `dueAmount = grandTotal - paidAmount`
   - Status is `PAID` (`dueAmount == 0`), `PARTIAL` (`paidAmount > 0 && dueAmount > 0`), or `UNPAID` (`paidAmount == 0`).

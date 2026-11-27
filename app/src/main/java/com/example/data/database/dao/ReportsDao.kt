package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Query

data class SalesSummaryTuple(
  val invoiceCount: Int,
  val subtotalPaise: Long,
  val discountPaise: Long,
  val taxablePaise: Long,
  val cgstPaise: Long,
  val sgstPaise: Long,
  val igstPaise: Long,
  val cessPaise: Long,
  val grandTotalPaise: Long,
  val paidPaise: Long,
  val duePaise: Long,
)

data class ProductSalesTuple(
  val productId: Long,
  val productName: String,
  val sku: String?,
  val hsnCode: String?,
  val quantityMilli: Long,
  val revenuePaise: Long,
  val costPaise: Long,
  val taxPaise: Long,
)

data class CategorySalesTuple(
  val categoryId: Long,
  val categoryName: String,
  val itemCount: Int,
  val quantityMilli: Long,
  val revenuePaise: Long,
)

data class CustomerSalesTuple(
  val customerId: Long,
  val customerName: String,
  val phone: String?,
  val invoiceCount: Int,
  val totalSalesPaise: Long,
  val paidPaise: Long,
  val outstandingPaise: Long,
)

data class SupplierPurchaseTuple(
  val supplierId: Long,
  val supplierName: String,
  val phone: String?,
  val billCount: Int,
  val totalPurchasePaise: Long,
  val paidPaise: Long,
  val payablePaise: Long,
)

data class GstSlabTuple(
  val gstRateBps: Int,
  val taxablePaise: Long,
  val cgstPaise: Long,
  val sgstPaise: Long,
  val igstPaise: Long,
  val cessPaise: Long,
  val totalTaxPaise: Long,
)

data class ExpenseCategorySummaryTuple(
  val categoryName: String,
  val entryCount: Int,
  val totalAmountPaise: Long,
)

data class PaymentModeSummaryTuple(
  val paymentMethod: String,
  val paymentDirection: String,
  val transactionCount: Int,
  val totalAmountPaise: Long,
)

@Dao
interface ReportsDao {
  @Query(
    """
    SELECT COUNT(*) AS invoiceCount,
           COALESCE(SUM(subtotal_paise), 0) AS subtotalPaise,
           COALESCE(SUM(item_discount_paise + invoice_discount_paise), 0) AS discountPaise,
           COALESCE(SUM(taxable_amount_paise), 0) AS taxablePaise,
           COALESCE(SUM(cgst_amount_paise), 0) AS cgstPaise,
           COALESCE(SUM(sgst_amount_paise), 0) AS sgstPaise,
           COALESCE(SUM(igst_amount_paise), 0) AS igstPaise,
           COALESCE(SUM(cess_amount_paise), 0) AS cessPaise,
           COALESCE(SUM(grand_total_paise), 0) AS grandTotalPaise,
           COALESCE(SUM(paid_amount_paise), 0) AS paidPaise,
           COALESCE(SUM(due_amount_paise), 0) AS duePaise
    FROM sales_invoices
    WHERE is_cancelled = 0 AND status = 'FINALIZED'
      AND invoice_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun getSalesSummary(startMillis: Long, endMillis: Long): SalesSummaryTuple

  @Query(
    """
    SELECT COALESCE(SUM(total_paise), 0)
    FROM sales_returns
    WHERE status != 'CANCELLED' AND return_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun sumSalesReturns(startMillis: Long, endMillis: Long): Long

  @Query(
    """
    SELECT COALESCE(SUM(total_paise), 0)
    FROM purchase_returns
    WHERE status != 'CANCELLED' AND return_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun sumPurchaseReturns(startMillis: Long, endMillis: Long): Long

  @Query(
    """
    SELECT COALESCE(p.id, 0) AS productId,
           si.product_name_snapshot AS productName,
           p.sku AS sku,
           COALESCE(si.hsn_snapshot, p.hsn_code) AS hsnCode,
           COALESCE(SUM(si.quantity_milli), 0) AS quantityMilli,
           COALESCE(SUM(si.total_amount_paise), 0) AS revenuePaise,
           COALESCE(SUM((si.quantity_milli * COALESCE(p.purchase_price_paise, 0)) / 1000), 0) AS costPaise,
           COALESCE(SUM(si.cgst_amount_paise + si.sgst_amount_paise + si.igst_amount_paise + si.cess_amount_paise), 0) AS taxPaise
    FROM sales_invoice_items si
    INNER JOIN sales_invoices inv ON inv.id = si.invoice_id
    LEFT JOIN products p ON p.id = si.product_id
    WHERE inv.is_cancelled = 0 AND inv.status = 'FINALIZED'
      AND inv.invoice_date BETWEEN :startMillis AND :endMillis
    GROUP BY COALESCE(p.id, 0), si.product_name_snapshot
    ORDER BY revenuePaise DESC
    """
  )
  suspend fun getProductWiseSales(startMillis: Long, endMillis: Long): List<ProductSalesTuple>

  @Query(
    """
    SELECT COALESCE(c.id, 0) AS categoryId,
           COALESCE(c.name, 'Uncategorized') AS categoryName,
           COUNT(DISTINCT p.id) AS itemCount,
           COALESCE(SUM(si.quantity_milli), 0) AS quantityMilli,
           COALESCE(SUM(si.total_amount_paise), 0) AS revenuePaise
    FROM sales_invoice_items si
    INNER JOIN sales_invoices inv ON inv.id = si.invoice_id
    LEFT JOIN products p ON p.id = si.product_id
    LEFT JOIN product_categories c ON c.id = p.category_id
    WHERE inv.is_cancelled = 0 AND inv.status = 'FINALIZED'
      AND inv.invoice_date BETWEEN :startMillis AND :endMillis
    GROUP BY COALESCE(c.id, 0), COALESCE(c.name, 'Uncategorized')
    ORDER BY revenuePaise DESC
    """
  )
  suspend fun getCategoryWiseSales(startMillis: Long, endMillis: Long): List<CategorySalesTuple>

  @Query(
    """
    SELECT c.id AS customerId,
           c.customer_name AS customerName,
           c.phone AS phone,
           COUNT(inv.id) AS invoiceCount,
           COALESCE(SUM(inv.grand_total_paise), 0) AS totalSalesPaise,
           COALESCE(SUM(inv.paid_amount_paise), 0) AS paidPaise,
           c.current_balance_paise AS outstandingPaise
    FROM customers c
    LEFT JOIN sales_invoices inv ON inv.customer_id = c.id
      AND inv.is_cancelled = 0 AND inv.status = 'FINALIZED'
      AND inv.invoice_date BETWEEN :startMillis AND :endMillis
    WHERE c.is_deleted = 0
    GROUP BY c.id
    HAVING invoiceCount > 0 OR c.current_balance_paise != 0
    ORDER BY totalSalesPaise DESC, c.current_balance_paise DESC
    """
  )
  suspend fun getCustomerWiseSales(startMillis: Long, endMillis: Long): List<CustomerSalesTuple>

  @Query(
    """
    SELECT s.id AS supplierId,
           s.supplier_name AS supplierName,
           s.phone AS phone,
           COUNT(p.id) AS billCount,
           COALESCE(SUM(p.total_amount_paise), 0) AS totalPurchasePaise,
           COALESCE(SUM(p.paid_amount_paise), 0) AS paidPaise,
           s.current_balance_paise AS payablePaise
    FROM suppliers s
    LEFT JOIN purchase_invoices p ON p.supplier_id = s.id
      AND p.purchase_status != 'CANCELLED'
      AND p.purchase_date BETWEEN :startMillis AND :endMillis
    WHERE s.is_deleted = 0
    GROUP BY s.id
    HAVING billCount > 0 OR s.current_balance_paise != 0
    ORDER BY totalPurchasePaise DESC, s.current_balance_paise DESC
    """
  )
  suspend fun getSupplierWisePurchases(startMillis: Long, endMillis: Long): List<SupplierPurchaseTuple>

  @Query(
    """
    SELECT t.gst_rate_bps AS gstRateBps,
           COALESCE(SUM(t.taxable_amount_paise), 0) AS taxablePaise,
           COALESCE(SUM(t.cgst_amount_paise), 0) AS cgstPaise,
           COALESCE(SUM(t.sgst_amount_paise), 0) AS sgstPaise,
           COALESCE(SUM(t.igst_amount_paise), 0) AS igstPaise,
           COALESCE(SUM(t.cess_amount_paise), 0) AS cessPaise,
           COALESCE(SUM(t.total_tax_paise), 0) AS totalTaxPaise
    FROM sales_invoice_taxes t
    INNER JOIN sales_invoices inv ON inv.id = t.invoice_id
    WHERE inv.is_cancelled = 0 AND inv.status = 'FINALIZED'
      AND inv.invoice_date BETWEEN :startMillis AND :endMillis
    GROUP BY t.gst_rate_bps
    ORDER BY t.gst_rate_bps ASC
    """
  )
  suspend fun getSalesGstBySlab(startMillis: Long, endMillis: Long): List<GstSlabTuple>

  @Query(
    """
    SELECT COALESCE(SUM(tax_paise), 0)
    FROM purchase_invoices
    WHERE purchase_status != 'CANCELLED' AND purchase_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun sumInputPurchaseGst(startMillis: Long, endMillis: Long): Long

  @Query(
    """
    SELECT category_name AS categoryName,
           COUNT(*) AS entryCount,
           COALESCE(SUM(amount_paise), 0) AS totalAmountPaise
    FROM expenses
    WHERE is_deleted = 0 AND expense_date BETWEEN :startMillis AND :endMillis
    GROUP BY category_name
    ORDER BY totalAmountPaise DESC
    """
  )
  suspend fun getExpensesByCategory(startMillis: Long, endMillis: Long): List<ExpenseCategorySummaryTuple>

  @Query(
    """
    SELECT payment_method AS paymentMethod,
           payment_direction AS paymentDirection,
           COUNT(*) AS transactionCount,
           COALESCE(SUM(amount_paise), 0) AS totalAmountPaise
    FROM payments
    WHERE is_reversed = 0 AND payment_date BETWEEN :startMillis AND :endMillis
    GROUP BY payment_method, payment_direction
    ORDER BY totalAmountPaise DESC
    """
  )
  suspend fun getPaymentModeSummary(startMillis: Long, endMillis: Long): List<PaymentModeSummaryTuple>
}

package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Query

data class TopSellingProductTuple(
  val productId: Long,
  val productName: String,
  val quantitySoldMilli: Long,
  val revenuePaise: Long,
)

data class RecentTransactionTuple(
  val transactionType: String,
  val referenceId: Long,
  val referenceNumber: String,
  val partyName: String?,
  val amountPaise: Long,
  val status: String,
  val transactionDate: Long,
)

@Dao
interface DashboardDao {
  @Query(
    """
    SELECT COALESCE(SUM(grand_total_paise), 0)
    FROM sales_invoices
    WHERE is_cancelled = 0 AND status = 'FINALIZED' AND invoice_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun sumSalesInRange(startMillis: Long, endMillis: Long): Long

  @Query(
    """
    SELECT COALESCE(SUM(total_amount_paise), 0)
    FROM purchase_invoices
    WHERE purchase_status != 'CANCELLED' AND purchase_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun sumPurchasesInRange(startMillis: Long, endMillis: Long): Long

  @Query(
    """
    SELECT COALESCE(SUM(amount_paise), 0)
    FROM expenses
    WHERE is_deleted = 0 AND expense_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun sumExpensesInRange(startMillis: Long, endMillis: Long): Long

  @Query(
    """
    SELECT COALESCE(SUM(amount_paise), 0)
    FROM expenses
    WHERE is_deleted = 0
    """
  )
  suspend fun sumAllExpenses(): Long

  @Query(
    """
    SELECT COALESCE(SUM(current_balance_paise), 0)
    FROM customers
    WHERE is_deleted = 0 AND current_balance_paise > 0
    """
  )
  suspend fun sumPendingReceivables(): Long

  @Query(
    """
    SELECT COALESCE(SUM(current_balance_paise), 0)
    FROM suppliers
    WHERE is_deleted = 0 AND current_balance_paise > 0
    """
  )
  suspend fun sumPendingPayables(): Long

  @Query(
    """
    SELECT COALESCE(SUM(
      CASE WHEN direction IN ('IN', 'INFLOW') THEN amount_paise ELSE -amount_paise END
    ), 0)
    FROM cashbook_entries
    WHERE payment_method = 'CASH'
    """
  )
  suspend fun calculateCashInHand(): Long

  @Query(
    """
    SELECT COALESCE(SUM((current_stock_milli * purchase_price_paise) / 1000), 0)
    FROM products
    WHERE is_deleted = 0 AND is_active = 1 AND current_stock_milli > 0
    """
  )
  suspend fun calculateTotalStockCostValue(): Long

  @Query(
    """
    SELECT COALESCE(SUM((current_stock_milli * selling_price_paise) / 1000), 0)
    FROM products
    WHERE is_deleted = 0 AND is_active = 1 AND current_stock_milli > 0
    """
  )
  suspend fun calculateTotalStockSellingValue(): Long

  @Query(
    """
    SELECT COALESCE(SUM(
      si.total_amount_paise - ((si.quantity_milli * COALESCE(p.purchase_price_paise, 0)) / 1000)
    ), 0)
    FROM sales_invoice_items si
    INNER JOIN sales_invoices inv ON inv.id = si.invoice_id
    LEFT JOIN products p ON p.id = si.product_id
    WHERE inv.is_cancelled = 0 AND inv.status = 'FINALIZED' AND inv.invoice_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun estimateGrossProfitInRange(startMillis: Long, endMillis: Long): Long

  @Query("SELECT COUNT(*) FROM products WHERE is_deleted = 0")
  suspend fun countAllProducts(): Int

  @Query("SELECT COUNT(*) FROM customers WHERE is_deleted = 0")
  suspend fun countAllCustomers(): Int

  @Query("SELECT COUNT(*) FROM suppliers WHERE is_deleted = 0")
  suspend fun countAllSuppliers(): Int

  @Query("SELECT COUNT(*) FROM sales_invoices WHERE is_cancelled = 0 AND status = 'FINALIZED'")
  suspend fun countFinalizedInvoices(): Int

  @Query("SELECT COUNT(*) FROM sales_invoices WHERE is_cancelled = 0 AND status = 'DRAFT'")
  suspend fun countDraftInvoices(): Int

  @Query(
    """
    SELECT COUNT(*) FROM products
    WHERE is_deleted = 0 AND is_active = 1 AND track_inventory = 1
      AND current_stock_milli > 0 AND current_stock_milli <= minimum_stock_milli
    """
  )
  suspend fun countLowStockProducts(): Int

  @Query(
    """
    SELECT COUNT(*) FROM products
    WHERE is_deleted = 0 AND is_active = 1 AND track_inventory = 1 AND current_stock_milli <= 0
    """
  )
  suspend fun countOutOfStockProducts(): Int

  @Query(
    """
    SELECT COUNT(*) FROM product_batches
    WHERE is_active = 1 AND available_qty_milli > 0
      AND expiry_date IS NOT NULL AND expiry_date <= :cutoffMillis
    """
  )
  suspend fun countExpiringBatches(cutoffMillis: Long): Int

  @Query(
    """
    SELECT COUNT(*) FROM sales_invoices
    WHERE is_cancelled = 0 AND status = 'FINALIZED' AND due_amount_paise > 0
      AND due_date IS NOT NULL AND due_date < :nowMillis
    """
  )
  suspend fun countOverdueInvoices(nowMillis: Long): Int

  @Query(
    """
    SELECT COALESCE(SUM(amount_paise), 0) FROM payments
    WHERE is_reversed = 0 AND payment_direction = 'INBOUND' AND payment_date BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun sumInboundPaymentsInRange(startMillis: Long, endMillis: Long): Long

  @Query(
    """
    SELECT COALESCE(p.id, 0) AS productId,
           si.product_name_snapshot AS productName,
           COALESCE(SUM(si.quantity_milli), 0) AS quantitySoldMilli,
           COALESCE(SUM(si.total_amount_paise), 0) AS revenuePaise
    FROM sales_invoice_items si
    INNER JOIN sales_invoices inv ON inv.id = si.invoice_id
    LEFT JOIN products p ON p.id = si.product_id
    WHERE inv.is_cancelled = 0 AND inv.status = 'FINALIZED'
      AND inv.invoice_date BETWEEN :startMillis AND :endMillis
    GROUP BY si.product_id, si.product_name_snapshot
    ORDER BY revenuePaise DESC
    LIMIT :limit
    """
  )
  suspend fun getTopSellingProducts(startMillis: Long, endMillis: Long, limit: Int): List<TopSellingProductTuple>

  @Query(
    """
    SELECT 'INVOICE' AS transactionType,
           id AS referenceId,
           invoice_number AS referenceNumber,
           COALESCE(customer_name_snapshot, 'Walk-in Customer') AS partyName,
           grand_total_paise AS amountPaise,
           payment_status AS status,
           invoice_date AS transactionDate
    FROM sales_invoices
    WHERE is_cancelled = 0
    UNION ALL
    SELECT 'PURCHASE' AS transactionType,
           id AS referenceId,
           purchase_number AS referenceNumber,
           COALESCE(supplier_name_snapshot, 'Supplier') AS partyName,
           total_amount_paise AS amountPaise,
           purchase_status AS status,
           purchase_date AS transactionDate
    FROM purchase_invoices
    WHERE purchase_status != 'CANCELLED'
    UNION ALL
    SELECT 'PAYMENT' AS transactionType,
           id AS referenceId,
           payment_number AS referenceNumber,
           payment_method AS partyName,
           amount_paise AS amountPaise,
           payment_direction AS status,
           payment_date AS transactionDate
    FROM payments
    WHERE is_reversed = 0
    UNION ALL
    SELECT 'EXPENSE' AS transactionType,
           id AS referenceId,
           category_name AS referenceNumber,
           title AS partyName,
           amount_paise AS amountPaise,
           payment_method AS status,
           expense_date AS transactionDate
    FROM expenses
    WHERE is_deleted = 0
    ORDER BY transactionDate DESC
    LIMIT :limit
    """
  )
  suspend fun getRecentTransactions(limit: Int): List<RecentTransactionTuple>
}

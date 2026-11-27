package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.database.entities.ExpenseCategoryEntity
import com.example.data.database.entities.ExpenseEntity
import com.example.data.database.entities.PaymentAllocationEntity
import com.example.data.database.entities.PaymentEntity
import com.example.data.database.entities.PaymentMethodEntity
import com.example.data.database.entities.PaymentTransactionEntity
import com.example.data.database.entities.PurchaseInvoiceEntity
import com.example.data.database.entities.PurchaseInvoiceItemEntity
import com.example.data.database.entities.PurchaseReturnEntity
import com.example.data.database.entities.PurchaseReturnItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PurchaseAndPaymentDao {
  // Purchases
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPurchase(purchase: PurchaseInvoiceEntity): Long

  @Update suspend fun updatePurchase(purchase: PurchaseInvoiceEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPurchaseItems(items: List<PurchaseInvoiceItemEntity>)

  @Query("DELETE FROM purchase_invoice_items WHERE purchase_id = :purchaseId")
  suspend fun deletePurchaseItems(purchaseId: Long)

  @Query("SELECT * FROM purchase_invoices WHERE id = :id LIMIT 1")
  suspend fun getPurchaseById(id: Long): PurchaseInvoiceEntity?

  @Query("SELECT * FROM purchase_invoices WHERE purchase_number = :purchaseNumber LIMIT 1")
  suspend fun getPurchaseByNumber(purchaseNumber: String): PurchaseInvoiceEntity?

  @Query("SELECT * FROM purchase_invoices WHERE idempotency_key = :key LIMIT 1")
  suspend fun getPurchaseByIdempotencyKey(key: String): PurchaseInvoiceEntity?

  @Query("SELECT * FROM purchase_invoice_items WHERE purchase_id = :purchaseId ORDER BY id ASC")
  suspend fun getPurchaseItems(purchaseId: Long): List<PurchaseInvoiceItemEntity>

  @Query(
    """
    SELECT * FROM purchase_invoices
    WHERE (:query = '' OR purchase_number LIKE '%' || :query || '%' OR supplier_name_snapshot LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR purchase_date >= :fromDate)
      AND (:toDate IS NULL OR purchase_date <= :toDate)
    ORDER BY purchase_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchPurchasesPaged(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<PurchaseInvoiceEntity>

  @Query(
    """
    SELECT COUNT(*) FROM purchase_invoices
    WHERE (:query = '' OR purchase_number LIKE '%' || :query || '%' OR supplier_name_snapshot LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR purchase_date >= :fromDate)
      AND (:toDate IS NULL OR purchase_date <= :toDate)
    """
  )
  suspend fun countPurchases(query: String, fromDate: Long?, toDate: Long?): Int

  @Query(
    """
    SELECT * FROM purchase_invoices
    WHERE supplier_id = :supplierId AND purchase_status = 'FINALIZED' AND outstanding_amount_paise > 0
    ORDER BY purchase_date ASC, id ASC
    """
  )
  suspend fun getSupplierPendingPurchases(supplierId: Long): List<PurchaseInvoiceEntity>

  @Query("SELECT * FROM purchase_invoices ORDER BY purchase_date DESC, id DESC")
  suspend fun getAllPurchases(): List<PurchaseInvoiceEntity>

  @Query(
    """
    UPDATE purchase_invoices
    SET paid_amount_paise = :paidPaise,
        outstanding_amount_paise = :outstandingPaise,
        updated_at = :updatedAt
    WHERE id = :purchaseId
    """
  )
  suspend fun updatePurchasePaymentTotals(
    purchaseId: Long,
    paidPaise: Long,
    outstandingPaise: Long,
    updatedAt: Long,
  )

  @Query(
    """
    UPDATE purchase_invoices
    SET purchase_status = 'CANCELLED', outstanding_amount_paise = 0, updated_at = :updatedAt
    WHERE id = :purchaseId
    """
  )
  suspend fun markPurchaseCancelled(purchaseId: Long, updatedAt: Long)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPurchaseReturn(purchaseReturn: PurchaseReturnEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPurchaseReturnItems(items: List<PurchaseReturnItemEntity>)

  @Query("SELECT * FROM purchase_returns WHERE id = :returnId LIMIT 1")
  suspend fun getPurchaseReturnById(returnId: Long): PurchaseReturnEntity?

  @Query("SELECT * FROM purchase_return_items WHERE purchase_return_id = :returnId ORDER BY id ASC")
  suspend fun getPurchaseReturnItems(returnId: Long): List<PurchaseReturnItemEntity>

  @Query(
    """
    SELECT COALESCE(SUM(pri.quantity_milli), 0)
    FROM purchase_return_items pri
    INNER JOIN purchase_returns pr ON pr.id = pri.purchase_return_id
    WHERE pri.purchase_item_id = :purchaseItemId AND pr.status != 'CANCELLED'
    """
  )
  suspend fun getAlreadyReturnedQtyForPurchaseItem(purchaseItemId: Long): Long

  @Query(
    """
    SELECT * FROM purchase_returns
    WHERE (:query = '' OR return_number LIKE '%' || :query || '%' OR reason LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR return_date >= :fromDate)
      AND (:toDate IS NULL OR return_date <= :toDate)
    ORDER BY return_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchPurchaseReturnsPaged(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<PurchaseReturnEntity>

  @Query(
    """
    SELECT COUNT(*) FROM purchase_returns
    WHERE (:query = '' OR return_number LIKE '%' || :query || '%' OR reason LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR return_date >= :fromDate)
      AND (:toDate IS NULL OR return_date <= :toDate)
    """
  )
  suspend fun countPurchaseReturns(query: String, fromDate: Long?, toDate: Long?): Int

  // Payments & Allocations
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPayment(payment: PaymentEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPaymentAllocations(allocations: List<PaymentAllocationEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPaymentTransaction(transaction: PaymentTransactionEntity): Long

  @Query("SELECT * FROM payments WHERE id = :id LIMIT 1")
  suspend fun getPaymentById(id: Long): PaymentEntity?

  @Query("SELECT * FROM payments WHERE idempotency_key = :key LIMIT 1")
  suspend fun getPaymentByIdempotencyKey(key: String): PaymentEntity?

  @Query("SELECT * FROM payment_allocations WHERE payment_id = :paymentId")
  suspend fun getAllocationsForPayment(paymentId: Long): List<PaymentAllocationEntity>

  @Query(
    "SELECT COALESCE(SUM(allocated_amount_paise), 0) FROM payment_allocations WHERE target_type = :targetType AND target_id = :targetId"
  )
  suspend fun getTotalAllocatedForTarget(targetType: String, targetId: Long): Long

  @Query("SELECT * FROM payment_methods WHERE is_active = 1 ORDER BY sort_order ASC")
  fun observePaymentMethods(): Flow<List<PaymentMethodEntity>>

  @Query("SELECT * FROM payments ORDER BY payment_date DESC, id DESC")
  suspend fun getAllPayments(): List<PaymentEntity>

  @Query("SELECT * FROM payments WHERE customer_id = :customerId AND is_reversed = 0 ORDER BY payment_date DESC, id DESC")
  suspend fun getPaymentsForCustomer(customerId: Long): List<PaymentEntity>

  @Query("SELECT * FROM payments WHERE supplier_id = :supplierId AND is_reversed = 0 ORDER BY payment_date DESC, id DESC")
  suspend fun getPaymentsForSupplier(supplierId: Long): List<PaymentEntity>

  @Query("SELECT * FROM payments WHERE invoice_id = :invoiceId AND is_reversed = 0 ORDER BY payment_date DESC, id DESC")
  suspend fun getPaymentsForInvoice(invoiceId: Long): List<PaymentEntity>

  @Query(
    """
    SELECT * FROM payments
    WHERE (:query = '' OR payment_number LIKE '%' || :query || '%' OR transaction_reference LIKE '%' || :query || '%' OR notes LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR payment_date >= :fromDate)
      AND (:toDate IS NULL OR payment_date <= :toDate)
      AND (:direction IS NULL OR payment_direction = :direction)
    ORDER BY payment_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchPaymentsFilteredPaged(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    direction: String?,
    limit: Int,
    offset: Int,
  ): List<PaymentEntity>

  @Query(
    """
    SELECT * FROM payments
    WHERE (:query = '' OR payment_number LIKE '%' || :query || '%' OR transaction_reference LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR payment_date >= :fromDate)
      AND (:toDate IS NULL OR payment_date <= :toDate)
    ORDER BY payment_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchPaymentsPaged(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<PaymentEntity>

  @Query(
    """
    SELECT COUNT(*) FROM payments
    WHERE (:query = '' OR payment_number LIKE '%' || :query || '%' OR transaction_reference LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR payment_date >= :fromDate)
      AND (:toDate IS NULL OR payment_date <= :toDate)
    """
  )
  suspend fun countPayments(query: String, fromDate: Long?, toDate: Long?): Int

  @Query(
    """
    SELECT COUNT(*) FROM payments
    WHERE (:query = '' OR payment_number LIKE '%' || :query || '%' OR transaction_reference LIKE '%' || :query || '%' OR notes LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR payment_date >= :fromDate)
      AND (:toDate IS NULL OR payment_date <= :toDate)
      AND (:direction IS NULL OR payment_direction = :direction)
    """
  )
  suspend fun countPaymentsFiltered(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    direction: String?,
  ): Int

  @Query("UPDATE payments SET is_reversed = 1 WHERE id = :paymentId")
  suspend fun markPaymentReversed(paymentId: Long)

  // Expenses
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertExpenseCategory(category: ExpenseCategoryEntity): Long

  @Query("SELECT * FROM expense_categories WHERE is_active = 1 ORDER BY name ASC")
  fun observeExpenseCategories(): Flow<List<ExpenseCategoryEntity>>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertExpense(expense: ExpenseEntity): Long

  @Update suspend fun updateExpense(expense: ExpenseEntity)

  @Query("SELECT * FROM expenses WHERE id = :expenseId AND is_deleted = 0 LIMIT 1")
  suspend fun getExpenseById(expenseId: Long): ExpenseEntity?

  @Query(
    """
    SELECT * FROM expenses
    WHERE is_deleted = 0
      AND (:query = '' OR title LIKE '%' || :query || '%' OR category_name LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR expense_date >= :fromDate)
      AND (:toDate IS NULL OR expense_date <= :toDate)
    ORDER BY expense_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchExpensesPaged(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<ExpenseEntity>

  @Query(
    """
    SELECT COUNT(*) FROM expenses
    WHERE is_deleted = 0
      AND (:query = '' OR title LIKE '%' || :query || '%' OR category_name LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR expense_date >= :fromDate)
      AND (:toDate IS NULL OR expense_date <= :toDate)
    """
  )
  suspend fun countExpenses(query: String, fromDate: Long?, toDate: Long?): Int

  @Query("UPDATE expenses SET is_deleted = 1 WHERE id = :expenseId")
  suspend fun softDeleteExpense(expenseId: Long)
}

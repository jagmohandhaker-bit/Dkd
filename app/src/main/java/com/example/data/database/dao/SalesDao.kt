package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.database.entities.QuotationEntity
import com.example.data.database.entities.QuotationItemEntity
import com.example.data.database.entities.SalesInvoiceEntity
import com.example.data.database.entities.SalesInvoiceItemEntity
import com.example.data.database.entities.SalesInvoiceTaxEntity
import com.example.data.database.entities.SalesReturnEntity
import com.example.data.database.entities.SalesReturnItemEntity

@Dao
interface SalesDao {
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertInvoice(invoice: SalesInvoiceEntity): Long

  @Update suspend fun updateInvoice(invoice: SalesInvoiceEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertInvoiceItems(items: List<SalesInvoiceItemEntity>)

  @Query("DELETE FROM sales_invoice_items WHERE invoice_id = :invoiceId")
  suspend fun deleteInvoiceItems(invoiceId: Long)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertInvoiceTaxes(taxes: List<SalesInvoiceTaxEntity>)

  @Query("DELETE FROM sales_invoice_taxes WHERE invoice_id = :invoiceId")
  suspend fun deleteInvoiceTaxes(invoiceId: Long)

  @Query("SELECT * FROM sales_invoices WHERE id = :id LIMIT 1")
  suspend fun getInvoiceById(id: Long): SalesInvoiceEntity?

  @Query("SELECT * FROM sales_invoices WHERE invoice_number = :invoiceNumber LIMIT 1")
  suspend fun getInvoiceByNumber(invoiceNumber: String): SalesInvoiceEntity?

  @Query("SELECT * FROM sales_invoices WHERE idempotency_key = :key LIMIT 1")
  suspend fun getInvoiceByIdempotencyKey(key: String): SalesInvoiceEntity?

  @Query("SELECT * FROM sales_invoice_items WHERE invoice_id = :invoiceId ORDER BY id ASC")
  suspend fun getInvoiceItems(invoiceId: Long): List<SalesInvoiceItemEntity>

  @Query("SELECT * FROM sales_invoice_taxes WHERE invoice_id = :invoiceId")
  suspend fun getInvoiceTaxes(invoiceId: Long): List<SalesInvoiceTaxEntity>

  @Query(
    """
    SELECT * FROM sales_invoices
    WHERE (:query = '' OR invoice_number LIKE '%' || :query || '%' OR customer_name_snapshot LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR invoice_date >= :fromDate)
      AND (:toDate IS NULL OR invoice_date <= :toDate)
    ORDER BY invoice_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchInvoicesPaged(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<SalesInvoiceEntity>

  @Query(
    """
    SELECT COUNT(*) FROM sales_invoices
    WHERE (:query = '' OR invoice_number LIKE '%' || :query || '%' OR customer_name_snapshot LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR invoice_date >= :fromDate)
      AND (:toDate IS NULL OR invoice_date <= :toDate)
    """
  )
  suspend fun countInvoices(query: String, fromDate: Long?, toDate: Long?): Int

  @Query(
    """
    SELECT * FROM sales_invoices
    WHERE (:query = '' OR invoice_number LIKE '%' || :query || '%' OR customer_name_snapshot LIKE '%' || :query || '%' OR customer_phone_snapshot LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR invoice_date >= :fromDate)
      AND (:toDate IS NULL OR invoice_date <= :toDate)
      AND (:statusFilter IS NULL OR status = :statusFilter)
      AND (:paymentStatusFilter IS NULL OR payment_status = :paymentStatusFilter)
      AND (:invoiceTypeFilter IS NULL OR invoice_type = :invoiceTypeFilter)
      AND (:customerId IS NULL OR customer_id = :customerId)
    ORDER BY invoice_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchInvoicesFilteredPaged(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    statusFilter: String?,
    paymentStatusFilter: String?,
    invoiceTypeFilter: String?,
    customerId: Long?,
    limit: Int,
    offset: Int,
  ): List<SalesInvoiceEntity>

  @Query(
    """
    SELECT COUNT(*) FROM sales_invoices
    WHERE (:query = '' OR invoice_number LIKE '%' || :query || '%' OR customer_name_snapshot LIKE '%' || :query || '%' OR customer_phone_snapshot LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR invoice_date >= :fromDate)
      AND (:toDate IS NULL OR invoice_date <= :toDate)
      AND (:statusFilter IS NULL OR status = :statusFilter)
      AND (:paymentStatusFilter IS NULL OR payment_status = :paymentStatusFilter)
      AND (:invoiceTypeFilter IS NULL OR invoice_type = :invoiceTypeFilter)
      AND (:customerId IS NULL OR customer_id = :customerId)
    """
  )
  suspend fun countInvoicesFiltered(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    statusFilter: String?,
    paymentStatusFilter: String?,
    invoiceTypeFilter: String?,
    customerId: Long?,
  ): Int

  @Query(
    """
    SELECT * FROM sales_invoices
    WHERE customer_id = :customerId
      AND is_cancelled = 0 AND status = 'FINALIZED' AND due_amount_paise > 0
    ORDER BY COALESCE(due_date, invoice_date) ASC, id ASC
    """
  )
  suspend fun getCustomerOutstandingInvoices(customerId: Long): List<SalesInvoiceEntity>

  @Query(
    """
    SELECT * FROM sales_invoices
    WHERE is_cancelled = 0 AND status = 'FINALIZED' AND due_amount_paise > 0
    ORDER BY COALESCE(due_date, invoice_date) ASC, id ASC
    """
  )
  suspend fun getAllOutstandingInvoices(): List<SalesInvoiceEntity>

  @Query("SELECT * FROM sales_invoices ORDER BY invoice_date DESC, id DESC")
  suspend fun getAllInvoices(): List<SalesInvoiceEntity>

  @Query(
    """
    UPDATE sales_invoices
    SET paid_amount_paise = :paidPaise,
        due_amount_paise = :duePaise,
        payment_status = :paymentStatus,
        updated_at = :updatedAt
    WHERE id = :invoiceId
    """
  )
  suspend fun updateInvoicePaymentTotals(
    invoiceId: Long,
    paidPaise: Long,
    duePaise: Long,
    paymentStatus: String,
    updatedAt: Long,
  )

  @Query(
    """
    UPDATE sales_invoices
    SET status = 'CANCELLED',
        is_cancelled = 1,
        due_amount_paise = 0,
        cancelled_at = :cancelledAt,
        cancellation_reason = :reason,
        updated_at = :cancelledAt
    WHERE id = :invoiceId
    """
  )
  suspend fun markInvoiceCancelled(invoiceId: Long, cancelledAt: Long, reason: String)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSalesReturn(salesReturn: SalesReturnEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSalesReturnItems(items: List<SalesReturnItemEntity>)

  @Query("SELECT * FROM sales_returns WHERE id = :returnId LIMIT 1")
  suspend fun getSalesReturnById(returnId: Long): SalesReturnEntity?

  @Query("SELECT * FROM sales_return_items WHERE sales_return_id = :returnId ORDER BY id ASC")
  suspend fun getSalesReturnItems(returnId: Long): List<SalesReturnItemEntity>

  @Query(
    """
    SELECT COALESCE(SUM(sri.quantity_milli), 0)
    FROM sales_return_items sri
    INNER JOIN sales_returns sr ON sr.id = sri.sales_return_id
    WHERE sri.invoice_item_id = :invoiceItemId AND sr.status != 'CANCELLED'
    """
  )
  suspend fun getAlreadyReturnedQtyForInvoiceItem(invoiceItemId: Long): Long

  @Query(
    """
    SELECT * FROM sales_returns
    WHERE (:query = '' OR return_number LIKE '%' || :query || '%' OR reason LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR return_date >= :fromDate)
      AND (:toDate IS NULL OR return_date <= :toDate)
    ORDER BY return_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchSalesReturnsPaged(
    query: String,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<SalesReturnEntity>

  @Query(
    """
    SELECT COUNT(*) FROM sales_returns
    WHERE (:query = '' OR return_number LIKE '%' || :query || '%' OR reason LIKE '%' || :query || '%')
      AND (:fromDate IS NULL OR return_date >= :fromDate)
      AND (:toDate IS NULL OR return_date <= :toDate)
    """
  )
  suspend fun countSalesReturns(query: String, fromDate: Long?, toDate: Long?): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertQuotation(quotation: QuotationEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertQuotationItems(items: List<QuotationItemEntity>)
}

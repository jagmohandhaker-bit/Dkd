package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.database.entities.CustomerAddressEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.CustomerLedgerEntity
import com.example.data.database.entities.CustomerOpeningBalanceEntity
import com.example.data.database.entities.SupplierAddressEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.SupplierLedgerEntity
import com.example.data.database.entities.SupplierOpeningBalanceEntity

@Dao
interface PartyDao {
  // Customers
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCustomer(customer: CustomerEntity): Long

  @Update suspend fun updateCustomer(customer: CustomerEntity)

  @Query("SELECT * FROM customers WHERE id = :id AND is_deleted = 0 LIMIT 1")
  suspend fun getCustomerById(id: Long): CustomerEntity?

  @Query(
    """
    SELECT * FROM customers
    WHERE is_deleted = 0
      AND (:query = '' OR customer_name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
    ORDER BY customer_name ASC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchCustomersPaged(query: String, limit: Int, offset: Int): List<CustomerEntity>

  @Query(
    """
    SELECT COUNT(*) FROM customers
    WHERE is_deleted = 0
      AND (:query = '' OR customer_name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
    """
  )
  suspend fun countCustomers(query: String): Int

  @Query(
    "UPDATE customers SET current_balance_paise = :newBalancePaise, updated_at = :updatedAt WHERE id = :customerId"
  )
  suspend fun updateCustomerBalance(customerId: Long, newBalancePaise: Long, updatedAt: Long)

  @Query("UPDATE customers SET is_deleted = 1, is_active = 0, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :customerId")
  suspend fun softDeleteCustomer(customerId: Long, deletedAt: Long)

  @Query("UPDATE customers SET is_deleted = 0, is_active = 1, deleted_at = NULL, updated_at = :updatedAt WHERE id = :customerId")
  suspend fun restoreDeletedCustomer(customerId: Long, updatedAt: Long)

  @Query(
    """
    UPDATE customers
    SET reminders_paused = :paused, excluded_from_reminders = :excluded, updated_at = :updatedAt
    WHERE id = :customerId
    """
  )
  suspend fun updateCustomerReminderFlags(
    customerId: Long,
    paused: Boolean,
    excluded: Boolean,
    updatedAt: Long,
  )

  @Query("SELECT * FROM customers WHERE is_deleted = 0 ORDER BY customer_name ASC")
  suspend fun getAllCustomers(): List<CustomerEntity>

  @Query("SELECT COUNT(*) FROM sales_invoices WHERE customer_id = :customerId")
  suspend fun countCustomerInvoiceReferences(customerId: Long): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCustomerAddress(address: CustomerAddressEntity): Long

  @Query("SELECT * FROM customer_addresses WHERE customer_id = :customerId")
  suspend fun getCustomerAddresses(customerId: Long): List<CustomerAddressEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCustomerOpeningBalance(opening: CustomerOpeningBalanceEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCustomerLedger(entry: CustomerLedgerEntity): Long

  @Query("SELECT * FROM customer_ledger WHERE idempotency_key = :key LIMIT 1")
  suspend fun findCustomerLedgerByIdempotencyKey(key: String): CustomerLedgerEntity?

  @Query(
    "SELECT * FROM customer_ledger WHERE customer_id = :customerId ORDER BY entry_date DESC, id DESC LIMIT 1"
  )
  suspend fun getLatestCustomerLedgerEntry(customerId: Long): CustomerLedgerEntity?

  @Query(
    """
    SELECT * FROM customer_ledger
    WHERE customer_id = :customerId
      AND (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
    ORDER BY entry_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun getCustomerLedgerPaged(
    customerId: Long,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<CustomerLedgerEntity>

  @Query(
    """
    SELECT COUNT(*) FROM customer_ledger
    WHERE customer_id = :customerId
      AND (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
    """
  )
  suspend fun countCustomerLedger(customerId: Long, fromDate: Long?, toDate: Long?): Int

  // Suppliers
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSupplier(supplier: SupplierEntity): Long

  @Update suspend fun updateSupplier(supplier: SupplierEntity)

  @Query("SELECT * FROM suppliers WHERE id = :id AND is_deleted = 0 LIMIT 1")
  suspend fun getSupplierById(id: Long): SupplierEntity?

  @Query("SELECT * FROM suppliers WHERE is_deleted = 0 ORDER BY supplier_name ASC")
  suspend fun getAllSuppliers(): List<SupplierEntity>

  @Query(
    """
    SELECT * FROM suppliers
    WHERE is_deleted = 0
      AND (:query = '' OR supplier_name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
    ORDER BY supplier_name ASC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchSuppliersPaged(query: String, limit: Int, offset: Int): List<SupplierEntity>

  @Query(
    """
    SELECT COUNT(*) FROM suppliers
    WHERE is_deleted = 0
      AND (:query = '' OR supplier_name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%')
    """
  )
  suspend fun countSuppliers(query: String): Int

  @Query(
    "UPDATE suppliers SET current_balance_paise = :newBalancePaise, updated_at = :updatedAt WHERE id = :supplierId"
  )
  suspend fun updateSupplierBalance(supplierId: Long, newBalancePaise: Long, updatedAt: Long)

  @Query("UPDATE suppliers SET is_deleted = 1, is_active = 0, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :supplierId")
  suspend fun softDeleteSupplier(supplierId: Long, deletedAt: Long)

  @Query("SELECT COUNT(*) FROM purchase_invoices WHERE supplier_id = :supplierId")
  suspend fun countSupplierPurchaseReferences(supplierId: Long): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSupplierAddress(address: SupplierAddressEntity): Long

  @Query("SELECT * FROM supplier_addresses WHERE supplier_id = :supplierId")
  suspend fun getSupplierAddresses(supplierId: Long): List<SupplierAddressEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSupplierOpeningBalance(opening: SupplierOpeningBalanceEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSupplierLedger(entry: SupplierLedgerEntity): Long

  @Query("SELECT * FROM supplier_ledger WHERE idempotency_key = :key LIMIT 1")
  suspend fun findSupplierLedgerByIdempotencyKey(key: String): SupplierLedgerEntity?

  @Query(
    "SELECT * FROM supplier_ledger WHERE supplier_id = :supplierId ORDER BY entry_date DESC, id DESC LIMIT 1"
  )
  suspend fun getLatestSupplierLedgerEntry(supplierId: Long): SupplierLedgerEntity?

  @Query(
    """
    SELECT * FROM supplier_ledger
    WHERE supplier_id = :supplierId
      AND (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
    ORDER BY entry_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun getSupplierLedgerPaged(
    supplierId: Long,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<SupplierLedgerEntity>

  @Query(
    """
    SELECT COUNT(*) FROM supplier_ledger
    WHERE supplier_id = :supplierId
      AND (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
    """
  )
  suspend fun countSupplierLedger(supplierId: Long, fromDate: Long?, toDate: Long?): Int
}

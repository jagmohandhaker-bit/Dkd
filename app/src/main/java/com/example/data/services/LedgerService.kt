package com.example.data.services

import com.example.data.database.DkdDatabase
import com.example.data.database.entities.CustomerLedgerEntity
import com.example.data.database.entities.SupplierLedgerEntity
import com.example.domain.models.CustomerLedgerEntry
import com.example.domain.models.LedgerDirection
import com.example.domain.models.LedgerEntryType
import com.example.domain.models.SupplierLedgerEntry

data class CustomerLedgerRequest(
  val customerId: Long,
  val entryType: LedgerEntryType,
  val direction: LedgerDirection,
  val amountPaise: Long,
  val referenceType: String? = null,
  val referenceId: Long? = null,
  val referenceNumber: String? = null,
  val idempotencyKey: String? = null,
  val entryDateMillis: Long = System.currentTimeMillis(),
  val notes: String? = null,
)

data class SupplierLedgerRequest(
  val supplierId: Long,
  val entryType: LedgerEntryType,
  val direction: LedgerDirection,
  val amountPaise: Long,
  val referenceType: String? = null,
  val referenceId: Long? = null,
  val referenceNumber: String? = null,
  val idempotencyKey: String? = null,
  val entryDateMillis: Long = System.currentTimeMillis(),
  val notes: String? = null,
)

/**
 * Atomic double-entry-style customer & supplier ledger posting service.
 *
 * Sign conventions:
 * - Customer balance (Receivable): DEBIT increases (+), CREDIT decreases (-).
 * - Supplier balance (Payable): CREDIT increases (+), DEBIT decreases (-).
 */
class LedgerService(
  private val database: DkdDatabase,
) {

  suspend fun postCustomerEntryInTransaction(request: CustomerLedgerRequest): CustomerLedgerEntry {
    require(request.amountPaise > 0L) { "Ledger entry amount must be greater than zero" }
    val partyDao = database.partyDao()

    if (!request.idempotencyKey.isNullOrBlank()) {
      val existing = partyDao.findCustomerLedgerByIdempotencyKey(request.idempotencyKey)
      if (existing != null) {
        return existing.toDomain()
      }
    }

    val customer =
      partyDao.getCustomerById(request.customerId)
        ?: throw IllegalArgumentException("Customer not found (id=${request.customerId})")

    val delta =
      when (request.direction) {
        LedgerDirection.DEBIT -> request.amountPaise
        LedgerDirection.CREDIT -> -request.amountPaise
      }

    val newBalance = customer.currentBalancePaise + delta
    val now = System.currentTimeMillis()

    val entity =
      CustomerLedgerEntity(
        customerId = customer.id,
        entryType = request.entryType.name,
        direction = request.direction.name,
        amountPaise = request.amountPaise,
        runningBalancePaise = newBalance,
        referenceType = request.referenceType,
        referenceId = request.referenceId,
        referenceNumber = request.referenceNumber,
        idempotencyKey = request.idempotencyKey?.takeIf { it.isNotBlank() },
        entryDate = request.entryDateMillis,
        notes = request.notes,
        createdAt = now,
      )

    val id = partyDao.insertCustomerLedger(entity)
    partyDao.updateCustomerBalance(customer.id, newBalance, now)
    return entity.copy(id = id).toDomain()
  }

  suspend fun postSupplierEntryInTransaction(request: SupplierLedgerRequest): SupplierLedgerEntry {
    require(request.amountPaise > 0L) { "Ledger entry amount must be greater than zero" }
    val partyDao = database.partyDao()

    if (!request.idempotencyKey.isNullOrBlank()) {
      val existing = partyDao.findSupplierLedgerByIdempotencyKey(request.idempotencyKey)
      if (existing != null) {
        return existing.toDomain()
      }
    }

    val supplier =
      partyDao.getSupplierById(request.supplierId)
        ?: throw IllegalArgumentException("Supplier not found (id=${request.supplierId})")

    val delta =
      when (request.direction) {
        LedgerDirection.CREDIT -> request.amountPaise
        LedgerDirection.DEBIT -> -request.amountPaise
      }

    val newBalance = supplier.currentBalancePaise + delta
    val now = System.currentTimeMillis()

    val entity =
      SupplierLedgerEntity(
        supplierId = supplier.id,
        entryType = request.entryType.name,
        direction = request.direction.name,
        amountPaise = request.amountPaise,
        runningBalancePaise = newBalance,
        referenceType = request.referenceType,
        referenceId = request.referenceId,
        referenceNumber = request.referenceNumber,
        idempotencyKey = request.idempotencyKey?.takeIf { it.isNotBlank() },
        entryDate = request.entryDateMillis,
        notes = request.notes,
        createdAt = now,
      )

    val id = partyDao.insertSupplierLedger(entity)
    partyDao.updateSupplierBalance(supplier.id, newBalance, now)
    return entity.copy(id = id).toDomain()
  }

  private fun CustomerLedgerEntity.toDomain(): CustomerLedgerEntry {
    return CustomerLedgerEntry(
      id = id,
      customerId = customerId,
      entryType = LedgerEntryType.valueOf(entryType),
      direction = LedgerDirection.valueOf(direction),
      amountPaise = amountPaise,
      runningBalancePaise = runningBalancePaise,
      referenceType = referenceType,
      referenceId = referenceId,
      referenceNumber = referenceNumber,
      idempotencyKey = idempotencyKey,
      entryDateMillis = entryDate,
      notes = notes,
      createdAtMillis = createdAt,
    )
  }

  private fun SupplierLedgerEntity.toDomain(): SupplierLedgerEntry {
    return SupplierLedgerEntry(
      id = id,
      supplierId = supplierId,
      entryType = LedgerEntryType.valueOf(entryType),
      direction = LedgerDirection.valueOf(direction),
      amountPaise = amountPaise,
      runningBalancePaise = runningBalancePaise,
      referenceType = requestSafeRefType(referenceType),
      referenceId = referenceId,
      referenceNumber = referenceNumber,
      idempotencyKey = idempotencyKey,
      entryDateMillis = entryDate,
      notes = notes,
      createdAtMillis = createdAt,
    )
  }

  private fun requestSafeRefType(ref: String?): String? = ref
}

package com.example.data.repositories

import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.DaybookEntryEntity
import com.example.data.services.AuditService
import com.example.data.services.CustomerLedgerRequest
import com.example.data.services.DatabaseService
import com.example.data.services.LedgerService
import com.example.data.services.SupplierLedgerRequest
import com.example.domain.models.CashbookEntry
import com.example.domain.models.CustomerLedgerEntry
import com.example.domain.models.DaybookEntry
import com.example.domain.models.LedgerDirection
import com.example.domain.models.LedgerEntryType
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.SupplierLedgerEntry
import com.example.domain.repositories.CashbookSummary
import com.example.domain.repositories.LedgerRepository
import java.util.UUID

class LedgerRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val ledgerService: LedgerService,
  private val auditService: AuditService,
) : LedgerRepository {

  private val partyDao = database.partyDao()
  private val inventoryDao = database.inventoryAndSystemDao()
  private val reminderDao = database.reminderDao()

  override suspend fun getCustomerLedger(
    customerId: Long,
    request: PageRequest,
  ): AppResult<PagedResult<CustomerLedgerEntry>> {
    return runDatabaseSafely {
      val rows =
        partyDao.getCustomerLedgerPaged(
          customerId = customerId,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        partyDao.countCustomerLedger(
          customerId = customerId,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
        )
      PagedResult(
        items =
          rows.map {
            CustomerLedgerEntry(
              id = it.id,
              customerId = it.customerId,
              entryType = LedgerEntryType.valueOf(it.entryType),
              direction = LedgerDirection.valueOf(it.direction),
              amountPaise = it.amountPaise,
              runningBalancePaise = it.runningBalancePaise,
              referenceType = it.referenceType,
              referenceId = it.referenceId,
              referenceNumber = it.referenceNumber,
              idempotencyKey = it.idempotencyKey,
              entryDateMillis = it.entryDate,
              notes = it.notes,
              createdAtMillis = it.createdAt,
            )
          },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getCustomerBalancePaise(customerId: Long): AppResult<Long> {
    val customer = partyDao.getCustomerById(customerId)
      ?: return AppResult.Failure(AppError.ValidationError("Customer not found"))
    return AppResult.Success(customer.currentBalancePaise)
  }

  override suspend fun getSupplierLedger(
    supplierId: Long,
    request: PageRequest,
  ): AppResult<PagedResult<SupplierLedgerEntry>> {
    return runDatabaseSafely {
      val rows =
        partyDao.getSupplierLedgerPaged(
          supplierId = supplierId,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        partyDao.countSupplierLedger(
          supplierId = supplierId,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
        )
      PagedResult(
        items =
          rows.map {
            SupplierLedgerEntry(
              id = it.id,
              supplierId = it.supplierId,
              entryType = LedgerEntryType.valueOf(it.entryType),
              direction = LedgerDirection.valueOf(it.direction),
              amountPaise = it.amountPaise,
              runningBalancePaise = it.runningBalancePaise,
              referenceType = it.referenceType,
              referenceId = it.referenceId,
              referenceNumber = it.referenceNumber,
              idempotencyKey = it.idempotencyKey,
              entryDateMillis = it.entryDate,
              notes = it.notes,
              createdAtMillis = it.createdAt,
            )
          },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getSupplierBalancePaise(supplierId: Long): AppResult<Long> {
    val supplier = partyDao.getSupplierById(supplierId)
      ?: return AppResult.Failure(AppError.ValidationError("Supplier not found"))
    return AppResult.Success(supplier.currentBalancePaise)
  }

  override suspend fun recordManualCustomerAdjustment(
    customerId: Long,
    direction: LedgerDirection,
    amountPaise: Long,
    notes: String,
    entryDateMillis: Long,
  ): AppResult<CustomerLedgerEntry> {
    if (amountPaise <= 0L) {
      return AppResult.Failure(AppError.ValidationError("Adjustment amount must be positive"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val voucher = "CADJ-${now}-${UUID.randomUUID().toString().take(4).uppercase()}"
      val customer =
        partyDao.getCustomerById(customerId)
          ?: throw IllegalArgumentException("Customer not found (id=$customerId)")
      val entry =
        ledgerService.postCustomerEntryInTransaction(
          CustomerLedgerRequest(
            customerId = customerId,
            entryType = LedgerEntryType.ADJUSTMENT,
            direction = direction,
            amountPaise = amountPaise,
            referenceType = "MANUAL_ADJUSTMENT",
            referenceId = customerId,
            referenceNumber = voucher,
            idempotencyKey = "cust_adj_${customerId}_$voucher",
            entryDateMillis = entryDateMillis,
            notes = notes.trim().ifEmpty { "Manual adjustment" },
          )
        )
      if (entry.runningBalancePaise <= 0L) {
        reminderDao.cancelPendingRemindersForCustomer(customerId, now)
      }
      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = entryDateMillis,
          voucherType = "CUSTOMER_ADJUSTMENT",
          voucherNumber = voucher,
          partyName = customer.customerName,
          debitPaise = if (direction == LedgerDirection.DEBIT) amountPaise else 0L,
          creditPaise = if (direction == LedgerDirection.CREDIT) amountPaise else 0L,
          referenceType = "CUSTOMER",
          referenceId = customerId,
          createdAt = now,
        )
      )
      auditService.log(
        entityType = "customer_ledger",
        entityId = entry.id,
        operationType = "MANUAL_CUSTOMER_ADJUSTMENT",
        newValue = "${direction.name}:$amountPaise",
        summary = "Manual adjustment (${direction.name}) for ${customer.customerName}",
        timestampMillis = now,
      )
      entry
    }
  }

  override suspend fun recordManualSupplierAdjustment(
    supplierId: Long,
    direction: LedgerDirection,
    amountPaise: Long,
    notes: String,
    entryDateMillis: Long,
  ): AppResult<SupplierLedgerEntry> {
    if (amountPaise <= 0L) {
      return AppResult.Failure(AppError.ValidationError("Adjustment amount must be positive"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val voucher = "SADJ-${now}-${UUID.randomUUID().toString().take(4).uppercase()}"
      val supplier =
        partyDao.getSupplierById(supplierId)
          ?: throw IllegalArgumentException("Supplier not found (id=$supplierId)")
      val entry =
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = supplierId,
            entryType = LedgerEntryType.ADJUSTMENT,
            direction = direction,
            amountPaise = amountPaise,
            referenceType = "MANUAL_ADJUSTMENT",
            referenceId = supplierId,
            referenceNumber = voucher,
            idempotencyKey = "sup_adj_${supplierId}_$voucher",
            entryDateMillis = entryDateMillis,
            notes = notes.trim().ifEmpty { "Manual adjustment" },
          )
        )
      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = entryDateMillis,
          voucherType = "SUPPLIER_ADJUSTMENT",
          voucherNumber = voucher,
          partyName = supplier.supplierName,
          debitPaise = if (direction == LedgerDirection.DEBIT) amountPaise else 0L,
          creditPaise = if (direction == LedgerDirection.CREDIT) amountPaise else 0L,
          referenceType = "SUPPLIER",
          referenceId = supplierId,
          createdAt = now,
        )
      )
      auditService.log(
        entityType = "supplier_ledger",
        entityId = entry.id,
        operationType = "MANUAL_SUPPLIER_ADJUSTMENT",
        newValue = "${direction.name}:$amountPaise",
        summary = "Manual adjustment (${direction.name}) for ${supplier.supplierName}",
        timestampMillis = now,
      )
      entry
    }
  }

  override suspend fun getCashbookEntries(
    request: PageRequest,
    paymentMethod: PaymentMethodType?,
  ): AppResult<PagedResult<CashbookEntry>> {
    return runDatabaseSafely {
      val rows =
        inventoryDao.getCashbookEntriesFilteredPaged(
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          paymentMethod = paymentMethod?.code,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        inventoryDao.countCashbookEntriesFiltered(
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          paymentMethod = paymentMethod?.code,
        )
      PagedResult(
        items =
          rows.map {
            CashbookEntry(
              id = it.id,
              entryDateMillis = it.entryDate,
              entryType = it.entryType,
              direction = it.direction,
              amountPaise = it.amountPaise,
              paymentMethod = PaymentMethodType.fromCode(it.paymentMethod),
              referenceType = it.referenceType,
              referenceId = it.referenceId,
              referenceNumber = it.referenceNumber,
              notes = it.notes,
              createdAtMillis = it.createdAt,
            )
          },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getCashbookSummary(
    fromDateMillis: Long?,
    toDateMillis: Long?,
    paymentMethod: PaymentMethodType?,
  ): AppResult<CashbookSummary> {
    return runDatabaseSafely {
      val methodCode = paymentMethod?.code
      val opening =
        if (fromDateMillis != null) {
          inventoryDao.sumNetCashbookBefore(fromDateMillis, methodCode)
        } else {
          0L
        }
      val inflow = inventoryDao.sumCashbookInflow(fromDateMillis, toDateMillis, methodCode)
      val outflow = inventoryDao.sumCashbookOutflow(fromDateMillis, toDateMillis, methodCode)
      CashbookSummary(
        openingBalancePaise = opening,
        totalInflowPaise = inflow,
        totalOutflowPaise = outflow,
        closingBalancePaise = opening + inflow - outflow,
      )
    }
  }

  override suspend fun getDaybookEntries(request: PageRequest): AppResult<PagedResult<DaybookEntry>> {
    return runDatabaseSafely {
      val rows =
        inventoryDao.getDaybookEntriesPaged(
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total = inventoryDao.countDaybookEntries(request.fromDateMillis, request.toDateMillis)
      PagedResult(
        items =
          rows.map {
            DaybookEntry(
              id = it.id,
              entryDateMillis = it.entryDate,
              voucherType = it.voucherType,
              voucherNumber = it.voucherNumber,
              partyName = it.partyName,
              debitPaise = it.debitPaise,
              creditPaise = it.creditPaise,
              referenceType = it.referenceType,
              referenceId = it.referenceId,
              createdAtMillis = it.createdAt,
            )
          },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }
}

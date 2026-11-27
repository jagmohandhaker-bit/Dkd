package com.example.data.repositories

import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.CashbookEntryEntity
import com.example.data.database.entities.DaybookEntryEntity
import com.example.data.database.entities.PaymentAllocationEntity
import com.example.data.database.entities.PaymentEntity
import com.example.data.database.entities.PaymentTransactionEntity
import com.example.data.services.AuditService
import com.example.data.services.CustomerLedgerRequest
import com.example.data.services.DatabaseService
import com.example.data.services.LedgerService
import com.example.data.services.SupplierLedgerRequest
import com.example.domain.models.LedgerDirection
import com.example.domain.models.LedgerEntryType
import com.example.domain.models.Payment
import com.example.domain.models.PaymentAllocation
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PaymentStatus
import com.example.domain.repositories.PaymentRepository
import com.example.domain.repositories.RecordPaymentRequest
import com.example.domain.repositories.RecordRefundRequest
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PaymentRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val ledgerService: LedgerService,
  private val auditService: AuditService,
) : PaymentRepository {

  private val paymentDao = database.purchaseAndPaymentDao()
  private val salesDao = database.salesDao()
  private val partyDao = database.partyDao()
  private val inventoryDao = database.inventoryAndSystemDao()
  private val reminderDao = database.reminderDao()

  override suspend fun recordPayment(request: RecordPaymentRequest): AppResult<Payment> {
    if (request.amountPaise <= 0L) {
      return AppResult.Failure(AppError.ValidationError("Payment amount must be greater than zero"))
    }
    val totalAllocated = request.allocations.sumOf { it.allocatedAmountPaise }
    if (request.allocations.any { it.allocatedAmountPaise <= 0L }) {
      return AppResult.Failure(
        AppError.ValidationError("Every payment allocation must be greater than zero")
      )
    }
    if (totalAllocated > request.amountPaise) {
      return AppResult.Failure(
        AppError.ValidationError("Total allocated amount cannot exceed payment amount")
      )
    }

    return databaseService.runInTransaction {
      val cleanKey = request.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
      if (cleanKey != null) {
        val existing = paymentDao.getPaymentByIdempotencyKey(cleanKey)
        if (existing != null) {
          return@runInTransaction loadCompletePayment(existing)
        }
      }

      val now = System.currentTimeMillis()
      val paymentNumber =
        request.paymentNumber?.trim()?.takeIf { it.isNotEmpty() }
          ?: "PAY-$now-${UUID.randomUUID().toString().take(4).uppercase()}"

      val firstInvoiceId =
        request.allocations.firstOrNull { it.targetType == "SALES_INVOICE" }?.targetId
      val firstPurchaseId =
        request.allocations.firstOrNull { it.targetType == "PURCHASE_INVOICE" }?.targetId

      var resolvedCustomerId = request.customerId
      if (resolvedCustomerId == null && firstInvoiceId != null) {
        resolvedCustomerId = salesDao.getInvoiceById(firstInvoiceId)?.customerId
      }

      var resolvedSupplierId = request.supplierId
      if (resolvedSupplierId == null && firstPurchaseId != null) {
        resolvedSupplierId = paymentDao.getPurchaseById(firstPurchaseId)?.supplierId
      }

      val paymentEntity =
        PaymentEntity(
          paymentNumber = paymentNumber,
          transactionReference = request.transactionReference?.trim()?.takeIf { it.isNotEmpty() },
          paymentDate = request.paymentDateMillis,
          amountPaise = request.amountPaise,
          paymentDirection = request.paymentDirection.name,
          paymentMethod = request.paymentMethod.code,
          customerId = resolvedCustomerId,
          supplierId = resolvedSupplierId,
          invoiceId = firstInvoiceId,
          purchaseId = firstPurchaseId,
          idempotencyKey = cleanKey,
          notes = request.notes,
          isReversed = false,
          createdAt = now,
        )

      val paymentId = paymentDao.insertPayment(paymentEntity)

      val allocationEntities = mutableListOf<PaymentAllocationEntity>()
      for (alloc in request.allocations) {
        when (alloc.targetType) {
          "SALES_INVOICE" -> {
            val invoice =
              salesDao.getInvoiceById(alloc.targetId)
                ?: throw IllegalArgumentException("Sales invoice not found (id=${alloc.targetId})")
            check(!invoice.isCancelled) {
              "Cannot allocate payment to cancelled invoice ${invoice.invoiceNumber}"
            }
            require(alloc.allocatedAmountPaise <= invoice.dueAmountPaise) {
              "Allocated amount exceeds due balance for invoice ${invoice.invoiceNumber}"
            }
            val newPaid = invoice.paidAmountPaise + alloc.allocatedAmountPaise
            val newDue = invoice.dueAmountPaise - alloc.allocatedAmountPaise
            val newStatus =
              when {
                newDue == 0L -> PaymentStatus.PAID
                newPaid > 0L -> PaymentStatus.PARTIAL
                else -> PaymentStatus.UNPAID
              }
            salesDao.updateInvoicePaymentTotals(
              invoiceId = invoice.id,
              paidPaise = newPaid,
              duePaise = newDue,
              paymentStatus = newStatus.name,
              updatedAt = now,
            )
            if (newDue == 0L) {
              reminderDao.cancelPendingRemindersForInvoice(invoice.id, now)
            }
            allocationEntities.add(
              PaymentAllocationEntity(
                paymentId = paymentId,
                targetType = "SALES_INVOICE",
                targetId = invoice.id,
                allocatedAmountPaise = alloc.allocatedAmountPaise,
                createdAt = now,
              )
            )
          }
          "PURCHASE_INVOICE" -> {
            val purchase =
              paymentDao.getPurchaseById(alloc.targetId)
                ?: throw IllegalArgumentException("Purchase invoice not found (id=${alloc.targetId})")
            require(alloc.allocatedAmountPaise <= purchase.outstandingAmountPaise) {
              "Allocated amount exceeds outstanding balance for purchase ${purchase.purchaseNumber}"
            }
            val newPaid = purchase.paidAmountPaise + alloc.allocatedAmountPaise
            val newOutstanding = purchase.outstandingAmountPaise - alloc.allocatedAmountPaise
            paymentDao.updatePurchasePaymentTotals(
              purchaseId = purchase.id,
              paidPaise = newPaid,
              outstandingPaise = newOutstanding,
              updatedAt = now,
            )
            allocationEntities.add(
              PaymentAllocationEntity(
                paymentId = paymentId,
                targetType = "PURCHASE_INVOICE",
                targetId = purchase.id,
                allocatedAmountPaise = alloc.allocatedAmountPaise,
                createdAt = now,
              )
            )
          }
          else -> throw IllegalArgumentException("Unsupported allocation target: ${alloc.targetType}")
        }
      }

      // Auto-allocate FIFO across open customer invoices if caller supplied customerId without explicit allocations
      if (
        request.paymentDirection == PaymentDirection.INBOUND &&
        resolvedCustomerId != null &&
        request.allocations.isEmpty()
      ) {
        var remaining = request.amountPaise
        val openInvoices = salesDao.getCustomerOutstandingInvoices(resolvedCustomerId)
        for (inv in openInvoices) {
          if (remaining <= 0L) break
          val apply = minOf(remaining, inv.dueAmountPaise)
          val newPaid = inv.paidAmountPaise + apply
          val newDue = inv.dueAmountPaise - apply
          val newStatus =
            when {
              newDue == 0L -> PaymentStatus.PAID
              newPaid > 0L -> PaymentStatus.PARTIAL
              else -> PaymentStatus.UNPAID
            }
          salesDao.updateInvoicePaymentTotals(inv.id, newPaid, newDue, newStatus.name, now)
          if (newDue == 0L) {
            reminderDao.cancelPendingRemindersForInvoice(inv.id, now)
          }
          allocationEntities.add(
            PaymentAllocationEntity(
              paymentId = paymentId,
              targetType = "SALES_INVOICE",
              targetId = inv.id,
              allocatedAmountPaise = apply,
              createdAt = now,
            )
          )
          remaining -= apply
        }
      }

      if (allocationEntities.isNotEmpty()) {
        paymentDao.insertPaymentAllocations(allocationEntities)
      }

      paymentDao.insertPaymentTransaction(
        PaymentTransactionEntity(
          paymentId = paymentId,
          methodCode = request.paymentMethod.code,
          amountPaise = request.amountPaise,
          referenceNumber = request.transactionReference,
          recordedAt = now,
        )
      )

      if (request.paymentDirection == PaymentDirection.INBOUND && resolvedCustomerId != null) {
        val entry =
          ledgerService.postCustomerEntryInTransaction(
            CustomerLedgerRequest(
              customerId = resolvedCustomerId,
              entryType = LedgerEntryType.RECEIPT,
              direction = LedgerDirection.CREDIT,
              amountPaise = request.amountPaise,
              referenceType = "PAYMENT",
              referenceId = paymentId,
              referenceNumber = paymentNumber,
              idempotencyKey = cleanKey?.let { "$it:ledger_customer" },
              entryDateMillis = request.paymentDateMillis,
              notes = request.notes ?: "Receipt $paymentNumber",
            )
          )
        // Automatically stop scheduled Udhaar reminders once full payment settles balance
        if (entry.runningBalancePaise <= 0L) {
          reminderDao.cancelPendingRemindersForCustomer(resolvedCustomerId, now)
        }
      } else if (request.paymentDirection == PaymentDirection.OUTBOUND && resolvedSupplierId != null) {
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = resolvedSupplierId,
            entryType = LedgerEntryType.PAYMENT,
            direction = LedgerDirection.DEBIT,
            amountPaise = request.amountPaise,
            referenceType = "PAYMENT",
            referenceId = paymentId,
            referenceNumber = paymentNumber,
            idempotencyKey = cleanKey?.let { "$it:ledger_supplier" },
            entryDateMillis = request.paymentDateMillis,
            notes = request.notes ?: "Payment $paymentNumber",
          )
        )
      }

      inventoryDao.insertCashbookEntry(
        CashbookEntryEntity(
          entryDate = request.paymentDateMillis,
          entryType = if (request.paymentDirection == PaymentDirection.INBOUND) "RECEIPT" else "PAYMENT",
          direction = if (request.paymentDirection == PaymentDirection.INBOUND) "IN" else "OUT",
          amountPaise = request.amountPaise,
          paymentMethod = request.paymentMethod.code,
          referenceType = "PAYMENT",
          referenceId = paymentId,
          referenceNumber = paymentNumber,
          notes = request.notes,
          createdAt = now,
        )
      )

      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = request.paymentDateMillis,
          voucherType = if (request.paymentDirection == PaymentDirection.INBOUND) "RECEIPT" else "PAYMENT",
          voucherNumber = paymentNumber,
          debitPaise = if (request.paymentDirection == PaymentDirection.OUTBOUND) request.amountPaise else 0L,
          creditPaise = if (request.paymentDirection == PaymentDirection.INBOUND) request.amountPaise else 0L,
          referenceType = "PAYMENT",
          referenceId = paymentId,
          createdAt = now,
        )
      )

      auditService.log(
        entityType = "payments",
        entityId = paymentId,
        operationType = "RECORD_PAYMENT",
        newValue = "$paymentNumber:${request.amountPaise}",
        summary = "Recorded ${request.paymentDirection.name.lowercase()} payment $paymentNumber",
        timestampMillis = now,
      )

      loadCompletePayment(paymentEntity.copy(id = paymentId))
    }
  }

  override suspend fun recordRefund(request: RecordRefundRequest): AppResult<Payment> {
    if (request.amountPaise <= 0L) {
      return AppResult.Failure(AppError.ValidationError("Refund amount must be positive"))
    }
    if (request.customerId == null && request.supplierId == null) {
      return AppResult.Failure(AppError.ValidationError("Select a customer or supplier for refund"))
    }
    return databaseService.runInTransaction {
      val cleanKey = request.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
      if (cleanKey != null) {
        val existing = paymentDao.getPaymentByIdempotencyKey(cleanKey)
        if (existing != null) return@runInTransaction loadCompletePayment(existing)
      }

      val now = System.currentTimeMillis()
      val isCustomerRefund = request.customerId != null
      val direction = if (isCustomerRefund) PaymentDirection.OUTBOUND else PaymentDirection.INBOUND
      val refundNumber = "REF-$now-${UUID.randomUUID().toString().take(4).uppercase()}"

      val paymentEntity =
        PaymentEntity(
          paymentNumber = refundNumber,
          transactionReference = request.reference?.trim()?.takeIf { it.isNotEmpty() },
          paymentDate = request.refundDateMillis,
          amountPaise = request.amountPaise,
          paymentDirection = direction.name,
          paymentMethod = request.paymentMethod.code,
          customerId = request.customerId,
          supplierId = request.supplierId,
          invoiceId = request.invoiceId,
          purchaseId = request.purchaseId,
          idempotencyKey = cleanKey,
          notes = request.notes?.trim()?.takeIf { it.isNotEmpty() } ?: "Refund $refundNumber",
          isReversed = false,
          createdAt = now,
        )
      val paymentId = paymentDao.insertPayment(paymentEntity)
      paymentDao.insertPaymentTransaction(
        PaymentTransactionEntity(
          paymentId = paymentId,
          methodCode = request.paymentMethod.code,
          amountPaise = request.amountPaise,
          referenceNumber = request.reference,
          recordedAt = now,
        )
      )

      if (request.customerId != null) {
        ledgerService.postCustomerEntryInTransaction(
          CustomerLedgerRequest(
            customerId = request.customerId,
            entryType = LedgerEntryType.ADJUSTMENT,
            direction = LedgerDirection.DEBIT,
            amountPaise = request.amountPaise,
            referenceType = "REFUND",
            referenceId = paymentId,
            referenceNumber = refundNumber,
            idempotencyKey = cleanKey?.let { "$it:ledger_customer" },
            entryDateMillis = request.refundDateMillis,
            notes = request.notes ?: "Customer refund $refundNumber",
          )
        )
      } else if (request.supplierId != null) {
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = request.supplierId,
            entryType = LedgerEntryType.ADJUSTMENT,
            direction = LedgerDirection.CREDIT,
            amountPaise = request.amountPaise,
            referenceType = "REFUND",
            referenceId = paymentId,
            referenceNumber = refundNumber,
            idempotencyKey = cleanKey?.let { "$it:ledger_supplier" },
            entryDateMillis = request.refundDateMillis,
            notes = request.notes ?: "Supplier refund $refundNumber",
          )
        )
      }

      inventoryDao.insertCashbookEntry(
        CashbookEntryEntity(
          entryDate = request.refundDateMillis,
          entryType = "REFUND",
          direction = if (isCustomerRefund) "OUT" else "IN",
          amountPaise = request.amountPaise,
          paymentMethod = request.paymentMethod.code,
          referenceType = "PAYMENT",
          referenceId = paymentId,
          referenceNumber = refundNumber,
          notes = request.notes ?: "Refund $refundNumber",
          createdAt = now,
        )
      )
      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = request.refundDateMillis,
          voucherType = "REFUND",
          voucherNumber = refundNumber,
          debitPaise = if (isCustomerRefund) request.amountPaise else 0L,
          creditPaise = if (!isCustomerRefund) request.amountPaise else 0L,
          referenceType = "PAYMENT",
          referenceId = paymentId,
          createdAt = now,
        )
      )

      auditService.log(
        entityType = "payments",
        entityId = paymentId,
        operationType = "RECORD_REFUND",
        newValue = "$refundNumber:${request.amountPaise}",
        summary = "Recorded refund $refundNumber",
        timestampMillis = now,
      )
      loadCompletePayment(paymentEntity.copy(id = paymentId))
    }
  }

  override suspend fun reversePayment(paymentId: Long, reason: String?): AppResult<Unit> {
    return databaseService.runInTransaction {
      val existing =
        paymentDao.getPaymentById(paymentId)
          ?: throw IllegalArgumentException("Payment not found (id=$paymentId)")
      check(!existing.isReversed) { "Payment ${existing.paymentNumber} is already reversed" }
      val now = System.currentTimeMillis()
      val allocations = paymentDao.getAllocationsForPayment(paymentId)

      allocations.forEach { alloc ->
        when (alloc.targetType) {
          "SALES_INVOICE" -> {
            val inv = salesDao.getInvoiceById(alloc.targetId)
            if (inv != null && !inv.isCancelled) {
              val newPaid = (inv.paidAmountPaise - alloc.allocatedAmountPaise).coerceAtLeast(0L)
              val newDue = (inv.grandTotalPaise - newPaid).coerceAtLeast(0L)
              val status =
                when {
                  newDue == 0L -> PaymentStatus.PAID
                  newPaid > 0L -> PaymentStatus.PARTIAL
                  else -> PaymentStatus.UNPAID
                }
              salesDao.updateInvoicePaymentTotals(inv.id, newPaid, newDue, status.name, now)
            }
          }
          "PURCHASE_INVOICE" -> {
            val pur = paymentDao.getPurchaseById(alloc.targetId)
            if (pur != null) {
              val newPaid = (pur.paidAmountPaise - alloc.allocatedAmountPaise).coerceAtLeast(0L)
              val newOutstanding = (pur.totalAmountPaise - newPaid).coerceAtLeast(0L)
              paymentDao.updatePurchasePaymentTotals(pur.id, newPaid, newOutstanding, now)
            }
          }
        }
      }

      if (existing.paymentDirection == PaymentDirection.INBOUND.name && existing.customerId != null) {
        ledgerService.postCustomerEntryInTransaction(
          CustomerLedgerRequest(
            customerId = existing.customerId,
            entryType = LedgerEntryType.ADJUSTMENT,
            direction = LedgerDirection.DEBIT,
            amountPaise = existing.amountPaise,
            referenceType = "PAYMENT_REVERSAL",
            referenceId = paymentId,
            referenceNumber = existing.paymentNumber,
            idempotencyKey = "rev_pay_cust_$paymentId",
            entryDateMillis = now,
            notes = reason ?: "Reversed payment ${existing.paymentNumber}",
          )
        )
      } else if (existing.paymentDirection == PaymentDirection.OUTBOUND.name && existing.supplierId != null) {
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = existing.supplierId,
            entryType = LedgerEntryType.ADJUSTMENT,
            direction = LedgerDirection.CREDIT,
            amountPaise = existing.amountPaise,
            referenceType = "PAYMENT_REVERSAL",
            referenceId = paymentId,
            referenceNumber = existing.paymentNumber,
            idempotencyKey = "rev_pay_sup_$paymentId",
            entryDateMillis = now,
            notes = reason ?: "Reversed payment ${existing.paymentNumber}",
          )
        )
      }

      inventoryDao.insertCashbookEntry(
        CashbookEntryEntity(
          entryDate = now,
          entryType = "PAYMENT_REVERSAL",
          direction = if (existing.paymentDirection == PaymentDirection.INBOUND.name) "OUT" else "IN",
          amountPaise = existing.amountPaise,
          paymentMethod = existing.paymentMethod,
          referenceType = "PAYMENT",
          referenceId = paymentId,
          referenceNumber = existing.paymentNumber,
          notes = reason ?: "Reversed ${existing.paymentNumber}",
          createdAt = now,
        )
      )

      paymentDao.markPaymentReversed(paymentId)
      auditService.log(
        entityType = "payments",
        entityId = paymentId,
        operationType = "REVERSE_PAYMENT",
        previousValue = existing.paymentNumber,
        summary = "Reversed payment ${existing.paymentNumber}",
        timestampMillis = now,
      )
    }
  }

  override suspend fun getPaymentById(paymentId: Long): AppResult<Payment?> {
    return runDatabaseSafely {
      val entity = paymentDao.getPaymentById(paymentId) ?: return@runDatabaseSafely null
      loadCompletePayment(entity)
    }
  }

  override suspend fun searchPayments(request: PageRequest): AppResult<PagedResult<Payment>> {
    return searchPaymentsFiltered(request, null)
  }

  override suspend fun searchPaymentsFiltered(
    request: PageRequest,
    direction: PaymentDirection?,
  ): AppResult<PagedResult<Payment>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val dirStr = direction?.name
      val rows =
        paymentDao.searchPaymentsFilteredPaged(
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          direction = dirStr,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        paymentDao.countPaymentsFiltered(
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          direction = dirStr,
        )
      PagedResult(
        items = rows.map { it.toDomain(emptyList()) },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getPaymentsForCustomer(customerId: Long): AppResult<List<Payment>> {
    return runDatabaseSafely {
      paymentDao.getPaymentsForCustomer(customerId).map { loadCompletePayment(it) }
    }
  }

  override suspend fun getPaymentsForSupplier(supplierId: Long): AppResult<List<Payment>> {
    return runDatabaseSafely {
      paymentDao.getPaymentsForSupplier(supplierId).map { loadCompletePayment(it) }
    }
  }

  override suspend fun getPaymentsForInvoice(invoiceId: Long): AppResult<List<Payment>> {
    return runDatabaseSafely {
      paymentDao.getPaymentsForInvoice(invoiceId).map { loadCompletePayment(it) }
    }
  }

  override fun observePaymentMethods(): Flow<List<PaymentMethodType>> {
    return paymentDao.observePaymentMethods().map { list ->
      list.map { PaymentMethodType.fromCode(it.code) }
    }
  }

  private suspend fun loadCompletePayment(entity: PaymentEntity): Payment {
    val allocations =
      paymentDao.getAllocationsForPayment(entity.id).map {
        PaymentAllocation(
          id = it.id,
          paymentId = it.paymentId,
          targetType = it.targetType,
          targetId = it.targetId,
          allocatedAmountPaise = it.allocatedAmountPaise,
          createdAtMillis = it.createdAt,
        )
      }
    return entity.toDomain(allocations)
  }

  private fun PaymentEntity.toDomain(allocations: List<PaymentAllocation>): Payment {
    return Payment(
      id = id,
      paymentNumber = paymentNumber,
      transactionReference = transactionReference,
      paymentDateMillis = paymentDate,
      amountPaise = amountPaise,
      paymentDirection = PaymentDirection.valueOf(paymentDirection),
      paymentMethod = PaymentMethodType.fromCode(paymentMethod),
      customerId = customerId,
      supplierId = supplierId,
      invoiceId = invoiceId,
      purchaseId = purchaseId,
      idempotencyKey = idempotencyKey,
      notes = notes,
      isReversed = isReversed,
      allocations = allocations,
      createdAtMillis = createdAt,
    )
  }
}

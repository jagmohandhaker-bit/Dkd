package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.CashbookEntry
import com.example.domain.models.CustomerLedgerEntry
import com.example.domain.models.DaybookEntry
import com.example.domain.models.LedgerDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.SupplierLedgerEntry

data class CashbookSummary(
  val openingBalancePaise: Long,
  val totalInflowPaise: Long,
  val totalOutflowPaise: Long,
  val closingBalancePaise: Long,
)

interface LedgerRepository {
  suspend fun getCustomerLedger(
    customerId: Long,
    request: PageRequest,
  ): AppResult<PagedResult<CustomerLedgerEntry>>

  suspend fun getCustomerBalancePaise(customerId: Long): AppResult<Long>

  suspend fun getSupplierLedger(
    supplierId: Long,
    request: PageRequest,
  ): AppResult<PagedResult<SupplierLedgerEntry>>

  suspend fun getSupplierBalancePaise(supplierId: Long): AppResult<Long>

  suspend fun recordManualCustomerAdjustment(
    customerId: Long,
    direction: LedgerDirection,
    amountPaise: Long,
    notes: String,
    entryDateMillis: Long = System.currentTimeMillis(),
  ): AppResult<CustomerLedgerEntry>

  suspend fun recordManualSupplierAdjustment(
    supplierId: Long,
    direction: LedgerDirection,
    amountPaise: Long,
    notes: String,
    entryDateMillis: Long = System.currentTimeMillis(),
  ): AppResult<SupplierLedgerEntry>

  suspend fun getCashbookEntries(
    request: PageRequest,
    paymentMethod: PaymentMethodType? = null,
  ): AppResult<PagedResult<CashbookEntry>>

  suspend fun getCashbookSummary(
    fromDateMillis: Long?,
    toDateMillis: Long?,
    paymentMethod: PaymentMethodType? = null,
  ): AppResult<CashbookSummary>

  suspend fun getDaybookEntries(request: PageRequest): AppResult<PagedResult<DaybookEntry>>
}

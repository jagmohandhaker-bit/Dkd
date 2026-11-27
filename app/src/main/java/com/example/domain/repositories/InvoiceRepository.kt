package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.DocumentStatus
import com.example.domain.models.InvoiceType
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PaymentStatus
import com.example.domain.models.SalesInvoice
import com.example.domain.models.SalesReturn

data class CreateSalesInvoiceItemInput(
  val productId: Long,
  val batchId: Long? = null,
  val quantityMilli: Long,
  val unitPricePaiseOverride: Long? = null,
  val discountPaise: Long = 0L,
  val gstRateBpsOverride: Int? = null,
  val cessRateBps: Int = 0,
  val isTaxInclusive: Boolean? = null,
)

data class CreateSalesInvoiceRequest(
  val invoiceNumber: String? = null,
  val invoiceType: InvoiceType = InvoiceType.TAX_INVOICE,
  val invoiceDateMillis: Long = System.currentTimeMillis(),
  val dueDateMillis: Long? = null,
  val customerId: Long? = null,
  val customerNameFallback: String? = null,
  val customerStateOrGstinOverride: String? = null,
  val items: List<CreateSalesInvoiceItemInput>,
  val invoiceDiscountPaise: Long = 0L,
  val paidAmountPaise: Long = 0L,
  val paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
  val transactionReference: String? = null,
  val notes: String? = null,
  val terms: String? = null,
  val idempotencyKey: String? = null,
  val saveAsDraft: Boolean = false,
)

data class CreateSalesReturnItemInput(
  val invoiceItemId: Long? = null,
  val productId: Long,
  val quantityMilli: Long,
  val unitPricePaise: Long,
  val gstRateBps: Int = 0,
  val isDamaged: Boolean = false,
)

data class CreateSalesReturnRequest(
  val returnNumber: String? = null,
  val originalInvoiceId: Long? = null,
  val customerId: Long? = null,
  val returnDateMillis: Long = System.currentTimeMillis(),
  val items: List<CreateSalesReturnItemInput>,
  val refundAmountPaise: Long = 0L,
  val refundMethod: PaymentMethodType = PaymentMethodType.CASH,
  val reason: String? = null,
)

interface InvoiceRepository {
  suspend fun createInvoice(request: CreateSalesInvoiceRequest): AppResult<SalesInvoice>

  suspend fun updateInvoice(invoiceId: Long, request: CreateSalesInvoiceRequest): AppResult<SalesInvoice>

  suspend fun finalizeDraftInvoice(invoiceId: Long): AppResult<SalesInvoice>

  suspend fun duplicateInvoice(invoiceId: Long, saveAsDraft: Boolean = true): AppResult<SalesInvoice>

  suspend fun getInvoiceById(invoiceId: Long): AppResult<SalesInvoice?>

  suspend fun searchInvoices(request: PageRequest): AppResult<PagedResult<SalesInvoice>>

  suspend fun searchInvoicesFiltered(
    request: PageRequest,
    status: DocumentStatus? = null,
    paymentStatus: PaymentStatus? = null,
    invoiceType: InvoiceType? = null,
    customerId: Long? = null,
  ): AppResult<PagedResult<SalesInvoice>>

  suspend fun getCustomerOutstandingInvoices(customerId: Long): AppResult<List<SalesInvoice>>

  suspend fun cancelInvoice(invoiceId: Long, reason: String): AppResult<SalesInvoice>

  suspend fun createSalesReturn(request: CreateSalesReturnRequest): AppResult<SalesReturn>

  suspend fun getSalesReturnById(returnId: Long): AppResult<SalesReturn?>

  suspend fun searchSalesReturns(request: PageRequest): AppResult<PagedResult<SalesReturn>>

  suspend fun getAlreadyReturnedQtyForInvoiceItem(invoiceItemId: Long): AppResult<Long>
}

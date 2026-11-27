package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.Payment
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import kotlinx.coroutines.flow.Flow

data class PaymentAllocationInput(
  val targetType: String, // "SALES_INVOICE" or "PURCHASE_INVOICE"
  val targetId: Long,
  val allocatedAmountPaise: Long,
)

data class RecordPaymentRequest(
  val paymentNumber: String? = null,
  val transactionReference: String? = null,
  val paymentDateMillis: Long = System.currentTimeMillis(),
  val amountPaise: Long,
  val paymentDirection: PaymentDirection,
  val paymentMethod: PaymentMethodType,
  val customerId: Long? = null,
  val supplierId: Long? = null,
  val allocations: List<PaymentAllocationInput> = emptyList(),
  val idempotencyKey: String? = null,
  val notes: String? = null,
)

data class RecordRefundRequest(
  val refundDateMillis: Long = System.currentTimeMillis(),
  val amountPaise: Long,
  val paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
  val customerId: Long? = null,
  val supplierId: Long? = null,
  val invoiceId: Long? = null,
  val purchaseId: Long? = null,
  val reference: String? = null,
  val notes: String? = null,
  val idempotencyKey: String? = null,
)

interface PaymentRepository {
  suspend fun recordPayment(request: RecordPaymentRequest): AppResult<Payment>

  suspend fun recordRefund(request: RecordRefundRequest): AppResult<Payment>

  suspend fun reversePayment(paymentId: Long, reason: String? = null): AppResult<Unit>

  suspend fun getPaymentById(paymentId: Long): AppResult<Payment?>

  suspend fun searchPayments(request: PageRequest): AppResult<PagedResult<Payment>>

  suspend fun searchPaymentsFiltered(
    request: PageRequest,
    direction: PaymentDirection? = null,
  ): AppResult<PagedResult<Payment>>

  suspend fun getPaymentsForCustomer(customerId: Long): AppResult<List<Payment>>

  suspend fun getPaymentsForSupplier(supplierId: Long): AppResult<List<Payment>>

  suspend fun getPaymentsForInvoice(invoiceId: Long): AppResult<List<Payment>>

  fun observePaymentMethods(): Flow<List<PaymentMethodType>>
}

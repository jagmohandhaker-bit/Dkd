package com.example.domain.models

data class PurchaseInvoice(
  val id: Long = 0L,
  val purchaseNumber: String,
  val supplierId: Long? = null,
  val supplierNameSnapshot: String? = null,
  val supplierGstinSnapshot: String? = null,
  val purchaseDateMillis: Long,
  val subtotalPaise: Long,
  val discountPaise: Long = 0L,
  val taxPaise: Long = 0L,
  val cgstAmountPaise: Long = 0L,
  val sgstAmountPaise: Long = 0L,
  val igstAmountPaise: Long = 0L,
  val totalAmountPaise: Long,
  val paidAmountPaise: Long = 0L,
  val outstandingAmountPaise: Long,
  val purchaseStatus: DocumentStatus = DocumentStatus.FINALIZED,
  val idempotencyKey: String? = null,
  val notes: String? = null,
  val items: List<PurchaseInvoiceItem> = emptyList(),
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class PurchaseInvoiceItem(
  val id: Long = 0L,
  val purchaseId: Long = 0L,
  val productId: Long? = null,
  val productNameSnapshot: String,
  val hsnSnapshot: String? = null,
  val unitSnapshot: String? = null,
  val quantityMilli: Long,
  val purchaseRatePaise: Long,
  val discountPaise: Long = 0L,
  val taxableAmountPaise: Long,
  val gstRateBps: Int = 0,
  val gstAmountPaise: Long = 0L,
  val totalAmountPaise: Long,
)

data class PurchaseReturn(
  val id: Long = 0L,
  val returnNumber: String,
  val originalPurchaseId: Long? = null,
  val supplierId: Long? = null,
  val returnDateMillis: Long,
  val subtotalPaise: Long,
  val taxPaise: Long,
  val totalPaise: Long,
  val status: DocumentStatus = DocumentStatus.FINALIZED,
  val reason: String? = null,
  val items: List<PurchaseReturnItem> = emptyList(),
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class PurchaseReturnItem(
  val id: Long = 0L,
  val purchaseReturnId: Long = 0L,
  val purchaseItemId: Long? = null,
  val productId: Long? = null,
  val productNameSnapshot: String,
  val quantityMilli: Long,
  val unitCostPaise: Long,
  val taxPaise: Long,
  val totalAmountPaise: Long,
)

data class Payment(
  val id: Long = 0L,
  val paymentNumber: String,
  val transactionReference: String? = null,
  val paymentDateMillis: Long,
  val amountPaise: Long,
  val paymentDirection: PaymentDirection,
  val paymentMethod: PaymentMethodType,
  val customerId: Long? = null,
  val supplierId: Long? = null,
  val invoiceId: Long? = null,
  val purchaseId: Long? = null,
  val idempotencyKey: String? = null,
  val notes: String? = null,
  val isReversed: Boolean = false,
  val allocations: List<PaymentAllocation> = emptyList(),
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class PaymentAllocation(
  val id: Long = 0L,
  val paymentId: Long = 0L,
  val targetType: String, // SALES_INVOICE or PURCHASE_INVOICE
  val targetId: Long,
  val allocatedAmountPaise: Long,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ExpenseCategory(
  val id: Long = 0L,
  val name: String,
  val description: String? = null,
  val isActive: Boolean = true,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class Expense(
  val id: Long = 0L,
  val title: String,
  val categoryId: Long? = null,
  val categoryName: String,
  val amountPaise: Long,
  val paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
  val expenseDateMillis: Long,
  val notes: String? = null,
  val isDeleted: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PurchaseInvoice
import com.example.domain.models.PurchaseReturn

data class CreatePurchaseItemInput(
  val productId: Long,
  val batchId: Long? = null,
  val quantityMilli: Long,
  val purchaseRatePaise: Long,
  val discountPaise: Long = 0L,
  val gstRateBps: Int = 0,
  val isTaxInclusive: Boolean = false,
)

data class CreatePurchaseRequest(
  val purchaseNumber: String? = null,
  val supplierId: Long? = null,
  val supplierNameFallback: String? = null,
  val supplierStateOrGstinOverride: String? = null,
  val purchaseDateMillis: Long = System.currentTimeMillis(),
  val items: List<CreatePurchaseItemInput>,
  val discountPaise: Long = 0L,
  val paidAmountPaise: Long = 0L,
  val paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
  val notes: String? = null,
  val idempotencyKey: String? = null,
)

data class CreatePurchaseReturnItemInput(
  val purchaseItemId: Long? = null,
  val productId: Long,
  val quantityMilli: Long,
  val unitCostPaise: Long,
  val gstRateBps: Int = 0,
)

data class CreatePurchaseReturnRequest(
  val returnNumber: String? = null,
  val originalPurchaseId: Long? = null,
  val supplierId: Long? = null,
  val returnDateMillis: Long = System.currentTimeMillis(),
  val items: List<CreatePurchaseReturnItemInput>,
  val reason: String? = null,
)

interface PurchaseRepository {
  suspend fun createPurchase(request: CreatePurchaseRequest): AppResult<PurchaseInvoice>

  suspend fun updatePurchase(
    purchaseId: Long,
    request: CreatePurchaseRequest,
  ): AppResult<PurchaseInvoice>

  suspend fun cancelPurchase(
    purchaseId: Long,
    reason: String? = null,
  ): AppResult<PurchaseInvoice>

  suspend fun getPurchaseById(purchaseId: Long): AppResult<PurchaseInvoice?>

  suspend fun searchPurchases(request: PageRequest): AppResult<PagedResult<PurchaseInvoice>>

  suspend fun getSupplierPendingPurchases(supplierId: Long): AppResult<List<PurchaseInvoice>>

  suspend fun createPurchaseReturn(request: CreatePurchaseReturnRequest): AppResult<PurchaseReturn>

  suspend fun getPurchaseReturnById(returnId: Long): AppResult<PurchaseReturn?>

  suspend fun searchPurchaseReturns(request: PageRequest): AppResult<PagedResult<PurchaseReturn>>
}

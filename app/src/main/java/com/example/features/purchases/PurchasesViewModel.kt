package com.example.features.purchases

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.domain.models.BusinessProfile
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.Product
import com.example.domain.models.PurchaseInvoice
import com.example.domain.models.PurchaseReturn
import com.example.domain.models.Supplier
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.CreatePurchaseItemInput
import com.example.domain.repositories.CreatePurchaseRequest
import com.example.domain.repositories.CreatePurchaseReturnItemInput
import com.example.domain.repositories.CreatePurchaseReturnRequest
import com.example.domain.repositories.ProductRepository
import com.example.domain.repositories.PurchaseRepository
import com.example.domain.repositories.SupplierRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PurchaseCartLine(
  val product: Product,
  val quantityMilli: Long = 1000L,
  val ratePaise: Long = product.purchasePricePaise.takeIf { it > 0L } ?: product.sellingPricePaise,
  val gstRateBps: Int = product.gstRateBps,
)

data class PurchasesUiState(
  val isLoading: Boolean = false,
  val purchases: List<PurchaseInvoice> = emptyList(),
  val purchaseReturns: List<PurchaseReturn> = emptyList(),
  val selectedPurchase: PurchaseInvoice? = null,
  val suppliers: List<Supplier> = emptyList(),
  val products: List<Product> = emptyList(),
  val businessProfile: BusinessProfile? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class PurchasesViewModel(
  private val purchaseRepository: PurchaseRepository,
  private val supplierRepository: SupplierRepository,
  private val productRepository: ProductRepository,
  private val businessProfileRepository: BusinessProfileRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(PurchasesUiState())
  val uiState: StateFlow<PurchasesUiState> = _uiState.asStateFlow()

  init {
    refresh()
  }

  fun refresh(query: String = "") {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      val purRes = purchaseRepository.searchPurchases(PageRequest(query = query, pageSize = 150))
      val retRes = purchaseRepository.searchPurchaseReturns(PageRequest(query = query, pageSize = 100))
      val supRes = supplierRepository.getAllSuppliers()
      val prodRes = productRepository.getAllProducts(false)
      val bizRes = businessProfileRepository.getProfileOnce()

      _uiState.update {
        it.copy(
          isLoading = false,
          purchases = (purRes as? AppResult.Success)?.data?.items.orEmpty(),
          purchaseReturns = (retRes as? AppResult.Success)?.data?.items.orEmpty(),
          suppliers = (supRes as? AppResult.Success)?.data.orEmpty(),
          products = (prodRes as? AppResult.Success)?.data.orEmpty(),
          businessProfile = (bizRes as? AppResult.Success)?.data,
        )
      }
    }
  }

  fun loadPurchaseDetail(purchaseId: Long) {
    viewModelScope.launch {
      val res = purchaseRepository.getPurchaseById(purchaseId)
      _uiState.update { it.copy(selectedPurchase = (res as? AppResult.Success)?.data) }
    }
  }

  fun savePurchase(
    existingId: Long?,
    supplier: Supplier?,
    lines: List<PurchaseCartLine>,
    paidAmountPaise: Long,
    method: PaymentMethodType,
    notes: String?,
    onSaved: (Long) -> Unit,
  ) {
    if (lines.isEmpty()) {
      _uiState.update { it.copy(errorMessage = "Add at least one item to record a purchase") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val req =
        CreatePurchaseRequest(
          supplierId = supplier?.id,
          supplierNameFallback = supplier?.supplierName ?: "Cash Supplier",
          items =
            lines.map { l ->
              CreatePurchaseItemInput(
                productId = l.product.id,
                quantityMilli = l.quantityMilli,
                purchaseRatePaise = l.ratePaise,
                gstRateBps = l.gstRateBps,
              )
            },
          paidAmountPaise = paidAmountPaise,
          paymentMethod = method,
          notes = notes?.takeIf { it.isNotBlank() },
        )
      val res =
        if (existingId != null && existingId > 0L) purchaseRepository.updatePurchase(existingId, req)
        else purchaseRepository.createPurchase(req)

      when (res) {
        is AppResult.Success -> {
          refresh()
          _uiState.update { it.copy(isLoading = false, statusMessage = "Purchase ${res.data.purchaseNumber} saved") }
          onSaved(res.data.id)
        }
        is AppResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun cancelPurchase(purchaseId: Long, reason: String) {
    viewModelScope.launch {
      when (val res = purchaseRepository.cancelPurchase(purchaseId, reason)) {
        is AppResult.Success -> {
          loadPurchaseDetail(purchaseId)
          refresh()
          _uiState.update { it.copy(statusMessage = "Purchase cancelled & stock reversed") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun createPurchaseReturn(
    purchase: PurchaseInvoice,
    items: List<CreatePurchaseReturnItemInput>,
    reason: String?,
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      when (
        val res =
          purchaseRepository.createPurchaseReturn(
            CreatePurchaseReturnRequest(
              originalPurchaseId = purchase.id,
              supplierId = purchase.supplierId,
              items = items,
              reason = reason,
            )
          )
      ) {
        is AppResult.Success -> {
          loadPurchaseDetail(purchase.id)
          refresh()
          _uiState.update { it.copy(statusMessage = "Purchase return ${res.data.returnNumber} saved") }
          onDone()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  class Factory(
    private val purchaseRepository: PurchaseRepository,
    private val supplierRepository: SupplierRepository,
    private val productRepository: ProductRepository,
    private val businessProfileRepository: BusinessProfileRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return PurchasesViewModel(
        purchaseRepository,
        supplierRepository,
        productRepository,
        businessProfileRepository,
      ) as T
    }
  }
}

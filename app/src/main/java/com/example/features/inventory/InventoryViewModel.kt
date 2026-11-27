package com.example.features.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.domain.models.Product
import com.example.domain.models.ProductBatch
import com.example.domain.models.ProductUnit
import com.example.domain.models.StockMovement
import com.example.domain.models.StockMovementType
import com.example.domain.repositories.AdjustStockRequest
import com.example.domain.repositories.InventoryRepository
import com.example.domain.repositories.ProductRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InventoryUiState(
  val isLoading: Boolean = false,
  val allProducts: List<Product> = emptyList(),
  val lowAndOutProducts: List<Product> = emptyList(),
  val expiringBatches: List<ProductBatch> = emptyList(),
  val stockMovements: List<StockMovement> = emptyList(),
  val units: List<ProductUnit> = emptyList(),
  val movementFilter: StockMovementType? = null,
  val totalCostValuationPaise: Long = 0L,
  val totalSellingValuationPaise: Long = 0L,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class InventoryViewModel(
  private val productRepository: ProductRepository,
  private val inventoryRepository: InventoryRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(InventoryUiState())
  val uiState: StateFlow<InventoryUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      productRepository.observeUnits().collectLatest { units ->
        _uiState.update { it.copy(units = units) }
      }
    }
    refresh()
  }

  fun setMovementFilter(type: StockMovementType?) {
    _uiState.update { it.copy(movementFilter = type) }
    refresh()
  }

  fun refresh() {
    val filter = _uiState.value.movementFilter
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val allRes = productRepository.getAllProducts(false)
      val lowRes = productRepository.getLowAndOutOfStockProducts()
      val expRes = productRepository.getExpiringBatches(30)
      val movRes = inventoryRepository.searchStockMovements(movementType = filter, request = PageRequest(pageSize = 120))

      val prods = (allRes as? AppResult.Success)?.data.orEmpty()
      val costVal = prods.sumOf { p ->
        if (p.trackInventory && p.currentStockMilli > 0L) (p.currentStockMilli * p.purchasePricePaise) / 1000L else 0L
      }
      val sellVal = prods.sumOf { p ->
        if (p.trackInventory && p.currentStockMilli > 0L) (p.currentStockMilli * p.sellingPricePaise) / 1000L else 0L
      }

      _uiState.update {
        it.copy(
          isLoading = false,
          allProducts = prods,
          lowAndOutProducts = (lowRes as? AppResult.Success)?.data.orEmpty(),
          expiringBatches = (expRes as? AppResult.Success)?.data.orEmpty(),
          stockMovements = (movRes as? AppResult.Success)?.data?.items.orEmpty(),
          totalCostValuationPaise = costVal,
          totalSellingValuationPaise = sellVal,
        )
      }
    }
  }

  fun markLowStockReviewed(productId: Long) {
    viewModelScope.launch {
      productRepository.markLowStockReviewed(productId)
      _uiState.update { it.copy(statusMessage = "Marked low stock alert as reviewed") }
      refresh()
    }
  }

  fun adjustStock(productId: Long, type: StockMovementType, qtyMilli: Long, reason: String) {
    viewModelScope.launch {
      when (
        val res =
          inventoryRepository.adjustStock(
            AdjustStockRequest(
              productId = productId,
              adjustmentType = type,
              quantityMilli = qtyMilli,
              reason = reason.takeIf { it.isNotBlank() },
            )
          )
      ) {
        is AppResult.Success -> {
          _uiState.update { it.copy(statusMessage = "Stock adjustment recorded") }
          refresh()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  class Factory(
    private val productRepository: ProductRepository,
    private val inventoryRepository: InventoryRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return InventoryViewModel(productRepository, inventoryRepository) as T
    }
  }
}

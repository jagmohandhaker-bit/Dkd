package com.example.features.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.barcode.BarcodeService
import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.domain.models.BarcodeFormatType
import com.example.domain.models.CategoryWithStats
import com.example.domain.models.PriceTier
import com.example.domain.models.Product
import com.example.domain.models.ProductBarcode
import com.example.domain.models.ProductBatch
import com.example.domain.models.ProductCategory
import com.example.domain.models.ProductPrice
import com.example.domain.models.ProductSortOrder
import com.example.domain.models.ProductStockFilter
import com.example.domain.models.ProductUnit
import com.example.domain.models.ProductUnitConversion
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

data class ProductsUiState(
  val isLoading: Boolean = false,
  val products: List<Product> = emptyList(),
  val categories: List<ProductCategory> = emptyList(),
  val categoryStats: List<CategoryWithStats> = emptyList(),
  val units: List<ProductUnit> = emptyList(),
  val searchQuery: String = "",
  val selectedCategoryId: Long? = null,
  val stockFilter: ProductStockFilter = ProductStockFilter.ALL,
  val sortOrder: ProductSortOrder = ProductSortOrder.NAME_ASC,
  val selectedProduct: Product? = null,
  val selectedBarcodes: List<ProductBarcode> = emptyList(),
  val selectedPrices: List<ProductPrice> = emptyList(),
  val selectedBatches: List<ProductBatch> = emptyList(),
  val selectedConversions: List<ProductUnitConversion> = emptyList(),
  val selectedMovements: List<StockMovement> = emptyList(),
  val errorMessage: String? = null,
  val statusMessage: String? = null,
)

class ProductsViewModel(
  private val productRepository: ProductRepository,
  private val inventoryRepository: InventoryRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ProductsUiState())
  val uiState: StateFlow<ProductsUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      productRepository.observeCategories().collectLatest { cats ->
        _uiState.update { it.copy(categories = cats) }
      }
    }
    viewModelScope.launch {
      productRepository.observeUnits().collectLatest { units ->
        _uiState.update { it.copy(units = units) }
      }
    }
    refreshProducts()
    refreshCategoryStats()
  }

  fun setSearchQuery(q: String) {
    _uiState.update { it.copy(searchQuery = q) }
    refreshProducts()
  }

  fun setCategoryFilter(categoryId: Long?) {
    _uiState.update { it.copy(selectedCategoryId = categoryId) }
    refreshProducts()
  }

  fun setStockFilter(filter: ProductStockFilter) {
    _uiState.update { it.copy(stockFilter = filter) }
    refreshProducts()
  }

  fun setSortOrder(order: ProductSortOrder) {
    _uiState.update { it.copy(sortOrder = order) }
    refreshProducts()
  }

  fun refreshProducts() {
    val state = _uiState.value
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      when (
        val res =
          productRepository.searchProductsFiltered(
            request = PageRequest(query = state.searchQuery, pageSize = 150),
            categoryId = state.selectedCategoryId,
            stockFilter = state.stockFilter,
            sortOrder = state.sortOrder,
          )
      ) {
        is AppResult.Success ->
          _uiState.update { it.copy(isLoading = false, products = res.data.items) }
        is AppResult.Failure ->
          _uiState.update { it.copy(isLoading = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun refreshCategoryStats() {
    viewModelScope.launch {
      val res = productRepository.getCategoriesWithStats()
      if (res is AppResult.Success) {
        _uiState.update { it.copy(categoryStats = res.data) }
      }
    }
  }

  fun loadProductDetail(productId: Long) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val prodRes = productRepository.getProductById(productId)
      val barcodesRes = productRepository.getBarcodes(productId)
      val pricesRes = productRepository.getPrices(productId)
      val batchesRes = productRepository.getBatches(productId)
      val convRes = productRepository.getUnitConversions(productId)
      val movRes = inventoryRepository.getProductMovements(productId, PageRequest(pageSize = 50))
      _uiState.update {
        it.copy(
          isLoading = false,
          selectedProduct = (prodRes as? AppResult.Success)?.data,
          selectedBarcodes = (barcodesRes as? AppResult.Success)?.data.orEmpty(),
          selectedPrices = (pricesRes as? AppResult.Success)?.data.orEmpty(),
          selectedBatches = (batchesRes as? AppResult.Success)?.data.orEmpty(),
          selectedConversions = (convRes as? AppResult.Success)?.data.orEmpty(),
          selectedMovements = (movRes as? AppResult.Success)?.data?.items.orEmpty(),
        )
      }
    }
  }

  fun saveProduct(
    existingId: Long?,
    product: Product,
    wholesalePricePaise: Long?,
    customPricePaise: Long?,
    initialBatchNumber: String?,
    initialBatchExpiryMillis: Long?,
    onSaved: (Long) -> Unit,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val priceTiers = buildList {
        add(ProductPrice(productId = existingId ?: 0L, priceTier = PriceTier.RETAIL, unitId = product.unitId, pricePaise = product.sellingPricePaise))
        if (wholesalePricePaise != null && wholesalePricePaise > 0L) {
          add(ProductPrice(productId = existingId ?: 0L, priceTier = PriceTier.WHOLESALE, unitId = product.unitId, pricePaise = wholesalePricePaise))
        }
        if (customPricePaise != null && customPricePaise > 0L) {
          add(ProductPrice(productId = existingId ?: 0L, priceTier = PriceTier.CUSTOM, unitId = product.unitId, pricePaise = customPricePaise))
        }
      }
      val batches =
        if (!initialBatchNumber.isNullOrBlank()) {
          listOf(
            ProductBatch(
              productId = 0L,
              batchNumber = initialBatchNumber.trim(),
              expiryDateMillis = initialBatchExpiryMillis,
              purchasePricePaise = product.purchasePricePaise,
              sellingPricePaise = product.sellingPricePaise,
              mrpPaise = product.mrpPaise,
              availableQtyMilli = product.openingStockMilli,
            )
          )
        } else emptyList()

      val result =
        if (existingId == null || existingId == 0L) {
          productRepository.createProduct(
            product = product,
            prices = priceTiers,
            initialBatches = batches,
          )
        } else {
          val upd = productRepository.updateProduct(product.copy(id = existingId))
          if (upd is AppResult.Success) {
            productRepository.replacePrices(existingId, priceTiers)
          }
          upd
        }

      when (result) {
        is AppResult.Success -> {
          refreshProducts()
          refreshCategoryStats()
          _uiState.update { it.copy(isLoading = false, statusMessage = "Product saved") }
          onSaved(result.data.id)
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(isLoading = false, errorMessage = result.error.userMessage) }
      }
    }
  }

  fun adjustStock(
    productId: Long,
    type: StockMovementType,
    qtyMilli: Long,
    reason: String?,
  ) {
    viewModelScope.launch {
      when (
        val res =
          inventoryRepository.adjustStock(
            AdjustStockRequest(
              productId = productId,
              adjustmentType = type,
              quantityMilli = qtyMilli,
              reason = reason,
            )
          )
      ) {
        is AppResult.Success -> {
          loadProductDetail(productId)
          refreshProducts()
          _uiState.update { it.copy(statusMessage = "Stock updated") }
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun addBarcode(productId: Long, code: String, label: String?, isPrimary: Boolean) {
    val clean = code.trim()
    val detected = BarcodeService.detectBarcodeType(clean)
    val check = BarcodeService.validateBarcode(clean, detected)
    if (check is AppResult.Failure) {
      _uiState.update { it.copy(errorMessage = check.error.userMessage) }
      return
    }
    viewModelScope.launch {
      when (
        val res =
          productRepository.addBarcode(
            ProductBarcode(
              productId = productId,
              barcode = clean,
              label = label?.takeIf { it.isNotBlank() },
              isPrimary = isPrimary,
            )
          )
      ) {
        is AppResult.Success -> {
          loadProductDetail(productId)
          _uiState.update { it.copy(statusMessage = "Barcode added") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun setPrimaryBarcode(productId: Long, barcodeId: Long) {
    viewModelScope.launch {
      productRepository.setPrimaryBarcode(productId, barcodeId)
      loadProductDetail(productId)
    }
  }

  fun deleteBarcode(productId: Long, barcodeId: Long) {
    viewModelScope.launch {
      productRepository.deleteBarcode(barcodeId)
      loadProductDetail(productId)
    }
  }

  fun addBatch(productId: Long, batchNumber: String, expiryMillis: Long?, qtyMilli: Long, sellPaise: Long) {
    viewModelScope.launch {
      when (
        val res =
          productRepository.addBatch(
            ProductBatch(
              productId = productId,
              batchNumber = batchNumber.trim(),
              expiryDateMillis = expiryMillis,
              sellingPricePaise = sellPaise,
              availableQtyMilli = qtyMilli,
            )
          )
      ) {
        is AppResult.Success -> {
          loadProductDetail(productId)
          _uiState.update { it.copy(statusMessage = "Batch added") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun addUnitConversion(productId: Long, fromUnitId: Long, toUnitId: Long, factorMilli: Long) {
    viewModelScope.launch {
      when (
        val res =
          productRepository.addUnitConversion(
            ProductUnitConversion(
              productId = productId,
              fromUnitId = fromUnitId,
              toUnitId = toUnitId,
              conversionFactorMilli = factorMilli,
            )
          )
      ) {
        is AppResult.Success -> {
          loadProductDetail(productId)
          _uiState.update { it.copy(statusMessage = "Unit conversion saved") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun deleteUnitConversion(productId: Long, conversionId: Long) {
    viewModelScope.launch {
      productRepository.deleteUnitConversion(conversionId)
      loadProductDetail(productId)
    }
  }

  fun deleteProduct(productId: Long, reason: String?, onDeleted: () -> Unit) {
    viewModelScope.launch {
      when (val res = productRepository.deleteProduct(productId, reason)) {
        is AppResult.Success -> {
          refreshProducts()
          refreshCategoryStats()
          _uiState.update { it.copy(statusMessage = "Product archived/deleted") }
          onDeleted()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun restoreProduct(productId: Long) {
    viewModelScope.launch {
      when (val res = productRepository.restoreDeletedProduct(productId)) {
        is AppResult.Success -> {
          loadProductDetail(productId)
          refreshProducts()
          _uiState.update { it.copy(statusMessage = "Product restored") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun createCategory(name: String, description: String?) {
    viewModelScope.launch {
      when (val res = productRepository.createCategory(name, description)) {
        is AppResult.Success -> {
          refreshCategoryStats()
          _uiState.update { it.copy(statusMessage = "Category created") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun updateCategory(categoryId: Long, name: String, description: String?) {
    viewModelScope.launch {
      when (val res = productRepository.updateCategory(categoryId, name, description)) {
        is AppResult.Success -> {
          refreshCategoryStats()
          _uiState.update { it.copy(statusMessage = "Category updated") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun deleteCategory(categoryId: Long, reassignToId: Long?) {
    viewModelScope.launch {
      when (val res = productRepository.deleteCategory(categoryId, reassignToId)) {
        is AppResult.Success -> {
          refreshCategoryStats()
          refreshProducts()
          _uiState.update { it.copy(statusMessage = "Category deleted") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun createUnit(name: String, shortName: String) {
    viewModelScope.launch {
      when (val res = productRepository.createUnit(name, shortName)) {
        is AppResult.Success -> _uiState.update { it.copy(statusMessage = "Unit added") }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun updateUnit(unitId: Long, name: String, shortName: String) {
    viewModelScope.launch {
      when (val res = productRepository.updateUnit(unitId, name, shortName)) {
        is AppResult.Success -> _uiState.update { it.copy(statusMessage = "Unit updated") }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun deleteCustomUnit(unitId: Long) {
    viewModelScope.launch {
      when (val res = productRepository.deleteCustomUnit(unitId)) {
        is AppResult.Success -> _uiState.update { it.copy(statusMessage = "Unit removed") }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun generateBarcode(format: BarcodeFormatType = BarcodeFormatType.EAN_13): String {
    return BarcodeService.generateForFormat(format)
  }

  fun clearMessages() {
    _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
  }

  class Factory(
    private val productRepository: ProductRepository,
    private val inventoryRepository: InventoryRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return ProductsViewModel(productRepository, inventoryRepository) as T
    }
  }
}

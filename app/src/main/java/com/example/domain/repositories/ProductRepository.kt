package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.CategoryWithStats
import com.example.domain.models.Product
import com.example.domain.models.ProductBarcode
import com.example.domain.models.ProductBatch
import com.example.domain.models.ProductCategory
import com.example.domain.models.ProductPrice
import com.example.domain.models.ProductSortOrder
import com.example.domain.models.ProductStockFilter
import com.example.domain.models.ProductUnit
import com.example.domain.models.ProductUnitConversion
import kotlinx.coroutines.flow.Flow

interface ProductRepository {
  suspend fun createProduct(
    product: Product,
    additionalBarcodes: List<ProductBarcode> = emptyList(),
    prices: List<ProductPrice> = emptyList(),
    initialBatches: List<ProductBatch> = emptyList(),
  ): AppResult<Product>

  suspend fun updateProduct(product: Product): AppResult<Product>

  suspend fun getProductById(productId: Long): AppResult<Product?>

  suspend fun findByBarcode(barcode: String): AppResult<Product?>

  suspend fun searchProducts(request: PageRequest): AppResult<PagedResult<Product>>

  suspend fun searchProductsFiltered(
    request: PageRequest,
    categoryId: Long? = null,
    stockFilter: ProductStockFilter = ProductStockFilter.ALL,
    sortOrder: ProductSortOrder = ProductSortOrder.NAME_ASC,
  ): AppResult<PagedResult<Product>>

  suspend fun getAllProducts(includeDeleted: Boolean = false): AppResult<List<Product>>

  suspend fun getLowAndOutOfStockProducts(): AppResult<List<Product>>

  suspend fun getExpiringBatches(withinDays: Int = 30): AppResult<List<ProductBatch>>

  suspend fun markLowStockReviewed(productId: Long): AppResult<Unit>

  /**
   * Soft-deletes a product when unreferenced, or fails with ValidationError if referenced
   * in sales invoices, purchase invoices, or stock movements (unless archived via updateProduct).
   */
  suspend fun deleteProduct(productId: Long, reason: String? = null): AppResult<Unit>

  suspend fun restoreDeletedProduct(productId: Long): AppResult<Product>

  suspend fun createCategory(name: String, description: String? = null): AppResult<ProductCategory>

  suspend fun updateCategory(categoryId: Long, name: String, description: String? = null): AppResult<ProductCategory>

  suspend fun deleteCategory(categoryId: Long, reassignToCategoryId: Long? = null): AppResult<Unit>

  suspend fun getCategoriesWithStats(): AppResult<List<CategoryWithStats>>

  fun observeCategories(): Flow<List<ProductCategory>>

  suspend fun createUnit(name: String, shortName: String): AppResult<ProductUnit>

  suspend fun updateUnit(unitId: Long, name: String, shortName: String): AppResult<ProductUnit>

  suspend fun deleteCustomUnit(unitId: Long): AppResult<Unit>

  fun observeUnits(): Flow<List<ProductUnit>>

  suspend fun addUnitConversion(conversion: ProductUnitConversion): AppResult<ProductUnitConversion>

  suspend fun getUnitConversions(productId: Long): AppResult<List<ProductUnitConversion>>

  suspend fun deleteUnitConversion(conversionId: Long): AppResult<Unit>

  suspend fun addBarcode(barcode: ProductBarcode): AppResult<ProductBarcode>

  suspend fun getBarcodes(productId: Long): AppResult<List<ProductBarcode>>

  suspend fun deleteBarcode(barcodeId: Long): AppResult<Unit>

  suspend fun setPrimaryBarcode(productId: Long, barcodeId: Long): AppResult<Unit>

  suspend fun addPrice(price: ProductPrice): AppResult<ProductPrice>

  suspend fun replacePrices(productId: Long, prices: List<ProductPrice>): AppResult<List<ProductPrice>>

  suspend fun getPrices(productId: Long): AppResult<List<ProductPrice>>

  suspend fun addBatch(batch: ProductBatch): AppResult<ProductBatch>

  suspend fun getBatches(productId: Long): AppResult<List<ProductBatch>>
}

package com.example.data.repositories

import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.ProductBarcodeEntity
import com.example.data.database.entities.ProductBatchEntity
import com.example.data.database.entities.ProductCategoryEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.ProductPriceEntity
import com.example.data.database.entities.ProductUnitConversionEntity
import com.example.data.database.entities.ProductUnitEntity
import com.example.data.database.entities.StockOpeningBalanceEntity
import com.example.data.services.AuditService
import com.example.data.services.DatabaseService
import com.example.data.services.StockMovementRequest
import com.example.data.services.StockService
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
import com.example.domain.models.StockMovementType
import com.example.domain.repositories.ProductRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProductRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val stockService: StockService,
  private val auditService: AuditService,
) : ProductRepository {

  private val productDao = database.productDao()

  override suspend fun createProduct(
    product: Product,
    additionalBarcodes: List<ProductBarcode>,
    prices: List<ProductPrice>,
    initialBatches: List<ProductBatch>,
  ): AppResult<Product> {
    val cleanName = product.productName.trim()
    if (cleanName.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Product name is required", "productName"))
    }
    if (product.purchasePricePaise < 0 || product.sellingPricePaise < 0 || product.mrpPaise < 0) {
      return AppResult.Failure(AppError.ValidationError("Product prices cannot be negative"))
    }
    if (product.gstRateBps < 0) {
      return AppResult.Failure(AppError.ValidationError("GST rate cannot be negative"))
    }

    val cleanSku = product.sku?.trim()?.takeIf { it.isNotEmpty() }
    val cleanBarcode = product.barcode?.trim()?.takeIf { it.isNotEmpty() }

    if (cleanSku != null && productDao.getProductBySku(cleanSku) != null) {
      return AppResult.Failure(AppError.ValidationError("SKU '$cleanSku' already exists", "sku"))
    }
    if (cleanBarcode != null && productDao.findByBarcode(cleanBarcode) != null) {
      return AppResult.Failure(
        AppError.ValidationError("Barcode '$cleanBarcode' is already assigned", "barcode")
      )
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        ProductEntity(
          productName = cleanName,
          sku = cleanSku,
          barcode = cleanBarcode,
          categoryId = product.categoryId,
          description = product.description?.trim()?.takeIf { it.isNotEmpty() },
          brand = product.brand?.trim()?.takeIf { it.isNotEmpty() },
          hsnCode = product.hsnCode?.trim()?.takeIf { it.isNotEmpty() },
          imageUri = product.imageUri?.trim()?.takeIf { it.isNotEmpty() },
          unitId = product.unitId,
          purchasePricePaise = product.purchasePricePaise,
          sellingPricePaise = product.sellingPricePaise,
          mrpPaise = product.mrpPaise,
          gstRateBps = product.gstRateBps,
          isTaxInclusive = product.isTaxInclusive,
          openingStockMilli = product.openingStockMilli,
          currentStockMilli = 0L,
          minimumStockMilli = product.minimumStockMilli,
          maximumStockMilli = product.maximumStockMilli,
          trackInventory = product.trackInventory,
          trackExpiry = product.trackExpiry,
          lowStockReviewedAt = product.lowStockReviewedAtMillis,
          isActive = product.isActive,
          isDeleted = false,
          createdAt = now,
          updatedAt = now,
        )

      val productId = productDao.insertProduct(entity)

      if (cleanBarcode != null) {
        productDao.insertBarcode(
          ProductBarcodeEntity(
            productId = productId,
            barcode = cleanBarcode,
            label = "Primary",
            isPrimary = true,
            createdAt = now,
          )
        )
      }

      for (extra in additionalBarcodes) {
        val code = extra.barcode.trim()
        if (code.isNotEmpty() && code != cleanBarcode) {
          require(productDao.findByBarcode(code) == null) {
            "Barcode '$code' is already assigned to another product"
          }
          productDao.insertBarcode(
            ProductBarcodeEntity(
              productId = productId,
              barcode = code,
              label = extra.label,
              isPrimary = extra.isPrimary,
              createdAt = now,
            )
          )
        }
      }

      for (price in prices) {
        require(price.pricePaise >= 0L) { "Tier price cannot be negative" }
        productDao.insertPrice(
          ProductPriceEntity(
            productId = productId,
            priceTier = price.priceTier.name,
            unitId = price.unitId,
            pricePaise = price.pricePaise,
            minQtyMilli = price.minQtyMilli,
            isActive = price.isActive,
            createdAt = now,
            updatedAt = now,
          )
        )
      }

      for (batch in initialBatches) {
        productDao.insertBatch(
          ProductBatchEntity(
            productId = productId,
            batchNumber = batch.batchNumber.trim(),
            mfgDate = batch.mfgDateMillis,
            expiryDate = batch.expiryDateMillis,
            purchasePricePaise = batch.purchasePricePaise,
            sellingPricePaise = batch.sellingPricePaise,
            mrpPaise = batch.mrpPaise,
            availableQtyMilli = batch.availableQtyMilli,
            isActive = batch.isActive,
            createdAt = now,
          )
        )
      }

      var finalStockMilli = 0L
      if (product.openingStockMilli > 0L) {
        val defaultLocationId = database.inventoryAndSystemDao().getDefaultStockLocation()?.id
        database.inventoryAndSystemDao().insertStockOpeningBalance(
          StockOpeningBalanceEntity(
            productId = productId,
            locationId = defaultLocationId,
            openingQtyMilli = product.openingStockMilli,
            unitCostPaise = product.purchasePricePaise,
            asOfDate = now,
            createdAt = now,
          )
        )
        val movement =
          stockService.recordMovementInTransaction(
            StockMovementRequest(
              productId = productId,
              locationId = defaultLocationId,
              movementType = StockMovementType.OPENING_STOCK,
              quantityMilli = product.openingStockMilli,
              referenceType = "PRODUCT_OPENING",
              referenceId = productId,
              idempotencyKey = "product_opening_$productId",
              movementDateMillis = now,
              notes = "Initial opening stock",
            )
          )
        finalStockMilli = movement.newStockMilli
      }

      auditService.log(
        entityType = "products",
        entityId = productId,
        operationType = "CREATE_PRODUCT",
        newValue = cleanName,
        summary = "Created product '$cleanName'",
        timestampMillis = now,
      )

      entity.copy(id = productId, currentStockMilli = finalStockMilli).toDomain()
    }
  }

  override suspend fun updateProduct(product: Product): AppResult<Product> {
    val cleanName = product.productName.trim()
    if (cleanName.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Product name is required", "productName"))
    }
    if (product.purchasePricePaise < 0 || product.sellingPricePaise < 0 || product.mrpPaise < 0) {
      return AppResult.Failure(AppError.ValidationError("Product prices cannot be negative"))
    }

    return databaseService.runInTransaction {
      val existing =
        productDao.getProductById(product.id)
          ?: throw IllegalArgumentException("Product not found (id=${product.id})")

      val cleanSku = product.sku?.trim()?.takeIf { it.isNotEmpty() }
      val cleanBarcode = product.barcode?.trim()?.takeIf { it.isNotEmpty() }

      if (cleanSku != null && cleanSku != existing.sku) {
        require(productDao.getProductBySku(cleanSku) == null) { "SKU '$cleanSku' already exists" }
      }
      if (cleanBarcode != null && cleanBarcode != existing.barcode) {
        val dup = productDao.findByBarcode(cleanBarcode)
        require(dup == null || dup.id == existing.id) {
          "Barcode '$cleanBarcode' is already assigned"
        }
      }

      val now = System.currentTimeMillis()
      val updated =
        existing.copy(
          productName = cleanName,
          sku = cleanSku,
          barcode = cleanBarcode,
          categoryId = product.categoryId,
          description = product.description?.trim()?.takeIf { it.isNotEmpty() },
          brand = product.brand?.trim()?.takeIf { it.isNotEmpty() },
          hsnCode = product.hsnCode?.trim()?.takeIf { it.isNotEmpty() },
          imageUri = product.imageUri?.trim()?.takeIf { it.isNotEmpty() },
          unitId = product.unitId,
          purchasePricePaise = product.purchasePricePaise,
          sellingPricePaise = product.sellingPricePaise,
          mrpPaise = product.mrpPaise,
          gstRateBps = product.gstRateBps,
          isTaxInclusive = product.isTaxInclusive,
          minimumStockMilli = product.minimumStockMilli,
          maximumStockMilli = product.maximumStockMilli,
          trackInventory = product.trackInventory,
          trackExpiry = product.trackExpiry,
          lowStockReviewedAt = product.lowStockReviewedAtMillis,
          isActive = product.isActive,
          updatedAt = now,
        )

      productDao.updateProduct(updated)
      auditService.log(
        entityType = "products",
        entityId = updated.id,
        operationType = "UPDATE_PRODUCT",
        previousValue = "${existing.productName}:${existing.sellingPricePaise}",
        newValue = "${updated.productName}:${updated.sellingPricePaise}",
        summary = "Updated product '${updated.productName}'",
        timestampMillis = now,
      )
      updated.toDomain()
    }
  }

  override suspend fun getProductById(productId: Long): AppResult<Product?> {
    return runDatabaseSafely { productDao.getProductById(productId)?.toDomain() }
  }

  override suspend fun findByBarcode(barcode: String): AppResult<Product?> {
    val clean = barcode.trim()
    if (clean.isEmpty()) return AppResult.Success(null)
    return runDatabaseSafely { productDao.findByBarcode(clean)?.toDomain() }
  }

  override suspend fun searchProducts(request: PageRequest): AppResult<PagedResult<Product>> {
    return searchProductsFiltered(request)
  }

  override suspend fun searchProductsFiltered(
    request: PageRequest,
    categoryId: Long?,
    stockFilter: ProductStockFilter,
    sortOrder: ProductSortOrder,
  ): AppResult<PagedResult<Product>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val onlyDeleted = stockFilter == ProductStockFilter.DELETED
      val includeDeleted = onlyDeleted
      val items =
        productDao.searchProductsFilteredPaged(
          query = cleanQuery,
          categoryId = categoryId,
          stockFilter = stockFilter.name,
          sortOrder = sortOrder.name,
          includeDeleted = includeDeleted,
          onlyDeleted = onlyDeleted,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        productDao.countProductsFiltered(
          query = cleanQuery,
          categoryId = categoryId,
          stockFilter = stockFilter.name,
          includeDeleted = includeDeleted,
          onlyDeleted = onlyDeleted,
        )
      PagedResult(
        items = items.map { it.toDomain() },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getAllProducts(includeDeleted: Boolean): AppResult<List<Product>> {
    return runDatabaseSafely {
      productDao.getAllProducts(includeDeleted).map { it.toDomain() }
    }
  }

  override suspend fun getLowAndOutOfStockProducts(): AppResult<List<Product>> {
    return runDatabaseSafely {
      productDao.getLowAndOutOfStockProducts().map { it.toDomain() }
    }
  }

  override suspend fun getExpiringBatches(withinDays: Int): AppResult<List<ProductBatch>> {
    return runDatabaseSafely {
      val cutoff = System.currentTimeMillis() + (withinDays.coerceAtLeast(1) * 86_400_000L)
      productDao.getExpiringBatches(cutoff).map {
        ProductBatch(
          id = it.id,
          productId = it.productId,
          batchNumber = it.batchNumber,
          mfgDateMillis = it.mfgDate,
          expiryDateMillis = it.expiryDate,
          purchasePricePaise = it.purchasePricePaise,
          sellingPricePaise = it.sellingPricePaise,
          mrpPaise = it.mrpPaise,
          availableQtyMilli = it.availableQtyMilli,
          isActive = it.isActive,
          createdAtMillis = it.createdAt,
        )
      }
    }
  }

  override suspend fun markLowStockReviewed(productId: Long): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      productDao.markLowStockReviewed(productId, now)
      auditService.log(
        entityType = "products",
        entityId = productId,
        operationType = "REVIEW_LOW_STOCK",
        summary = "Marked low stock alert reviewed for product #$productId",
        timestampMillis = now,
      )
    }
  }

  override suspend fun deleteProduct(productId: Long, reason: String?): AppResult<Unit> {
    val existing = productDao.getProductById(productId)
      ?: return AppResult.Failure(AppError.ValidationError("Product not found"))

    val salesRefs = productDao.countSalesReferences(productId)
    val purchaseRefs = productDao.countPurchaseReferences(productId)
    val movementRefs = productDao.countStockMovementReferences(productId)
    if (salesRefs > 0 || purchaseRefs > 0 || movementRefs > 0) {
      return AppResult.Failure(
        AppError.ValidationError(
          "Cannot delete '${existing.productName}' because it is referenced by invoices, purchases, or stock movements. Deactivate it instead."
        )
      )
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      productDao.softDeleteProduct(productId, now)
      auditService.recordSoftDelete(
        entityType = "products",
        entityId = productId,
        snapshotJson = "{\"id\":$productId,\"name\":\"${existing.productName.replace("\"", "'")}\"}",
        reason = reason,
        deletedAtMillis = now,
      )
      auditService.log(
        entityType = "products",
        entityId = productId,
        operationType = "DELETE_PRODUCT",
        previousValue = existing.productName,
        summary = "Soft-deleted unreferenced product '${existing.productName}'",
        timestampMillis = now,
      )
    }
  }

  override suspend fun restoreDeletedProduct(productId: Long): AppResult<Product> {
    return databaseService.runInTransaction {
      val existing =
        productDao.getProductByIdIncludingDeleted(productId)
          ?: throw IllegalArgumentException("Product not found")
      val now = System.currentTimeMillis()
      productDao.restoreDeletedProduct(productId, now)
      database.inventoryAndSystemDao().removeDeletedRecordSnapshot("products", productId)
      auditService.log(
        entityType = "products",
        entityId = productId,
        operationType = "RESTORE_PRODUCT",
        summary = "Restored deleted product '${existing.productName}'",
        timestampMillis = now,
      )
      productDao.getProductById(productId)!!.toDomain()
    }
  }

  override suspend fun createCategory(name: String, description: String?): AppResult<ProductCategory> {
    val clean = name.trim()
    if (clean.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Category name is required"))
    }
    if (productDao.getCategoryByNameIgnoreCase(clean) != null) {
      return AppResult.Failure(AppError.ValidationError("Category '$clean' already exists"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        ProductCategoryEntity(
          name = clean,
          description = description?.trim()?.takeIf { it.isNotEmpty() },
          createdAt = now,
          updatedAt = now,
        )
      val id = productDao.insertCategory(entity)
      ProductCategory(id, entity.name, entity.description, now, now)
    }
  }

  override suspend fun updateCategory(
    categoryId: Long,
    name: String,
    description: String?,
  ): AppResult<ProductCategory> {
    val clean = name.trim()
    if (clean.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Category name is required"))
    }
    return databaseService.runInTransaction {
      val existing =
        productDao.getCategoryById(categoryId)
          ?: throw IllegalArgumentException("Category not found")
      val dup = productDao.getCategoryByNameIgnoreCase(clean)
      require(dup == null || dup.id == categoryId) { "Category '$clean' already exists" }
      val now = System.currentTimeMillis()
      val updated =
        existing.copy(
          name = clean,
          description = description?.trim()?.takeIf { it.isNotEmpty() },
          updatedAt = now,
        )
      productDao.updateCategory(updated)
      ProductCategory(updated.id, updated.name, updated.description, updated.createdAt, updated.updatedAt)
    }
  }

  override suspend fun deleteCategory(categoryId: Long, reassignToCategoryId: Long?): AppResult<Unit> {
    if (reassignToCategoryId == categoryId) {
      return AppResult.Failure(AppError.ValidationError("Cannot reassign category to itself"))
    }
    return databaseService.runInTransaction {
      val existing =
        productDao.getCategoryById(categoryId)
          ?: throw IllegalArgumentException("Category not found")
      if (reassignToCategoryId != null) {
        require(productDao.getCategoryById(reassignToCategoryId) != null) {
          "Target category not found"
        }
      }
      val now = System.currentTimeMillis()
      productDao.reassignProductCategory(categoryId, reassignToCategoryId, now)
      productDao.deleteCategoryById(categoryId)
      auditService.log(
        entityType = "product_categories",
        entityId = categoryId,
        operationType = "DELETE_CATEGORY",
        previousValue = existing.name,
        summary = "Deleted category '${existing.name}' (reassigned to ${reassignToCategoryId ?: "Uncategorized"})",
        timestampMillis = now,
      )
    }
  }

  override suspend fun getCategoriesWithStats(): AppResult<List<CategoryWithStats>> {
    return runDatabaseSafely {
      productDao.getCategoriesWithStats().map {
        CategoryWithStats(
          category = ProductCategory(it.id, it.name, it.description, it.createdAt, it.updatedAt),
          productCount = it.productCount,
          totalStockMilli = it.totalStockMilli,
          totalStockValuePaise = it.totalStockValuePaise,
        )
      }
    }
  }

  override fun observeCategories(): Flow<List<ProductCategory>> {
    return productDao.observeCategories().map { list ->
      list.map { ProductCategory(it.id, it.name, it.description, it.createdAt, it.updatedAt) }
    }
  }

  override suspend fun createUnit(name: String, shortName: String): AppResult<ProductUnit> {
    val cleanName = name.trim()
    val cleanShort = shortName.trim().uppercase()
    if (cleanName.isEmpty() || cleanShort.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Unit name and short name are required"))
    }
    if (productDao.getUnitByShortNameIgnoreCase(cleanShort) != null) {
      return AppResult.Failure(AppError.ValidationError("Unit '$cleanShort' already exists"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity = ProductUnitEntity(name = cleanName, shortName = cleanShort, isCustom = true, createdAt = now)
      val id = productDao.insertUnit(entity)
      ProductUnit(id, cleanName, cleanShort, isCustom = true, createdAtMillis = now)
    }
  }

  override suspend fun updateUnit(unitId: Long, name: String, shortName: String): AppResult<ProductUnit> {
    val cleanName = name.trim()
    val cleanShort = shortName.trim().uppercase()
    if (cleanName.isEmpty() || cleanShort.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Unit name and short name are required"))
    }
    return databaseService.runInTransaction {
      val existing = productDao.getUnitById(unitId) ?: throw IllegalArgumentException("Unit not found")
      val dup = productDao.getUnitByShortNameIgnoreCase(cleanShort)
      require(dup == null || dup.id == unitId) { "Unit '$cleanShort' already exists" }
      val updated = existing.copy(name = cleanName, shortName = cleanShort)
      productDao.updateUnit(updated)
      ProductUnit(updated.id, updated.name, updated.shortName, updated.isCustom, updated.createdAt)
    }
  }

  override suspend fun deleteCustomUnit(unitId: Long): AppResult<Unit> {
    val existing = productDao.getUnitById(unitId)
      ?: return AppResult.Failure(AppError.ValidationError("Unit not found"))
    if (!existing.isCustom) {
      return AppResult.Failure(AppError.ValidationError("Default system units cannot be deleted"))
    }
    if (productDao.countProductsUsingUnit(unitId) > 0) {
      return AppResult.Failure(
        AppError.ValidationError("Cannot delete unit '${existing.shortName}' while products use it")
      )
    }
    return databaseService.runInTransaction {
      productDao.deleteCustomUnitById(unitId)
    }
  }

  override fun observeUnits(): Flow<List<ProductUnit>> {
    return productDao.observeUnits().map { list ->
      list.map { ProductUnit(it.id, it.name, it.shortName, it.isCustom, it.createdAt) }
    }
  }

  override suspend fun addUnitConversion(
    conversion: ProductUnitConversion
  ): AppResult<ProductUnitConversion> {
    if (conversion.conversionFactorMilli <= 0L) {
      return AppResult.Failure(AppError.ValidationError("Conversion factor must be positive"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        ProductUnitConversionEntity(
          productId = conversion.productId,
          fromUnitId = conversion.fromUnitId,
          toUnitId = conversion.toUnitId,
          conversionFactorMilli = conversion.conversionFactorMilli,
          createdAt = now,
        )
      val id = productDao.insertUnitConversion(entity)
      conversion.copy(id = id, createdAtMillis = now)
    }
  }

  override suspend fun getUnitConversions(productId: Long): AppResult<List<ProductUnitConversion>> {
    return runDatabaseSafely {
      productDao.getUnitConversions(productId).map {
        ProductUnitConversion(
          id = it.id,
          productId = it.productId,
          fromUnitId = it.fromUnitId,
          toUnitId = it.toUnitId,
          conversionFactorMilli = it.conversionFactorMilli,
          createdAtMillis = it.createdAt,
        )
      }
    }
  }

  override suspend fun deleteUnitConversion(conversionId: Long): AppResult<Unit> {
    return databaseService.runInTransaction {
      productDao.deleteUnitConversionById(conversionId)
    }
  }

  override suspend fun addBarcode(barcode: ProductBarcode): AppResult<ProductBarcode> {
    val clean = barcode.barcode.trim()
    if (clean.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Barcode cannot be blank"))
    }
    if (productDao.findByBarcode(clean) != null) {
      return AppResult.Failure(AppError.ValidationError("Barcode '$clean' is already in use"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        ProductBarcodeEntity(
          productId = barcode.productId,
          barcode = clean,
          label = barcode.label,
          isPrimary = barcode.isPrimary,
          createdAt = now,
        )
      val id = productDao.insertBarcode(entity)
      if (barcode.isPrimary) {
        val prod = productDao.getProductById(barcode.productId)
        if (prod != null) {
          productDao.updateProduct(prod.copy(barcode = clean, updatedAt = now))
        }
        productDao.markPrimaryBarcode(barcode.productId, id)
      }
      barcode.copy(id = id, barcode = clean, createdAtMillis = now)
    }
  }

  override suspend fun getBarcodes(productId: Long): AppResult<List<ProductBarcode>> {
    return runDatabaseSafely {
      productDao.getBarcodesForProduct(productId).map {
        ProductBarcode(it.id, it.productId, it.barcode, it.label, it.isPrimary, it.createdAt)
      }
    }
  }

  override suspend fun deleteBarcode(barcodeId: Long): AppResult<Unit> {
    return databaseService.runInTransaction {
      productDao.deleteBarcodeById(barcodeId)
    }
  }

  override suspend fun setPrimaryBarcode(productId: Long, barcodeId: Long): AppResult<Unit> {
    return databaseService.runInTransaction {
      val barcodes = productDao.getBarcodesForProduct(productId)
      val target = barcodes.firstOrNull { it.id == barcodeId }
        ?: throw IllegalArgumentException("Barcode not found for product")
      val prod = productDao.getProductById(productId)
        ?: throw IllegalArgumentException("Product not found")
      val now = System.currentTimeMillis()
      productDao.markPrimaryBarcode(productId, barcodeId)
      productDao.updateProduct(prod.copy(barcode = target.barcode, updatedAt = now))
    }
  }

  override suspend fun addPrice(price: ProductPrice): AppResult<ProductPrice> {
    if (price.pricePaise < 0L) {
      return AppResult.Failure(AppError.ValidationError("Price cannot be negative"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        ProductPriceEntity(
          productId = price.productId,
          priceTier = price.priceTier.name,
          unitId = price.unitId,
          pricePaise = price.pricePaise,
          minQtyMilli = price.minQtyMilli,
          isActive = price.isActive,
          createdAt = now,
          updatedAt = now,
        )
      val id = productDao.insertPrice(entity)
      price.copy(id = id, createdAtMillis = now, updatedAtMillis = now)
    }
  }

  override suspend fun replacePrices(
    productId: Long,
    prices: List<ProductPrice>,
  ): AppResult<List<ProductPrice>> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      productDao.deleteAllPricesForProduct(productId)
      prices.map { price ->
        require(price.pricePaise >= 0L) { "Price cannot be negative" }
        val id =
          productDao.insertPrice(
            ProductPriceEntity(
              productId = productId,
              priceTier = price.priceTier.name,
              unitId = price.unitId,
              pricePaise = price.pricePaise,
              minQtyMilli = price.minQtyMilli,
              isActive = price.isActive,
              createdAt = now,
              updatedAt = now,
            )
          )
        price.copy(id = id, productId = productId, createdAtMillis = now, updatedAtMillis = now)
      }
    }
  }

  override suspend fun getPrices(productId: Long): AppResult<List<ProductPrice>> {
    return runDatabaseSafely {
      productDao.getPricesForProduct(productId).map {
        ProductPrice(
          id = it.id,
          productId = it.productId,
          priceTier = PriceTier.valueOf(it.priceTier),
          unitId = it.unitId,
          pricePaise = it.pricePaise,
          minQtyMilli = it.minQtyMilli,
          isActive = it.isActive,
          createdAtMillis = it.createdAt,
          updatedAtMillis = it.updatedAt,
        )
      }
    }
  }

  override suspend fun addBatch(batch: ProductBatch): AppResult<ProductBatch> {
    if (batch.batchNumber.isBlank()) {
      return AppResult.Failure(AppError.ValidationError("Batch number is required"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        ProductBatchEntity(
          productId = batch.productId,
          batchNumber = batch.batchNumber.trim(),
          mfgDate = batch.mfgDateMillis,
          expiryDate = batch.expiryDateMillis,
          purchasePricePaise = batch.purchasePricePaise,
          sellingPricePaise = batch.sellingPricePaise,
          mrpPaise = batch.mrpPaise,
          availableQtyMilli = batch.availableQtyMilli,
          isActive = batch.isActive,
          createdAt = now,
        )
      val id = productDao.insertBatch(entity)
      batch.copy(id = id, batchNumber = entity.batchNumber, createdAtMillis = now)
    }
  }

  override suspend fun getBatches(productId: Long): AppResult<List<ProductBatch>> {
    return runDatabaseSafely {
      productDao.getBatchesForProduct(productId).map {
        ProductBatch(
          id = it.id,
          productId = it.productId,
          batchNumber = it.batchNumber,
          mfgDateMillis = it.mfgDate,
          expiryDateMillis = it.expiryDate,
          purchasePricePaise = it.purchasePricePaise,
          sellingPricePaise = it.sellingPricePaise,
          mrpPaise = it.mrpPaise,
          availableQtyMilli = it.availableQtyMilli,
          isActive = it.isActive,
          createdAtMillis = it.createdAt,
        )
      }
    }
  }

  private fun ProductEntity.toDomain(): Product {
    return Product(
      id = id,
      productName = productName,
      sku = sku,
      barcode = barcode,
      categoryId = categoryId,
      description = description,
      brand = brand,
      hsnCode = hsnCode,
      imageUri = imageUri,
      unitId = unitId,
      purchasePricePaise = purchasePricePaise,
      sellingPricePaise = sellingPricePaise,
      mrpPaise = mrpPaise,
      gstRateBps = gstRateBps,
      isTaxInclusive = isTaxInclusive,
      openingStockMilli = openingStockMilli,
      currentStockMilli = currentStockMilli,
      minimumStockMilli = minimumStockMilli,
      maximumStockMilli = maximumStockMilli,
      trackInventory = trackInventory,
      trackExpiry = trackExpiry,
      lowStockReviewedAtMillis = lowStockReviewedAt,
      isActive = isActive,
      isDeleted = isDeleted,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )
  }
}

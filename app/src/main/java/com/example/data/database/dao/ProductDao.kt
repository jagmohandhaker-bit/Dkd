package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.database.entities.ProductBarcodeEntity
import com.example.data.database.entities.ProductBatchEntity
import com.example.data.database.entities.ProductCategoryEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.ProductPriceEntity
import com.example.data.database.entities.ProductUnitConversionEntity
import com.example.data.database.entities.ProductUnitEntity
import kotlinx.coroutines.flow.Flow

data class CategoryStatTuple(
  val id: Long,
  val name: String,
  val description: String?,
  val createdAt: Long,
  val updatedAt: Long,
  val productCount: Int,
  val totalStockMilli: Long,
  val totalStockValuePaise: Long,
)

@Dao
interface ProductDao {
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertProduct(product: ProductEntity): Long

  @Update suspend fun updateProduct(product: ProductEntity)

  @Query("SELECT * FROM products WHERE id = :id AND is_deleted = 0 LIMIT 1")
  suspend fun getProductById(id: Long): ProductEntity?

  @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
  suspend fun getProductByIdIncludingDeleted(id: Long): ProductEntity?

  @Query("SELECT * FROM products WHERE sku = :sku AND is_deleted = 0 LIMIT 1")
  suspend fun getProductBySku(sku: String): ProductEntity?

  @Query("SELECT * FROM products WHERE LOWER(product_name) = LOWER(:name) AND is_deleted = 0 LIMIT 1")
  suspend fun getProductByNameIgnoreCase(name: String): ProductEntity?

  @Query(
    """
    SELECT p.* FROM products p
    LEFT JOIN product_barcodes pb ON pb.product_id = p.id
    WHERE p.is_deleted = 0 AND (p.barcode = :barcode OR pb.barcode = :barcode)
    LIMIT 1
    """
  )
  suspend fun findByBarcode(barcode: String): ProductEntity?

  @Query(
    """
    SELECT * FROM products
    WHERE is_deleted = 0
      AND (:query = '' OR product_name LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%' OR barcode LIKE '%' || :query || '%' OR brand LIKE '%' || :query || '%')
    ORDER BY product_name ASC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchProductsPaged(query: String, limit: Int, offset: Int): List<ProductEntity>

  @Query(
    """
    SELECT COUNT(*) FROM products
    WHERE is_deleted = 0
      AND (:query = '' OR product_name LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%' OR barcode LIKE '%' || :query || '%' OR brand LIKE '%' || :query || '%')
    """
  )
  suspend fun countProducts(query: String): Int

  @Query(
    """
    SELECT * FROM products
    WHERE (:includeDeleted = 1 OR is_deleted = 0)
      AND (:onlyDeleted = 0 OR is_deleted = 1)
      AND (:categoryId IS NULL OR category_id = :categoryId)
      AND (:query = '' OR product_name LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%' OR barcode LIKE '%' || :query || '%' OR brand LIKE '%' || :query || '%')
      AND (
        :stockFilter = 'ALL'
        OR (:stockFilter = 'IN_STOCK' AND is_active = 1 AND current_stock_milli > minimum_stock_milli)
        OR (:stockFilter = 'LOW_STOCK' AND is_active = 1 AND track_inventory = 1 AND current_stock_milli > 0 AND current_stock_milli <= minimum_stock_milli)
        OR (:stockFilter = 'OUT_OF_STOCK' AND is_active = 1 AND track_inventory = 1 AND current_stock_milli <= 0)
        OR (:stockFilter = 'INACTIVE' AND is_active = 0 AND is_deleted = 0)
        OR (:stockFilter = 'DELETED' AND is_deleted = 1)
      )
    ORDER BY
      CASE WHEN :sortOrder = 'NAME_ASC' THEN product_name END ASC,
      CASE WHEN :sortOrder = 'PRICE_ASC' THEN selling_price_paise END ASC,
      CASE WHEN :sortOrder = 'PRICE_DESC' THEN selling_price_paise END DESC,
      CASE WHEN :sortOrder = 'STOCK_ASC' THEN current_stock_milli END ASC,
      CASE WHEN :sortOrder = 'STOCK_DESC' THEN current_stock_milli END DESC,
      product_name ASC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchProductsFilteredPaged(
    query: String,
    categoryId: Long?,
    stockFilter: String,
    sortOrder: String,
    includeDeleted: Boolean,
    onlyDeleted: Boolean,
    limit: Int,
    offset: Int,
  ): List<ProductEntity>

  @Query(
    """
    SELECT COUNT(*) FROM products
    WHERE (:includeDeleted = 1 OR is_deleted = 0)
      AND (:onlyDeleted = 0 OR is_deleted = 1)
      AND (:categoryId IS NULL OR category_id = :categoryId)
      AND (:query = '' OR product_name LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%' OR barcode LIKE '%' || :query || '%' OR brand LIKE '%' || :query || '%')
      AND (
        :stockFilter = 'ALL'
        OR (:stockFilter = 'IN_STOCK' AND is_active = 1 AND current_stock_milli > minimum_stock_milli)
        OR (:stockFilter = 'LOW_STOCK' AND is_active = 1 AND track_inventory = 1 AND current_stock_milli > 0 AND current_stock_milli <= minimum_stock_milli)
        OR (:stockFilter = 'OUT_OF_STOCK' AND is_active = 1 AND track_inventory = 1 AND current_stock_milli <= 0)
        OR (:stockFilter = 'INACTIVE' AND is_active = 0 AND is_deleted = 0)
        OR (:stockFilter = 'DELETED' AND is_deleted = 1)
      )
    """
  )
  suspend fun countProductsFiltered(
    query: String,
    categoryId: Long?,
    stockFilter: String,
    includeDeleted: Boolean,
    onlyDeleted: Boolean,
  ): Int

  @Query("SELECT * FROM products WHERE (:includeDeleted = 1 OR is_deleted = 0) ORDER BY product_name ASC")
  suspend fun getAllProducts(includeDeleted: Boolean = false): List<ProductEntity>

  @Query(
    """
    SELECT * FROM products
    WHERE is_deleted = 0 AND is_active = 1 AND track_inventory = 1
      AND current_stock_milli <= minimum_stock_milli
    ORDER BY current_stock_milli ASC, product_name ASC
    """
  )
  suspend fun getLowAndOutOfStockProducts(): List<ProductEntity>

  @Query("UPDATE products SET low_stock_reviewed_at = :reviewedAt, updated_at = :reviewedAt WHERE id = :productId")
  suspend fun markLowStockReviewed(productId: Long, reviewedAt: Long)

  @Query(
    "UPDATE products SET current_stock_milli = :newStockMilli, updated_at = :updatedAt WHERE id = :productId"
  )
  suspend fun updateCurrentStock(productId: Long, newStockMilli: Long, updatedAt: Long)

  @Query("UPDATE products SET is_deleted = 1, is_active = 0, deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :productId")
  suspend fun softDeleteProduct(productId: Long, deletedAt: Long)

  @Query("UPDATE products SET is_deleted = 0, is_active = 1, deleted_at = NULL, updated_at = :restoredAt WHERE id = :productId")
  suspend fun restoreDeletedProduct(productId: Long, restoredAt: Long)

  @Query("SELECT COUNT(*) FROM sales_invoice_items WHERE product_id = :productId")
  suspend fun countSalesReferences(productId: Long): Int

  @Query("SELECT COUNT(*) FROM purchase_invoice_items WHERE product_id = :productId")
  suspend fun countPurchaseReferences(productId: Long): Int

  @Query("SELECT COUNT(*) FROM stock_movements WHERE product_id = :productId")
  suspend fun countStockMovementReferences(productId: Long): Int

  // Categories
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCategory(category: ProductCategoryEntity): Long

  @Update suspend fun updateCategory(category: ProductCategoryEntity)

  @Query("SELECT * FROM product_categories WHERE id = :id LIMIT 1")
  suspend fun getCategoryById(id: Long): ProductCategoryEntity?

  @Query("SELECT * FROM product_categories WHERE LOWER(name) = LOWER(:name) LIMIT 1")
  suspend fun getCategoryByNameIgnoreCase(name: String): ProductCategoryEntity?

  @Query("SELECT * FROM product_categories ORDER BY name ASC")
  fun observeCategories(): Flow<List<ProductCategoryEntity>>

  @Query("SELECT * FROM product_categories ORDER BY name ASC")
  suspend fun getAllCategories(): List<ProductCategoryEntity>

  @Query("UPDATE products SET category_id = :toCategoryId, updated_at = :updatedAt WHERE category_id = :fromCategoryId")
  suspend fun reassignProductCategory(fromCategoryId: Long, toCategoryId: Long?, updatedAt: Long)

  @Query("DELETE FROM product_categories WHERE id = :categoryId")
  suspend fun deleteCategoryById(categoryId: Long)

  @Query(
    """
    SELECT c.id, c.name, c.description, c.created_at AS createdAt, c.updated_at AS updatedAt,
           COUNT(p.id) AS productCount,
           COALESCE(SUM(p.current_stock_milli), 0) AS totalStockMilli,
           COALESCE(SUM((p.current_stock_milli * p.purchase_price_paise) / 1000), 0) AS totalStockValuePaise
    FROM product_categories c
    LEFT JOIN products p ON p.category_id = c.id AND p.is_deleted = 0
    GROUP BY c.id
    ORDER BY c.name ASC
    """
  )
  suspend fun getCategoriesWithStats(): List<CategoryStatTuple>

  // Units & Conversions
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertUnit(unit: ProductUnitEntity): Long

  @Update suspend fun updateUnit(unit: ProductUnitEntity)

  @Query("SELECT * FROM product_units WHERE id = :id LIMIT 1")
  suspend fun getUnitById(id: Long): ProductUnitEntity?

  @Query("SELECT * FROM product_units WHERE LOWER(short_name) = LOWER(:shortName) LIMIT 1")
  suspend fun getUnitByShortNameIgnoreCase(shortName: String): ProductUnitEntity?

  @Query("SELECT * FROM product_units ORDER BY is_custom ASC, name ASC")
  fun observeUnits(): Flow<List<ProductUnitEntity>>

  @Query("SELECT * FROM product_units ORDER BY is_custom ASC, name ASC")
  suspend fun getAllUnits(): List<ProductUnitEntity>

  @Query("SELECT COUNT(*) FROM products WHERE unit_id = :unitId AND is_deleted = 0")
  suspend fun countProductsUsingUnit(unitId: Long): Int

  @Query("DELETE FROM product_units WHERE id = :unitId AND is_custom = 1")
  suspend fun deleteCustomUnitById(unitId: Long): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertUnitConversion(conversion: ProductUnitConversionEntity): Long

  @Query("SELECT * FROM product_unit_conversions WHERE product_id = :productId")
  suspend fun getUnitConversions(productId: Long): List<ProductUnitConversionEntity>

  @Query("DELETE FROM product_unit_conversions WHERE id = :conversionId")
  suspend fun deleteUnitConversionById(conversionId: Long)

  // Barcodes, Prices, Batches
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertBarcode(barcode: ProductBarcodeEntity): Long

  @Query("SELECT * FROM product_barcodes WHERE product_id = :productId ORDER BY is_primary DESC, id ASC")
  suspend fun getBarcodesForProduct(productId: Long): List<ProductBarcodeEntity>

  @Query("SELECT * FROM product_barcodes ORDER BY product_id ASC, is_primary DESC")
  suspend fun getAllBarcodes(): List<ProductBarcodeEntity>

  @Query("DELETE FROM product_barcodes WHERE id = :barcodeId")
  suspend fun deleteBarcodeById(barcodeId: Long)

  @Query("UPDATE product_barcodes SET is_primary = (id = :barcodeId) WHERE product_id = :productId")
  suspend fun markPrimaryBarcode(productId: Long, barcodeId: Long)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPrice(price: ProductPriceEntity): Long

  @Query("SELECT * FROM product_prices WHERE product_id = :productId AND is_active = 1")
  suspend fun getPricesForProduct(productId: Long): List<ProductPriceEntity>

  @Query("DELETE FROM product_prices WHERE product_id = :productId")
  suspend fun deleteAllPricesForProduct(productId: Long)

  @Query("DELETE FROM product_prices WHERE id = :priceId")
  suspend fun deletePriceById(priceId: Long)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertBatch(batch: ProductBatchEntity): Long

  @Query("SELECT * FROM product_batches WHERE id = :batchId LIMIT 1")
  suspend fun getBatchById(batchId: Long): ProductBatchEntity?

  @Query("UPDATE product_batches SET available_qty_milli = :newQtyMilli WHERE id = :batchId")
  suspend fun updateBatchAvailableQty(batchId: Long, newQtyMilli: Long)

  @Query("SELECT * FROM product_batches WHERE product_id = :productId AND is_active = 1 ORDER BY expiry_date ASC")
  suspend fun getBatchesForProduct(productId: Long): List<ProductBatchEntity>

  @Query(
    """
    SELECT * FROM product_batches
    WHERE is_active = 1 AND available_qty_milli > 0
      AND expiry_date IS NOT NULL AND expiry_date <= :cutoffMillis
    ORDER BY expiry_date ASC
    """
  )
  suspend fun getExpiringBatches(cutoffMillis: Long): List<ProductBatchEntity>
}

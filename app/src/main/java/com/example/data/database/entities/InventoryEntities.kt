package com.example.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "product_categories",
  indices = [Index(value = ["name"], unique = true)],
)
data class ProductCategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "name") val name: String,
  @ColumnInfo(name = "description") val description: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "product_units",
  indices = [Index(value = ["short_name"], unique = true)],
)
data class ProductUnitEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "name") val name: String,
  @ColumnInfo(name = "short_name") val shortName: String,
  @ColumnInfo(name = "is_custom") val isCustom: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "products",
  foreignKeys =
    [
      ForeignKey(
        entity = ProductCategoryEntity::class,
        parentColumns = ["id"],
        childColumns = ["category_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
      ForeignKey(
        entity = ProductUnitEntity::class,
        parentColumns = ["id"],
        childColumns = ["unit_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices =
    [
      Index(value = ["sku"], unique = true),
      Index(value = ["barcode"], unique = true),
      Index(value = ["category_id"]),
      Index(value = ["unit_id"]),
      Index(value = ["product_name"]),
      Index(value = ["is_deleted", "is_active"]),
    ],
)
data class ProductEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "product_name") val productName: String,
  @ColumnInfo(name = "sku") val sku: String? = null,
  @ColumnInfo(name = "barcode") val barcode: String? = null,
  @ColumnInfo(name = "category_id") val categoryId: Long? = null,
  @ColumnInfo(name = "description") val description: String? = null,
  @ColumnInfo(name = "brand") val brand: String? = null,
  @ColumnInfo(name = "hsn_code") val hsnCode: String? = null,
  @ColumnInfo(name = "image_uri") val imageUri: String? = null,
  @ColumnInfo(name = "unit_id") val unitId: Long? = null,
  @ColumnInfo(name = "purchase_price_paise") val purchasePricePaise: Long = 0L,
  @ColumnInfo(name = "selling_price_paise") val sellingPricePaise: Long = 0L,
  @ColumnInfo(name = "mrp_paise") val mrpPaise: Long = 0L,
  @ColumnInfo(name = "gst_rate_bps") val gstRateBps: Int = 0,
  @ColumnInfo(name = "is_tax_inclusive") val isTaxInclusive: Boolean = false,
  @ColumnInfo(name = "opening_stock_milli") val openingStockMilli: Long = 0L,
  @ColumnInfo(name = "current_stock_milli") val currentStockMilli: Long = 0L,
  @ColumnInfo(name = "minimum_stock_milli") val minimumStockMilli: Long = 0L,
  @ColumnInfo(name = "maximum_stock_milli") val maximumStockMilli: Long = 0L,
  @ColumnInfo(name = "track_inventory") val trackInventory: Boolean = true,
  @ColumnInfo(name = "track_expiry") val trackExpiry: Boolean = false,
  @ColumnInfo(name = "low_stock_reviewed_at") val lowStockReviewedAt: Long? = null,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
  @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "product_unit_conversions",
  foreignKeys =
    [
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = ProductUnitEntity::class,
        parentColumns = ["id"],
        childColumns = ["from_unit_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
        entity = ProductUnitEntity::class,
        parentColumns = ["id"],
        childColumns = ["to_unit_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
    ],
  indices =
    [
      Index(value = ["product_id"]),
      Index(value = ["from_unit_id"]),
      Index(value = ["to_unit_id"]),
    ],
)
data class ProductUnitConversionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "product_id") val productId: Long,
  @ColumnInfo(name = "from_unit_id") val fromUnitId: Long,
  @ColumnInfo(name = "to_unit_id") val toUnitId: Long,
  @ColumnInfo(name = "conversion_factor_milli") val conversionFactorMilli: Long,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "product_barcodes",
  foreignKeys =
    [
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["product_id"]), Index(value = ["barcode"], unique = true)],
)
data class ProductBarcodeEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "product_id") val productId: Long,
  @ColumnInfo(name = "barcode") val barcode: String,
  @ColumnInfo(name = "label") val label: String? = null,
  @ColumnInfo(name = "is_primary") val isPrimary: Boolean = false,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "product_prices",
  foreignKeys =
    [
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = ProductUnitEntity::class,
        parentColumns = ["id"],
        childColumns = ["unit_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices = [Index(value = ["product_id"]), Index(value = ["unit_id"])],
)
data class ProductPriceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "product_id") val productId: Long,
  @ColumnInfo(name = "price_tier") val priceTier: String,
  @ColumnInfo(name = "unit_id") val unitId: Long? = null,
  @ColumnInfo(name = "price_paise") val pricePaise: Long,
  @ColumnInfo(name = "min_qty_milli") val minQtyMilli: Long = 1000L,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "product_batches",
  foreignKeys =
    [
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices =
    [
      Index(value = ["product_id", "batch_number"], unique = true),
      Index(value = ["expiry_date"]),
    ],
)
data class ProductBatchEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "product_id") val productId: Long,
  @ColumnInfo(name = "batch_number") val batchNumber: String,
  @ColumnInfo(name = "mfg_date") val mfgDate: Long? = null,
  @ColumnInfo(name = "expiry_date") val expiryDate: Long? = null,
  @ColumnInfo(name = "purchase_price_paise") val purchasePricePaise: Long = 0L,
  @ColumnInfo(name = "selling_price_paise") val sellingPricePaise: Long = 0L,
  @ColumnInfo(name = "mrp_paise") val mrpPaise: Long = 0L,
  @ColumnInfo(name = "available_qty_milli") val availableQtyMilli: Long = 0L,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "stock_locations",
  indices = [Index(value = ["code"], unique = true)],
)
data class StockLocationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "name") val name: String,
  @ColumnInfo(name = "code") val code: String,
  @ColumnInfo(name = "is_default") val isDefault: Boolean = false,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "stock_movements",
  foreignKeys =
    [
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
        entity = ProductBatchEntity::class,
        parentColumns = ["id"],
        childColumns = ["batch_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
      ForeignKey(
        entity = StockLocationEntity::class,
        parentColumns = ["id"],
        childColumns = ["location_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices =
    [
      Index(value = ["product_id"]),
      Index(value = ["batch_id"]),
      Index(value = ["location_id"]),
      Index(value = ["movement_date"]),
      Index(value = ["idempotency_key"], unique = true),
    ],
)
data class StockMovementEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "product_id") val productId: Long,
  @ColumnInfo(name = "batch_id") val batchId: Long? = null,
  @ColumnInfo(name = "location_id") val locationId: Long? = null,
  @ColumnInfo(name = "movement_type") val movementType: String,
  @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
  @ColumnInfo(name = "previous_stock_milli") val previousStockMilli: Long,
  @ColumnInfo(name = "new_stock_milli") val newStockMilli: Long,
  @ColumnInfo(name = "reference_type") val referenceType: String? = null,
  @ColumnInfo(name = "reference_id") val referenceId: Long? = null,
  @ColumnInfo(name = "reference_number") val referenceNumber: String? = null,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
  @ColumnInfo(name = "movement_date") val movementDate: Long,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "stock_adjustments",
  foreignKeys =
    [
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
        entity = StockLocationEntity::class,
        parentColumns = ["id"],
        childColumns = ["location_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices =
    [
      Index(value = ["adjustment_number"], unique = true),
      Index(value = ["product_id"]),
      Index(value = ["location_id"]),
      Index(value = ["adjustment_date"]),
    ],
)
data class StockAdjustmentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "adjustment_number") val adjustmentNumber: String,
  @ColumnInfo(name = "product_id") val productId: Long,
  @ColumnInfo(name = "location_id") val locationId: Long? = null,
  @ColumnInfo(name = "adjustment_type") val adjustmentType: String,
  @ColumnInfo(name = "quantity_delta_milli") val quantityDeltaMilli: Long,
  @ColumnInfo(name = "reason") val reason: String? = null,
  @ColumnInfo(name = "adjustment_date") val adjustmentDate: Long,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "stock_opening_balances",
  foreignKeys =
    [
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = StockLocationEntity::class,
        parentColumns = ["id"],
        childColumns = ["location_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices = [Index(value = ["product_id"]), Index(value = ["location_id"])],
)
data class StockOpeningBalanceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "product_id") val productId: Long,
  @ColumnInfo(name = "location_id") val locationId: Long? = null,
  @ColumnInfo(name = "opening_qty_milli") val openingQtyMilli: Long,
  @ColumnInfo(name = "unit_cost_paise") val unitCostPaise: Long = 0L,
  @ColumnInfo(name = "as_of_date") val asOfDate: Long,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

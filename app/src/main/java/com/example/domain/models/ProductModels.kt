package com.example.domain.models

data class Product(
  val id: Long = 0L,
  val productName: String,
  val sku: String? = null,
  val barcode: String? = null,
  val categoryId: Long? = null,
  val description: String? = null,
  val brand: String? = null,
  val hsnCode: String? = null,
  val imageUri: String? = null,
  val unitId: Long? = null,
  val purchasePricePaise: Long = 0L,
  val sellingPricePaise: Long = 0L,
  val mrpPaise: Long = 0L,
  val gstRateBps: Int = 0,
  val isTaxInclusive: Boolean = false,
  val openingStockMilli: Long = 0L,
  val currentStockMilli: Long = 0L,
  val minimumStockMilli: Long = 0L,
  val maximumStockMilli: Long = 0L,
  val trackInventory: Boolean = true,
  val trackExpiry: Boolean = false,
  val lowStockReviewedAtMillis: Long? = null,
  val isActive: Boolean = true,
  val isDeleted: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class ProductCategory(
  val id: Long = 0L,
  val name: String,
  val description: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class ProductUnit(
  val id: Long = 0L,
  val name: String,
  val shortName: String,
  val isCustom: Boolean = true,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ProductUnitConversion(
  val id: Long = 0L,
  val productId: Long,
  val fromUnitId: Long,
  val toUnitId: Long,
  val conversionFactorMilli: Long,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ProductBarcode(
  val id: Long = 0L,
  val productId: Long,
  val barcode: String,
  val label: String? = null,
  val isPrimary: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ProductPrice(
  val id: Long = 0L,
  val productId: Long,
  val priceTier: PriceTier,
  val unitId: Long? = null,
  val pricePaise: Long,
  val minQtyMilli: Long = 1000L,
  val isActive: Boolean = true,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class ProductBatch(
  val id: Long = 0L,
  val productId: Long,
  val batchNumber: String,
  val mfgDateMillis: Long? = null,
  val expiryDateMillis: Long? = null,
  val purchasePricePaise: Long = 0L,
  val sellingPricePaise: Long = 0L,
  val mrpPaise: Long = 0L,
  val availableQtyMilli: Long = 0L,
  val isActive: Boolean = true,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

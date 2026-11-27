package com.example.data.services

import com.example.data.database.DkdDatabase
import com.example.data.database.entities.StockMovementEntity
import com.example.domain.models.StockMovement
import com.example.domain.models.StockMovementType

data class StockMovementRequest(
  val productId: Long,
  val batchId: Long? = null,
  val locationId: Long? = null,
  val movementType: StockMovementType,
  val quantityMilli: Long,
  val referenceType: String? = null,
  val referenceId: Long? = null,
  val referenceNumber: String? = null,
  val idempotencyKey: String? = null,
  val movementDateMillis: Long = System.currentTimeMillis(),
  val notes: String? = null,
)

/**
 * Atomic inventory stock movement engine.
 * Designed to run inside an active Room transaction (`withTransaction`) so any
 * negative-stock or validation error automatically rolls back the parent operation.
 */
class StockService(
  private val database: DkdDatabase,
) {
  suspend fun recordMovementInTransaction(request: StockMovementRequest): StockMovement {
    val productDao = database.productDao()
    val inventoryDao = database.inventoryAndSystemDao()

    if (!request.idempotencyKey.isNullOrBlank()) {
      val existing = inventoryDao.findStockMovementByIdempotencyKey(request.idempotencyKey)
      if (existing != null) {
        return existing.toDomain()
      }
    }

    if (request.movementType == StockMovementType.ADJUSTMENT) {
      require(request.quantityMilli != 0L) { "Stock adjustment delta cannot be zero" }
    } else {
      require(request.quantityMilli > 0L) { "Movement quantity must be positive" }
    }

    val product =
      productDao.getProductById(request.productId)
        ?: throw IllegalArgumentException("Product not found (id=${request.productId})")

    val deltaMilli =
      when (request.movementType) {
        StockMovementType.ADJUSTMENT -> request.quantityMilli
        else -> request.quantityMilli * request.movementType.signedDirection
      }

    val previousStock = product.currentStockMilli
    val newStock = previousStock + deltaMilli

    val settings = database.businessProfileDao().getBusinessSettings()
    val allowNegativeStock = settings?.allowNegativeStock ?: false

    if (product.trackInventory && !allowNegativeStock && newStock < 0L) {
      throw IllegalStateException(
        "Insufficient stock for '${product.productName}'. Available: ${previousStock / 1000.0}, Required delta: ${-deltaMilli / 1000.0}"
      )
    }

    if (request.batchId != null) {
      val batch =
        productDao.getBatchById(request.batchId)
          ?: throw IllegalArgumentException("Batch not found (id=${request.batchId})")
      require(batch.productId == request.productId) {
        "Batch ${request.batchId} does not belong to product ${request.productId}"
      }
      val newBatchQty = batch.availableQtyMilli + deltaMilli
      if (product.trackInventory && !allowNegativeStock && newBatchQty < 0L) {
        throw IllegalStateException(
          "Insufficient batch stock for batch '${batch.batchNumber}'."
        )
      }
      productDao.updateBatchAvailableQty(batch.id, newBatchQty)
    }

    val resolvedLocationId =
      request.locationId ?: inventoryDao.getDefaultStockLocation()?.id
    val now = System.currentTimeMillis()

    productDao.updateCurrentStock(
      productId = product.id,
      newStockMilli = newStock,
      updatedAt = now,
    )

    val entity =
      StockMovementEntity(
        productId = product.id,
        batchId = request.batchId,
        locationId = resolvedLocationId,
        movementType = request.movementType.name,
        quantityMilli = deltaMilli,
        previousStockMilli = previousStock,
        newStockMilli = newStock,
        referenceType = request.referenceType,
        referenceId = request.referenceId,
        referenceNumber = request.referenceNumber,
        idempotencyKey = request.idempotencyKey?.takeIf { it.isNotBlank() },
        movementDate = request.movementDateMillis,
        notes = request.notes,
        createdAt = now,
      )
    val id = inventoryDao.insertStockMovement(entity)
    return entity.copy(id = id).toDomain()
  }

  private fun StockMovementEntity.toDomain(): StockMovement {
    return StockMovement(
      id = id,
      productId = productId,
      batchId = batchId,
      locationId = locationId,
      movementType = StockMovementType.valueOf(movementType),
      quantityMilli = quantityMilli,
      previousStockMilli = previousStockMilli,
      newStockMilli = newStockMilli,
      referenceType = referenceType,
      referenceId = referenceId,
      referenceNumber = referenceNumber,
      idempotencyKey = idempotencyKey,
      movementDateMillis = movementDate,
      notes = notes,
      createdAtMillis = createdAt,
    )
  }
}

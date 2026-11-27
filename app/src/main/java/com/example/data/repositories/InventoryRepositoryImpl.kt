package com.example.data.repositories

import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.StockAdjustmentEntity
import com.example.data.database.entities.StockLocationEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.StockOpeningBalanceEntity
import com.example.data.services.AuditService
import com.example.data.services.DatabaseService
import com.example.data.services.StockMovementRequest
import com.example.data.services.StockService
import com.example.domain.models.StockLocation
import com.example.domain.models.StockMovement
import com.example.domain.models.StockMovementType
import com.example.domain.repositories.AdjustStockRequest
import com.example.domain.repositories.InventoryRepository
import java.util.UUID

class InventoryRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val stockService: StockService,
  private val auditService: AuditService,
) : InventoryRepository {

  private val inventoryDao = database.inventoryAndSystemDao()

  override suspend fun getActiveLocations(): AppResult<List<StockLocation>> {
    return runDatabaseSafely {
      inventoryDao.getActiveStockLocations().map {
        StockLocation(it.id, it.name, it.code, it.isDefault, it.isActive, it.createdAt)
      }
    }
  }

  override suspend fun createLocation(
    name: String,
    code: String,
    isDefault: Boolean,
  ): AppResult<StockLocation> {
    if (name.isBlank() || code.isBlank()) {
      return AppResult.Failure(AppError.ValidationError("Location name and code are required"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        StockLocationEntity(
          name = name.trim(),
          code = code.trim().uppercase(),
          isDefault = isDefault,
          isActive = true,
          createdAt = now,
        )
      val id = inventoryDao.insertStockLocation(entity)
      StockLocation(id, entity.name, entity.code, entity.isDefault, true, now)
    }
  }

  override suspend fun recordOpeningStock(
    productId: Long,
    openingQtyMilli: Long,
    unitCostPaise: Long,
    locationId: Long?,
    asOfDateMillis: Long,
  ): AppResult<StockMovement> {
    if (openingQtyMilli <= 0L) {
      return AppResult.Failure(AppError.ValidationError("Opening stock quantity must be positive"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val resolvedLocation = locationId ?: inventoryDao.getDefaultStockLocation()?.id
      inventoryDao.insertStockOpeningBalance(
        StockOpeningBalanceEntity(
          productId = productId,
          locationId = resolvedLocation,
          openingQtyMilli = openingQtyMilli,
          unitCostPaise = unitCostPaise,
          asOfDate = asOfDateMillis,
          createdAt = now,
        )
      )
      val movement =
        stockService.recordMovementInTransaction(
          StockMovementRequest(
            productId = productId,
            locationId = resolvedLocation,
            movementType = StockMovementType.OPENING_STOCK,
            quantityMilli = openingQtyMilli,
            referenceType = "STOCK_OPENING",
            referenceId = productId,
            movementDateMillis = asOfDateMillis,
            notes = "Stock opening balance",
          )
        )
      auditService.log(
        entityType = "stock_opening_balances",
        entityId = productId,
        operationType = "RECORD_OPENING_STOCK",
        newValue = "$openingQtyMilli",
        summary = "Recorded opening stock for product #$productId",
        timestampMillis = now,
      )
      movement
    }
  }

  override suspend fun adjustStock(request: AdjustStockRequest): AppResult<StockMovement> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val resolvedLocation = request.locationId ?: inventoryDao.getDefaultStockLocation()?.id
      val adjNumber = "ADJ-${now}-${UUID.randomUUID().toString().take(4).uppercase()}"

      val deltaForAdjustmentRow =
        when (request.adjustmentType) {
          StockMovementType.ADJUSTMENT -> request.quantityMilli
          else -> request.quantityMilli * request.adjustmentType.signedDirection
        }

      val movement =
        stockService.recordMovementInTransaction(
          StockMovementRequest(
            productId = request.productId,
            batchId = request.batchId,
            locationId = resolvedLocation,
            movementType = request.adjustmentType,
            quantityMilli = request.quantityMilli,
            referenceType = "STOCK_ADJUSTMENT",
            referenceNumber = adjNumber,
            idempotencyKey = request.idempotencyKey,
            movementDateMillis = request.adjustmentDateMillis,
            notes = request.reason,
          )
        )

      val adjId =
        inventoryDao.insertStockAdjustment(
          StockAdjustmentEntity(
            adjustmentNumber = adjNumber,
            productId = request.productId,
            locationId = resolvedLocation,
            adjustmentType = request.adjustmentType.name,
            quantityDeltaMilli = deltaForAdjustmentRow,
            reason = request.reason,
            adjustmentDate = request.adjustmentDateMillis,
            createdAt = now,
          )
        )

      auditService.log(
        entityType = "stock_adjustments",
        entityId = adjId,
        operationType = "ADJUST_STOCK",
        previousValue = "${movement.previousStockMilli}",
        newValue = "${movement.newStockMilli}",
        summary = "Adjusted stock ($adjNumber) for product #${request.productId}",
        timestampMillis = now,
      )

      movement
    }
  }

  override suspend fun getProductMovements(
    productId: Long,
    request: PageRequest,
  ): AppResult<PagedResult<StockMovement>> {
    return runDatabaseSafely {
      val rows =
        inventoryDao.getMovementsForProductPaged(
          productId = productId,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        inventoryDao.countMovementsForProduct(
          productId = productId,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
        )
      PagedResult(
        items = rows.map { it.toDomain() },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun searchStockMovements(
    productId: Long?,
    movementType: StockMovementType?,
    request: PageRequest,
  ): AppResult<PagedResult<StockMovement>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val rows =
        inventoryDao.searchStockMovementsPaged(
          productId = productId,
          movementType = movementType?.name,
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        inventoryDao.countStockMovementsFiltered(
          productId = productId,
          movementType = movementType?.name,
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
        )
      PagedResult(
        items = rows.map { it.toDomain() },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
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

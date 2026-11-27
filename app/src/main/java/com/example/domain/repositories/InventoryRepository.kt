package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.StockLocation
import com.example.domain.models.StockMovement
import com.example.domain.models.StockMovementType

data class AdjustStockRequest(
  val productId: Long,
  val batchId: Long? = null,
  val locationId: Long? = null,
  val adjustmentType: StockMovementType,
  val quantityMilli: Long,
  val reason: String? = null,
  val idempotencyKey: String? = null,
  val adjustmentDateMillis: Long = System.currentTimeMillis(),
)

interface InventoryRepository {
  suspend fun getActiveLocations(): AppResult<List<StockLocation>>

  suspend fun createLocation(name: String, code: String, isDefault: Boolean = false): AppResult<StockLocation>

  suspend fun recordOpeningStock(
    productId: Long,
    openingQtyMilli: Long,
    unitCostPaise: Long = 0L,
    locationId: Long? = null,
    asOfDateMillis: Long = System.currentTimeMillis(),
  ): AppResult<StockMovement>

  suspend fun adjustStock(request: AdjustStockRequest): AppResult<StockMovement>

  suspend fun getProductMovements(
    productId: Long,
    request: PageRequest,
  ): AppResult<PagedResult<StockMovement>>

  suspend fun searchStockMovements(
    productId: Long? = null,
    movementType: StockMovementType? = null,
    request: PageRequest,
  ): AppResult<PagedResult<StockMovement>>
}

package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.database.entities.BackupHistoryEntity
import com.example.data.database.entities.CashbookEntryEntity
import com.example.data.database.entities.DaybookEntryEntity
import com.example.data.database.entities.DeletedRecordEntity
import com.example.data.database.entities.StockAdjustmentEntity
import com.example.data.database.entities.StockLocationEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.StockOpeningBalanceEntity

@Dao
interface InventoryAndSystemDao {
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStockLocation(location: StockLocationEntity): Long

  @Query("SELECT * FROM stock_locations WHERE is_default = 1 LIMIT 1")
  suspend fun getDefaultStockLocation(): StockLocationEntity?

  @Query("SELECT * FROM stock_locations WHERE is_active = 1 ORDER BY id ASC")
  suspend fun getActiveStockLocations(): List<StockLocationEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStockMovement(movement: StockMovementEntity): Long

  @Query("SELECT * FROM stock_movements WHERE idempotency_key = :key LIMIT 1")
  suspend fun findStockMovementByIdempotencyKey(key: String): StockMovementEntity?

  @Query(
    """
    SELECT * FROM stock_movements
    WHERE product_id = :productId
      AND (:fromDate IS NULL OR movement_date >= :fromDate)
      AND (:toDate IS NULL OR movement_date <= :toDate)
    ORDER BY movement_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun getMovementsForProductPaged(
    productId: Long,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<StockMovementEntity>

  @Query(
    """
    SELECT COUNT(*) FROM stock_movements
    WHERE product_id = :productId
      AND (:fromDate IS NULL OR movement_date >= :fromDate)
      AND (:toDate IS NULL OR movement_date <= :toDate)
    """
  )
  suspend fun countMovementsForProduct(productId: Long, fromDate: Long?, toDate: Long?): Int

  @Query(
    """
    SELECT sm.* FROM stock_movements sm
    INNER JOIN products p ON p.id = sm.product_id
    WHERE (:productId IS NULL OR sm.product_id = :productId)
      AND (:movementType IS NULL OR sm.movement_type = :movementType)
      AND (:fromDate IS NULL OR sm.movement_date >= :fromDate)
      AND (:toDate IS NULL OR sm.movement_date <= :toDate)
      AND (:query = '' OR p.product_name LIKE '%' || :query || '%' OR sm.reference_number LIKE '%' || :query || '%' OR sm.notes LIKE '%' || :query || '%')
    ORDER BY sm.movement_date DESC, sm.id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchStockMovementsPaged(
    productId: Long?,
    movementType: String?,
    query: String,
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<StockMovementEntity>

  @Query(
    """
    SELECT COUNT(*) FROM stock_movements sm
    INNER JOIN products p ON p.id = sm.product_id
    WHERE (:productId IS NULL OR sm.product_id = :productId)
      AND (:movementType IS NULL OR sm.movement_type = :movementType)
      AND (:fromDate IS NULL OR sm.movement_date >= :fromDate)
      AND (:toDate IS NULL OR sm.movement_date <= :toDate)
      AND (:query = '' OR p.product_name LIKE '%' || :query || '%' OR sm.reference_number LIKE '%' || :query || '%' OR sm.notes LIKE '%' || :query || '%')
    """
  )
  suspend fun countStockMovementsFiltered(
    productId: Long?,
    movementType: String?,
    query: String,
    fromDate: Long?,
    toDate: Long?,
  ): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStockAdjustment(adjustment: StockAdjustmentEntity): Long

  @Query(
    """
    SELECT * FROM stock_adjustments
    WHERE (:productId IS NULL OR product_id = :productId)
    ORDER BY adjustment_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun getStockAdjustmentsPaged(
    productId: Long?,
    limit: Int,
    offset: Int,
  ): List<StockAdjustmentEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertStockOpeningBalance(openingBalance: StockOpeningBalanceEntity): Long

  @Query("SELECT * FROM stock_opening_balances WHERE product_id = :productId ORDER BY as_of_date DESC, id DESC")
  suspend fun getStockOpeningBalancesForProduct(productId: Long): List<StockOpeningBalanceEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCashbookEntry(entry: CashbookEntryEntity): Long

  @Query(
    """
    SELECT * FROM cashbook_entries
    WHERE (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
      AND (:paymentMethod IS NULL OR payment_method = :paymentMethod)
    ORDER BY entry_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun getCashbookEntriesFilteredPaged(
    fromDate: Long?,
    toDate: Long?,
    paymentMethod: String?,
    limit: Int,
    offset: Int,
  ): List<CashbookEntryEntity>

  @Query(
    """
    SELECT COUNT(*) FROM cashbook_entries
    WHERE (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
      AND (:paymentMethod IS NULL OR payment_method = :paymentMethod)
    """
  )
  suspend fun countCashbookEntriesFiltered(
    fromDate: Long?,
    toDate: Long?,
    paymentMethod: String?,
  ): Int

  @Query(
    """
    SELECT COALESCE(SUM(
      CASE WHEN direction IN ('IN', 'INFLOW') THEN amount_paise ELSE -amount_paise END
    ), 0)
    FROM cashbook_entries
    WHERE (:untilMillis IS NULL OR entry_date < :untilMillis)
      AND (:paymentMethod IS NULL OR payment_method = :paymentMethod)
    """
  )
  suspend fun sumNetCashbookBefore(untilMillis: Long?, paymentMethod: String?): Long

  @Query(
    """
    SELECT COALESCE(SUM(
      CASE WHEN direction IN ('IN', 'INFLOW') THEN amount_paise ELSE 0 END
    ), 0)
    FROM cashbook_entries
    WHERE (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
      AND (:paymentMethod IS NULL OR payment_method = :paymentMethod)
    """
  )
  suspend fun sumCashbookInflow(fromDate: Long?, toDate: Long?, paymentMethod: String?): Long

  @Query(
    """
    SELECT COALESCE(SUM(
      CASE WHEN direction IN ('OUT', 'OUTFLOW') THEN amount_paise ELSE 0 END
    ), 0)
    FROM cashbook_entries
    WHERE (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
      AND (:paymentMethod IS NULL OR payment_method = :paymentMethod)
    """
  )
  suspend fun sumCashbookOutflow(fromDate: Long?, toDate: Long?, paymentMethod: String?): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertDaybookEntry(entry: DaybookEntryEntity): Long

  @Query(
    """
    SELECT * FROM daybook_entries
    WHERE (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
    ORDER BY entry_date DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun getDaybookEntriesPaged(
    fromDate: Long?,
    toDate: Long?,
    limit: Int,
    offset: Int,
  ): List<DaybookEntryEntity>

  @Query(
    """
    SELECT COUNT(*) FROM daybook_entries
    WHERE (:fromDate IS NULL OR entry_date >= :fromDate)
      AND (:toDate IS NULL OR entry_date <= :toDate)
    """
  )
  suspend fun countDaybookEntries(fromDate: Long?, toDate: Long?): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertDeletedRecord(record: DeletedRecordEntity): Long

  @Query("SELECT * FROM deleted_records ORDER BY deleted_at DESC LIMIT :limit OFFSET :offset")
  suspend fun getDeletedRecordsPaged(limit: Int, offset: Int): List<DeletedRecordEntity>

  @Query("DELETE FROM deleted_records WHERE entity_type = :entityType AND entity_id = :entityId")
  suspend fun removeDeletedRecordSnapshot(entityType: String, entityId: Long)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertBackupHistory(entry: BackupHistoryEntity): Long

  @Query("SELECT * FROM backup_history ORDER BY created_at DESC LIMIT :limit")
  suspend fun getBackupHistory(limit: Int = 30): List<BackupHistoryEntity>
}

package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.data.database.entities.AuditLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditLogDao {
  @Insert
  suspend fun insert(log: AuditLogEntity)

  @Query("SELECT * FROM audit_logs ORDER BY created_at DESC LIMIT :limit")
  fun observeRecentLogs(limit: Int = 20): Flow<List<AuditLogEntity>>

  @Query(
    """
    SELECT * FROM audit_logs
    WHERE (:query = '' OR summary LIKE '%' || :query || '%' OR entity_type LIKE '%' || :query || '%' OR operation_type LIKE '%' || :query || '%')
    ORDER BY created_at DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchAuditLogsPaged(query: String, limit: Int, offset: Int): List<AuditLogEntity>

  @Query(
    """
    SELECT COUNT(*) FROM audit_logs
    WHERE (:query = '' OR summary LIKE '%' || :query || '%' OR entity_type LIKE '%' || :query || '%' OR operation_type LIKE '%' || :query || '%')
    """
  )
  suspend fun countAuditLogs(query: String): Int
}

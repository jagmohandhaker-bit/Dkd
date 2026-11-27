package com.example.data.services

import com.example.core.logging.AppLogger
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.DeletedRecordEntity

/**
 * Centralized audit trail and soft-delete snapshot service.
 * Sanitizes values before persisting so sensitive identifiers/fields are redacted safely.
 */
class AuditService(
  private val database: DkdDatabase,
) {
  suspend fun log(
    entityType: String,
    entityId: Long?,
    operationType: String,
    summary: String,
    previousValue: String? = null,
    newValue: String? = null,
    timestampMillis: Long = System.currentTimeMillis(),
  ) {
    database.auditLogDao().insert(
      AuditLogEntity(
        entityType = entityType,
        entityId = entityId,
        operationType = operationType,
        previousValue = previousValue?.let { AppLogger.sanitize(it) },
        newValue = newValue?.let { AppLogger.sanitize(it) },
        summary = AppLogger.sanitize(summary),
        createdAt = timestampMillis,
      )
    )
  }

  suspend fun recordSoftDelete(
    entityType: String,
    entityId: Long,
    snapshotJson: String,
    reason: String? = null,
    deletedAtMillis: Long = System.currentTimeMillis(),
  ) {
    database.inventoryAndSystemDao().insertDeletedRecord(
      DeletedRecordEntity(
        entityType = entityType,
        entityId = entityId,
        snapshotJson = snapshotJson,
        reason = reason,
        deletedAt = deletedAtMillis,
      )
    )
  }
}

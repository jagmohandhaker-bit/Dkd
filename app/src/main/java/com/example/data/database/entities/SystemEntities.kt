package com.example.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "cashbook_entries",
  indices = [Index(value = ["entry_date"]), Index(value = ["reference_type", "reference_id"])],
)
data class CashbookEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "entry_date") val entryDate: Long,
  @ColumnInfo(name = "entry_type") val entryType: String,
  @ColumnInfo(name = "direction") val direction: String, // IN or OUT
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "payment_method") val paymentMethod: String,
  @ColumnInfo(name = "reference_type") val referenceType: String? = null,
  @ColumnInfo(name = "reference_id") val referenceId: Long? = null,
  @ColumnInfo(name = "reference_number") val referenceNumber: String? = null,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "daybook_entries",
  indices = [Index(value = ["entry_date"]), Index(value = ["reference_type", "reference_id"])],
)
data class DaybookEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "entry_date") val entryDate: Long,
  @ColumnInfo(name = "voucher_type") val voucherType: String,
  @ColumnInfo(name = "voucher_number") val voucherNumber: String,
  @ColumnInfo(name = "party_name") val partyName: String? = null,
  @ColumnInfo(name = "debit_paise") val debitPaise: Long = 0L,
  @ColumnInfo(name = "credit_paise") val creditPaise: Long = 0L,
  @ColumnInfo(name = "reference_type") val referenceType: String? = null,
  @ColumnInfo(name = "reference_id") val referenceId: Long? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "audit_logs",
  indices = [Index(value = ["entity_type", "entity_id"]), Index(value = ["created_at"])],
)
data class AuditLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "entity_type") val entityType: String,
  @ColumnInfo(name = "entity_id") val entityId: Long? = null,
  @ColumnInfo(name = "operation_type") val operationType: String,
  @ColumnInfo(name = "previous_value") val previousValue: String? = null,
  @ColumnInfo(name = "new_value") val newValue: String? = null,
  @ColumnInfo(name = "summary") val summary: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
  @PrimaryKey @ColumnInfo(name = "setting_key") val key: String,
  @ColumnInfo(name = "setting_value") val value: String,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "backup_history",
  indices = [Index(value = ["created_at"])],
)
data class BackupHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "file_name") val fileName: String,
  @ColumnInfo(name = "file_path") val filePath: String,
  @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
  @ColumnInfo(name = "is_encrypted") val isEncrypted: Boolean = false,
  @ColumnInfo(name = "status") val status: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "deleted_records",
  indices = [Index(value = ["entity_type", "entity_id"]), Index(value = ["deleted_at"])],
)
data class DeletedRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "entity_type") val entityType: String,
  @ColumnInfo(name = "entity_id") val entityId: Long,
  @ColumnInfo(name = "snapshot_json") val snapshotJson: String,
  @ColumnInfo(name = "reason") val reason: String? = null,
  @ColumnInfo(name = "deleted_at") val deletedAt: Long,
)

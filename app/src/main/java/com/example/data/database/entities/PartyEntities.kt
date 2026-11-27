package com.example.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "customers",
  indices =
    [
      Index(value = ["customer_name"]),
      Index(value = ["phone"]),
      Index(value = ["is_deleted", "is_active"]),
    ],
)
data class CustomerEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "customer_name") val customerName: String,
  @ColumnInfo(name = "phone") val phone: String? = null,
  @ColumnInfo(name = "alternate_phone") val alternatePhone: String? = null,
  @ColumnInfo(name = "email") val email: String? = null,
  @ColumnInfo(name = "address") val address: String? = null,
  @ColumnInfo(name = "city") val city: String? = null,
  @ColumnInfo(name = "state") val state: String? = null,
  @ColumnInfo(name = "pincode") val pincode: String? = null,
  @ColumnInfo(name = "gstin") val gstin: String? = null,
  @ColumnInfo(name = "opening_balance_paise") val openingBalancePaise: Long = 0L,
  @ColumnInfo(name = "current_balance_paise") val currentBalancePaise: Long = 0L,
  @ColumnInfo(name = "credit_limit_paise") val creditLimitPaise: Long = 0L,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "reminders_paused") val remindersPaused: Boolean = false,
  @ColumnInfo(name = "excluded_from_reminders") val excludedFromReminders: Boolean = false,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
  @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "customer_addresses",
  foreignKeys =
    [
      ForeignKey(
        entity = CustomerEntity::class,
        parentColumns = ["id"],
        childColumns = ["customer_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["customer_id"])],
)
data class CustomerAddressEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "customer_id") val customerId: Long,
  @ColumnInfo(name = "address_type") val addressType: String = "BILLING",
  @ColumnInfo(name = "address_line") val addressLine: String,
  @ColumnInfo(name = "city") val city: String? = null,
  @ColumnInfo(name = "state") val state: String? = null,
  @ColumnInfo(name = "pincode") val pincode: String? = null,
  @ColumnInfo(name = "is_default") val isDefault: Boolean = false,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "customer_ledger",
  foreignKeys =
    [
      ForeignKey(
        entity = CustomerEntity::class,
        parentColumns = ["id"],
        childColumns = ["customer_id"],
        onDelete = ForeignKey.RESTRICT,
      )
    ],
  indices =
    [
      Index(value = ["customer_id", "entry_date"]),
      Index(value = ["idempotency_key"], unique = true),
    ],
)
data class CustomerLedgerEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "customer_id") val customerId: Long,
  @ColumnInfo(name = "entry_type") val entryType: String,
  @ColumnInfo(name = "direction") val direction: String,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "running_balance_paise") val runningBalancePaise: Long,
  @ColumnInfo(name = "reference_type") val referenceType: String? = null,
  @ColumnInfo(name = "reference_id") val referenceId: Long? = null,
  @ColumnInfo(name = "reference_number") val referenceNumber: String? = null,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
  @ColumnInfo(name = "entry_date") val entryDate: Long,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "customer_opening_balances",
  foreignKeys =
    [
      ForeignKey(
        entity = CustomerEntity::class,
        parentColumns = ["id"],
        childColumns = ["customer_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["customer_id"], unique = true)],
)
data class CustomerOpeningBalanceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "customer_id") val customerId: Long,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "balance_type") val balanceType: String = "RECEIVABLE",
  @ColumnInfo(name = "as_of_date") val asOfDate: Long,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "suppliers",
  indices =
    [
      Index(value = ["supplier_name"]),
      Index(value = ["phone"]),
      Index(value = ["is_deleted", "is_active"]),
    ],
)
data class SupplierEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "supplier_name") val supplierName: String,
  @ColumnInfo(name = "phone") val phone: String? = null,
  @ColumnInfo(name = "alternate_phone") val alternatePhone: String? = null,
  @ColumnInfo(name = "email") val email: String? = null,
  @ColumnInfo(name = "address") val address: String? = null,
  @ColumnInfo(name = "city") val city: String? = null,
  @ColumnInfo(name = "state") val state: String? = null,
  @ColumnInfo(name = "pincode") val pincode: String? = null,
  @ColumnInfo(name = "gstin") val gstin: String? = null,
  @ColumnInfo(name = "opening_balance_paise") val openingBalancePaise: Long = 0L,
  @ColumnInfo(name = "current_balance_paise") val currentBalancePaise: Long = 0L,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
  @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "supplier_addresses",
  foreignKeys =
    [
      ForeignKey(
        entity = SupplierEntity::class,
        parentColumns = ["id"],
        childColumns = ["supplier_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["supplier_id"])],
)
data class SupplierAddressEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "supplier_id") val supplierId: Long,
  @ColumnInfo(name = "address_type") val addressType: String = "BILLING",
  @ColumnInfo(name = "address_line") val addressLine: String,
  @ColumnInfo(name = "city") val city: String? = null,
  @ColumnInfo(name = "state") val state: String? = null,
  @ColumnInfo(name = "pincode") val pincode: String? = null,
  @ColumnInfo(name = "is_default") val isDefault: Boolean = false,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "supplier_ledger",
  foreignKeys =
    [
      ForeignKey(
        entity = SupplierEntity::class,
        parentColumns = ["id"],
        childColumns = ["supplier_id"],
        onDelete = ForeignKey.RESTRICT,
      )
    ],
  indices =
    [
      Index(value = ["supplier_id", "entry_date"]),
      Index(value = ["idempotency_key"], unique = true),
    ],
)
data class SupplierLedgerEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "supplier_id") val supplierId: Long,
  @ColumnInfo(name = "entry_type") val entryType: String,
  @ColumnInfo(name = "direction") val direction: String,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "running_balance_paise") val runningBalancePaise: Long,
  @ColumnInfo(name = "reference_type") val referenceType: String? = null,
  @ColumnInfo(name = "reference_id") val referenceId: Long? = null,
  @ColumnInfo(name = "reference_number") val referenceNumber: String? = null,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
  @ColumnInfo(name = "entry_date") val entryDate: Long,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "supplier_opening_balances",
  foreignKeys =
    [
      ForeignKey(
        entity = SupplierEntity::class,
        parentColumns = ["id"],
        childColumns = ["supplier_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["supplier_id"], unique = true)],
)
data class SupplierOpeningBalanceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "supplier_id") val supplierId: Long,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "balance_type") val balanceType: String = "PAYABLE",
  @ColumnInfo(name = "as_of_date") val asOfDate: Long,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "payment_reminders",
  foreignKeys =
    [
      ForeignKey(
        entity = CustomerEntity::class,
        parentColumns = ["id"],
        childColumns = ["customer_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = SalesInvoiceEntity::class,
        parentColumns = ["id"],
        childColumns = ["invoice_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices =
    [
      Index(value = ["customer_id"]),
      Index(value = ["invoice_id"]),
      Index(value = ["scheduled_at"]),
      Index(value = ["status"]),
      Index(value = ["idempotency_key"], unique = true),
    ],
)
data class PaymentReminderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "customer_id") val customerId: Long,
  @ColumnInfo(name = "invoice_id") val invoiceId: Long? = null,
  @ColumnInfo(name = "scheduled_at") val scheduledAt: Long,
  @ColumnInfo(name = "channel") val channel: String = "NOTIFICATION",
  @ColumnInfo(name = "reminder_type") val reminderType: String = "CUSTOM",
  @ColumnInfo(name = "status") val status: String = "SCHEDULED",
  @ColumnInfo(name = "message") val message: String? = null,
  @ColumnInfo(name = "is_paused") val isPaused: Boolean = false,
  @ColumnInfo(name = "next_reminder_at") val nextReminderAt: Long? = null,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
  @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)


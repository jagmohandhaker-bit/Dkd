package com.example.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "purchase_invoices",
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
      Index(value = ["purchase_number"], unique = true),
      Index(value = ["idempotency_key"], unique = true),
      Index(value = ["supplier_id"]),
      Index(value = ["purchase_date"]),
    ],
)
data class PurchaseInvoiceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "purchase_number") val purchaseNumber: String,
  @ColumnInfo(name = "supplier_id") val supplierId: Long? = null,
  @ColumnInfo(name = "supplier_name_snapshot") val supplierNameSnapshot: String? = null,
  @ColumnInfo(name = "supplier_gstin_snapshot") val supplierGstinSnapshot: String? = null,
  @ColumnInfo(name = "purchase_date") val purchaseDate: Long,
  @ColumnInfo(name = "subtotal_paise") val subtotalPaise: Long = 0L,
  @ColumnInfo(name = "discount_paise") val discountPaise: Long = 0L,
  @ColumnInfo(name = "tax_paise") val taxPaise: Long = 0L,
  @ColumnInfo(name = "cgst_amount_paise") val cgstAmountPaise: Long = 0L,
  @ColumnInfo(name = "sgst_amount_paise") val sgstAmountPaise: Long = 0L,
  @ColumnInfo(name = "igst_amount_paise") val igstAmountPaise: Long = 0L,
  @ColumnInfo(name = "total_amount_paise") val totalAmountPaise: Long = 0L,
  @ColumnInfo(name = "paid_amount_paise") val paidAmountPaise: Long = 0L,
  @ColumnInfo(name = "outstanding_amount_paise") val outstandingAmountPaise: Long = 0L,
  @ColumnInfo(name = "purchase_status") val purchaseStatus: String = "FINALIZED",
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "purchase_invoice_items",
  foreignKeys =
    [
      ForeignKey(
        entity = PurchaseInvoiceEntity::class,
        parentColumns = ["id"],
        childColumns = ["purchase_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
    ],
  indices = [Index(value = ["purchase_id"]), Index(value = ["product_id"])],
)
data class PurchaseInvoiceItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "purchase_id") val purchaseId: Long,
  @ColumnInfo(name = "product_id") val productId: Long? = null,
  @ColumnInfo(name = "product_name_snapshot") val productNameSnapshot: String,
  @ColumnInfo(name = "hsn_snapshot") val hsnSnapshot: String? = null,
  @ColumnInfo(name = "unit_snapshot") val unitSnapshot: String? = null,
  @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
  @ColumnInfo(name = "purchase_rate_paise") val purchaseRatePaise: Long,
  @ColumnInfo(name = "discount_paise") val discountPaise: Long = 0L,
  @ColumnInfo(name = "taxable_amount_paise") val taxableAmountPaise: Long = 0L,
  @ColumnInfo(name = "gst_rate_bps") val gstRateBps: Int = 0,
  @ColumnInfo(name = "gst_amount_paise") val gstAmountPaise: Long = 0L,
  @ColumnInfo(name = "total_amount_paise") val totalAmountPaise: Long = 0L,
)

@Entity(
  tableName = "purchase_returns",
  foreignKeys =
    [
      ForeignKey(
        entity = PurchaseInvoiceEntity::class,
        parentColumns = ["id"],
        childColumns = ["original_purchase_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
        entity = SupplierEntity::class,
        parentColumns = ["id"],
        childColumns = ["supplier_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
    ],
  indices =
    [
      Index(value = ["return_number"], unique = true),
      Index(value = ["original_purchase_id"]),
      Index(value = ["supplier_id"]),
      Index(value = ["return_date"]),
    ],
)
data class PurchaseReturnEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "return_number") val returnNumber: String,
  @ColumnInfo(name = "original_purchase_id") val originalPurchaseId: Long? = null,
  @ColumnInfo(name = "supplier_id") val supplierId: Long? = null,
  @ColumnInfo(name = "return_date") val returnDate: Long,
  @ColumnInfo(name = "subtotal_paise") val subtotalPaise: Long,
  @ColumnInfo(name = "tax_paise") val taxPaise: Long,
  @ColumnInfo(name = "total_paise") val totalPaise: Long,
  @ColumnInfo(name = "status") val status: String = "FINALIZED",
  @ColumnInfo(name = "reason") val reason: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "purchase_return_items",
  foreignKeys =
    [
      ForeignKey(
        entity = PurchaseReturnEntity::class,
        parentColumns = ["id"],
        childColumns = ["purchase_return_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = PurchaseInvoiceItemEntity::class,
        parentColumns = ["id"],
        childColumns = ["purchase_item_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
    ],
  indices =
    [
      Index(value = ["purchase_return_id"]),
      Index(value = ["purchase_item_id"]),
      Index(value = ["product_id"]),
    ],
)
data class PurchaseReturnItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "purchase_return_id") val purchaseReturnId: Long,
  @ColumnInfo(name = "purchase_item_id") val purchaseItemId: Long? = null,
  @ColumnInfo(name = "product_id") val productId: Long? = null,
  @ColumnInfo(name = "product_name_snapshot") val productNameSnapshot: String,
  @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
  @ColumnInfo(name = "unit_cost_paise") val unitCostPaise: Long,
  @ColumnInfo(name = "tax_paise") val taxPaise: Long,
  @ColumnInfo(name = "total_amount_paise") val totalAmountPaise: Long,
)

@Entity(
  tableName = "payments",
  foreignKeys =
    [
      ForeignKey(
        entity = CustomerEntity::class,
        parentColumns = ["id"],
        childColumns = ["customer_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
        entity = SupplierEntity::class,
        parentColumns = ["id"],
        childColumns = ["supplier_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
        entity = SalesInvoiceEntity::class,
        parentColumns = ["id"],
        childColumns = ["invoice_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
        entity = PurchaseInvoiceEntity::class,
        parentColumns = ["id"],
        childColumns = ["purchase_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
    ],
  indices =
    [
      Index(value = ["payment_number"], unique = true),
      Index(value = ["idempotency_key"], unique = true),
      Index(value = ["customer_id"]),
      Index(value = ["supplier_id"]),
      Index(value = ["invoice_id"]),
      Index(value = ["purchase_id"]),
      Index(value = ["payment_date"]),
    ],
)
data class PaymentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "payment_number") val paymentNumber: String,
  @ColumnInfo(name = "transaction_reference") val transactionReference: String? = null,
  @ColumnInfo(name = "payment_date") val paymentDate: Long,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "payment_direction") val paymentDirection: String,
  @ColumnInfo(name = "payment_method") val paymentMethod: String,
  @ColumnInfo(name = "customer_id") val customerId: Long? = null,
  @ColumnInfo(name = "supplier_id") val supplierId: Long? = null,
  @ColumnInfo(name = "invoice_id") val invoiceId: Long? = null,
  @ColumnInfo(name = "purchase_id") val purchaseId: Long? = null,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "is_reversed") val isReversed: Boolean = false,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "payment_allocations",
  foreignKeys =
    [
      ForeignKey(
        entity = PaymentEntity::class,
        parentColumns = ["id"],
        childColumns = ["payment_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices =
    [
      Index(value = ["payment_id"]),
      Index(value = ["target_type", "target_id"]),
    ],
)
data class PaymentAllocationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "payment_id") val paymentId: Long,
  @ColumnInfo(name = "target_type") val targetType: String,
  @ColumnInfo(name = "target_id") val targetId: Long,
  @ColumnInfo(name = "allocated_amount_paise") val allocatedAmountPaise: Long,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "payment_methods",
  indices = [Index(value = ["code"], unique = true)],
)
data class PaymentMethodEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "code") val code: String,
  @ColumnInfo(name = "display_name") val displayName: String,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

@Entity(
  tableName = "payment_transactions",
  foreignKeys =
    [
      ForeignKey(
        entity = PaymentEntity::class,
        parentColumns = ["id"],
        childColumns = ["payment_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["payment_id"])],
)
data class PaymentTransactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "payment_id") val paymentId: Long,
  @ColumnInfo(name = "method_code") val methodCode: String,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "reference_number") val referenceNumber: String? = null,
  @ColumnInfo(name = "status") val status: String = "COMPLETED",
  @ColumnInfo(name = "recorded_at") val recordedAt: Long,
)

@Entity(
  tableName = "expense_categories",
  indices = [Index(value = ["name"], unique = true)],
)
data class ExpenseCategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "name") val name: String,
  @ColumnInfo(name = "description") val description: String? = null,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "expenses",
  foreignKeys =
    [
      ForeignKey(
        entity = ExpenseCategoryEntity::class,
        parentColumns = ["id"],
        childColumns = ["category_id"],
        onDelete = ForeignKey.SET_NULL,
      )
    ],
  indices =
    [
      Index(value = ["category_id"]),
      Index(value = ["expense_date"]),
      Index(value = ["is_deleted"]),
    ],
)
data class ExpenseEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "title") val title: String,
  @ColumnInfo(name = "category_id") val categoryId: Long? = null,
  @ColumnInfo(name = "category_name") val categoryName: String,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "payment_method") val paymentMethod: String = "CASH",
  @ColumnInfo(name = "expense_date") val expenseDate: Long,
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

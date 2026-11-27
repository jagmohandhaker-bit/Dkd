package com.example.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "sales_invoices",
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
      Index(value = ["invoice_number"], unique = true),
      Index(value = ["idempotency_key"], unique = true),
      Index(value = ["customer_id"]),
      Index(value = ["invoice_date"]),
      Index(value = ["payment_status"]),
    ],
)
data class SalesInvoiceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "invoice_number") val invoiceNumber: String,
  @ColumnInfo(name = "invoice_type") val invoiceType: String = "TAX_INVOICE",
  @ColumnInfo(name = "invoice_date") val invoiceDate: Long,
  @ColumnInfo(name = "due_date") val dueDate: Long? = null,
  @ColumnInfo(name = "customer_id") val customerId: Long? = null,
  @ColumnInfo(name = "customer_name_snapshot") val customerNameSnapshot: String? = null,
  @ColumnInfo(name = "customer_phone_snapshot") val customerPhoneSnapshot: String? = null,
  @ColumnInfo(name = "customer_gstin_snapshot") val customerGstinSnapshot: String? = null,
  @ColumnInfo(name = "customer_address_snapshot") val customerAddressSnapshot: String? = null,
  @ColumnInfo(name = "subtotal_paise") val subtotalPaise: Long = 0L,
  @ColumnInfo(name = "item_discount_paise") val itemDiscountPaise: Long = 0L,
  @ColumnInfo(name = "invoice_discount_paise") val invoiceDiscountPaise: Long = 0L,
  @ColumnInfo(name = "taxable_amount_paise") val taxableAmountPaise: Long = 0L,
  @ColumnInfo(name = "cgst_amount_paise") val cgstAmountPaise: Long = 0L,
  @ColumnInfo(name = "sgst_amount_paise") val sgstAmountPaise: Long = 0L,
  @ColumnInfo(name = "igst_amount_paise") val igstAmountPaise: Long = 0L,
  @ColumnInfo(name = "cess_amount_paise") val cessAmountPaise: Long = 0L,
  @ColumnInfo(name = "round_off_paise") val roundOffPaise: Long = 0L,
  @ColumnInfo(name = "grand_total_paise") val grandTotalPaise: Long = 0L,
  @ColumnInfo(name = "paid_amount_paise") val paidAmountPaise: Long = 0L,
  @ColumnInfo(name = "due_amount_paise") val dueAmountPaise: Long = 0L,
  @ColumnInfo(name = "payment_status") val paymentStatus: String = "UNPAID",
  @ColumnInfo(name = "payment_method") val paymentMethod: String = "CASH",
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "terms") val terms: String? = null,
  @ColumnInfo(name = "status") val status: String = "FINALIZED",
  @ColumnInfo(name = "is_cancelled") val isCancelled: Boolean = false,
  @ColumnInfo(name = "cancelled_at") val cancelledAt: Long? = null,
  @ColumnInfo(name = "cancellation_reason") val cancellationReason: String? = null,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "sales_invoice_items",
  foreignKeys =
    [
      ForeignKey(
        entity = SalesInvoiceEntity::class,
        parentColumns = ["id"],
        childColumns = ["invoice_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
    ],
  indices = [Index(value = ["invoice_id"]), Index(value = ["product_id"])],
)
data class SalesInvoiceItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "invoice_id") val invoiceId: Long,
  @ColumnInfo(name = "product_id") val productId: Long? = null,
  @ColumnInfo(name = "product_name_snapshot") val productNameSnapshot: String,
  @ColumnInfo(name = "sku_snapshot") val skuSnapshot: String? = null,
  @ColumnInfo(name = "hsn_snapshot") val hsnSnapshot: String? = null,
  @ColumnInfo(name = "unit_snapshot") val unitSnapshot: String? = null,
  @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
  @ColumnInfo(name = "unit_price_paise") val unitPricePaise: Long,
  @ColumnInfo(name = "discount_paise") val discountPaise: Long = 0L,
  @ColumnInfo(name = "taxable_amount_paise") val taxableAmountPaise: Long = 0L,
  @ColumnInfo(name = "gst_rate_bps") val gstRateBps: Int = 0,
  @ColumnInfo(name = "cgst_amount_paise") val cgstAmountPaise: Long = 0L,
  @ColumnInfo(name = "sgst_amount_paise") val sgstAmountPaise: Long = 0L,
  @ColumnInfo(name = "igst_amount_paise") val igstAmountPaise: Long = 0L,
  @ColumnInfo(name = "cess_amount_paise") val cessAmountPaise: Long = 0L,
  @ColumnInfo(name = "total_amount_paise") val totalAmountPaise: Long = 0L,
)

@Entity(
  tableName = "sales_invoice_taxes",
  foreignKeys =
    [
      ForeignKey(
        entity = SalesInvoiceEntity::class,
        parentColumns = ["id"],
        childColumns = ["invoice_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["invoice_id"])],
)
data class SalesInvoiceTaxEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "invoice_id") val invoiceId: Long,
  @ColumnInfo(name = "gst_rate_bps") val gstRateBps: Int,
  @ColumnInfo(name = "taxable_amount_paise") val taxableAmountPaise: Long,
  @ColumnInfo(name = "cgst_amount_paise") val cgstAmountPaise: Long,
  @ColumnInfo(name = "sgst_amount_paise") val sgstAmountPaise: Long,
  @ColumnInfo(name = "igst_amount_paise") val igstAmountPaise: Long,
  @ColumnInfo(name = "cess_amount_paise") val cessAmountPaise: Long,
  @ColumnInfo(name = "total_tax_paise") val totalTaxPaise: Long,
)

@Entity(
  tableName = "sales_returns",
  foreignKeys =
    [
      ForeignKey(
        entity = SalesInvoiceEntity::class,
        parentColumns = ["id"],
        childColumns = ["original_invoice_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
        entity = CustomerEntity::class,
        parentColumns = ["id"],
        childColumns = ["customer_id"],
        onDelete = ForeignKey.RESTRICT,
      ),
    ],
  indices =
    [
      Index(value = ["return_number"], unique = true),
      Index(value = ["original_invoice_id"]),
      Index(value = ["customer_id"]),
      Index(value = ["return_date"]),
    ],
)
data class SalesReturnEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "return_number") val returnNumber: String,
  @ColumnInfo(name = "original_invoice_id") val originalInvoiceId: Long? = null,
  @ColumnInfo(name = "customer_id") val customerId: Long? = null,
  @ColumnInfo(name = "return_date") val returnDate: Long,
  @ColumnInfo(name = "subtotal_paise") val subtotalPaise: Long,
  @ColumnInfo(name = "tax_paise") val taxPaise: Long,
  @ColumnInfo(name = "total_paise") val totalPaise: Long,
  @ColumnInfo(name = "refund_amount_paise") val refundAmountPaise: Long,
  @ColumnInfo(name = "status") val status: String = "FINALIZED",
  @ColumnInfo(name = "reason") val reason: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "sales_return_items",
  foreignKeys =
    [
      ForeignKey(
        entity = SalesReturnEntity::class,
        parentColumns = ["id"],
        childColumns = ["sales_return_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = SalesInvoiceItemEntity::class,
        parentColumns = ["id"],
        childColumns = ["invoice_item_id"],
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
      Index(value = ["sales_return_id"]),
      Index(value = ["invoice_item_id"]),
      Index(value = ["product_id"]),
    ],
)
data class SalesReturnItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "sales_return_id") val salesReturnId: Long,
  @ColumnInfo(name = "invoice_item_id") val invoiceItemId: Long? = null,
  @ColumnInfo(name = "product_id") val productId: Long? = null,
  @ColumnInfo(name = "product_name_snapshot") val productNameSnapshot: String,
  @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
  @ColumnInfo(name = "unit_price_paise") val unitPricePaise: Long,
  @ColumnInfo(name = "tax_paise") val taxPaise: Long,
  @ColumnInfo(name = "total_amount_paise") val totalAmountPaise: Long,
)

@Entity(
  tableName = "quotations",
  foreignKeys =
    [
      ForeignKey(
        entity = CustomerEntity::class,
        parentColumns = ["id"],
        childColumns = ["customer_id"],
        onDelete = ForeignKey.SET_NULL,
      )
    ],
  indices =
    [
      Index(value = ["quotation_number"], unique = true),
      Index(value = ["customer_id"]),
      Index(value = ["quotation_date"]),
    ],
)
data class QuotationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "quotation_number") val quotationNumber: String,
  @ColumnInfo(name = "customer_id") val customerId: Long? = null,
  @ColumnInfo(name = "quotation_date") val quotationDate: Long,
  @ColumnInfo(name = "valid_until") val validUntil: Long? = null,
  @ColumnInfo(name = "subtotal_paise") val subtotalPaise: Long,
  @ColumnInfo(name = "discount_paise") val discountPaise: Long = 0L,
  @ColumnInfo(name = "tax_paise") val taxPaise: Long = 0L,
  @ColumnInfo(name = "grand_total_paise") val grandTotalPaise: Long,
  @ColumnInfo(name = "status") val status: String = "OPEN",
  @ColumnInfo(name = "notes") val notes: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "quotation_items",
  foreignKeys =
    [
      ForeignKey(
        entity = QuotationEntity::class,
        parentColumns = ["id"],
        childColumns = ["quotation_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["product_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices = [Index(value = ["quotation_id"]), Index(value = ["product_id"])],
)
data class QuotationItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "quotation_id") val quotationId: Long,
  @ColumnInfo(name = "product_id") val productId: Long? = null,
  @ColumnInfo(name = "product_name_snapshot") val productNameSnapshot: String,
  @ColumnInfo(name = "hsn_snapshot") val hsnSnapshot: String? = null,
  @ColumnInfo(name = "unit_snapshot") val unitSnapshot: String? = null,
  @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
  @ColumnInfo(name = "unit_price_paise") val unitPricePaise: Long,
  @ColumnInfo(name = "discount_paise") val discountPaise: Long = 0L,
  @ColumnInfo(name = "gst_rate_bps") val gstRateBps: Int = 0,
  @ColumnInfo(name = "tax_paise") val taxPaise: Long = 0L,
  @ColumnInfo(name = "total_amount_paise") val totalAmountPaise: Long,
)

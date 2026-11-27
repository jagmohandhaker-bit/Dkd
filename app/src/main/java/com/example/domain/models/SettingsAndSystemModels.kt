package com.example.domain.models

import com.example.core.constants.AppConstants

data class BusinessSettings(
  val id: Long = AppConstants.SINGLE_BUSINESS_ID,
  val allowNegativeStock: Boolean = false,
  val defaultGstInclusive: Boolean = false,
  val lowStockAlertEnabled: Boolean = true,
  val enableRoundOff: Boolean = true,
  val currencyCode: String = AppConstants.DEFAULT_CURRENCY_CODE,
  val timezone: String = AppConstants.DEFAULT_TIMEZONE,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class BusinessTaxSettings(
  val id: Long = AppConstants.SINGLE_BUSINESS_ID,
  val isGstRegistered: Boolean = false,
  val gstin: String? = null,
  val stateCode: String? = null,
  val stateName: String? = null,
  val compositionScheme: Boolean = false,
  val cessEnabled: Boolean = false,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class InvoiceSettings(
  val id: Long = AppConstants.SINGLE_BUSINESS_ID,
  val invoicePrefix: String = "DKD-",
  val nextInvoiceNumber: Long = 1L,
  val quotationPrefix: String = "QTN-",
  val nextQuotationNumber: Long = 1L,
  val purchasePrefix: String = "PUR-",
  val nextPurchaseNumber: Long = 1L,
  val defaultTerms: String = "Goods once sold will not be taken back without original invoice.",
  val defaultNotes: String = "Thank you for your business!",
  val showHsnColumn: Boolean = true,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class StockLocation(
  val id: Long = 0L,
  val name: String,
  val code: String,
  val isDefault: Boolean = false,
  val isActive: Boolean = true,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class StockMovement(
  val id: Long = 0L,
  val productId: Long,
  val batchId: Long? = null,
  val locationId: Long? = null,
  val movementType: StockMovementType,
  val quantityMilli: Long,
  val previousStockMilli: Long,
  val newStockMilli: Long,
  val referenceType: String? = null,
  val referenceId: Long? = null,
  val referenceNumber: String? = null,
  val idempotencyKey: String? = null,
  val movementDateMillis: Long,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

data class AuditLogEntry(
  val id: Long = 0L,
  val entityType: String,
  val entityId: Long? = null,
  val operationType: String,
  val previousValue: String? = null,
  val newValue: String? = null,
  val summary: String,
  val createdAtMillis: Long,
)

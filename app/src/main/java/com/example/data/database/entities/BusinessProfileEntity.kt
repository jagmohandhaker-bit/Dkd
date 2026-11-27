package com.example.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.core.constants.AppConstants

@Entity(tableName = "businesses")
data class BusinessProfileEntity(
  @PrimaryKey val id: Long = AppConstants.SINGLE_BUSINESS_ID,
  @ColumnInfo(name = "business_name") val businessName: String,
  @ColumnInfo(name = "owner_name") val ownerName: String,
  @ColumnInfo(name = "phone") val phone: String,
  @ColumnInfo(name = "address") val address: String,
  @ColumnInfo(name = "is_gst_registered") val isGstRegistered: Boolean,
  @ColumnInfo(name = "gstin") val gstin: String?,
  @ColumnInfo(name = "email") val email: String?,
  @ColumnInfo(name = "logo_uri") val logoUri: String? = null,
  @ColumnInfo(name = "currency_code") val currencyCode: String = AppConstants.DEFAULT_CURRENCY_CODE,
  @ColumnInfo(name = "currency_symbol")
  val currencySymbol: String = AppConstants.DEFAULT_CURRENCY_SYMBOL,
  @ColumnInfo(name = "country") val country: String = AppConstants.DEFAULT_COUNTRY,
  @ColumnInfo(name = "timezone") val timezone: String = AppConstants.DEFAULT_TIMEZONE,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "business_settings")
data class BusinessSettingsEntity(
  @PrimaryKey val id: Long = AppConstants.SINGLE_BUSINESS_ID,
  @ColumnInfo(name = "allow_negative_stock") val allowNegativeStock: Boolean = false,
  @ColumnInfo(name = "default_gst_inclusive") val defaultGstInclusive: Boolean = false,
  @ColumnInfo(name = "low_stock_alert_enabled") val lowStockAlertEnabled: Boolean = true,
  @ColumnInfo(name = "enable_round_off") val enableRoundOff: Boolean = true,
  @ColumnInfo(name = "currency_code") val currencyCode: String = AppConstants.DEFAULT_CURRENCY_CODE,
  @ColumnInfo(name = "timezone") val timezone: String = AppConstants.DEFAULT_TIMEZONE,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "business_tax_settings")
data class BusinessTaxSettingsEntity(
  @PrimaryKey val id: Long = AppConstants.SINGLE_BUSINESS_ID,
  @ColumnInfo(name = "is_gst_registered") val isGstRegistered: Boolean = false,
  @ColumnInfo(name = "gstin") val gstin: String? = null,
  @ColumnInfo(name = "state_code") val stateCode: String? = null,
  @ColumnInfo(name = "state_name") val stateName: String? = null,
  @ColumnInfo(name = "composition_scheme") val compositionScheme: Boolean = false,
  @ColumnInfo(name = "cess_enabled") val cessEnabled: Boolean = false,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "invoice_settings")
data class InvoiceSettingsEntity(
  @PrimaryKey val id: Long = AppConstants.SINGLE_BUSINESS_ID,
  @ColumnInfo(name = "invoice_prefix") val invoicePrefix: String = "DKD-",
  @ColumnInfo(name = "next_invoice_number") val nextInvoiceNumber: Long = 1L,
  @ColumnInfo(name = "quotation_prefix") val quotationPrefix: String = "QTN-",
  @ColumnInfo(name = "next_quotation_number") val nextQuotationNumber: Long = 1L,
  @ColumnInfo(name = "purchase_prefix") val purchasePrefix: String = "PUR-",
  @ColumnInfo(name = "next_purchase_number") val nextPurchaseNumber: Long = 1L,
  @ColumnInfo(name = "default_terms")
  val defaultTerms: String = "Goods once sold will not be taken back without original invoice.",
  @ColumnInfo(name = "default_notes") val defaultNotes: String = "Thank you for your business!",
  @ColumnInfo(name = "show_hsn_column") val showHsnColumn: Boolean = true,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

package com.example.domain.models

enum class PaymentMethodType(val code: String, val displayName: String) {
  CASH("CASH", "Cash"),
  UPI("UPI", "UPI"),
  BANK_TRANSFER("BANK_TRANSFER", "Bank Transfer"),
  CARD("CARD", "Card"),
  CREDIT("CREDIT", "Credit"),
  OTHER("OTHER", "Other");

  companion object {
    fun fromCode(code: String?): PaymentMethodType {
      return entries.firstOrNull { it.code == code } ?: CASH
    }
  }
}

enum class PaymentDirection {
  INBOUND, // Received from customer
  OUTBOUND, // Paid to supplier or expense
}

enum class PaymentStatus {
  PAID,
  PARTIAL,
  UNPAID,
}

enum class StockMovementType(val signedDirection: Int) {
  OPENING_STOCK(1),
  PURCHASE(1),
  SALE(-1),
  SALES_RETURN(1),
  PURCHASE_RETURN(-1),
  STOCK_IN(1),
  STOCK_OUT(-1),
  ADJUSTMENT(0), // Signed delta provided explicitly
  DAMAGED_STOCK(-1),
}

enum class LedgerDirection {
  DEBIT,
  CREDIT,
}

enum class LedgerEntryType {
  OPENING_BALANCE,
  SALE,
  RECEIPT,
  SALES_RETURN,
  PURCHASE,
  PAYMENT,
  PURCHASE_RETURN,
  ADJUSTMENT,
}

enum class InvoiceType {
  TAX_INVOICE,
  BILL_OF_SUPPLY,
  RETAIL_RECEIPT,
}

enum class DocumentStatus {
  DRAFT,
  FINALIZED,
  CANCELLED,
}

enum class PriceTier {
  RETAIL,
  WHOLESALE,
  CUSTOM,
}

enum class BarcodeFormatType(val label: String) {
  EAN_13("EAN-13"),
  EAN_8("EAN-8"),
  UPC_A("UPC-A"),
  CODE_128("Code 128"),
  QR_CODE("QR Code"),
}

enum class ProductStockFilter(val label: String) {
  ALL("All"),
  IN_STOCK("In Stock"),
  LOW_STOCK("Low Stock"),
  OUT_OF_STOCK("Out of Stock"),
  INACTIVE("Inactive"),
  DELETED("Deleted"),
}

enum class ProductSortOrder(val label: String) {
  NAME_ASC("Name (A-Z)"),
  PRICE_ASC("Price (Low-High)"),
  PRICE_DESC("Price (High-Low)"),
  STOCK_ASC("Stock (Low-High)"),
  STOCK_DESC("Stock (High-Low)"),
}

enum class DuplicateHandlingStrategy(val label: String) {
  SKIP_DUPLICATES("Skip Duplicates"),
  UPDATE_MATCHING("Update Matching"),
  IMPORT_NEW("Import New Only"),
}

enum class ReminderChannel(val label: String) {
  NOTIFICATION("Local Notification"),
  WHATSAPP("WhatsApp"),
  SMS("SMS"),
}

enum class ReminderStatus(val label: String) {
  SCHEDULED("Scheduled"),
  OPENED("Opened"),
  SENT_THROUGH_USER_ACTION("Sent Through User Action"),
  COMPLETED("Completed"),
  FAILED("Failed"),
  CANCELLED("Cancelled"),
  PAUSED("Paused"),
}

enum class UdhaarPriority(val label: String) {
  OVERDUE("Overdue"),
  DUE_TODAY("Due Today"),
  HIGH_OUTSTANDING("High Outstanding"),
  PARTIALLY_PAID("Partially Paid"),
  UPCOMING("Upcoming"),
}

enum class UdhaarSortOrder(val label: String) {
  HIGHEST_OUTSTANDING("Highest Outstanding"),
  OLDEST_DUE("Oldest Due"),
  MOST_OVERDUE("Most Overdue"),
  RECENTLY_ADDED("Recently Added"),
}

enum class InvoiceTemplateType(val label: String) {
  CLASSIC_GST("Classic GST A4"),
  MODERN_ORANGE("Modern DKD Orange"),
  COMPACT_THERMAL("Compact Summary"),
}

enum class PrintPaperFormat(val label: String) {
  A4("A4 Standard"),
  THERMAL_58MM("58mm Thermal Receipt"),
  THERMAL_80MM("80mm Thermal Receipt"),
}

enum class DateRangePreset(val label: String) {
  TODAY("Today"),
  YESTERDAY("Yesterday"),
  THIS_WEEK("This Week"),
  THIS_MONTH("This Month"),
  PREVIOUS_MONTH("Previous Month"),
  FINANCIAL_YEAR("Financial Year"),
  CUSTOM("Custom"),
}


package com.example.domain.models

data class TopProductSummary(
  val productId: Long,
  val productName: String,
  val quantitySoldMilli: Long,
  val revenuePaise: Long,
)

data class RecentTransactionSummary(
  val transactionType: String,
  val referenceId: Long,
  val referenceNumber: String,
  val partyName: String?,
  val amountPaise: Long,
  val status: String,
  val transactionDateMillis: Long,
)

data class UdhaarDashboardSummary(
  val totalPendingReceivablesPaise: Long,
  val totalOverdueAmountPaise: Long,
  val customersWithOutstandingCount: Int,
  val overdueCustomersCount: Int,
  val dueTodayAmountPaise: Long,
  val dueThisWeekAmountPaise: Long,
  val upcomingAmountPaise: Long,
  val scheduledRemindersTodayCount: Int,
  val collectedTodayPaise: Long,
  val collectedThisMonthPaise: Long,
  val dailyCollectionTargetPaise: Long,
)

data class DashboardSummary(
  val businessName: String,
  val isGstRegistered: Boolean,
  val todaySalesPaise: Long,
  val yesterdaySalesPaise: Long,
  val thisWeekSalesPaise: Long,
  val thisMonthSalesPaise: Long,
  val todayPurchasePaise: Long,
  val todayProfitPaise: Long,
  val pendingReceivablesPaise: Long,
  val pendingPayablesPaise: Long,
  val totalExpensesPaise: Long,
  val todayExpensesPaise: Long,
  val cashInHandPaise: Long,
  val totalStockValuePaise: Long,
  val totalStockSellingValuePaise: Long,
  val totalProductsCount: Int,
  val totalCustomersCount: Int,
  val totalSuppliersCount: Int,
  val finalizedInvoicesCount: Int,
  val draftInvoicesCount: Int,
  val lowStockCount: Int,
  val outOfStockCount: Int,
  val expiringBatchCount: Int,
  val overdueInvoicesCount: Int,
  val topSellingProducts: List<TopProductSummary>,
  val recentTransactions: List<RecentTransactionSummary>,
  val udhaarSummary: UdhaarDashboardSummary,
)

data class CategoryWithStats(
  val category: ProductCategory,
  val productCount: Int,
  val totalStockMilli: Long,
  val totalStockValuePaise: Long,
)

data class UdhaarRecoveryCustomer(
  val customer: Customer,
  val outstandingPaise: Long,
  val overduePaise: Long,
  val dueTodayPaise: Long,
  val upcomingPaise: Long,
  val oldestPendingInvoiceId: Long?,
  val oldestPendingInvoiceNumber: String?,
  val dueDateMillis: Long?,
  val daysOverdue: Int,
  val lastPaymentDateMillis: Long?,
  val lastReminderDateMillis: Long?,
  val nextScheduledReminderMillis: Long?,
  val pendingInvoicesCount: Int,
  val priority: UdhaarPriority,
)

data class UdhaarAgeingCustomerBucket(
  val customerId: Long,
  val customerName: String,
  val phone: String?,
  val bucket1To7Paise: Long,
  val bucket8To15Paise: Long,
  val bucket16To30Paise: Long,
  val bucket30PlusPaise: Long,
  val notYetDuePaise: Long,
  val totalOutstandingPaise: Long,
)

data class UdhaarRecoveryAnalytics(
  val totalRecoveredInPeriodPaise: Long,
  val totalCreditIssuedInPeriodPaise: Long,
  val recoveryRatePercent: Int,
  val activeOverdueCustomers: Int,
  val averageDaysToCollect: Int,
  val remindersTriggeredCount: Int,
  val ageingBuckets: List<UdhaarAgeingCustomerBucket>,
)

enum class ReportKind(val title: String, val subtitle: String, val category: String) {
  SALES_REPORT("Sales Report", "Invoice totals, discounts, taxes & receipts", "Sales"),
  PRODUCT_WISE_SALES("Product-wise Sales", "Quantity, revenue, COGS & margin by item", "Sales"),
  CATEGORY_WISE_SALES("Category-wise Sales", "Revenue and volume grouped by category", "Sales"),
  CUSTOMER_WISE_SALES("Customer-wise Sales", "Sales volume, collected & pending dues", "Sales"),
  PURCHASE_REPORT("Purchase Report", "Supplier purchase bills & payment summary", "Purchases"),
  SUPPLIER_WISE_PURCHASE("Supplier-wise Purchase", "Purchase totals, payments & payables", "Purchases"),
  PROFIT_AND_LOSS("Profit & Loss Report", "Sales revenue, COGS, returns & net profit", "Financial"),
  GST_SUMMARY("GST Summary Report", "Output CGST/SGST/IGST/Cess vs Input GST", "Tax"),
  GSTR1_LIKE("GSTR-1 Summary", "Taxable & slab-wise outward supply breakup", "Tax"),
  STOCK_SUMMARY("Stock Summary Report", "Current stock valuation at cost & MRP", "Inventory"),
  LOW_STOCK_REPORT("Low Stock Report", "Items at or below reorder level", "Inventory"),
  OUT_OF_STOCK_REPORT("Out of Stock Report", "Zero or negative stock tracked items", "Inventory"),
  STOCK_MOVEMENT_REPORT("Stock Movement Report", "Inward, outward & adjustment audit trail", "Inventory"),
  EXPENSE_REPORT("Expense Report", "Operating expenses by category & mode", "Financial"),
  PAYMENT_REPORT("Payment Report", "Inbound & outbound payments by mode", "Financial"),
  CASHBOOK_REPORT("Cashbook Report", "Daily cash & mode-wise inflow/outflow", "Accounting"),
  DAYBOOK_REPORT("Daybook Report", "Chronological voucher-by-voucher journal", "Accounting"),
  CUSTOMER_OUTSTANDING("Customer Outstanding", "Party-wise Udhaar & credit limit status", "Accounting"),
  SUPPLIER_OUTSTANDING("Supplier Outstanding", "Payable balances across suppliers", "Accounting"),
  EXPIRY_REPORT("Expiry Report", "Batches expired or expiring within 30 days", "Inventory"),
  UDHAAR_AGEING_REPORT("Udhaar Ageing Report", "Overdue buckets: 1-7, 8-15, 16-30 & 30+ days", "Udhaar"),
}

data class ReportColumn(val header: String, val alignRight: Boolean = false)

data class GeneratedReport(
  val kind: ReportKind,
  val startMillis: Long,
  val endMillis: Long,
  val summaryCards: List<Pair<String, String>>,
  val columns: List<String>,
  val rows: List<List<String>>,
  val generatedAtMillis: Long = System.currentTimeMillis(),
)

data class AdvancedBusinessAnalytics(
  val bestSellingByQty: List<TopProductSummary>,
  val highestRevenueProducts: List<TopProductSummary>,
  val highestProfitProducts: List<Pair<String, Long>>,
  val slowMovingProducts: List<Pair<String, Long>>,
  val inventoryTurnoverPercent: Int,
  val customerContribution: List<Pair<String, Long>>,
  val supplierDependency: List<Pair<String, Long>>,
  val dailySalesTrend: List<Pair<String, Long>>,
  val salesGrowthPercent: Int,
)

data class CashbookEntry(
  val id: Long,
  val entryDateMillis: Long,
  val entryType: String,
  val direction: String,
  val amountPaise: Long,
  val paymentMethod: PaymentMethodType,
  val referenceType: String?,
  val referenceId: Long?,
  val referenceNumber: String?,
  val notes: String?,
  val createdAtMillis: Long,
)

data class DaybookEntry(
  val id: Long,
  val entryDateMillis: Long,
  val voucherType: String,
  val voucherNumber: String,
  val partyName: String?,
  val debitPaise: Long,
  val creditPaise: Long,
  val referenceType: String?,
  val referenceId: Long?,
  val createdAtMillis: Long,
)

data class DeletedRecordSnapshot(
  val id: Long,
  val entityType: String,
  val entityId: Long,
  val snapshotJson: String,
  val reason: String?,
  val deletedAtMillis: Long,
)

package com.example.data.repositories

import com.example.core.constants.AppConstants
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.storage.LocalPreferencesDataSource
import com.example.core.utils.DateTimeHelper
import com.example.data.database.DkdDatabase
import com.example.domain.models.DashboardSummary
import com.example.domain.models.DateRangePreset
import com.example.domain.models.RecentTransactionSummary
import com.example.domain.models.TopProductSummary
import com.example.domain.repositories.DashboardRepository
import com.example.domain.repositories.UdhaarAndReminderRepository

class DashboardRepositoryImpl(
  private val database: DkdDatabase,
  private val localPreferences: LocalPreferencesDataSource,
  private val udhaarAndReminderRepository: UdhaarAndReminderRepository,
) : DashboardRepository {

  private val dashboardDao = database.dashboardDao()
  private val businessDao = database.businessProfileDao()

  override suspend fun getDashboardSummary(nowMillis: Long): AppResult<DashboardSummary> {
    return runDatabaseSafely {
      val profile = businessDao.getProfileOnce()
      val taxSettings = businessDao.getBusinessTaxSettings()

      val today = DateTimeHelper.rangeForPreset(DateRangePreset.TODAY, nowMillis)
      val yesterday = DateTimeHelper.rangeForPreset(DateRangePreset.YESTERDAY, nowMillis)
      val thisWeek = DateTimeHelper.rangeForPreset(DateRangePreset.THIS_WEEK, nowMillis)
      val thisMonth = DateTimeHelper.rangeForPreset(DateRangePreset.THIS_MONTH, nowMillis)

      val todaySales = dashboardDao.sumSalesInRange(today.startMillis, today.endMillis)
      val yesterdaySales = dashboardDao.sumSalesInRange(yesterday.startMillis, yesterday.endMillis)
      val weekSales = dashboardDao.sumSalesInRange(thisWeek.startMillis, thisWeek.endMillis)
      val monthSales = dashboardDao.sumSalesInRange(thisMonth.startMillis, thisMonth.endMillis)
      val todayPurchases = dashboardDao.sumPurchasesInRange(today.startMillis, today.endMillis)
      val todayExpenses = dashboardDao.sumExpensesInRange(today.startMillis, today.endMillis)
      val grossProfitToday = dashboardDao.estimateGrossProfitInRange(today.startMillis, today.endMillis)
      val todayProfit = grossProfitToday - todayExpenses

      val pendingReceivables = dashboardDao.sumPendingReceivables()
      val pendingPayables = dashboardDao.sumPendingPayables()
      val totalExpenses = dashboardDao.sumAllExpenses()
      val cashInHand = dashboardDao.calculateCashInHand()
      val stockCostValue = dashboardDao.calculateTotalStockCostValue()
      val stockSellingValue = dashboardDao.calculateTotalStockSellingValue()

      val expiryCutoff = DateTimeHelper.addDaysIst(nowMillis, 30)
      val topProducts =
        dashboardDao.getTopSellingProducts(thisMonth.startMillis, thisMonth.endMillis, 5).map {
          TopProductSummary(
            productId = it.productId,
            productName = it.productName,
            quantitySoldMilli = it.quantitySoldMilli,
            revenuePaise = it.revenuePaise,
          )
        }
      val recentTx =
        dashboardDao.getRecentTransactions(10).map {
          RecentTransactionSummary(
            transactionType = it.transactionType,
            referenceId = it.referenceId,
            referenceNumber = it.referenceNumber,
            partyName = it.partyName,
            amountPaise = it.amountPaise,
            status = it.status,
            transactionDateMillis = it.transactionDate,
          )
        }

      val udhaarSummary = udhaarAndReminderRepository.computeUdhaarSummaryInternal(nowMillis)

      DashboardSummary(
        businessName = profile?.businessName?.takeIf { it.isNotBlank() } ?: AppConstants.APP_NAME,
        isGstRegistered = taxSettings?.isGstRegistered ?: profile?.isGstRegistered ?: false,
        todaySalesPaise = todaySales,
        yesterdaySalesPaise = yesterdaySales,
        thisWeekSalesPaise = weekSales,
        thisMonthSalesPaise = monthSales,
        todayPurchasePaise = todayPurchases,
        todayProfitPaise = todayProfit,
        pendingReceivablesPaise = pendingReceivables,
        pendingPayablesPaise = pendingPayables,
        totalExpensesPaise = totalExpenses,
        todayExpensesPaise = todayExpenses,
        cashInHandPaise = cashInHand,
        totalStockValuePaise = stockCostValue,
        totalStockSellingValuePaise = stockSellingValue,
        totalProductsCount = dashboardDao.countAllProducts(),
        totalCustomersCount = dashboardDao.countAllCustomers(),
        totalSuppliersCount = dashboardDao.countAllSuppliers(),
        finalizedInvoicesCount = dashboardDao.countFinalizedInvoices(),
        draftInvoicesCount = dashboardDao.countDraftInvoices(),
        lowStockCount = dashboardDao.countLowStockProducts(),
        outOfStockCount = dashboardDao.countOutOfStockProducts(),
        expiringBatchCount = dashboardDao.countExpiringBatches(expiryCutoff),
        overdueInvoicesCount = dashboardDao.countOverdueInvoices(today.startMillis),
        topSellingProducts = topProducts,
        recentTransactions = recentTx,
        udhaarSummary = udhaarSummary,
      )
    }
  }
}

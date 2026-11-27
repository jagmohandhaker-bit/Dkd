package com.example.data.repositories

import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.data.database.DkdDatabase
import com.example.domain.models.AdvancedBusinessAnalytics
import com.example.domain.models.DocumentStatus
import com.example.domain.models.GeneratedReport
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.ReportKind
import com.example.domain.models.TopProductSummary
import com.example.domain.repositories.ReportsRepository
import com.example.domain.repositories.UdhaarAndReminderRepository

class ReportsRepositoryImpl(
  private val database: DkdDatabase,
  private val udhaarAndReminderRepository: UdhaarAndReminderRepository,
) : ReportsRepository {

  private val reportsDao = database.reportsDao()
  private val productDao = database.productDao()
  private val salesDao = database.salesDao()
  private val purchaseDao = database.purchaseAndPaymentDao()
  private val partyDao = database.partyDao()
  private val inventoryDao = database.inventoryAndSystemDao()
  private val dashboardDao = database.dashboardDao()

  override suspend fun generateReport(
    kind: ReportKind,
    startMillis: Long,
    endMillis: Long,
  ): AppResult<GeneratedReport> {
    return runDatabaseSafely {
      when (kind) {
        ReportKind.SALES_REPORT -> buildSalesReport(startMillis, endMillis)
        ReportKind.PRODUCT_WISE_SALES -> buildProductWiseSales(startMillis, endMillis)
        ReportKind.CATEGORY_WISE_SALES -> buildCategoryWiseSales(startMillis, endMillis)
        ReportKind.CUSTOMER_WISE_SALES -> buildCustomerWiseSales(startMillis, endMillis)
        ReportKind.PURCHASE_REPORT -> buildPurchaseReport(startMillis, endMillis)
        ReportKind.SUPPLIER_WISE_PURCHASE -> buildSupplierWisePurchase(startMillis, endMillis)
        ReportKind.PROFIT_AND_LOSS -> buildProfitAndLoss(startMillis, endMillis)
        ReportKind.GST_SUMMARY -> buildGstSummary(startMillis, endMillis)
        ReportKind.GSTR1_LIKE -> buildGstr1Summary(startMillis, endMillis)
        ReportKind.STOCK_SUMMARY -> buildStockSummary(startMillis, endMillis)
        ReportKind.LOW_STOCK_REPORT -> buildLowStockReport(startMillis, endMillis)
        ReportKind.OUT_OF_STOCK_REPORT -> buildOutOfStockReport(startMillis, endMillis)
        ReportKind.STOCK_MOVEMENT_REPORT -> buildStockMovementReport(startMillis, endMillis)
        ReportKind.EXPENSE_REPORT -> buildExpenseReport(startMillis, endMillis)
        ReportKind.PAYMENT_REPORT -> buildPaymentReport(startMillis, endMillis)
        ReportKind.CASHBOOK_REPORT -> buildCashbookReport(startMillis, endMillis)
        ReportKind.DAYBOOK_REPORT -> buildDaybookReport(startMillis, endMillis)
        ReportKind.CUSTOMER_OUTSTANDING -> buildCustomerOutstanding(startMillis, endMillis)
        ReportKind.SUPPLIER_OUTSTANDING -> buildSupplierOutstanding(startMillis, endMillis)
        ReportKind.EXPIRY_REPORT -> buildExpiryReport(startMillis, endMillis)
        ReportKind.UDHAAR_AGEING_REPORT -> buildUdhaarAgeingReport(startMillis, endMillis)
      }
    }
  }

  override suspend fun getAdvancedAnalytics(
    startMillis: Long,
    endMillis: Long,
  ): AppResult<AdvancedBusinessAnalytics> {
    return runDatabaseSafely {
      val productSales = reportsDao.getProductWiseSales(startMillis, endMillis)
      val bestQty =
        productSales
          .sortedByDescending { it.quantityMilli }
          .take(5)
          .map {
            TopProductSummary(it.productId, it.productName, it.quantityMilli, it.revenuePaise)
          }
      val highRev =
        productSales
          .sortedByDescending { it.revenuePaise }
          .take(5)
          .map {
            TopProductSummary(it.productId, it.productName, it.quantityMilli, it.revenuePaise)
          }
      val highProfit =
        productSales
          .map { it.productName to (it.revenuePaise - it.costPaise) }
          .sortedByDescending { it.second }
          .take(5)

      val soldProductIds = productSales.map { it.productId }.toSet()
      val slowMoving =
        productDao
          .getAllProducts(false)
          .filter { it.isActive && it.currentStockMilli > 0L && it.id !in soldProductIds }
          .sortedByDescending { (it.currentStockMilli * it.purchasePricePaise) / 1000L }
          .take(8)
          .map { it.productName to ((it.currentStockMilli * it.purchasePricePaise) / 1000L) }

      val totalCogs = productSales.sumOf { it.costPaise }
      val stockVal = dashboardDao.calculateTotalStockCostValue().coerceAtLeast(1L)
      val turnoverPct = ((totalCogs * 100L) / stockVal).toInt().coerceAtLeast(0)

      val customerContrib =
        reportsDao
          .getCustomerWiseSales(startMillis, endMillis)
          .filter { it.totalSalesPaise > 0L }
          .sortedByDescending { it.totalSalesPaise }
          .take(5)
          .map { it.customerName to it.totalSalesPaise }

      val supplierDep =
        reportsDao
          .getSupplierWisePurchases(startMillis, endMillis)
          .filter { it.totalPurchasePaise > 0L }
          .sortedByDescending { it.totalPurchasePaise }
          .take(5)
          .map { it.supplierName to it.totalPurchasePaise }

      val periodInvoices =
        salesDao
          .getAllInvoices()
          .filter {
            !it.isCancelled &&
              it.status == DocumentStatus.FINALIZED.name &&
              it.invoiceDate in startMillis..endMillis
          }
      val dailyTrend =
        periodInvoices
          .groupBy { DateTimeHelper.formatDateIst(it.invoiceDate, "dd MMM") }
          .map { (day, invs) -> day to invs.sumOf { it.grandTotalPaise } }
          .takeLast(14)

      val spanMillis = (endMillis - startMillis).coerceAtLeast(86_400_000L)
      val prevEnd = startMillis - 1L
      val prevStart = prevEnd - spanMillis
      val currTotal = periodInvoices.sumOf { it.grandTotalPaise }
      val prevTotal = dashboardDao.sumSalesInRange(prevStart, prevEnd)
      val growth =
        if (prevTotal > 0L) (((currTotal - prevTotal) * 100L) / prevTotal).toInt()
        else if (currTotal > 0L) 100
        else 0

      AdvancedBusinessAnalytics(
        bestSellingByQty = bestQty,
        highestRevenueProducts = highRev,
        highestProfitProducts = highProfit,
        slowMovingProducts = slowMoving,
        inventoryTurnoverPercent = turnoverPct,
        customerContribution = customerContrib,
        supplierDependency = supplierDep,
        dailySalesTrend = dailyTrend,
        salesGrowthPercent = growth,
      )
    }
  }

  private suspend fun buildSalesReport(start: Long, end: Long): GeneratedReport {
    val summary = reportsDao.getSalesSummary(start, end)
    val invoices =
      salesDao.getAllInvoices().filter {
        !it.isCancelled && it.status == DocumentStatus.FINALIZED.name && it.invoiceDate in start..end
      }
    return GeneratedReport(
      kind = ReportKind.SALES_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Invoices" to "${summary.invoiceCount}",
          "Total Sales" to MoneyFormatter.formatPaise(summary.grandTotalPaise),
          "Collected" to MoneyFormatter.formatPaise(summary.paidPaise),
          "Due" to MoneyFormatter.formatPaise(summary.duePaise),
        ),
      columns = listOf("Invoice #", "Date", "Customer", "Type", "Total", "Paid", "Due"),
      rows =
        invoices.map {
          listOf(
            it.invoiceNumber,
            DateTimeHelper.formatDateIst(it.invoiceDate),
            it.customerNameSnapshot ?: "Walk-in",
            it.invoiceType.replace("_", " "),
            MoneyFormatter.formatPaise(it.grandTotalPaise),
            MoneyFormatter.formatPaise(it.paidAmountPaise),
            MoneyFormatter.formatPaise(it.dueAmountPaise),
          )
        },
    )
  }

  private suspend fun buildProductWiseSales(start: Long, end: Long): GeneratedReport {
    val rows = reportsDao.getProductWiseSales(start, end)
    val totalRev = rows.sumOf { it.revenuePaise }
    val totalMargin = rows.sumOf { it.revenuePaise - it.costPaise }
    return GeneratedReport(
      kind = ReportKind.PRODUCT_WISE_SALES,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Products Sold" to "${rows.size}",
          "Total Revenue" to MoneyFormatter.formatPaise(totalRev),
          "Est. Margin" to MoneyFormatter.formatPaise(totalMargin),
        ),
      columns = listOf("Product", "HSN", "Qty Sold", "Revenue", "COGS", "Margin"),
      rows =
        rows.map {
          listOf(
            it.productName,
            it.hsnCode ?: "-",
            MoneyFormatter.formatMilliQty(it.quantityMilli),
            MoneyFormatter.formatPaise(it.revenuePaise),
            MoneyFormatter.formatPaise(it.costPaise),
            MoneyFormatter.formatPaise(it.revenuePaise - it.costPaise),
          )
        },
    )
  }

  private suspend fun buildCategoryWiseSales(start: Long, end: Long): GeneratedReport {
    val rows = reportsDao.getCategoryWiseSales(start, end)
    return GeneratedReport(
      kind = ReportKind.CATEGORY_WISE_SALES,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Categories" to "${rows.size}",
          "Total Revenue" to MoneyFormatter.formatPaise(rows.sumOf { it.revenuePaise }),
        ),
      columns = listOf("Category", "Products", "Qty Sold", "Revenue"),
      rows =
        rows.map {
          listOf(
            it.categoryName,
            "${it.itemCount}",
            MoneyFormatter.formatMilliQty(it.quantityMilli),
            MoneyFormatter.formatPaise(it.revenuePaise),
          )
        },
    )
  }

  private suspend fun buildCustomerWiseSales(start: Long, end: Long): GeneratedReport {
    val rows = reportsDao.getCustomerWiseSales(start, end)
    return GeneratedReport(
      kind = ReportKind.CUSTOMER_WISE_SALES,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Customers" to "${rows.size}",
          "Sales Volume" to MoneyFormatter.formatPaise(rows.sumOf { it.totalSalesPaise }),
          "Total Outstanding" to MoneyFormatter.formatPaise(rows.sumOf { it.outstandingPaise }),
        ),
      columns = listOf("Customer", "Phone", "Invoices", "Sales", "Paid", "Balance"),
      rows =
        rows.map {
          listOf(
            it.customerName,
            it.phone ?: "-",
            "${it.invoiceCount}",
            MoneyFormatter.formatPaise(it.totalSalesPaise),
            MoneyFormatter.formatPaise(it.paidPaise),
            MoneyFormatter.formatPaise(it.outstandingPaise),
          )
        },
    )
  }

  private suspend fun buildPurchaseReport(start: Long, end: Long): GeneratedReport {
    val rows =
      purchaseDao.getAllPurchases().filter {
        it.purchaseStatus != DocumentStatus.CANCELLED.name && it.purchaseDate in start..end
      }
    return GeneratedReport(
      kind = ReportKind.PURCHASE_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Bills" to "${rows.size}",
          "Total Purchases" to MoneyFormatter.formatPaise(rows.sumOf { it.totalAmountPaise }),
          "Payable Due" to MoneyFormatter.formatPaise(rows.sumOf { it.outstandingAmountPaise }),
        ),
      columns = listOf("Bill #", "Date", "Supplier", "Tax", "Total", "Paid", "Due"),
      rows =
        rows.map {
          listOf(
            it.purchaseNumber,
            DateTimeHelper.formatDateIst(it.purchaseDate),
            it.supplierNameSnapshot ?: "Supplier",
            MoneyFormatter.formatPaise(it.taxPaise),
            MoneyFormatter.formatPaise(it.totalAmountPaise),
            MoneyFormatter.formatPaise(it.paidAmountPaise),
            MoneyFormatter.formatPaise(it.outstandingAmountPaise),
          )
        },
    )
  }

  private suspend fun buildSupplierWisePurchase(start: Long, end: Long): GeneratedReport {
    val rows = reportsDao.getSupplierWisePurchases(start, end)
    return GeneratedReport(
      kind = ReportKind.SUPPLIER_WISE_PURCHASE,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Suppliers" to "${rows.size}",
          "Purchases" to MoneyFormatter.formatPaise(rows.sumOf { it.totalPurchasePaise }),
          "Payable" to MoneyFormatter.formatPaise(rows.sumOf { it.payablePaise }),
        ),
      columns = listOf("Supplier", "Phone", "Bills", "Purchased", "Paid", "Payable"),
      rows =
        rows.map {
          listOf(
            it.supplierName,
            it.phone ?: "-",
            "${it.billCount}",
            MoneyFormatter.formatPaise(it.totalPurchasePaise),
            MoneyFormatter.formatPaise(it.paidPaise),
            MoneyFormatter.formatPaise(it.payablePaise),
          )
        },
    )
  }

  private suspend fun buildProfitAndLoss(start: Long, end: Long): GeneratedReport {
    val sales = reportsDao.getSalesSummary(start, end)
    val salesReturns = reportsDao.sumSalesReturns(start, end)
    val cogs = reportsDao.getProductWiseSales(start, end).sumOf { it.costPaise }
    val expenses = dashboardDao.sumExpensesInRange(start, end)
    val netSales = sales.grandTotalPaise - salesReturns
    val grossProfit = netSales - cogs
    val netProfit = grossProfit - expenses
    return GeneratedReport(
      kind = ReportKind.PROFIT_AND_LOSS,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Net Sales" to MoneyFormatter.formatPaise(netSales),
          "Gross Profit" to MoneyFormatter.formatPaise(grossProfit),
          "Expenses" to MoneyFormatter.formatPaise(expenses),
          "Net Profit" to MoneyFormatter.formatPaise(netProfit),
        ),
      columns = listOf("Particular", "Amount"),
      rows =
        listOf(
          listOf("Gross Sales Revenue", MoneyFormatter.formatPaise(sales.grandTotalPaise)),
          listOf("Less: Sales Returns", MoneyFormatter.formatPaise(salesReturns)),
          listOf("Net Sales", MoneyFormatter.formatPaise(netSales)),
          listOf("Less: Cost of Goods Sold (COGS)", MoneyFormatter.formatPaise(cogs)),
          listOf("Gross Profit", MoneyFormatter.formatPaise(grossProfit)),
          listOf("Less: Operating Expenses", MoneyFormatter.formatPaise(expenses)),
          listOf("Net Profit / (Loss)", MoneyFormatter.formatPaise(netProfit)),
        ),
    )
  }

  private suspend fun buildGstSummary(start: Long, end: Long): GeneratedReport {
    val sales = reportsDao.getSalesSummary(start, end)
    val outputTax = sales.cgstPaise + sales.sgstPaise + sales.igstPaise + sales.cessPaise
    val inputTax = reportsDao.sumInputPurchaseGst(start, end)
    val netGst = outputTax - inputTax
    return GeneratedReport(
      kind = ReportKind.GST_SUMMARY,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Output GST" to MoneyFormatter.formatPaise(outputTax),
          "Input ITC" to MoneyFormatter.formatPaise(inputTax),
          "Net Payable" to MoneyFormatter.formatPaise(netGst),
        ),
      columns = listOf("Tax Head", "Amount"),
      rows =
        listOf(
          listOf("Total Taxable Outward Supply", MoneyFormatter.formatPaise(sales.taxablePaise)),
          listOf("Output CGST", MoneyFormatter.formatPaise(sales.cgstPaise)),
          listOf("Output SGST", MoneyFormatter.formatPaise(sales.sgstPaise)),
          listOf("Output IGST", MoneyFormatter.formatPaise(sales.igstPaise)),
          listOf("Output Cess", MoneyFormatter.formatPaise(sales.cessPaise)),
          listOf("Total Output GST", MoneyFormatter.formatPaise(outputTax)),
          listOf("Total Input GST (Purchases)", MoneyFormatter.formatPaise(inputTax)),
          listOf("Net GST Liability", MoneyFormatter.formatPaise(netGst)),
        ),
    )
  }

  private suspend fun buildGstr1Summary(start: Long, end: Long): GeneratedReport {
    val slabs = reportsDao.getSalesGstBySlab(start, end)
    val totalTax = slabs.sumOf { it.totalTaxPaise }
    return GeneratedReport(
      kind = ReportKind.GSTR1_LIKE,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Tax Slabs" to "${slabs.size}",
          "Taxable Value" to MoneyFormatter.formatPaise(slabs.sumOf { it.taxablePaise }),
          "Total Output Tax" to MoneyFormatter.formatPaise(totalTax),
        ),
      columns = listOf("GST Slab", "Taxable Value", "CGST", "SGST", "IGST", "Cess", "Total Tax"),
      rows =
        slabs.map {
          listOf(
            MoneyFormatter.formatBpsPercent(it.gstRateBps),
            MoneyFormatter.formatPaise(it.taxablePaise),
            MoneyFormatter.formatPaise(it.cgstPaise),
            MoneyFormatter.formatPaise(it.sgstPaise),
            MoneyFormatter.formatPaise(it.igstPaise),
            MoneyFormatter.formatPaise(it.cessPaise),
            MoneyFormatter.formatPaise(it.totalTaxPaise),
          )
        },
    )
  }

  private suspend fun buildStockSummary(start: Long, end: Long): GeneratedReport {
    val products = productDao.getAllProducts(false)
    val units = productDao.getAllUnits().associateBy { it.id }
    val costVal = products.filter { it.currentStockMilli > 0 }.sumOf { (it.currentStockMilli * it.purchasePricePaise) / 1000L }
    val sellVal = products.filter { it.currentStockMilli > 0 }.sumOf { (it.currentStockMilli * it.sellingPricePaise) / 1000L }
    return GeneratedReport(
      kind = ReportKind.STOCK_SUMMARY,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Total SKUs" to "${products.size}",
          "Stock Cost Value" to MoneyFormatter.formatPaise(costVal),
          "Selling Value" to MoneyFormatter.formatPaise(sellVal),
        ),
      columns = listOf("Product", "SKU", "Stock", "Cost Price", "Sell Price", "Stock Value"),
      rows =
        products.map { p ->
          val unitShort = units[p.unitId]?.shortName ?: "PCS"
          val valPaise = (p.currentStockMilli * p.purchasePricePaise) / 1000L
          listOf(
            p.productName,
            p.sku ?: "-",
            "${MoneyFormatter.formatMilliQty(p.currentStockMilli)} $unitShort",
            MoneyFormatter.formatPaise(p.purchasePricePaise),
            MoneyFormatter.formatPaise(p.sellingPricePaise),
            MoneyFormatter.formatPaise(valPaise),
          )
        },
    )
  }

  private suspend fun buildLowStockReport(start: Long, end: Long): GeneratedReport {
    val items =
      productDao.getLowAndOutOfStockProducts().filter { it.currentStockMilli > 0L }
    return GeneratedReport(
      kind = ReportKind.LOW_STOCK_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards = listOf("Low Stock Items" to "${items.size}"),
      columns = listOf("Product", "Current Stock", "Min Level", "Suggested Reorder"),
      rows =
        items.map { p ->
          val target = maxOf(p.maximumStockMilli, p.minimumStockMilli * 2L)
          val reorder = (target - p.currentStockMilli).coerceAtLeast(1000L)
          listOf(
            p.productName,
            MoneyFormatter.formatMilliQty(p.currentStockMilli),
            MoneyFormatter.formatMilliQty(p.minimumStockMilli),
            MoneyFormatter.formatMilliQty(reorder),
          )
        },
    )
  }

  private suspend fun buildOutOfStockReport(start: Long, end: Long): GeneratedReport {
    val items =
      productDao.getLowAndOutOfStockProducts().filter { it.currentStockMilli <= 0L }
    return GeneratedReport(
      kind = ReportKind.OUT_OF_STOCK_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards = listOf("Out of Stock" to "${items.size}"),
      columns = listOf("Product", "SKU", "Current Stock", "Min Level"),
      rows =
        items.map { p ->
          listOf(
            p.productName,
            p.sku ?: "-",
            MoneyFormatter.formatMilliQty(p.currentStockMilli),
            MoneyFormatter.formatMilliQty(p.minimumStockMilli),
          )
        },
    )
  }

  private suspend fun buildStockMovementReport(start: Long, end: Long): GeneratedReport {
    val rows = inventoryDao.searchStockMovementsPaged(null, null, "", start, end, 300, 0)
    val products = productDao.getAllProducts(true).associateBy { it.id }
    return GeneratedReport(
      kind = ReportKind.STOCK_MOVEMENT_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards = listOf("Movements" to "${rows.size}"),
      columns = listOf("Date", "Product", "Type", "Qty", "Before -> After", "Reference"),
      rows =
        rows.map { m ->
          listOf(
            DateTimeHelper.formatDateIst(m.movementDate),
            products[m.productId]?.productName ?: "#${m.productId}",
            m.movementType,
            MoneyFormatter.formatMilliQty(m.quantityMilli),
            "${MoneyFormatter.formatMilliQty(m.previousStockMilli)} -> ${MoneyFormatter.formatMilliQty(m.newStockMilli)}",
            m.referenceNumber ?: m.notes ?: "-",
          )
        },
    )
  }

  private suspend fun buildExpenseReport(start: Long, end: Long): GeneratedReport {
    val rows = purchaseDao.searchExpensesPaged("", start, end, 500, 0)
    val byCat = reportsDao.getExpensesByCategory(start, end)
    val total = rows.sumOf { it.amountPaise }
    return GeneratedReport(
      kind = ReportKind.EXPENSE_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Entries" to "${rows.size}",
          "Categories" to "${byCat.size}",
          "Total Expenses" to MoneyFormatter.formatPaise(total),
        ),
      columns = listOf("Date", "Title", "Category", "Mode", "Amount"),
      rows =
        rows.map {
          listOf(
            DateTimeHelper.formatDateIst(it.expenseDate),
            it.title,
            it.categoryName,
            PaymentMethodType.fromCode(it.paymentMethod).displayName,
            MoneyFormatter.formatPaise(it.amountPaise),
          )
        },
    )
  }

  private suspend fun buildPaymentReport(start: Long, end: Long): GeneratedReport {
    val rows = purchaseDao.searchPaymentsPaged("", start, end, 500, 0).filter { !it.isReversed }
    val inbound = rows.filter { it.paymentDirection == "INBOUND" }.sumOf { it.amountPaise }
    val outbound = rows.filter { it.paymentDirection == "OUTBOUND" }.sumOf { it.amountPaise }
    return GeneratedReport(
      kind = ReportKind.PAYMENT_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Transactions" to "${rows.size}",
          "Inbound Receipts" to MoneyFormatter.formatPaise(inbound),
          "Outbound Payments" to MoneyFormatter.formatPaise(outbound),
        ),
      columns = listOf("Receipt #", "Date", "Direction", "Mode", "Amount", "Reference"),
      rows =
        rows.map {
          listOf(
            it.paymentNumber,
            DateTimeHelper.formatDateIst(it.paymentDate),
            it.paymentDirection,
            PaymentMethodType.fromCode(it.paymentMethod).displayName,
            MoneyFormatter.formatPaise(it.amountPaise),
            it.transactionReference ?: it.notes ?: "-",
          )
        },
    )
  }

  private suspend fun buildCashbookReport(start: Long, end: Long): GeneratedReport {
    val opening = inventoryDao.sumNetCashbookBefore(start, null)
    val inflow = inventoryDao.sumCashbookInflow(start, end, null)
    val outflow = inventoryDao.sumCashbookOutflow(start, end, null)
    val entries = inventoryDao.getCashbookEntriesFilteredPaged(start, end, null, 500, 0)
    return GeneratedReport(
      kind = ReportKind.CASHBOOK_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Opening" to MoneyFormatter.formatPaise(opening),
          "Inflow" to MoneyFormatter.formatPaise(inflow),
          "Outflow" to MoneyFormatter.formatPaise(outflow),
          "Closing" to MoneyFormatter.formatPaise(opening + inflow - outflow),
        ),
      columns = listOf("Date", "Type", "Direction", "Mode", "Amount", "Ref"),
      rows =
        entries.map {
          listOf(
            DateTimeHelper.formatDateIst(it.entryDate),
            it.entryType,
            it.direction,
            PaymentMethodType.fromCode(it.paymentMethod).displayName,
            MoneyFormatter.formatPaise(it.amountPaise),
            it.referenceNumber ?: it.notes ?: "-",
          )
        },
    )
  }

  private suspend fun buildDaybookReport(start: Long, end: Long): GeneratedReport {
    val entries = inventoryDao.getDaybookEntriesPaged(start, end, 500, 0)
    return GeneratedReport(
      kind = ReportKind.DAYBOOK_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Vouchers" to "${entries.size}",
          "Total Debit" to MoneyFormatter.formatPaise(entries.sumOf { it.debitPaise }),
          "Total Credit" to MoneyFormatter.formatPaise(entries.sumOf { it.creditPaise }),
        ),
      columns = listOf("Date", "Voucher Type", "Voucher #", "Party", "Debit", "Credit"),
      rows =
        entries.map {
          listOf(
            DateTimeHelper.formatDateIst(it.entryDate),
            it.voucherType,
            it.voucherNumber,
            it.partyName ?: "-",
            MoneyFormatter.formatPaise(it.debitPaise),
            MoneyFormatter.formatPaise(it.creditPaise),
          )
        },
    )
  }

  private suspend fun buildCustomerOutstanding(start: Long, end: Long): GeneratedReport {
    val customers =
      partyDao.getAllCustomers()
        .filter { it.currentBalancePaise != 0L }
        .sortedByDescending { it.currentBalancePaise }
    val total = customers.filter { it.currentBalancePaise > 0L }.sumOf { it.currentBalancePaise }
    return GeneratedReport(
      kind = ReportKind.CUSTOMER_OUTSTANDING,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Customers" to "${customers.size}",
          "Total Receivable" to MoneyFormatter.formatPaise(total),
        ),
      columns = listOf("Customer", "Phone", "Credit Limit", "Balance"),
      rows =
        customers.map {
          listOf(
            it.customerName,
            it.phone ?: "-",
            if (it.creditLimitPaise > 0L) MoneyFormatter.formatPaise(it.creditLimitPaise) else "No Limit",
            MoneyFormatter.formatPaise(it.currentBalancePaise),
          )
        },
    )
  }

  private suspend fun buildSupplierOutstanding(start: Long, end: Long): GeneratedReport {
    val suppliers =
      partyDao.getAllSuppliers()
        .filter { it.currentBalancePaise != 0L }
        .sortedByDescending { it.currentBalancePaise }
    val total = suppliers.filter { it.currentBalancePaise > 0L }.sumOf { it.currentBalancePaise }
    return GeneratedReport(
      kind = ReportKind.SUPPLIER_OUTSTANDING,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Suppliers" to "${suppliers.size}",
          "Total Payable" to MoneyFormatter.formatPaise(total),
        ),
      columns = listOf("Supplier", "Phone", "GSTIN", "Payable Balance"),
      rows =
        suppliers.map {
          listOf(
            it.supplierName,
            it.phone ?: "-",
            it.gstin ?: "-",
            MoneyFormatter.formatPaise(it.currentBalancePaise),
          )
        },
    )
  }

  private suspend fun buildExpiryReport(start: Long, end: Long): GeneratedReport {
    val cutoff = DateTimeHelper.addDaysIst(System.currentTimeMillis(), 30)
    val batches = productDao.getExpiringBatches(cutoff)
    val products = productDao.getAllProducts(false).associateBy { it.id }
    val now = System.currentTimeMillis()
    return GeneratedReport(
      kind = ReportKind.EXPIRY_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Expiring Batches" to "${batches.size}",
          "Already Expired" to "${batches.count { (it.expiryDate ?: Long.MAX_VALUE) < now }}",
        ),
      columns = listOf("Product", "Batch #", "Expiry Date", "Qty Available", "Status"),
      rows =
        batches.map { b ->
          val exp = b.expiryDate
          val status = if (exp != null && exp < now) "EXPIRED" else "EXPIRING SOON"
          listOf(
            products[b.productId]?.productName ?: "#${b.productId}",
            b.batchNumber,
            exp?.let { DateTimeHelper.formatDateIst(it) } ?: "-",
            MoneyFormatter.formatMilliQty(b.availableQtyMilli),
            status,
          )
        },
    )
  }

  private suspend fun buildUdhaarAgeingReport(start: Long, end: Long): GeneratedReport {
    val analyticsResult = udhaarAndReminderRepository.getUdhaarRecoveryAnalytics(start, end)
    val analytics =
      (analyticsResult as? AppResult.Success)?.data
        ?: return GeneratedReport(
          kind = ReportKind.UDHAAR_AGEING_REPORT,
          startMillis = start,
          endMillis = end,
          summaryCards = emptyList(),
          columns = listOf("Customer", "1-7 Days", "8-15 Days", "16-30 Days", "30+ Days", "Total"),
          rows = emptyList(),
        )
    val b30Plus = analytics.ageingBuckets.sumOf { it.bucket30PlusPaise }
    val totalOut = analytics.ageingBuckets.sumOf { it.totalOutstandingPaise }
    return GeneratedReport(
      kind = ReportKind.UDHAAR_AGEING_REPORT,
      startMillis = start,
      endMillis = end,
      summaryCards =
        listOf(
          "Overdue Customers" to "${analytics.activeOverdueCustomers}",
          "30+ Days Critical" to MoneyFormatter.formatPaise(b30Plus),
          "Total Outstanding" to MoneyFormatter.formatPaise(totalOut),
        ),
      columns = listOf("Customer", "Not Due", "1-7 Days", "8-15 Days", "16-30 Days", "30+ Days", "Total"),
      rows =
        analytics.ageingBuckets.map { b ->
          listOf(
            b.customerName,
            MoneyFormatter.formatPaise(b.notYetDuePaise),
            MoneyFormatter.formatPaise(b.bucket1To7Paise),
            MoneyFormatter.formatPaise(b.bucket8To15Paise),
            MoneyFormatter.formatPaise(b.bucket16To30Paise),
            MoneyFormatter.formatPaise(b.bucket30PlusPaise),
            MoneyFormatter.formatPaise(b.totalOutstandingPaise),
          )
        },
    )
  }
}

package com.example.features.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.constants.AppConstants
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.KpiStatCard
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboardScreen(
  container: AppContainer,
  onOpenBilling: () -> Unit,
  onOpenInventory: () -> Unit,
  onOpenReports: () -> Unit,
  onEditBusinessProfile: () -> Unit,
  onOpenAddProduct: () -> Unit,
  onOpenNewPurchase: () -> Unit,
  onOpenUdhaarRecovery: () -> Unit,
  onOpenScanner: () -> Unit,
  onOpenExpenses: () -> Unit,
  onOpenInvoiceDetail: (Long) -> Unit,
  onOpenProductDetail: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val viewModel: HomeDashboardViewModel =
    viewModel(
      factory =
        HomeDashboardViewModel.Factory(
          observeBusinessProfileUseCase = container.observeBusinessProfileUseCase,
          businessProfileRepository = container.businessProfileRepository,
          dashboardRepository = container.dashboardRepository,
          productRepository = container.productRepository,
          invoiceRepository = container.invoiceRepository,
          settingsRepository = container.settingsRepository,
        )
    )
  LaunchedEffect(Unit) { viewModel.refreshDashboard() }

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  var showAlertsSheet by remember { mutableStateOf(false) }

  val alertCount =
    (uiState.summary?.lowStockCount ?: 0) +
      (uiState.summary?.outOfStockCount ?: 0) +
      (uiState.summary?.expiringBatchCount ?: 0) +
      (uiState.summary?.overdueInvoicesCount ?: 0)

  Column(modifier = modifier.fillMaxSize().testTag("home_dashboard_screen")) {
    DkdTopBar(
      title = uiState.businessProfile?.businessName ?: AppConstants.APP_NAME,
      subtitle = "${DateTimeHelper.formatDateIst(System.currentTimeMillis())} • ${AppConstants.DEFAULT_CURRENCY_CODE} (₹)",
      actions = {
        IconButton(
          onClick = { showAlertsSheet = true },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("dashboard_alerts_btn"),
        ) {
          BadgedBox(
            badge = {
              if (alertCount > 0) {
                Badge { Text(alertCount.coerceAtMost(99).toString()) }
              }
            }
          ) {
            Icon(
              imageVector = Icons.Outlined.NotificationsActive,
              contentDescription = "Business alerts",
            )
          }
        }
        IconButton(
          onClick = onEditBusinessProfile,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("dashboard_edit_profile_btn"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = "Edit business profile",
          )
        }
      },
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = 840.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        // Business Identity Card
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.size(44.dp)
                  .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Outlined.Business,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = uiState.businessProfile?.businessName ?: AppConstants.APP_NAME,
                style = MaterialTheme.typography.titleLarge,
              )
              uiState.businessProfile?.let { profile ->
                Text(
                  text = "${profile.ownerName} • +91 ${profile.phone}",
                  style = MaterialTheme.typography.bodySmall,
                  color = semantic.secondaryText,
                )
              }
            }
            DkdStatusBadge(
              text = "Offline",
              icon = Icons.Outlined.Lock,
              containerColor = semantic.successContainer,
              contentColor = semantic.success,
            )
          }
          uiState.businessProfile?.let { profile ->
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              val gstLabel =
                when {
                  profile.isGstRegistered && !profile.gstin.isNullOrBlank() -> "GSTIN: ${profile.gstin}"
                  profile.isGstRegistered -> "GST Registered"
                  else -> "Non-GST"
                }
              DkdStatusBadge(text = gstLabel, icon = Icons.Outlined.VerifiedUser)
            }
          }
        }

        // Quick Actions Grid
        Text("Quick Actions", style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            QuickActionButton(
              icon = Icons.AutoMirrored.Outlined.ReceiptLong,
              label = "New Sale",
              testTag = "quick_new_sale_btn",
              onClick = onOpenBilling,
              modifier = Modifier.weight(1f),
            )
            QuickActionButton(
              icon = Icons.Outlined.AddShoppingCart,
              label = "Purchase",
              testTag = "quick_new_purchase_btn",
              onClick = onOpenNewPurchase,
              modifier = Modifier.weight(1f),
            )
            QuickActionButton(
              icon = Icons.Outlined.AddBox,
              label = "Add Item",
              testTag = "quick_add_product_btn",
              onClick = onOpenAddProduct,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            QuickActionButton(
              icon = Icons.Outlined.Payments,
              label = "Collect Udhaar",
              testTag = "quick_collect_udhaar_btn",
              onClick = onOpenUdhaarRecovery,
              modifier = Modifier.weight(1f),
            )
            QuickActionButton(
              icon = Icons.Outlined.QrCodeScanner,
              label = "Scan Barcode",
              testTag = "quick_scan_barcode_btn",
              onClick = onOpenScanner,
              modifier = Modifier.weight(1f),
            )
            QuickActionButton(
              icon = Icons.Outlined.Receipt,
              label = "Expenses",
              testTag = "quick_expenses_btn",
              onClick = onOpenExpenses,
              modifier = Modifier.weight(1f),
            )
          }
        }

        val summary = uiState.summary

        // Prominent Clickable Udhaar Recovery Card
        Surface(
          onClick = onOpenUdhaarRecovery,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("dashboard_udhaar_card"),
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
        ) {
          Column(modifier = Modifier.padding(AppDimensions.SpaceMd)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Outlined.CurrencyRupee, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Udhaar Recovery Center", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              }
              Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open Udhaar Recovery Center")
            }
            Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
            val u = summary?.udhaarSummary
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm)) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Pending Receivables", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
                Text(
                  text = MoneyFormatter.formatPaise(u?.totalPendingReceivablesPaise ?: 0L),
                  style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "${u?.customersWithOutstandingCount ?: 0} customers",
                  style = MaterialTheme.typography.labelSmall,
                  color = semantic.secondaryText,
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text("Overdue Amount", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Text(
                  text = MoneyFormatter.formatPaise(u?.totalOverdueAmountPaise ?: 0L),
                  style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.error,
                )
                Text(
                  text = "${u?.overdueCustomersCount ?: 0} overdue customers",
                  style = MaterialTheme.typography.labelSmall,
                  color = semantic.secondaryText,
                )
              }
            }
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            HorizontalDivider(color = semantic.cardBorder)
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              MiniStat("Due Today", MoneyFormatter.formatPaise(u?.dueTodayAmountPaise ?: 0L))
              MiniStat("Reminders", "${u?.scheduledRemindersTodayCount ?: 0} today")
              MiniStat("Collected Today", MoneyFormatter.formatPaise(u?.collectedTodayPaise ?: 0L))
            }
            if ((u?.dailyCollectionTargetPaise ?: 0L) > 0L) {
              val target = u!!.dailyCollectionTargetPaise
              val progress = (u.collectedTodayPaise.toFloat() / target.toFloat()).coerceIn(0f, 1f)
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Daily Target: ${MoneyFormatter.formatPaise(u.collectedTodayPaise)} / ${MoneyFormatter.formatPaise(target)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.height(4.dp))
              LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
          }
        }

        // 8 Financial Summary Cards
        Text("Business Snapshot", style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            KpiStatCard(
              title = "Today's Sales",
              value = MoneyFormatter.formatPaise(summary?.todaySalesPaise ?: 0L),
              icon = Icons.AutoMirrored.Outlined.TrendingUp,
              onClick = onOpenBilling,
              testTag = "kpi_today_sales",
              modifier = Modifier.weight(1f),
            )
            KpiStatCard(
              title = "Today's Purchase",
              value = MoneyFormatter.formatPaise(summary?.todayPurchasePaise ?: 0L),
              icon = Icons.Outlined.ShoppingBag,
              onClick = onOpenNewPurchase,
              testTag = "kpi_today_purchase",
              modifier = Modifier.weight(1f),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            KpiStatCard(
              title = "Today's Profit",
              value = if (uiState.maskProfitOnHome) "₹ •••••" else MoneyFormatter.formatPaise(summary?.todayProfitPaise ?: 0L),
              icon = Icons.Outlined.CurrencyRupee,
              accentColor = semantic.success,
              onClick = onOpenReports,
              testTag = "kpi_today_profit",
              modifier = Modifier.weight(1f),
            )
            KpiStatCard(
              title = "Cash in Hand",
              value = MoneyFormatter.formatPaise(summary?.cashInHandPaise ?: 0L),
              icon = Icons.Outlined.AccountBalanceWallet,
              testTag = "kpi_cash_in_hand",
              modifier = Modifier.weight(1f),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            KpiStatCard(
              title = "Receivables",
              value = MoneyFormatter.formatPaise(summary?.pendingReceivablesPaise ?: 0L),
              icon = Icons.Outlined.Payments,
              onClick = onOpenUdhaarRecovery,
              testTag = "kpi_receivables",
              modifier = Modifier.weight(1f),
            )
            KpiStatCard(
              title = "Payables",
              value = MoneyFormatter.formatPaise(summary?.pendingPayablesPaise ?: 0L),
              icon = Icons.Outlined.ShoppingBag,
              accentColor = MaterialTheme.colorScheme.error,
              testTag = "kpi_payables",
              modifier = Modifier.weight(1f),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            KpiStatCard(
              title = "Total Expenses",
              value = MoneyFormatter.formatPaise(summary?.totalExpensesPaise ?: 0L),
              subtitle = "Today: ${MoneyFormatter.formatPaise(summary?.todayExpensesPaise ?: 0L)}",
              icon = Icons.Outlined.Receipt,
              onClick = onOpenExpenses,
              testTag = "kpi_expenses",
              modifier = Modifier.weight(1f),
            )
            KpiStatCard(
              title = "Total Stock Value",
              value = MoneyFormatter.formatPaise(summary?.totalStockValuePaise ?: 0L),
              subtitle = "MRP/Sell: ${MoneyFormatter.formatPaise(summary?.totalStockSellingValuePaise ?: 0L)}",
              icon = Icons.Outlined.Inventory2,
              onClick = onOpenInventory,
              testTag = "kpi_stock_value",
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Sales Overview Card
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Sales Overview", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "${summary?.totalProductsCount ?: 0} items • ${summary?.finalizedInvoicesCount ?: 0} bills",
              style = MaterialTheme.typography.labelSmall,
              color = semantic.secondaryText,
            )
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MiniStat("Today", MoneyFormatter.formatPaise(summary?.todaySalesPaise ?: 0L))
            MiniStat("Yesterday", MoneyFormatter.formatPaise(summary?.yesterdaySalesPaise ?: 0L))
            MiniStat("This Week", MoneyFormatter.formatPaise(summary?.thisWeekSalesPaise ?: 0L))
            MiniStat("This Month", MoneyFormatter.formatPaise(summary?.thisMonthSalesPaise ?: 0L))
          }
        }

        // Top Selling Products
        if (!summary?.topSellingProducts.isNullOrEmpty()) {
          DkdSectionCard {
            Text("Top Selling Products", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            summary!!.topSellingProducts.forEach { prod ->
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenProductDetail(prod.productId) }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(prod.productName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                  Text(
                    "Qty sold: ${MoneyFormatter.formatMilliQty(prod.quantitySoldMilli)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.secondaryText,
                  )
                }
                Text(
                  text = MoneyFormatter.formatPaise(prod.revenuePaise),
                  style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        // Recent Transactions
        DkdSectionCard {
          Text("Recent Transactions", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          val txs = summary?.recentTransactions.orEmpty()
          if (txs.isEmpty()) {
            Text(
              text = "No sales, purchases, payments or expenses recorded yet. Create your first invoice or purchase above.",
              style = MaterialTheme.typography.bodySmall,
              color = semantic.secondaryText,
            )
          } else {
            txs.forEach { tx ->
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = tx.transactionType == "SALE") {
                      onOpenInvoiceDetail(tx.referenceId)
                    }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "${tx.transactionType} • ${tx.referenceNumber}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "${tx.partyName ?: "Cash"} • ${DateTimeHelper.formatDateIst(tx.transactionDateMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.secondaryText,
                  )
                }
                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    text = MoneyFormatter.formatPaise(tx.amountPaise),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                  )
                  Text(
                    text = tx.status,
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.secondaryText,
                  )
                }
              }
            }
          }
        }

        // Developer Credit Footer
        Text(
          text = "${AppConstants.APP_NAME} • ${AppConstants.DEVELOPER_CREDIT}",
          style = MaterialTheme.typography.labelSmall,
          color = semantic.secondaryText,
          modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp),
        )
      }
    }
  }

  if (showAlertsSheet) {
    ModalBottomSheet(onDismissRequest = { showAlertsSheet = false }) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
      ) {
        Text("Business Alerts ($alertCount)", style = MaterialTheme.typography.titleLarge)
        if (alertCount == 0) {
          Text("Everything looks healthy! No low stock, expired batches, or overdue bills.", color = semantic.secondaryText)
        }
        if (uiState.lowStockAlerts.isNotEmpty()) {
          Text("Low / Out of Stock (${uiState.lowStockAlerts.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
          uiState.lowStockAlerts.take(10).forEach { prod ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    showAlertsSheet = false
                    onOpenProductDetail(prod.id)
                  }
                  .padding(vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(prod.productName, style = MaterialTheme.typography.bodyMedium)
              Text(
                "Stock: ${MoneyFormatter.formatMilliQty(prod.currentStockMilli)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
        if (uiState.expiringBatches.isNotEmpty()) {
          Text("Expiring Batches (${uiState.expiringBatches.size})", style = MaterialTheme.typography.titleSmall, color = semantic.warning)
          uiState.expiringBatches.take(10).forEach { b ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Batch ${b.batchNumber}", style = MaterialTheme.typography.bodyMedium)
              Text(
                b.expiryDateMillis?.let { DateTimeHelper.formatDateIst(it) } ?: "-",
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }
        if (uiState.overdueInvoices.isNotEmpty()) {
          Text("Overdue Invoices (${uiState.overdueInvoices.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
          uiState.overdueInvoices.take(10).forEach { inv ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    showAlertsSheet = false
                    onOpenInvoiceDetail(inv.id)
                  }
                  .padding(vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                Text("${inv.invoiceNumber} • ${inv.customerNameSnapshot ?: "Customer"}")
              }
              Text(MoneyFormatter.formatPaise(inv.dueAmountPaise), style = MaterialTheme.typography.labelMedium)
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}

@Composable
private fun QuickActionButton(
  icon: ImageVector,
  label: String,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize().testTag(testTag),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun MiniStat(label: String, value: String) {
  Column {
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = LocalDkdSemanticColors.current.secondaryText)
    Text(
      text = value,
      style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
      fontWeight = FontWeight.SemiBold,
    )
  }
}

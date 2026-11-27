package com.example.features.reports

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.transfer.SpreadsheetAndCsvService
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.DateRangePreset
import com.example.domain.models.ReportKind
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DateRangePresetBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiStatCard
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReportsScreen(
  container: AppContainer,
  onOpenReport: (ReportKind) -> Unit,
  modifier: Modifier = Modifier,
) {
  val viewModel: ReportsViewModel =
    viewModel(
      factory = ReportsViewModel.Factory(container.reportsRepository, container.businessProfileRepository)
    )
  LaunchedEffect(Unit) { viewModel.loadAnalytics() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var selectedTab by remember { mutableIntStateOf(0) }
  val groupedReports = remember { ReportKind.entries.groupBy { it.category } }

  Column(modifier = modifier.fillMaxSize().testTag("reports_screen")) {
    DkdTopBar(
      title = "Reports & Analytics",
      subtitle = "21 Business Reports, GST & Insights",
    )

    TabRow(selectedTabIndex = selectedTab) {
      Tab(
        selected = selectedTab == 0,
        onClick = { selectedTab = 0 },
        text = { Text("Reports Directory (${ReportKind.entries.size})") },
        modifier = Modifier.testTag("reports_tab_directory"),
      )
      Tab(
        selected = selectedTab == 1,
        onClick = {
          selectedTab = 1
          viewModel.loadAnalytics()
        },
        text = { Text("Business Analytics") },
        modifier = Modifier.testTag("reports_tab_analytics"),
      )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      if (selectedTab == 0) {
        LazyColumn(
          modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
          contentPadding = PaddingValues(AppDimensions.SpaceMd),
          verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
        ) {
          groupedReports.forEach { (category, kinds) ->
            item(key = "cat_hdr_$category") {
              Text(
                text = category,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
              )
            }
            items(kinds, key = { it.name }) { kind ->
              Surface(
                onClick = { onOpenReport(kind) },
                modifier =
                  Modifier.fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("report_item_${kind.name.lowercase()}"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(AppDimensions.CardStrokeWidth, semantic.cardBorder),
              ) {
                Row(
                  modifier = Modifier.padding(AppDimensions.SpaceSm),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
                ) {
                  Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(kind.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(kind.subtitle, style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
                  }
                  Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open ${kind.title}")
                }
              }
            }
          }
        }
      } else {
        Column(
          modifier =
            Modifier.widthIn(max = 840.dp)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(AppDimensions.SpaceMd),
          verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
        ) {
          DateRangePresetBar(
            selectedPreset = uiState.preset,
            customStartMillis = uiState.startMillis,
            customEndMillis = uiState.endMillis,
            onSelectPreset = { viewModel.setDatePreset(it) },
            onCustomRangeApplied = { s, e -> viewModel.setDatePreset(DateRangePreset.CUSTOM, s, e) },
          )

          val a = uiState.analytics
          if (uiState.isLoading) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
          } else if (a == null) {
            EmptyStatePanel(
              icon = Icons.Outlined.Analytics,
              title = "No Analytics Available",
              message = "Record invoices or purchases to inspect performance analytics.",
            )
          } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              KpiStatCard(
                title = "Sales Growth",
                value = "${if (a.salesGrowthPercent >= 0) "+" else ""}${a.salesGrowthPercent}%",
                subtitle = "vs previous period",
                icon = Icons.AutoMirrored.Outlined.TrendingUp,
                accentColor = if (a.salesGrowthPercent >= 0) semantic.success else MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
              )
              KpiStatCard(
                title = "Inventory Turnover",
                value = "${a.inventoryTurnoverPercent}%",
                subtitle = "COGS vs stock value",
                icon = Icons.Outlined.Analytics,
                modifier = Modifier.weight(1f),
              )
            }

            AnalyticsListCard(
              title = "Best Selling Products (Qty)",
              rows = a.bestSellingByQty.map { it.productName to "${MoneyFormatter.formatMilliQty(it.quantitySoldMilli)} (${MoneyFormatter.formatPaise(it.revenuePaise)})" },
            )
            AnalyticsListCard(
              title = "Highest Revenue Products",
              rows = a.highestRevenueProducts.map { it.productName to MoneyFormatter.formatPaise(it.revenuePaise) },
            )
            AnalyticsListCard(
              title = "Highest Profit Products",
              rows = a.highestProfitProducts.map { it.first to MoneyFormatter.formatPaise(it.second) },
            )
            AnalyticsListCard(
              title = "Slow-Moving Items (Zero/Low Movement)",
              rows = a.slowMovingProducts.map { it.first to "Stock Qty: ${MoneyFormatter.formatMilliQty(it.second)}" },
            )
            AnalyticsListCard(
              title = "Top Customer Contribution",
              rows = a.customerContribution.map { it.first to MoneyFormatter.formatPaise(it.second) },
            )
            AnalyticsListCard(
              title = "Supplier Spend Dependency",
              rows = a.supplierDependency.map { it.first to MoneyFormatter.formatPaise(it.second) },
            )
            AnalyticsListCard(
              title = "Daily Sales Trend",
              rows = a.dailySalesTrend.map { it.first to MoneyFormatter.formatPaise(it.second) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AnalyticsListCard(
  title: String,
  rows: List<Pair<String, String>>,
) {
  val semantic = LocalDkdSemanticColors.current
  DkdSectionCard {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(6.dp))
    if (rows.isEmpty()) {
      Text("No records in selected period.", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
    } else {
      rows.forEach { (left, right) ->
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = left,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
          )
          Text(
            text = right,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@Composable
fun ReportViewerScreen(
  container: AppContainer,
  reportKind: ReportKind,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val viewModel: ReportsViewModel =
    viewModel(
      factory = ReportsViewModel.Factory(container.reportsRepository, container.businessProfileRepository)
    )
  LaunchedEffect(reportKind) { viewModel.loadReport(reportKind) }

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  var exportStatus by remember { mutableStateOf<String?>(null) }

  Column(modifier = Modifier.fillMaxSize().testTag("report_viewer_screen")) {
    DkdTopBar(
      title = reportKind.title,
      subtitle = reportKind.subtitle,
      onNavigateBack = onNavigateBack,
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = 960.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        DateRangePresetBar(
          selectedPreset = uiState.preset,
          customStartMillis = uiState.startMillis,
          customEndMillis = uiState.endMillis,
          onSelectPreset = { viewModel.setDatePreset(it, reloadKind = reportKind) },
          onCustomRangeApplied = { s, e ->
            viewModel.setDatePreset(DateRangePreset.CUSTOM, s, e, reloadKind = reportKind)
          },
        )

        if (!exportStatus.isNullOrBlank()) {
          DkdStatusBadge(
            text = exportStatus!!,
            containerColor = semantic.successContainer,
            contentColor = semantic.success,
          )
        }

        val report = uiState.currentReport
        if (uiState.isLoading) {
          Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        } else if (report != null) {
          // Export Action Row
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DkdOutlinedButton(
              text = "PDF Share",
              onClick = {
                scope.launch {
                  val file =
                    withContext(Dispatchers.IO) {
                      container.pdfAndPrintService.generateReportPdf(report, uiState.businessProfile)
                    }
                  exportStatus = "Saved PDF: ${file.name}"
                  context.startActivity(
                    container.pdfAndPrintService.createShareFileIntent(file, "application/pdf", "Share ${reportKind.title}")
                  )
                }
              },
              modifier = Modifier.weight(1f),
              testTag = "report_export_pdf_btn",
            )
            DkdOutlinedButton(
              text = "Print",
              onClick = {
                scope.launch {
                  val file =
                    withContext(Dispatchers.IO) {
                      container.pdfAndPrintService.generateReportPdf(report, uiState.businessProfile)
                    }
                  container.pdfAndPrintService.printPdfWithSystemPrintManager(file, reportKind.title)
                }
              },
              modifier = Modifier.weight(1f),
              testTag = "report_print_pdf_btn",
            )
            DkdOutlinedButton(
              text = "CSV",
              onClick = {
                scope.launch {
                  val file =
                    withContext(Dispatchers.IO) {
                      val dir = container.localPreferences.getExportDirectory().apply { mkdirs() }
                      val out = File(dir, "rpt_${reportKind.name.lowercase()}_${System.currentTimeMillis()}.csv")
                      SpreadsheetAndCsvService.exportCsv(out, report.columns, report.rows)
                    }
                  exportStatus = "Exported CSV: ${file.name}"
                  context.startActivity(
                    container.pdfAndPrintService.createShareFileIntent(file, "text/csv", "Share Report CSV")
                  )
                }
              },
              modifier = Modifier.weight(1f),
              testTag = "report_export_csv_btn",
            )
            DkdOutlinedButton(
              text = "Excel",
              onClick = {
                scope.launch {
                  val file =
                    withContext(Dispatchers.IO) {
                      val dir = container.localPreferences.getExportDirectory().apply { mkdirs() }
                      val out = File(dir, "rpt_${reportKind.name.lowercase()}_${System.currentTimeMillis()}.xlsx")
                      SpreadsheetAndCsvService.exportXlsx(out, reportKind.title, report.columns, report.rows)
                    }
                  exportStatus = "Exported Excel: ${file.name}"
                  context.startActivity(
                    container.pdfAndPrintService.createShareFileIntent(
                      file,
                      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                      "Share Report Excel",
                    )
                  )
                }
              },
              modifier = Modifier.weight(1f),
              testTag = "report_export_xlsx_btn",
            )
          }

          // Summary KPIs
          report.summaryCards.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              pair.forEach { (title, value) ->
                KpiStatCard(
                  title = title,
                  value = value,
                  icon = Icons.Outlined.TableChart,
                  modifier = Modifier.weight(1f),
                )
              }
              if (pair.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }

          // Scrollable Tabular Data
          DkdSectionCard {
            Text(
              text = "${report.rows.size} row(s) • ${DateTimeHelper.formatDateIst(report.startMillis)} – ${DateTimeHelper.formatDateIst(report.endMillis)}",
              style = MaterialTheme.typography.labelSmall,
              color = semantic.secondaryText,
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (report.rows.isEmpty()) {
              Text("No rows found for this period.", color = semantic.secondaryText)
            } else {
              val hScroll = rememberScrollState()
              Column(modifier = Modifier.fillMaxWidth().horizontalScroll(hScroll)) {
                // Header
                Row(
                  modifier =
                    Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                      .padding(vertical = 8.dp, horizontal = 6.dp),
                ) {
                  report.columns.forEach { col ->
                    Text(
                      text = col,
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.width(120.dp).padding(horizontal = 4.dp),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                HorizontalDivider(color = semantic.cardBorder)
                report.rows.forEachIndexed { rIdx, row ->
                  Row(
                    modifier =
                      Modifier.background(
                        if (rIdx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surface
                      )
                        .padding(vertical = 7.dp, horizontal = 6.dp),
                  ) {
                    report.columns.indices.forEach { cIdx ->
                      Text(
                        text = row.getOrElse(cIdx) { "-" },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        modifier = Modifier.width(120.dp).padding(horizontal = 4.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                  HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.4f))
                }
              }
            }
          }
        }
      }
    }
  }
}

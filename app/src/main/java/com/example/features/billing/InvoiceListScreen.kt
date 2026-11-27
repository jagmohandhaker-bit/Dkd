package com.example.features.billing

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AssignmentReturn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.DocumentStatus
import com.example.domain.models.PaymentStatus
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun InvoiceListScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
  onOpenInvoiceDetail: (Long) -> Unit,
  onOpenSalesReturns: () -> Unit,
) {
  val viewModel: BillingViewModel =
    viewModel(
      factory =
        BillingViewModel.Factory(
          container.invoiceRepository,
          container.productRepository,
          container.customerRepository,
          container.paymentRepository,
          container.businessProfileRepository,
          container.settingsRepository,
          container.udhaarAndReminderRepository,
          container.financialCalculationService,
          container.taxCalculationService,
        )
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var query by remember { mutableStateOf("") }
  var selectedTab by remember { mutableStateOf("ALL") }

  LaunchedEffect(query, selectedTab) {
    val statusFilter =
      when (selectedTab) {
        "DRAFT" -> DocumentStatus.DRAFT
        "CANCELLED" -> DocumentStatus.CANCELLED
        "FINALIZED" -> DocumentStatus.FINALIZED
        else -> null
      }
    val payFilter = if (selectedTab == "DUE") PaymentStatus.UNPAID else null
    viewModel.loadInvoices(query = query, status = statusFilter, paymentStatus = payFilter)
  }

  Column(modifier = Modifier.fillMaxSize().testTag("invoice_list_screen")) {
    DkdTopBar(
      title = "Sales Invoices (${uiState.invoices.size})",
      subtitle = "Finalized, Drafts, Due & Cancelled",
      onNavigateBack = onNavigateBack,
      actions = {
        IconButton(
          onClick = onOpenSalesReturns,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("open_sales_returns_btn"),
        ) {
          Icon(Icons.Outlined.AssignmentReturn, contentDescription = "Sales returns")
        }
      },
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
        DkdSearchBar(
          query = query,
          onQueryChange = { query = it },
          placeholder = "Search invoice # or customer...",
          testTag = "invoice_list_search",
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            "ALL" to "All",
            "FINALIZED" to "Finalized",
            "DRAFT" to "Drafts",
            "DUE" to "Unpaid",
            "CANCELLED" to "Cancelled",
          ).forEach { (key, lbl) ->
            FilterChip(
              selected = selectedTab == key,
              onClick = { selectedTab = key },
              label = { Text(lbl) },
              modifier = Modifier.testTag("inv_filter_${key.lowercase()}"),
            )
          }
        }
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))

        if (uiState.invoices.isEmpty()) {
          EmptyStatePanel(
            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
            title = "No invoices found",
            message = "Create a new bill from the Billing tab to view records here.",
          )
        } else {
          LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            items(uiState.invoices, key = { it.id }) { inv ->
              Surface(
                onClick = { onOpenInvoiceDetail(inv.id) },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("invoice_card_${inv.id}"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(AppDimensions.CardStrokeWidth, semantic.cardBorder),
              ) {
                Column(modifier = Modifier.padding(AppDimensions.SpaceSm)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(inv.invoiceNumber, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                      Text(
                        "${inv.customerNameSnapshot ?: "Walk-in"} • ${DateTimeHelper.formatDateIst(inv.invoiceDateMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.secondaryText,
                      )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                      Text(
                        MoneyFormatter.formatPaise(inv.grandTotalPaise),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                      )
                      if (inv.dueAmountPaise > 0L) {
                        Text(
                          "Due: ${MoneyFormatter.formatPaise(inv.dueAmountPaise)}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.error,
                        )
                      }
                    }
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DkdStatusBadge(text = inv.status.name)
                    DkdStatusBadge(
                      text = inv.paymentStatus.name,
                      containerColor =
                        when (inv.paymentStatus) {
                          PaymentStatus.PAID -> semantic.successContainer
                          PaymentStatus.PARTIAL -> semantic.warningContainer
                          PaymentStatus.UNPAID -> MaterialTheme.colorScheme.errorContainer
                        },
                      contentColor =
                        when (inv.paymentStatus) {
                          PaymentStatus.PAID -> semantic.success
                          PaymentStatus.PARTIAL -> MaterialTheme.colorScheme.onSurface
                          PaymentStatus.UNPAID -> MaterialTheme.colorScheme.error
                        },
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

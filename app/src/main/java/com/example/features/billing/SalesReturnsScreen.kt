package com.example.features.billing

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AssignmentReturn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun SalesReturnsScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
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

  LaunchedEffect(query) { viewModel.loadSalesReturns(query) }

  Column(modifier = Modifier.fillMaxSize().testTag("sales_returns_screen")) {
    DkdTopBar(
      title = "Sales Returns (${uiState.salesReturns.size})",
      subtitle = "Credit notes, restocked & damaged returns",
      onNavigateBack = onNavigateBack,
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
        DkdSearchBar(
          query = query,
          onQueryChange = { query = it },
          placeholder = "Search return number or reason...",
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        if (uiState.salesReturns.isEmpty()) {
          EmptyStatePanel(
            icon = Icons.Outlined.AssignmentReturn,
            title = "No Sales Returns",
            message = "Sales returns created from an invoice detail screen appear here.",
          )
        } else {
          LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            items(uiState.salesReturns, key = { it.id }) { ret ->
              DkdSectionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(ret.returnNumber, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                      "${DateTimeHelper.formatDateIst(ret.returnDateMillis)} • ${ret.reason ?: "Return"}",
                      style = MaterialTheme.typography.bodySmall,
                      color = semantic.secondaryText,
                    )
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      MoneyFormatter.formatPaise(ret.totalPaise),
                      style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      "Refunded: ${MoneyFormatter.formatPaise(ret.refundAmountPaise)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = semantic.secondaryText,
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

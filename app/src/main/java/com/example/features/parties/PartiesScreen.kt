package com.example.features.parties

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.Customer
import com.example.domain.models.Supplier
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun PartiesScreen(
  container: AppContainer,
  initialTab: Int = 0,
  onNavigateBack: () -> Unit,
  onOpenCustomerDetail: (Long) -> Unit,
  onOpenSupplierDetail: (Long) -> Unit,
) {
  val viewModel: PartiesViewModel =
    viewModel(
      factory =
        PartiesViewModel.Factory(
          container.customerRepository,
          container.supplierRepository,
          container.ledgerRepository,
          container.invoiceRepository,
          container.purchaseRepository,
          container.paymentRepository,
        )
    )
  LaunchedEffect(Unit) { viewModel.refreshAll() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var selectedTab by remember { mutableIntStateOf(initialTab) }
  var showAddPartyDialog by remember { mutableStateOf(false) }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddPartyDialog = true },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("add_party_fab"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "Add party")
      }
    }
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("parties_screen")) {
      DkdTopBar(
        title = "Parties & Ledgers",
        subtitle = "${uiState.customers.size} Customers • ${uiState.suppliers.size} Suppliers",
        onNavigateBack = onNavigateBack,
      )
      TabRow(selectedTabIndex = selectedTab) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("Customers (${uiState.customers.size})") },
          modifier = Modifier.testTag("parties_tab_customers"),
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("Suppliers (${uiState.suppliers.size})") },
          modifier = Modifier.testTag("parties_tab_suppliers"),
        )
      }

      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
          if (!uiState.errorMessage.isNullOrBlank()) {
            DkdStatusBadge(
              text = uiState.errorMessage!!,
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(6.dp))
          }
          DkdSearchBar(
            query = uiState.query,
            onQueryChange = { viewModel.setQuery(it) },
            placeholder = "Search name, phone, city or GSTIN...",
            testTag = "party_search_input",
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))

          if (selectedTab == 0) {
            if (uiState.customers.isEmpty()) {
              EmptyStatePanel(
                icon = Icons.Outlined.People,
                title = "No customers yet",
                message = "Add customers to track credit sales (Udhaar), credit limits, and reminders.",
                actionLabel = "Add Customer",
                onAction = { showAddPartyDialog = true },
              )
            } else {
              LazyColumn(
                contentPadding = PaddingValues(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
              ) {
                items(uiState.customers, key = { it.id }) { c ->
                  Surface(
                    onClick = { onOpenCustomerDetail(c.id) },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("customer_card_${c.id}"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(AppDimensions.CardStrokeWidth, semantic.cardBorder),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(AppDimensions.SpaceSm),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(c.customerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                          listOfNotNull(c.phone, c.city, c.gstin).joinToString(" • ").ifBlank { "No contact details" },
                          style = MaterialTheme.typography.bodySmall,
                          color = semantic.secondaryText,
                        )
                      }
                      Column(horizontalAlignment = Alignment.End) {
                        Text(
                          MoneyFormatter.formatPaise(c.currentBalancePaise),
                          style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                          fontWeight = FontWeight.Bold,
                          color = if (c.currentBalancePaise > 0) MaterialTheme.colorScheme.error else semantic.success,
                        )
                        Text(
                          if (c.currentBalancePaise > 0) "Receivable" else "Settled",
                          style = MaterialTheme.typography.labelSmall,
                          color = semantic.secondaryText,
                        )
                      }
                    }
                  }
                }
              }
            }
          } else {
            if (uiState.suppliers.isEmpty()) {
              EmptyStatePanel(
                icon = Icons.Outlined.People,
                title = "No suppliers yet",
                message = "Add suppliers to record purchases, payables, and supplier ledgers.",
                actionLabel = "Add Supplier",
                onAction = { showAddPartyDialog = true },
              )
            } else {
              LazyColumn(
                contentPadding = PaddingValues(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
              ) {
                items(uiState.suppliers, key = { it.id }) { s ->
                  Surface(
                    onClick = { onOpenSupplierDetail(s.id) },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("supplier_card_${s.id}"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(AppDimensions.CardStrokeWidth, semantic.cardBorder),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(AppDimensions.SpaceSm),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(s.supplierName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                          listOfNotNull(s.phone, s.city, s.gstin).joinToString(" • ").ifBlank { "No contact details" },
                          style = MaterialTheme.typography.bodySmall,
                          color = semantic.secondaryText,
                        )
                      }
                      Column(horizontalAlignment = Alignment.End) {
                        Text(
                          MoneyFormatter.formatPaise(s.currentBalancePaise),
                          style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                          fontWeight = FontWeight.Bold,
                          color = if (s.currentBalancePaise > 0) MaterialTheme.colorScheme.error else semantic.success,
                        )
                        Text(
                          if (s.currentBalancePaise > 0) "Payable" else "Settled",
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
  }

  if (showAddPartyDialog) {
    val isCustomer = selectedTab == 0
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var openingStr by remember { mutableStateOf("") }
    var limitStr by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showAddPartyDialog = false },
      title = { Text(if (isCustomer) "Add Customer" else "Add Supplier") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
        ) {
          DkdTextField(value = name, onValueChange = { name = it }, label = "Name *", testTag = "party_name_input")
          DkdTextField(
            value = phone,
            onValueChange = { phone = it },
            label = "Phone (10 digits)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            testTag = "party_phone_input",
          )
          DkdTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = "GSTIN (Optional)")
          DkdTextField(value = address, onValueChange = { address = it }, label = "Address")
          DkdTextField(value = state, onValueChange = { state = it }, label = "State / State Code (e.g. 08-RJ)")
          DkdTextField(
            value = openingStr,
            onValueChange = { openingStr = it },
            label = "Opening Balance (₹)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          )
          if (isCustomer) {
            DkdTextField(
              value = limitStr,
              onValueChange = { limitStr = it },
              label = "Credit Limit (₹, 0 = Unlimited)",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (name.isNotBlank()) {
              val openPaise = MoneyFormatter.parseRupeesToPaise(openingStr) ?: 0L
              if (isCustomer) {
                viewModel.saveCustomer(
                  existingId = null,
                  customer =
                    Customer(
                      customerName = name.trim(),
                      phone = phone.trim().takeIf { it.isNotEmpty() },
                      gstin = gstin.trim().takeIf { it.isNotEmpty() },
                      address = address.trim().takeIf { it.isNotEmpty() },
                      state = state.trim().takeIf { it.isNotEmpty() },
                      openingBalancePaise = openPaise,
                      currentBalancePaise = openPaise,
                      creditLimitPaise = MoneyFormatter.parseRupeesToPaise(limitStr) ?: 0L,
                    ),
                ) { showAddPartyDialog = false }
              } else {
                viewModel.saveSupplier(
                  existingId = null,
                  supplier =
                    Supplier(
                      supplierName = name.trim(),
                      phone = phone.trim().takeIf { it.isNotEmpty() },
                      gstin = gstin.trim().takeIf { it.isNotEmpty() },
                      address = address.trim().takeIf { it.isNotEmpty() },
                      state = state.trim().takeIf { it.isNotEmpty() },
                      openingBalancePaise = openPaise,
                      currentBalancePaise = openPaise,
                    ),
                ) { showAddPartyDialog = false }
              }
            }
          },
          modifier = Modifier.testTag("save_party_btn"),
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAddPartyDialog = false }) { Text("Cancel") } },
    )
  }
}

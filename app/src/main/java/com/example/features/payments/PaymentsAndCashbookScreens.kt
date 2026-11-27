package com.example.features.payments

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.Payment
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiStatCard
import com.example.ui.components.PaymentMethodChipRow
import com.example.ui.components.ReasonPromptDialog
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun PaymentsScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  val viewModel: PaymentsViewModel =
    viewModel(
      factory =
        PaymentsViewModel.Factory(
          container.paymentRepository,
          container.customerRepository,
          container.supplierRepository,
          container.ledgerRepository,
          container.businessProfileRepository,
        )
    )
  LaunchedEffect(Unit) { viewModel.refreshPayments() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  val context = LocalContext.current

  var showAddDialog by remember { mutableStateOf(false) }
  var reverseTarget by remember { mutableStateOf<Payment?>(null) }

  val custMap = remember(uiState.customers) { uiState.customers.associateBy { it.id } }
  val supMap = remember(uiState.suppliers) { uiState.suppliers.associateBy { it.id } }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddDialog = true },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("add_payment_fab"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "Record payment")
      }
    }
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("payments_screen")) {
      DkdTopBar(
        title = "Payments (${uiState.payments.size})",
        subtitle = "Receipts, Payouts, Refunds & PDF Vouchers",
        onNavigateBack = onNavigateBack,
      )

      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
          if (!uiState.statusMessage.isNullOrBlank()) {
            DkdStatusBadge(text = uiState.statusMessage!!, containerColor = semantic.successContainer, contentColor = semantic.success)
            Spacer(modifier = Modifier.height(6.dp))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = uiState.directionFilter == null, onClick = { viewModel.setDirectionFilter(null) }, label = { Text("All") })
            FilterChip(selected = uiState.directionFilter == PaymentDirection.INBOUND, onClick = { viewModel.setDirectionFilter(PaymentDirection.INBOUND) }, label = { Text("Inbound") })
            FilterChip(selected = uiState.directionFilter == PaymentDirection.OUTBOUND, onClick = { viewModel.setDirectionFilter(PaymentDirection.OUTBOUND) }, label = { Text("Outbound") })
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          if (uiState.payments.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Outlined.Payments,
              title = "No Payments Yet",
              message = "Record customer receipts, supplier payments, or refunds.",
              actionLabel = "Record Payment",
              onAction = { showAddDialog = true },
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(bottom = 84.dp),
              verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
            ) {
              items(uiState.payments, key = { it.id }) { pay ->
                val partyName =
                  pay.customerId?.let { custMap[it]?.customerName }
                    ?: pay.supplierId?.let { supMap[it]?.supplierName }
                    ?: "General"
                val partyBal =
                  pay.customerId?.let { custMap[it]?.currentBalancePaise }
                    ?: pay.supplierId?.let { supMap[it]?.currentBalancePaise }
                    ?: 0L
                DkdSectionCard {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${pay.paymentNumber} • $partyName", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text(
                        "${pay.paymentDirection.name} • ${pay.paymentMethod.displayName} • ${DateTimeHelper.formatDateIst(pay.paymentDateMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.secondaryText,
                      )
                      if (pay.isReversed) {
                        Text("REVERSED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                      }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        MoneyFormatter.formatPaise(pay.amountPaise),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (pay.paymentDirection == PaymentDirection.INBOUND) semantic.success else MaterialTheme.colorScheme.error,
                      )
                      IconButton(onClick = {
                        val pdf =
                          container.pdfAndPrintService.generatePaymentReceiptPdf(
                            payment = pay,
                            partyName = partyName,
                            currentBalancePaise = partyBal,
                            businessProfile = uiState.businessProfile,
                          )
                        context.startActivity(
                          container.pdfAndPrintService.createShareFileIntent(pdf, "application/pdf", "Share Payment Receipt")
                        )
                      }) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = "Share payment receipt PDF")
                      }
                      if (!pay.isReversed) {
                        IconButton(onClick = { reverseTarget = pay }) {
                          Icon(Icons.Outlined.Undo, contentDescription = "Reverse payment")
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
  }

  if (showAddDialog) {
    var direction by remember { mutableStateOf(PaymentDirection.INBOUND) }
    var selectedCustomerId by remember { mutableStateOf(uiState.customers.firstOrNull()?.id) }
    var selectedSupplierId by remember { mutableStateOf(uiState.suppliers.firstOrNull()?.id) }
    var amtStr by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethodType.CASH) }
    var ref by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showAddDialog = false },
      title = { Text("Record Payment") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = direction == PaymentDirection.INBOUND, onClick = { direction = PaymentDirection.INBOUND }, label = { Text("Customer Receipt") })
            FilterChip(selected = direction == PaymentDirection.OUTBOUND, onClick = { direction = PaymentDirection.OUTBOUND }, label = { Text("Supplier Payout") })
          }
          if (direction == PaymentDirection.INBOUND && uiState.customers.isNotEmpty()) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              uiState.customers.take(12).forEach { c ->
                FilterChip(selected = selectedCustomerId == c.id, onClick = { selectedCustomerId = c.id }, label = { Text(c.customerName) })
              }
            }
          } else if (direction == PaymentDirection.OUTBOUND && uiState.suppliers.isNotEmpty()) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              uiState.suppliers.take(12).forEach { s ->
                FilterChip(selected = selectedSupplierId == s.id, onClick = { selectedSupplierId = s.id }, label = { Text(s.supplierName) })
              }
            }
          }
          DkdTextField(value = amtStr, onValueChange = { amtStr = it }, label = "Amount (₹) *", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), testTag = "payment_amount_input")
          PaymentMethodChipRow(selected = method, onSelect = { method = it }, includeCredit = false)
          DkdTextField(value = ref, onValueChange = { ref = it }, label = "Reference / UTR")
          DkdTextField(value = notes, onValueChange = { notes = it }, label = "Notes")
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val paise = MoneyFormatter.parseRupeesToPaise(amtStr)
            if (paise != null && paise > 0L) {
              viewModel.recordPayment(
                direction = direction,
                customerId = if (direction == PaymentDirection.INBOUND) selectedCustomerId else null,
                supplierId = if (direction == PaymentDirection.OUTBOUND) selectedSupplierId else null,
                amountPaise = paise,
                method = method,
                reference = ref,
                notes = notes,
              )
              showAddDialog = false
            }
          },
          modifier = Modifier.testTag("save_payment_btn"),
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } },
    )
  }

  reverseTarget?.let { target ->
    ReasonPromptDialog(
      title = "Reverse ${target.paymentNumber}",
      label = "Reason for reversal",
      confirmLabel = "Reverse",
      onConfirm = { reason ->
        viewModel.reversePayment(target.id, reason)
        reverseTarget = null
      },
      onDismiss = { reverseTarget = null },
    )
  }
}

@Composable
fun CashbookDaybookScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  val viewModel: PaymentsViewModel =
    viewModel(
      factory =
        PaymentsViewModel.Factory(
          container.paymentRepository,
          container.customerRepository,
          container.supplierRepository,
          container.ledgerRepository,
          container.businessProfileRepository,
        )
    )
  LaunchedEffect(Unit) { viewModel.refreshCashbookAndDaybook() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  var selectedTab by remember { mutableIntStateOf(0) }

  Column(modifier = Modifier.fillMaxSize().testTag("cashbook_daybook_screen")) {
    DkdTopBar(
      title = "Cashbook & Daybook",
      subtitle = "Cash Flow & Chronological Vouchers",
      onNavigateBack = onNavigateBack,
    )
    TabRow(selectedTabIndex = selectedTab) {
      Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Cashbook (${uiState.cashbookEntries.size})") })
      Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Daybook (${uiState.daybookEntries.size})") })
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
        if (selectedTab == 0) {
          val sum = uiState.cashbookSummary
          if (sum != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              KpiStatCard(
                title = "Total Inflow",
                value = MoneyFormatter.formatPaise(sum.totalInflowPaise),
                icon = Icons.Outlined.AccountBalanceWallet,
                accentColor = semantic.success,
                modifier = Modifier.weight(1f),
              )
              KpiStatCard(
                title = "Total Outflow",
                value = MoneyFormatter.formatPaise(sum.totalOutflowPaise),
                icon = Icons.Outlined.AccountBalanceWallet,
                accentColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
              )
            }
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            KpiStatCard(
              title = "Closing Cash / Bank Balance",
              value = MoneyFormatter.formatPaise(sum.closingBalancePaise),
              icon = Icons.Outlined.AccountBalanceWallet,
            )
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          }
          Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = uiState.cashbookMethodFilter == null, onClick = { viewModel.setCashbookMethodFilter(null) }, label = { Text("All Modes") })
            PaymentMethodType.entries.filter { it != PaymentMethodType.CREDIT }.forEach { m ->
              FilterChip(selected = uiState.cashbookMethodFilter == m, onClick = { viewModel.setCashbookMethodFilter(m) }, label = { Text(m.displayName) })
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          LazyColumn(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            items(uiState.cashbookEntries, key = { it.id }) { e ->
              val isIn = e.direction.uppercase() in setOf("IN", "INFLOW")
              DkdSectionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${e.entryType} • ${e.referenceNumber ?: e.notes ?: "-"}", style = MaterialTheme.typography.titleSmall)
                    Text("${e.paymentMethod.displayName} • ${DateTimeHelper.formatDateTimeIst(e.entryDateMillis)}", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
                  }
                  Text(
                    "${if (isIn) "+" else "-"}${MoneyFormatter.formatPaise(e.amountPaise)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = if (isIn) semantic.success else MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }
        } else {
          if (uiState.daybookEntries.isEmpty()) {
            EmptyStatePanel(icon = Icons.Outlined.MenuBook, title = "No Daybook Entries", message = "Invoices, purchases, payments and expenses automatically populate the Daybook.")
          } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              items(uiState.daybookEntries, key = { it.id }) { d ->
                DkdSectionCard {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${d.voucherType} • ${d.voucherNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                      Text("${d.partyName ?: "-"} • ${DateTimeHelper.formatDateTimeIst(d.entryDateMillis)}", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                      if (d.debitPaise > 0L) Text("Dr ${MoneyFormatter.formatPaise(d.debitPaise)}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.error)
                      if (d.creditPaise > 0L) Text("Cr ${MoneyFormatter.formatPaise(d.creditPaise)}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily), color = semantic.success)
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

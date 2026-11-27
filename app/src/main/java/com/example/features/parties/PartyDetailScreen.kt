package com.example.features.parties

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.LedgerDirection
import com.example.domain.models.PaymentMethodType
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.PaymentMethodChipRow
import com.example.ui.components.ReasonPromptDialog
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun CustomerDetailScreen(
  container: AppContainer,
  customerId: Long,
  onNavigateBack: () -> Unit,
  onOpenInvoiceDetail: (Long) -> Unit,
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
  LaunchedEffect(customerId) { viewModel.loadCustomerDetail(customerId) }

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  val customer = uiState.selectedCustomer

  var showPayDialog by remember { mutableStateOf(false) }
  var showAdjustDialog by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize().testTag("customer_detail_screen")) {
    DkdTopBar(
      title = customer?.customerName ?: "Customer Profile",
      subtitle = customer?.phone,
      onNavigateBack = onNavigateBack,
      actions = {
        if (customer != null) {
          IconButton(
            onClick = { showDeleteDialog = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_customer_btn"),
          ) {
            Icon(Icons.Outlined.Delete, contentDescription = "Delete customer")
          }
        }
      },
    )

    if (customer == null) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Loading customer...", color = semantic.secondaryText)
      }
      return@Column
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = AppDimensions.MaxContentWidth)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        if (!uiState.statusMessage.isNullOrBlank()) {
          DkdStatusBadge(text = uiState.statusMessage!!, containerColor = semantic.successContainer, contentColor = semantic.success)
        }
        if (!uiState.errorMessage.isNullOrBlank()) {
          DkdStatusBadge(text = uiState.errorMessage!!, containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.error)
        }

        // Complete Udhaar & Financial Profile Card
        DkdSectionCard {
          Text("Customer Udhaar Summary", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ProfileMetric("Total Purchases", MoneyFormatter.formatPaise(uiState.customerTotalPurchasesPaise))
            ProfileMetric("Total Paid", MoneyFormatter.formatPaise(uiState.customerTotalPaidPaise))
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ProfileMetric(
              "Total Outstanding",
              MoneyFormatter.formatPaise(customer.currentBalancePaise),
              highlightError = customer.currentBalancePaise > 0,
            )
            ProfileMetric(
              "Overdue Amount",
              MoneyFormatter.formatPaise(uiState.customerOverduePaise),
              highlightError = uiState.customerOverduePaise > 0,
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ProfileMetric(
              "Last Payment",
              uiState.customerLastPaymentDateMillis?.let { DateTimeHelper.formatDateIst(it) } ?: "None",
            )
            ProfileMetric(
              "Next Due Date",
              uiState.customerNextDueDateMillis?.let { DateTimeHelper.formatDateIst(it) } ?: "No pending due",
            )
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdPrimaryButton(
              text = "Receive Payment",
              onClick = { showPayDialog = true },
              testTag = "customer_receive_payment_btn",
              modifier = Modifier.weight(1f),
            )
            DkdOutlinedButton(
              text = "Adjust Ledger",
              onClick = { showAdjustDialog = true },
              testTag = "customer_adjust_ledger_btn",
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Reminder Opt-out / Pause Controls
        DkdSectionCard {
          Text("Payment Reminder Controls", style = MaterialTheme.typography.titleMedium)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Pause Reminders for Customer", style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = customer.remindersPaused,
              onCheckedChange = {
                viewModel.updateCustomerReminderFlags(customer.id, paused = it, excluded = customer.excludedFromReminders)
              },
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Exclude Permanently From Reminders", style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = customer.excludedFromReminders,
              onCheckedChange = {
                viewModel.updateCustomerReminderFlags(customer.id, paused = customer.remindersPaused, excluded = it)
              },
            )
          }
        }

        // Outstanding Invoices
        DkdSectionCard {
          Text("Outstanding Invoices (${uiState.customerOutstandingInvoices.size})", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          if (uiState.customerOutstandingInvoices.isEmpty()) {
            Text("No pending invoices.", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          } else {
            uiState.customerOutstandingInvoices.forEach { inv ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                  Text(
                    "Due: ${inv.dueDateMillis?.let { DateTimeHelper.formatDateIst(it) } ?: "-"} • Total ${MoneyFormatter.formatPaise(inv.grandTotalPaise)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.secondaryText,
                  )
                }
                TextButton(onClick = { onOpenInvoiceDetail(inv.id) }) {
                  Text(MoneyFormatter.formatPaise(inv.dueAmountPaise), color = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }

        // Payment History
        DkdSectionCard {
          Text("Payment History (${uiState.customerPayments.size})", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          if (uiState.customerPayments.isEmpty()) {
            Text("No payments recorded yet.", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          } else {
            uiState.customerPayments.forEach { p ->
              Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${p.paymentNumber} • ${p.paymentMethod.displayName} • ${DateTimeHelper.formatDateIst(p.paymentDateMillis)}")
                Text(MoneyFormatter.formatPaise(p.amountPaise), style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily))
              }
            }
          }
        }

        // Customer Ledger
        DkdSectionCard {
          Text("Ledger Entries (${uiState.customerLedger.size})", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          uiState.customerLedger.take(30).forEach { entry ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${entry.entryType.name} (${entry.direction.name}) • ${entry.referenceNumber ?: entry.notes ?: "-"}", style = MaterialTheme.typography.bodySmall)
                Text(DateTimeHelper.formatDateTimeIst(entry.entryDateMillis), style = MaterialTheme.typography.labelSmall, color = semantic.secondaryText)
              }
              Column(horizontalAlignment = Alignment.End) {
                Text(MoneyFormatter.formatPaise(entry.amountPaise), style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily))
                Text("Bal: ${MoneyFormatter.formatPaise(entry.runningBalancePaise)}", style = MaterialTheme.typography.labelSmall, color = semantic.secondaryText)
              }
            }
          }
        }
      }
    }
  }

  if (showPayDialog && customer != null) {
    var amtStr by remember { mutableStateOf(MoneyFormatter.formatPaise(customer.currentBalancePaise.coerceAtLeast(0L), false).replace(",", "")) }
    var method by remember { mutableStateOf(PaymentMethodType.CASH) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showPayDialog = false },
      title = { Text("Receive Udhaar Payment") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdTextField(
            value = amtStr,
            onValueChange = { amtStr = it },
            label = "Amount (₹)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            testTag = "customer_pay_amount_input",
          )
          PaymentMethodChipRow(selected = method, onSelect = { method = it }, includeCredit = false)
          DkdTextField(value = notes, onValueChange = { notes = it }, label = "Notes / Reference")
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val paise = MoneyFormatter.parseRupeesToPaise(amtStr)
            if (paise != null && paise > 0L) {
              viewModel.recordCustomerPayment(customer.id, paise, method, notes.takeIf { it.isNotBlank() })
              showPayDialog = false
            }
          },
          modifier = Modifier.testTag("confirm_customer_pay_btn"),
        ) { Text("Record") }
      },
      dismissButton = { TextButton(onClick = { showPayDialog = false }) { Text("Cancel") } },
    )
  }

  if (showAdjustDialog && customer != null) {
    var dir by remember { mutableStateOf(LedgerDirection.CREDIT) }
    var amtStr by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAdjustDialog = false },
      title = { Text("Manual Ledger Adjustment") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = dir == LedgerDirection.DEBIT, onClick = { dir = LedgerDirection.DEBIT }, label = { Text("Debit (+Due)") })
            FilterChip(selected = dir == LedgerDirection.CREDIT, onClick = { dir = LedgerDirection.CREDIT }, label = { Text("Credit (-Due)") })
          }
          DkdTextField(value = amtStr, onValueChange = { amtStr = it }, label = "Amount (₹)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
          DkdTextField(value = note, onValueChange = { note = it }, label = "Reason / Note *")
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val p = MoneyFormatter.parseRupeesToPaise(amtStr)
          if (p != null && p > 0L && note.isNotBlank()) {
            viewModel.recordManualAdjustment(isCustomer = true, customer.id, dir, p, note.trim())
            showAdjustDialog = false
          }
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAdjustDialog = false }) { Text("Cancel") } },
    )
  }

  if (showDeleteDialog && customer != null) {
    ReasonPromptDialog(
      title = "Delete ${customer.customerName}",
      label = "Deletion Reason",
      onConfirm = { reason ->
        viewModel.deleteCustomer(customer.id, reason, onDone = onNavigateBack)
        showDeleteDialog = false
      },
      onDismiss = { showDeleteDialog = false },
    )
  }
}

@Composable
fun SupplierDetailScreen(
  container: AppContainer,
  supplierId: Long,
  onNavigateBack: () -> Unit,
  onOpenPurchaseDetail: (Long) -> Unit,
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
  LaunchedEffect(supplierId) { viewModel.loadSupplierDetail(supplierId) }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  val supplier = uiState.selectedSupplier

  var showPayDialog by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize().testTag("supplier_detail_screen")) {
    DkdTopBar(
      title = supplier?.supplierName ?: "Supplier Profile",
      subtitle = supplier?.phone,
      onNavigateBack = onNavigateBack,
    )
    if (supplier == null) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Loading supplier...", color = semantic.secondaryText)
      }
      return@Column
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = AppDimensions.MaxContentWidth)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        DkdSectionCard {
          Text("Payable Balance", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          Text(
            MoneyFormatter.formatPaise(supplier.currentBalancePaise),
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
            fontWeight = FontWeight.Bold,
            color = if (supplier.currentBalancePaise > 0) MaterialTheme.colorScheme.error else semantic.success,
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          DkdPrimaryButton(
            text = "Pay Supplier",
            onClick = { showPayDialog = true },
            testTag = "pay_supplier_btn",
          )
        }

        DkdSectionCard {
          Text("Pending Purchases (${uiState.supplierPendingPurchases.size})", style = MaterialTheme.typography.titleMedium)
          uiState.supplierPendingPurchases.forEach { pur ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column {
                Text(pur.purchaseNumber, style = MaterialTheme.typography.titleSmall)
                Text(DateTimeHelper.formatDateIst(pur.purchaseDateMillis), style = MaterialTheme.typography.labelSmall, color = semantic.secondaryText)
              }
              TextButton(onClick = { onOpenPurchaseDetail(pur.id) }) {
                Text(MoneyFormatter.formatPaise(pur.outstandingAmountPaise))
              }
            }
          }
        }

        DkdSectionCard {
          Text("Supplier Ledger (${uiState.supplierLedger.size})", style = MaterialTheme.typography.titleMedium)
          uiState.supplierLedger.take(30).forEach { entry ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${entry.entryType.name} • ${entry.referenceNumber ?: entry.notes ?: "-"}", style = MaterialTheme.typography.bodySmall)
                Text(DateTimeHelper.formatDateIst(entry.entryDateMillis), style = MaterialTheme.typography.labelSmall, color = semantic.secondaryText)
              }
              Text("Bal: ${MoneyFormatter.formatPaise(entry.runningBalancePaise)}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily))
            }
          }
        }
      }
    }
  }

  if (showPayDialog && supplier != null) {
    var amtStr by remember { mutableStateOf(MoneyFormatter.formatPaise(supplier.currentBalancePaise.coerceAtLeast(0L), false).replace(",", "")) }
    var method by remember { mutableStateOf(PaymentMethodType.BANK_TRANSFER) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showPayDialog = false },
      title = { Text("Pay Supplier") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdTextField(value = amtStr, onValueChange = { amtStr = it }, label = "Amount (₹)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
          PaymentMethodChipRow(selected = method, onSelect = { method = it }, includeCredit = false)
          DkdTextField(value = notes, onValueChange = { notes = it }, label = "Notes / UTR")
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val p = MoneyFormatter.parseRupeesToPaise(amtStr)
          if (p != null && p > 0L) {
            viewModel.recordSupplierPayment(supplier.id, p, method, notes.takeIf { it.isNotBlank() })
            showPayDialog = false
          }
        }) { Text("Record Payment") }
      },
      dismissButton = { TextButton(onClick = { showPayDialog = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun ProfileMetric(label: String, value: String, highlightError: Boolean = false) {
  Column {
    Text(label, style = MaterialTheme.typography.labelSmall, color = LocalDkdSemanticColors.current.secondaryText)
    Text(
      value,
      style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
      fontWeight = FontWeight.Bold,
      color = if (highlightError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
  }
}

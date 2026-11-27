package com.example.features.billing

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.outlined.AssignmentReturn
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.errors.AppResult
import com.example.core.printing.PairedBluetoothPrinter
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.DocumentStatus
import com.example.domain.models.InvoiceTemplateType
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PrintPaperFormat
import com.example.domain.repositories.CreateSalesReturnItemInput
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun InvoiceDetailScreen(
  container: AppContainer,
  invoiceId: Long,
  onNavigateBack: () -> Unit,
  onEditInvoice: (Long) -> Unit,
  onOpenDuplicated: (Long) -> Unit,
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
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  LaunchedEffect(invoiceId) { viewModel.loadInvoiceDetail(invoiceId) }

  var showCollectDialog by remember { mutableStateOf(false) }
  var showCancelDialog by remember { mutableStateOf(false) }
  var showReturnDialog by remember { mutableStateOf(false) }
  var showBluetoothDialog by remember { mutableStateOf(false) }
  var pairedPrinters by remember { mutableStateOf<List<PairedBluetoothPrinter>>(emptyList()) }
  var printStatus by remember { mutableStateOf<String?>(null) }

  var selectedTemplate by remember { mutableStateOf(InvoiceTemplateType.MODERN_ORANGE) }
  var selectedPaper by remember { mutableStateOf(PrintPaperFormat.A4) }

  val btPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        when (val res = container.pdfAndPrintService.getPairedBluetoothPrinters()) {
          is AppResult.Success -> {
            pairedPrinters = res.data
            showBluetoothDialog = true
          }
          is AppResult.Failure -> printStatus = res.error.userMessage
        }
      } else {
        printStatus = "Bluetooth Connect permission denied"
      }
    }

  val invoice = uiState.selectedInvoice

  Column(modifier = Modifier.fillMaxSize().testTag("invoice_detail_screen")) {
    DkdTopBar(
      title = invoice?.invoiceNumber ?: "Invoice Detail",
      subtitle = invoice?.let { "${it.status.name} • ${DateTimeHelper.formatDateIst(it.invoiceDateMillis)}" },
      onNavigateBack = onNavigateBack,
      actions = {
        if (invoice != null && !invoice.isCancelled) {
          IconButton(
            onClick = { onEditInvoice(invoice.id) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_invoice_btn"),
          ) {
            Icon(Icons.Outlined.Edit, contentDescription = "Edit invoice")
          }
          IconButton(
            onClick = { viewModel.duplicateInvoice(invoice.id, onOpenDuplicated) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("duplicate_invoice_btn"),
          ) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate invoice")
          }
        }
      },
    )

    if (invoice == null) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Loading invoice...", color = semantic.secondaryText)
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
        val statusMsg = printStatus ?: uiState.statusMessage
        if (!statusMsg.isNullOrBlank()) {
          DkdStatusBadge(text = statusMsg, containerColor = semantic.successContainer, contentColor = semantic.success)
        }
        if (!uiState.errorMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.errorMessage!!,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
          )
        }

        // Invoice Header Summary
        DkdSectionCard {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f)) {
              Text(invoice.customerNameSnapshot ?: "Walk-in Cash Customer", style = MaterialTheme.typography.titleLarge)
              invoice.customerPhoneSnapshot?.let { Text("Ph: $it", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText) }
              invoice.customerGstinSnapshot?.let { Text("GSTIN: $it", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText) }
            }
            Column(horizontalAlignment = Alignment.End) {
              DkdStatusBadge(text = invoice.status.name)
              Spacer(modifier = Modifier.height(4.dp))
              DkdStatusBadge(text = invoice.paymentStatus.name)
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
              Text("Grand Total", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
              Text(
                MoneyFormatter.formatPaise(invoice.grandTotalPaise),
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("Due Balance", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
              Text(
                MoneyFormatter.formatPaise(invoice.dueAmountPaise),
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = if (invoice.dueAmountPaise > 0) MaterialTheme.colorScheme.error else semantic.success,
              )
            }
          }
          if (uiState.appSettings["inv.show_amount_words"] != "false") {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              MoneyFormatter.amountInWordsIndian(invoice.grandTotalPaise),
              style = MaterialTheme.typography.labelSmall,
              color = semantic.secondaryText,
            )
          }
        }

        // Actions Row
        if (invoice.status == DocumentStatus.DRAFT) {
          DkdPrimaryButton(
            text = "Finalize Draft Invoice",
            onClick = { viewModel.finalizeDraft(invoice.id) },
            testTag = "finalize_draft_btn",
          )
        } else if (!invoice.isCancelled) {
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            if (invoice.dueAmountPaise > 0L) {
              DkdPrimaryButton(
                text = "Collect Payment",
                onClick = { showCollectDialog = true },
                testTag = "collect_invoice_payment_btn",
                modifier = Modifier.weight(1f),
              )
            }
            DkdOutlinedButton(
              text = "Sales Return",
              onClick = { showReturnDialog = true },
              testTag = "create_sales_return_btn",
              modifier = Modifier.weight(1f),
            )
            DkdOutlinedButton(
              text = "Cancel",
              onClick = { showCancelDialog = true },
              testTag = "cancel_invoice_btn",
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Items Table
        DkdSectionCard {
          Text("Line Items (${invoice.items.size})", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          invoice.items.forEach { item ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                  "${MoneyFormatter.formatMilliQty(item.quantityMilli)} ${item.unitSnapshot ?: ""} x ${MoneyFormatter.formatPaise(item.unitPricePaise)} • GST ${MoneyFormatter.formatBpsPercent(item.gstRateBps)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = semantic.secondaryText,
                )
              }
              Text(
                MoneyFormatter.formatPaise(item.totalAmountPaise),
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
          HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = semantic.cardBorder)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("CGST + SGST + IGST", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
            Text(
              MoneyFormatter.formatPaise(invoice.cgstAmountPaise + invoice.sgstAmountPaise + invoice.igstAmountPaise),
              style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
            )
          }
        }

        // PDF, Print & Share Controls
        DkdSectionCard {
          Text("PDF, Print & Share", style = MaterialTheme.typography.titleMedium)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            InvoiceTemplateType.entries.forEach { tpl ->
              FilterChip(selected = selectedTemplate == tpl, onClick = { selectedTemplate = tpl }, label = { Text(tpl.label) })
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PrintPaperFormat.entries.forEach { fmt ->
              FilterChip(selected = selectedPaper == fmt, onClick = { selectedPaper = fmt }, label = { Text(fmt.label) })
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdPrimaryButton(
              text = "Print PDF",
              onClick = {
                val pdf =
                  container.pdfAndPrintService.generateInvoicePdf(
                    invoice = invoice,
                    businessProfile = uiState.businessProfile,
                    taxSettings = uiState.taxSettings,
                    invoiceSettings = uiState.invoiceSettings,
                    template = selectedTemplate,
                    paperFormat = selectedPaper,
                    customFooter = uiState.appSettings["inv.custom_footer"].orEmpty(),
                    includeQrCode = uiState.appSettings["inv.show_qr_code"] != "false",
                  )
                container.pdfAndPrintService.printPdfWithSystemPrintManager(pdf, "Invoice ${invoice.invoiceNumber}")
              },
              testTag = "print_invoice_pdf_btn",
              modifier = Modifier.weight(1f),
            )
            DkdOutlinedButton(
              text = "Share PDF",
              onClick = {
                val pdf =
                  container.pdfAndPrintService.generateInvoicePdf(
                    invoice = invoice,
                    businessProfile = uiState.businessProfile,
                    taxSettings = uiState.taxSettings,
                    invoiceSettings = uiState.invoiceSettings,
                    template = selectedTemplate,
                    paperFormat = selectedPaper,
                    customFooter = uiState.appSettings["inv.custom_footer"].orEmpty(),
                    includeQrCode = uiState.appSettings["inv.show_qr_code"] != "false",
                  )
                context.startActivity(
                  container.pdfAndPrintService.createShareFileIntent(pdf, "application/pdf", "Share Invoice PDF")
                )
              },
              testTag = "share_invoice_pdf_btn",
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdOutlinedButton(
              text = "Thermal BT Print",
              onClick = {
                val hasPerm =
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                      PackageManager.PERMISSION_GRANTED
                  } else true
                if (!hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                  btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                  when (val res = container.pdfAndPrintService.getPairedBluetoothPrinters()) {
                    is AppResult.Success -> {
                      pairedPrinters = res.data
                      showBluetoothDialog = true
                    }
                    is AppResult.Failure -> printStatus = res.error.userMessage
                  }
                }
              },
              testTag = "bluetooth_print_btn",
              modifier = Modifier.weight(1f),
            )
            DkdOutlinedButton(
              text = "WhatsApp Text",
              onClick = {
                val msg =
                  "Bill ${invoice.invoiceNumber} from ${uiState.businessProfile?.businessName ?: "DKD Billing"}: Total ${MoneyFormatter.formatPaise(invoice.grandTotalPaise)}, Paid ${MoneyFormatter.formatPaise(invoice.paidAmountPaise)}, Due ${MoneyFormatter.formatPaise(invoice.dueAmountPaise)}."
                context.startActivity(
                  container.pdfAndPrintService.buildWhatsAppMessageIntent(
                    phoneNumber = invoice.customerPhoneSnapshot,
                    message = msg,
                    preferWhatsAppBusiness = uiState.appSettings["pay.whatsapp_prefer_business"] == "true",
                  )
                )
              },
              testTag = "whatsapp_invoice_btn",
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Payments History
        if (uiState.invoicePayments.isNotEmpty()) {
          DkdSectionCard {
            Text("Payments Received (${uiState.invoicePayments.size})", style = MaterialTheme.typography.titleMedium)
            uiState.invoicePayments.forEach { p ->
              Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${p.paymentNumber} (${p.paymentMethod.displayName}) • ${DateTimeHelper.formatDateIst(p.paymentDateMillis)}")
                Text(MoneyFormatter.formatPaise(p.amountPaise), style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily))
              }
            }
          }
        }
      }
    }
  }

  if (showCollectDialog && invoice != null) {
    var amtStr by remember { mutableStateOf(MoneyFormatter.formatPaise(invoice.dueAmountPaise, false).replace(",", "")) }
    var method by remember { mutableStateOf(PaymentMethodType.CASH) }
    var ref by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showCollectDialog = false },
      title = { Text("Collect Payment (${invoice.invoiceNumber})") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdTextField(
            value = amtStr,
            onValueChange = { amtStr = it },
            label = "Amount Received (₹)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            testTag = "collect_invoice_amt_input",
          )
          PaymentMethodChipRow(selected = method, onSelect = { method = it }, includeCredit = false)
          DkdTextField(value = ref, onValueChange = { ref = it }, label = "Reference / UTR (Optional)")
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val paise = MoneyFormatter.parseRupeesToPaise(amtStr)
            if (paise != null && paise > 0L) {
              viewModel.collectPaymentForInvoice(invoice, paise, method, ref)
              showCollectDialog = false
            }
          },
          modifier = Modifier.testTag("confirm_collect_invoice_pay_btn"),
        ) { Text("Record") }
      },
      dismissButton = { TextButton(onClick = { showCollectDialog = false }) { Text("Cancel") } },
    )
  }

  if (showReturnDialog && invoice != null) {
    val qtyInputs = remember(invoice.id) {
      mutableStateMapOf<Long, String>().apply {
        invoice.items.forEach { item -> put(item.id, "") }
      }
    }
    val damagedFlags = remember(invoice.id) {
      mutableStateMapOf<Long, Boolean>().apply {
        invoice.items.forEach { item -> put(item.id, false) }
      }
    }
    var reason by remember { mutableStateOf("") }
    var refundStr by remember { mutableStateOf("0") }
    AlertDialog(
      onDismissRequest = { showReturnDialog = false },
      title = { Text("Create Sales Return") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
        ) {
          invoice.items.forEach { item ->
            val alreadyRet = uiState.returnedQtyByItemId[item.id] ?: 0L
            val maxRet = (item.quantityMilli - alreadyRet).coerceAtLeast(0L)
            Text(
              "${item.productNameSnapshot} (Max return: ${MoneyFormatter.formatMilliQty(maxRet)})",
              style = MaterialTheme.typography.labelLarge,
            )
            DkdTextField(
              value = qtyInputs[item.id].orEmpty(),
              onValueChange = { qtyInputs[item.id] = it },
              label = "Return Qty",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(
                checked = damagedFlags[item.id] == true,
                onCheckedChange = { damagedFlags[item.id] = it },
              )
              Text("Mark as Damaged Stock (quarantine)", style = MaterialTheme.typography.bodySmall)
            }
          }
          DkdTextField(
            value = refundStr,
            onValueChange = { refundStr = it },
            label = "Cash Refund Amount (₹, 0 = Credit Note)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          )
          DkdTextField(value = reason, onValueChange = { reason = it }, label = "Return Reason")
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val returnItems =
            invoice.items.mapNotNull { item ->
              val q = MoneyFormatter.parseQtyToMilli(qtyInputs[item.id].orEmpty()) ?: 0L
              if (q > 0L && item.productId != null) {
                CreateSalesReturnItemInput(
                  invoiceItemId = item.id,
                  productId = item.productId,
                  quantityMilli = q,
                  unitPricePaise = item.unitPricePaise,
                  gstRateBps = item.gstRateBps,
                  isDamaged = damagedFlags[item.id] == true,
                )
              } else null
            }
          if (returnItems.isNotEmpty()) {
            viewModel.createSalesReturn(
              invoice = invoice,
              items = returnItems,
              refundPaise = MoneyFormatter.parseRupeesToPaise(refundStr) ?: 0L,
              refundMethod = PaymentMethodType.CASH,
              reason = reason.takeIf { it.isNotBlank() },
              onCreated = { showReturnDialog = false },
            )
          }
        }) { Text("Submit Return") }
      },
      dismissButton = { TextButton(onClick = { showReturnDialog = false }) { Text("Cancel") } },
    )
  }

  if (showCancelDialog && invoice != null) {
    ReasonPromptDialog(
      title = "Cancel Invoice ${invoice.invoiceNumber}",
      label = "Cancellation Reason",
      confirmLabel = "Cancel Invoice",
      onConfirm = { reason ->
        viewModel.cancelInvoice(invoice.id, reason)
        showCancelDialog = false
      },
      onDismiss = { showCancelDialog = false },
    )
  }

  if (showBluetoothDialog && invoice != null) {
    AlertDialog(
      onDismissRequest = { showBluetoothDialog = false },
      title = { Text("Select Paired Thermal Printer") },
      text = {
        if (pairedPrinters.isEmpty()) {
          Text("No paired Bluetooth printers found. Pair your 58mm/80mm printer in Android Bluetooth settings first.")
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            pairedPrinters.forEach { printer ->
              DkdOutlinedButton(
                text = "${printer.name} (${printer.address})",
                onClick = {
                  showBluetoothDialog = false
                  scope.launch {
                    val bytes =
                      container.pdfAndPrintService.formatEscPosReceipt(
                        invoice = invoice,
                        businessProfile = uiState.businessProfile,
                        paperFormat = selectedPaper,
                      )
                    val res =
                      withContext(Dispatchers.IO) {
                        container.pdfAndPrintService.sendEscPosToBluetoothPrinter(printer.address, bytes)
                      }
                    printStatus =
                      when (res) {
                        is AppResult.Success -> "Printed to ${printer.name}"
                        is AppResult.Failure -> res.error.userMessage
                      }
                  }
                },
              )
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showBluetoothDialog = false }) { Text("Close") } },
    )
  }
}

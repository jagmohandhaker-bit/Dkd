package com.example.features.billing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.InvoiceType
import com.example.domain.models.PaymentMethodType
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PaymentMethodChipRow
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingScreen(
  container: AppContainer,
  editInvoiceId: Long? = null,
  scannedBarcode: String? = null,
  onClearScannedBarcode: () -> Unit = {},
  onOpenScanner: () -> Unit,
  onOpenInvoiceList: () -> Unit,
  onOpenAddCustomer: () -> Unit,
  onInvoiceSaved: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val viewModel: BillingViewModel =
    viewModel(
      factory =
        BillingViewModel.Factory(
          invoiceRepository = container.invoiceRepository,
          productRepository = container.productRepository,
          customerRepository = container.customerRepository,
          paymentRepository = container.paymentRepository,
          businessProfileRepository = container.businessProfileRepository,
          settingsRepository = container.settingsRepository,
          udhaarAndReminderRepository = container.udhaarAndReminderRepository,
          financialCalculationService = container.financialCalculationService,
          taxCalculationService = container.taxCalculationService,
        )
    )

  LaunchedEffect(Unit) { viewModel.refreshCatalogsAndConfig() }
  LaunchedEffect(editInvoiceId) {
    if (editInvoiceId != null && editInvoiceId > 0L) {
      viewModel.loadInvoiceForEdit(editInvoiceId)
    }
  }
  LaunchedEffect(scannedBarcode) {
    if (!scannedBarcode.isNullOrBlank()) {
      viewModel.addProductByBarcode(scannedBarcode)
      onClearScannedBarcode()
    }
  }

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var showProductPicker by remember { mutableStateOf(false) }
  var showCustomerPicker by remember { mutableStateOf(false) }
  var productSearch by remember { mutableStateOf("") }
  var customerSearch by remember { mutableStateOf("") }
  var editingLineIndex by remember { mutableStateOf<Int?>(null) }

  Column(modifier = modifier.fillMaxSize().testTag("billing_screen")) {
    DkdTopBar(
      title = if (uiState.editingInvoiceId != null) "Edit Bill" else "New Sale / Billing",
      subtitle = uiState.invoiceSettings?.let { "Next: ${it.invoicePrefix}${it.nextInvoiceNumber}" },
      actions = {
        IconButton(
          onClick = onOpenScanner,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("billing_scan_btn"),
        ) {
          Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan barcode to add")
        }
        IconButton(
          onClick = onOpenInvoiceList,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("billing_history_btn"),
        ) {
          Icon(Icons.Outlined.History, contentDescription = "Invoice history")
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
        if (!uiState.errorMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.errorMessage!!,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
          )
        }
        if (!uiState.creditLimitWarning.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.creditLimitWarning!!,
            icon = Icons.Outlined.WarningAmber,
            containerColor = semantic.warningContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
          )
        }

        // Invoice Mode Selector
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            InvoiceType.TAX_INVOICE to "GST Tax Invoice",
            InvoiceType.BILL_OF_SUPPLY to "Bill of Supply",
            InvoiceType.RETAIL_RECEIPT to "Quick Cash Bill",
          ).forEach { (type, label) ->
            FilterChip(
              selected = uiState.invoiceType == type,
              onClick = { viewModel.setInvoiceType(type) },
              label = { Text(label) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("bill_type_${type.name.lowercase()}"),
            )
          }
        }

        // Customer Selector
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Customer", style = MaterialTheme.typography.labelMedium, color = semantic.secondaryText)
              Text(
                text = uiState.selectedCustomer?.customerName ?: uiState.walkInName.ifBlank { "Walk-in Cash Customer" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              uiState.selectedCustomer?.let { c ->
                Text(
                  text = "Udhaar: ${MoneyFormatter.formatPaise(c.currentBalancePaise)} • ${c.phone ?: "No phone"}",
                  style = MaterialTheme.typography.bodySmall,
                  color = if (c.currentBalancePaise > 0) MaterialTheme.colorScheme.error else semantic.secondaryText,
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              TextButton(
                onClick = { showCustomerPicker = true },
                modifier = Modifier.testTag("select_customer_btn"),
              ) {
                Text(if (uiState.selectedCustomer == null) "Select" else "Change")
              }
              IconButton(
                onClick = onOpenAddCustomer,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("billing_add_customer_btn"),
              ) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = "Add new customer")
              }
            }
          }
          if (uiState.selectedCustomer == null) {
            Spacer(modifier = Modifier.height(6.dp))
            DkdTextField(
              value = uiState.walkInName,
              onValueChange = { viewModel.setWalkInName(it) },
              label = "Walk-in Customer Name (Optional)",
              testTag = "walk_in_name_input",
            )
          }
        }

        // Cart Items Section
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Items (${uiState.cartLines.size})", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              TextButton(
                onClick = onOpenScanner,
                modifier = Modifier.testTag("cart_scan_btn"),
              ) {
                Text("Scan")
              }
              TextButton(
                onClick = { showProductPicker = true },
                modifier = Modifier.testTag("add_item_to_bill_btn"),
              ) {
                Text("+ Add Item")
              }
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))

          if (uiState.cartLines.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Outlined.ShoppingCart,
              title = "Cart is empty",
              message = "Tap Add Item or Scan Barcode to build the invoice.",
              actionLabel = "Pick Product",
              onAction = { showProductPicker = true },
            )
          } else {
            uiState.cartLines.forEachIndexed { idx, line ->
              Surface(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { editingLineIndex = idx },
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, semantic.cardBorder),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
              ) {
                Column(modifier = Modifier.padding(10.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(line.product.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                      Text(
                        "${MoneyFormatter.formatPaise(line.unitPricePaise)} • GST ${MoneyFormatter.formatBpsPercent(if (uiState.invoiceType == InvoiceType.TAX_INVOICE) line.gstRateBps else 0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.secondaryText,
                      )
                    }
                    Text(
                      text = MoneyFormatter.formatPaise(line.lineTotalPaise),
                      style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                      fontWeight = FontWeight.Bold,
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      IconButton(
                        onClick = {
                          if (line.quantityMilli <= 1000L) viewModel.removeCartLine(idx)
                          else viewModel.updateCartLine(idx, quantityMilli = line.quantityMilli - 1000L)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                      ) {
                        Icon(Icons.Outlined.Remove, contentDescription = "Decrease quantity")
                      }
                      Text(
                        MoneyFormatter.formatMilliQty(line.quantityMilli),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                      )
                      IconButton(
                        onClick = { viewModel.updateCartLine(idx, quantityMilli = line.quantityMilli + 1000L) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                      ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Increase quantity")
                      }
                    }
                    Row {
                      TextButton(onClick = { editingLineIndex = idx }) { Text("Edit Rate/Disc") }
                      IconButton(onClick = { viewModel.removeCartLine(idx) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Remove item", tint = MaterialTheme.colorScheme.error)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // Totals & Payment Section
        val totals = uiState.totals
        if (totals != null) {
          DkdSectionCard {
            Text("Bill Summary", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            SummaryLine("Subtotal", MoneyFormatter.formatPaise(totals.subtotalPaise))
            if (totals.itemDiscountPaise + totals.invoiceDiscountPaise > 0L) {
              SummaryLine("Discounts", "-${MoneyFormatter.formatPaise(totals.itemDiscountPaise + totals.invoiceDiscountPaise)}")
            }
            SummaryLine("Taxable Amount", MoneyFormatter.formatPaise(totals.taxableAmountPaise))
            if (totals.cgstPaise + totals.sgstPaise > 0L) {
              SummaryLine("CGST + SGST", "${MoneyFormatter.formatPaise(totals.cgstPaise)} + ${MoneyFormatter.formatPaise(totals.sgstPaise)}")
            }
            if (totals.igstPaise > 0L) {
              SummaryLine("IGST", MoneyFormatter.formatPaise(totals.igstPaise))
            }
            if (totals.cessPaise > 0L) {
              SummaryLine("Cess", MoneyFormatter.formatPaise(totals.cessPaise))
            }
            if (totals.roundOffPaise != 0L) {
              SummaryLine("Round Off", MoneyFormatter.formatPaise(totals.roundOffPaise))
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = semantic.cardBorder)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Grand Total", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
              Text(
                MoneyFormatter.formatPaise(totals.grandTotalPaise),
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("billing_grand_total"),
              )
            }

            if (uiState.appSettings["inv.allow_discount"] != "false") {
              var discStr by remember(uiState.invoiceDiscountPaise) {
                mutableStateOf(
                  if (uiState.invoiceDiscountPaise > 0) MoneyFormatter.formatPaise(uiState.invoiceDiscountPaise, false).replace(",", "") else ""
                )
              }
              Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
              DkdTextField(
                value = discStr,
                onValueChange = {
                  discStr = it
                  viewModel.setInvoiceDiscount(MoneyFormatter.parseRupeesToPaise(it) ?: 0L)
                },
                label = "Extra Bill Discount (₹)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                testTag = "invoice_discount_input",
              )
            }

            Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
            Text("Payment Mode & Received Amount", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            PaymentMethodChipRow(
              selected = uiState.paymentMethod,
              onSelect = { viewModel.setPaymentMethod(it) },
            )
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            var paidStr by remember(uiState.paidAmountPaise) {
              mutableStateOf(MoneyFormatter.formatPaise(uiState.paidAmountPaise, false).replace(",", ""))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs), verticalAlignment = Alignment.CenterVertically) {
              DkdTextField(
                value = paidStr,
                onValueChange = {
                  paidStr = it
                  viewModel.setPaidAmount(MoneyFormatter.parseRupeesToPaise(it) ?: 0L, manual = true)
                },
                label = "Paid Now (₹)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                testTag = "billing_paid_input",
              )
              TextButton(onClick = { viewModel.setPaidAmount(totals.grandTotalPaise, manual = true) }) { Text("Full") }
              TextButton(onClick = { viewModel.setPaidAmount(0L, manual = true) }) { Text("Credit (₹0)") }
            }

            if (totals.dueAmountPaise > 0L) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                "Udhaar / Balance Due: ${MoneyFormatter.formatPaise(totals.dueAmountPaise)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error,
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf(0 to "Due Today", 3 to "+3 Days", 7 to "+7 Days", 15 to "+15 Days", 30 to "+30 Days").forEach { (d, lbl) ->
                  FilterChip(
                    selected = uiState.dueDaysFromNow == d,
                    onClick = { viewModel.setDueDays(d) },
                    label = { Text(lbl) },
                  )
                }
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdOutlinedButton(
              text = "Save Draft",
              enabled = !uiState.isLoading,
              onClick = { viewModel.submitInvoice(saveAsDraft = true, onSuccess = onInvoiceSaved) },
              testTag = "save_draft_invoice_btn",
              modifier = Modifier.weight(1f),
            )
            DkdPrimaryButton(
              text = if (uiState.editingInvoiceId != null) "Update & Finalize" else "Finalize Bill",
              enabled = !uiState.isLoading,
              onClick = { viewModel.submitInvoice(saveAsDraft = false, onSuccess = onInvoiceSaved) },
              testTag = "finalize_invoice_btn",
              modifier = Modifier.weight(1f),
            )
          }
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  if (showProductPicker) {
    ModalBottomSheet(onDismissRequest = { showProductPicker = false }) {
      Column(modifier = Modifier.fillMaxWidth().padding(AppDimensions.SpaceMd)) {
        Text("Add Product to Bill", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        DkdSearchBar(
          query = productSearch,
          onQueryChange = { productSearch = it },
          placeholder = "Filter products...",
          testTag = "picker_product_search",
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        val filtered =
          uiState.productsCatalog.filter {
            productSearch.isBlank() ||
              it.productName.contains(productSearch, ignoreCase = true) ||
              it.sku?.contains(productSearch, ignoreCase = true) == true ||
              it.barcode?.contains(productSearch, ignoreCase = true) == true
          }
        LazyColumn(modifier = Modifier.height(340.dp)) {
          items(filtered, key = { it.id }) { prod ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.addProductToCart(prod)
                    showProductPicker = false
                  }
                  .padding(vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(prod.productName, style = MaterialTheme.typography.titleSmall)
                Text(
                  "Stock: ${MoneyFormatter.formatMilliQty(prod.currentStockMilli)} • GST ${MoneyFormatter.formatBpsPercent(prod.gstRateBps)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = semantic.secondaryText,
                )
              }
              Text(
                MoneyFormatter.formatPaise(prod.sellingPricePaise),
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }
  }

  if (showCustomerPicker) {
    ModalBottomSheet(onDismissRequest = { showCustomerPicker = false }) {
      Column(modifier = Modifier.fillMaxWidth().padding(AppDimensions.SpaceMd)) {
        Text("Select Customer", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        DkdSearchBar(
          query = customerSearch,
          onQueryChange = { customerSearch = it },
          placeholder = "Search name or phone...",
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        TextButton(onClick = {
          viewModel.selectCustomer(null)
          showCustomerPicker = false
        }) {
          Text("Walk-in Cash Customer (No Party)")
        }
        val filtered =
          uiState.customersCatalog.filter {
            customerSearch.isBlank() ||
              it.customerName.contains(customerSearch, ignoreCase = true) ||
              it.phone?.contains(customerSearch) == true
          }
        LazyColumn(modifier = Modifier.height(320.dp)) {
          items(filtered, key = { it.id }) { cust ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.selectCustomer(cust)
                    showCustomerPicker = false
                  }
                  .padding(vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(cust.customerName, style = MaterialTheme.typography.titleSmall)
                Text(cust.phone ?: "No phone", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
              }
              Text(
                "Due: ${MoneyFormatter.formatPaise(cust.currentBalancePaise)}",
                style = MaterialTheme.typography.labelMedium,
                color = if (cust.currentBalancePaise > 0) MaterialTheme.colorScheme.error else semantic.success,
              )
            }
          }
        }
      }
    }
  }

  editingLineIndex?.let { idx ->
    val line = uiState.cartLines.getOrNull(idx)
    if (line != null) {
      var qtyStr by remember(idx) { mutableStateOf(MoneyFormatter.formatMilliQty(line.quantityMilli)) }
      var rateStr by remember(idx) { mutableStateOf(MoneyFormatter.formatPaise(line.unitPricePaise, false).replace(",", "")) }
      var discStr by remember(idx) { mutableStateOf(MoneyFormatter.formatPaise(line.discountPaise, false).replace(",", "")) }
      var gstBps by remember(idx) { mutableStateOf(line.gstRateBps) }
      AlertDialog(
        onDismissRequest = { editingLineIndex = null },
        title = { Text("Edit ${line.product.productName}") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdTextField(value = qtyStr, onValueChange = { qtyStr = it }, label = "Quantity", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (uiState.appSettings["inv.allow_rate_edit"] != "false") {
              DkdTextField(value = rateStr, onValueChange = { rateStr = it }, label = "Unit Rate (₹)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            if (uiState.appSettings["inv.allow_discount"] != "false") {
              DkdTextField(value = discStr, onValueChange = { discStr = it }, label = "Line Discount (₹)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              listOf(0, 500, 1200, 1800, 2800).forEach { bps ->
                FilterChip(
                  selected = gstBps == bps,
                  onClick = { gstBps = bps },
                  label = { Text(MoneyFormatter.formatBpsPercent(bps)) },
                )
              }
            }
          }
        },
        confirmButton = {
          TextButton(onClick = {
            viewModel.updateCartLine(
              index = idx,
              quantityMilli = MoneyFormatter.parseQtyToMilli(qtyStr) ?: line.quantityMilli,
              unitPricePaise = MoneyFormatter.parseRupeesToPaise(rateStr) ?: line.unitPricePaise,
              discountPaise = MoneyFormatter.parseRupeesToPaise(discStr) ?: 0L,
              gstRateBps = gstBps,
            )
            editingLineIndex = null
          }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = { editingLineIndex = null }) { Text("Cancel") } },
      )
    }
  }
}

@Composable
private fun SummaryLine(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = LocalDkdSemanticColors.current.secondaryText)
    Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily))
  }
}

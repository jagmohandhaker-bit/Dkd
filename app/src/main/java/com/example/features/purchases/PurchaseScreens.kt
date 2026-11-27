package com.example.features.purchases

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.domain.models.DocumentStatus
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.Supplier
import com.example.domain.repositories.CreatePurchaseReturnItemInput
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PaymentMethodChipRow
import com.example.ui.components.ReasonPromptDialog
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun PurchasesScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
  onNewPurchase: () -> Unit,
  onOpenPurchaseDetail: (Long) -> Unit,
) {
  val viewModel: PurchasesViewModel =
    viewModel(
      factory =
        PurchasesViewModel.Factory(
          container.purchaseRepository,
          container.supplierRepository,
          container.productRepository,
          container.businessProfileRepository,
        )
    )
  LaunchedEffect(Unit) { viewModel.refresh() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var selectedTab by remember { mutableIntStateOf(0) }
  var query by remember { mutableStateOf("") }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(
        onClick = onNewPurchase,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("add_purchase_fab"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "New purchase")
      }
    }
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("purchases_screen")) {
      DkdTopBar(
        title = "Purchases (${uiState.purchases.size})",
        subtitle = "Supplier Stock Inward & Purchase Returns",
        onNavigateBack = onNavigateBack,
      )
      TabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Purchase Bills (${uiState.purchases.size})") })
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Returns (${uiState.purchaseReturns.size})") })
      }
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
          DkdSearchBar(
            query = query,
            onQueryChange = {
              query = it
              viewModel.refresh(it)
            },
            placeholder = "Search purchase # or supplier...",
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          if (selectedTab == 0) {
            if (uiState.purchases.isEmpty()) {
              EmptyStatePanel(
                icon = Icons.Outlined.ShoppingBag,
                title = "No Purchases Recorded",
                message = "Record supplier purchases to automatically increase stock and update supplier payables.",
                actionLabel = "New Purchase",
                onAction = onNewPurchase,
              )
            } else {
              LazyColumn(
                contentPadding = PaddingValues(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
              ) {
                items(uiState.purchases, key = { it.id }) { pur ->
                  Surface(
                    onClick = { onOpenPurchaseDetail(pur.id) },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("purchase_card_${pur.id}"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(AppDimensions.CardStrokeWidth, semantic.cardBorder),
                  ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(AppDimensions.SpaceSm), horizontalArrangement = Arrangement.SpaceBetween) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(pur.purchaseNumber, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                          "${pur.supplierNameSnapshot ?: "Cash Supplier"} • ${DateTimeHelper.formatDateIst(pur.purchaseDateMillis)}",
                          style = MaterialTheme.typography.bodySmall,
                          color = semantic.secondaryText,
                        )
                        DkdStatusBadge(text = pur.purchaseStatus.name)
                      }
                      Column(horizontalAlignment = Alignment.End) {
                        Text(
                          MoneyFormatter.formatPaise(pur.totalAmountPaise),
                          style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                          fontWeight = FontWeight.Bold,
                        )
                        if (pur.outstandingAmountPaise > 0L) {
                          Text(
                            "Due: ${MoneyFormatter.formatPaise(pur.outstandingAmountPaise)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              items(uiState.purchaseReturns, key = { it.id }) { ret ->
                DkdSectionCard {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                      Text(ret.returnNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text("${DateTimeHelper.formatDateIst(ret.returnDateMillis)} • ${ret.reason ?: "-"}", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
                    }
                    Text(MoneyFormatter.formatPaise(ret.totalPaise), style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily))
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

@Composable
fun PurchaseFormScreen(
  container: AppContainer,
  editPurchaseId: Long? = null,
  onNavigateBack: () -> Unit,
  onSaved: (Long) -> Unit,
) {
  val viewModel: PurchasesViewModel =
    viewModel(
      factory =
        PurchasesViewModel.Factory(
          container.purchaseRepository,
          container.supplierRepository,
          container.productRepository,
          container.businessProfileRepository,
        )
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var selectedSupplier by remember { mutableStateOf<Supplier?>(null) }
  val lines = remember { mutableStateListOf<PurchaseCartLine>() }
  var paidStr by remember { mutableStateOf("0") }
  var method by remember { mutableStateOf(PaymentMethodType.CASH) }
  var notes by remember { mutableStateOf("") }
  var initialized by remember { mutableStateOf(false) }

  LaunchedEffect(editPurchaseId) {
    if (editPurchaseId != null && editPurchaseId > 0L) {
      viewModel.loadPurchaseDetail(editPurchaseId)
    }
  }

  LaunchedEffect(uiState.selectedPurchase, uiState.products, uiState.suppliers, editPurchaseId) {
    val p = uiState.selectedPurchase
    if (editPurchaseId != null && p != null && p.id == editPurchaseId && !initialized && uiState.products.isNotEmpty()) {
      initialized = true
      selectedSupplier = uiState.suppliers.firstOrNull { it.id == p.supplierId }
      val prodMap = uiState.products.associateBy { it.id }
      lines.clear()
      p.items.forEach { item ->
        prodMap[item.productId]?.let { prod ->
          lines.add(PurchaseCartLine(prod, item.quantityMilli, item.purchaseRatePaise, item.gstRateBps))
        }
      }
      paidStr = MoneyFormatter.formatPaise(p.paidAmountPaise, false).replace(",", "")
      notes = p.notes.orEmpty()
    }
  }

  Column(modifier = Modifier.fillMaxSize().testTag("purchase_form_screen")) {
    DkdTopBar(
      title = if (editPurchaseId != null && editPurchaseId > 0L) "Edit Purchase" else "New Purchase Bill",
      subtitle = "Updates Stock & Supplier Payables",
      onNavigateBack = onNavigateBack,
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = AppDimensions.MaxContentWidth)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        if (!uiState.errorMessage.isNullOrBlank()) {
          DkdStatusBadge(text = uiState.errorMessage!!, containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.error)
        }

        DkdSectionCard {
          Text("Supplier", style = MaterialTheme.typography.titleSmall)
          Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = selectedSupplier == null, onClick = { selectedSupplier = null }, label = { Text("Cash Supplier") })
            uiState.suppliers.forEach { sup ->
              FilterChip(selected = selectedSupplier?.id == sup.id, onClick = { selectedSupplier = sup }, label = { Text(sup.supplierName) })
            }
          }
        }

        DkdSectionCard {
          Text("Add Products", style = MaterialTheme.typography.titleSmall)
          Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            uiState.products.take(25).forEach { prod ->
              FilterChip(
                selected = false,
                onClick = {
                  val idx = lines.indexOfFirst { it.product.id == prod.id }
                  if (idx >= 0) lines[idx] = lines[idx].copy(quantityMilli = lines[idx].quantityMilli + 1000L)
                  else lines.add(PurchaseCartLine(prod))
                },
                label = { Text("+ ${prod.productName}") },
              )
            }
          }
          lines.forEachIndexed { idx, line ->
            var qStr by remember(idx, line.quantityMilli) { mutableStateOf(MoneyFormatter.formatMilliQty(line.quantityMilli)) }
            var rStr by remember(idx, line.ratePaise) { mutableStateOf(MoneyFormatter.formatPaise(line.ratePaise, false).replace(",", "")) }
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(line.product.productName, modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium)
              DkdTextField(
                value = qStr,
                onValueChange = {
                  qStr = it
                  val q = MoneyFormatter.parseQtyToMilli(it)
                  if (q != null && q > 0) lines[idx] = lines[idx].copy(quantityMilli = q)
                },
                label = "Qty",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(0.7f),
              )
              DkdTextField(
                value = rStr,
                onValueChange = {
                  rStr = it
                  val r = MoneyFormatter.parseRupeesToPaise(it)
                  if (r != null && r >= 0) lines[idx] = lines[idx].copy(ratePaise = r)
                },
                label = "Rate",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(0.9f),
              )
              IconButton(onClick = { lines.removeAt(idx) }) {
                Icon(Icons.Outlined.Delete, contentDescription = "Remove purchase item", tint = MaterialTheme.colorScheme.error)
              }
            }
          }
        }

        DkdSectionCard {
          val estTotal = lines.sumOf { (it.quantityMilli * it.ratePaise) / 1000L }
          Text(
            "Estimated Subtotal (pre-tax): ${MoneyFormatter.formatPaise(estTotal)}",
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          PaymentMethodChipRow(selected = method, onSelect = { method = it })
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          DkdTextField(
            value = paidStr,
            onValueChange = { paidStr = it },
            label = "Paid Now (₹)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            testTag = "purchase_paid_input",
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          DkdTextField(value = notes, onValueChange = { notes = it }, label = "Notes / Bill Reference")
        }

        DkdPrimaryButton(
          text = if (editPurchaseId != null && editPurchaseId > 0L) "Update Purchase" else "Save Purchase",
          enabled = !uiState.isLoading && lines.isNotEmpty(),
          onClick = {
            viewModel.savePurchase(
              existingId = editPurchaseId,
              supplier = selectedSupplier,
              lines = lines.toList(),
              paidAmountPaise = MoneyFormatter.parseRupeesToPaise(paidStr) ?: 0L,
              method = method,
              notes = notes,
              onSaved = onSaved,
            )
          },
          testTag = "save_purchase_btn",
        )
      }
    }
  }
}

@Composable
fun PurchaseDetailScreen(
  container: AppContainer,
  purchaseId: Long,
  onNavigateBack: () -> Unit,
  onEditPurchase: (Long) -> Unit,
) {
  val viewModel: PurchasesViewModel =
    viewModel(
      factory =
        PurchasesViewModel.Factory(
          container.purchaseRepository,
          container.supplierRepository,
          container.productRepository,
          container.businessProfileRepository,
        )
    )
  LaunchedEffect(purchaseId) { viewModel.loadPurchaseDetail(purchaseId) }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  val context = LocalContext.current
  val purchase = uiState.selectedPurchase

  var showCancelDialog by remember { mutableStateOf(false) }
  var showReturnDialog by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize().testTag("purchase_detail_screen")) {
    DkdTopBar(
      title = purchase?.purchaseNumber ?: "Purchase Detail",
      subtitle = purchase?.supplierNameSnapshot ?: "Cash Supplier",
      onNavigateBack = onNavigateBack,
      actions = {
        if (purchase != null && purchase.purchaseStatus != DocumentStatus.CANCELLED) {
          IconButton(onClick = { onEditPurchase(purchase.id) }) {
            Icon(Icons.Outlined.Edit, contentDescription = "Edit purchase")
          }
        }
      },
    )
    if (purchase == null) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Loading purchase...", color = semantic.secondaryText)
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

        DkdSectionCard {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
              Text("Total Amount", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
              Text(MoneyFormatter.formatPaise(purchase.totalAmountPaise), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("Outstanding", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
              Text(MoneyFormatter.formatPaise(purchase.outstandingAmountPaise), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.error)
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdPrimaryButton(
              text = "Share PDF",
              onClick = {
                val pdf = container.pdfAndPrintService.generatePurchasePdf(purchase, uiState.businessProfile)
                context.startActivity(container.pdfAndPrintService.createShareFileIntent(pdf, "application/pdf", "Share Purchase Bill"))
              },
              modifier = Modifier.weight(1f),
            )
            if (purchase.purchaseStatus != DocumentStatus.CANCELLED) {
              DkdOutlinedButton(text = "Return", onClick = { showReturnDialog = true }, modifier = Modifier.weight(1f))
              DkdOutlinedButton(text = "Cancel", onClick = { showCancelDialog = true }, modifier = Modifier.weight(1f))
            }
          }
        }

        DkdSectionCard {
          Text("Purchased Items (${purchase.items.size})", style = MaterialTheme.typography.titleMedium)
          purchase.items.forEach { item ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
              Column(modifier = Modifier.weight(1f)) {
                Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text("${MoneyFormatter.formatMilliQty(item.quantityMilli)} x ${MoneyFormatter.formatPaise(item.purchaseRatePaise)}", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
              }
              Text(MoneyFormatter.formatPaise(item.totalAmountPaise), style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily))
            }
          }
        }
      }
    }
  }

  if (showCancelDialog && purchase != null) {
    ReasonPromptDialog(
      title = "Cancel ${purchase.purchaseNumber}",
      label = "Cancellation Reason",
      confirmLabel = "Cancel Purchase",
      onConfirm = { reason ->
        viewModel.cancelPurchase(purchase.id, reason)
        showCancelDialog = false
      },
      onDismiss = { showCancelDialog = false },
    )
  }

  if (showReturnDialog && purchase != null) {
    val qtyInputs = remember(purchase.id) { mutableStateMapOf<Long, String>() }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showReturnDialog = false },
      title = { Text("Purchase Return to Supplier") },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          purchase.items.forEach { item ->
            DkdTextField(
              value = qtyInputs[item.id].orEmpty(),
              onValueChange = { qtyInputs[item.id] = it },
              label = "${item.productNameSnapshot} (Bought ${MoneyFormatter.formatMilliQty(item.quantityMilli)})",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
          }
          DkdTextField(value = reason, onValueChange = { reason = it }, label = "Reason")
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val items =
            purchase.items.mapNotNull { item ->
              val q = MoneyFormatter.parseQtyToMilli(qtyInputs[item.id].orEmpty()) ?: 0L
              if (q > 0L && item.productId != null) {
                CreatePurchaseReturnItemInput(
                  purchaseItemId = item.id,
                  productId = item.productId,
                  quantityMilli = q,
                  unitCostPaise = item.purchaseRatePaise,
                  gstRateBps = item.gstRateBps,
                )
              } else null
            }
          if (items.isNotEmpty()) {
            viewModel.createPurchaseReturn(purchase, items, reason.takeIf { it.isNotBlank() }) {
              showReturnDialog = false
            }
          }
        }) { Text("Submit") }
      },
      dismissButton = { TextButton(onClick = { showReturnDialog = false }) { Text("Cancel") } },
    )
  }
}

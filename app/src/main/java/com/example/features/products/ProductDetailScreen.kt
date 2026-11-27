package com.example.features.products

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.domain.models.StockMovementType
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.ReasonPromptDialog
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ProductDetailScreen(
  container: AppContainer,
  productId: Long,
  onNavigateBack: () -> Unit,
  onEditProduct: (Long) -> Unit,
  onOpenBarcodeStudio: (Long) -> Unit,
) {
  val viewModel: ProductsViewModel =
    viewModel(
      factory = ProductsViewModel.Factory(container.productRepository, container.inventoryRepository)
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  LaunchedEffect(productId) { viewModel.loadProductDetail(productId) }

  var showAdjustDialog by remember { mutableStateOf(false) }
  var showAddBarcodeDialog by remember { mutableStateOf(false) }
  var showAddBatchDialog by remember { mutableStateOf(false) }
  var showAddConversionDialog by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }

  val product = uiState.selectedProduct
  val unitMap = remember(uiState.units) { uiState.units.associateBy { it.id } }

  Column(modifier = Modifier.fillMaxSize().testTag("product_detail_screen")) {
    DkdTopBar(
      title = product?.productName ?: "Product Details",
      subtitle = product?.sku?.let { "SKU: $it" } ?: product?.barcode,
      onNavigateBack = onNavigateBack,
      actions = {
        if (product != null) {
          IconButton(
            onClick = { onOpenBarcodeStudio(product.id) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("product_barcode_studio_btn"),
          ) {
            Icon(Icons.Outlined.QrCode2, contentDescription = "Barcode studio")
          }
          IconButton(
            onClick = { onEditProduct(product.id) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_product_btn"),
          ) {
            Icon(Icons.Outlined.Edit, contentDescription = "Edit product")
          }
        }
      },
    )

    if (product == null) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Loading product...", color = semantic.secondaryText)
      }
      return@Column
    }

    val unitShort = product.unitId?.let { unitMap[it]?.shortName } ?: "PCS"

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
          DkdStatusBadge(
            text = uiState.errorMessage!!,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
          )
        }
        if (!uiState.statusMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.statusMessage!!,
            containerColor = semantic.successContainer,
            contentColor = semantic.success,
          )
        }

        // Stock & Valuation Summary
        DkdSectionCard {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
              Text("Current Stock", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
              Text(
                text = "${MoneyFormatter.formatMilliQty(product.currentStockMilli)} $unitShort",
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Min alert: ${MoneyFormatter.formatMilliQty(product.minimumStockMilli)} $unitShort",
                style = MaterialTheme.typography.labelSmall,
                color = semantic.secondaryText,
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("Selling Price", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
              Text(
                text = MoneyFormatter.formatPaise(product.sellingPricePaise),
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Buy: ${MoneyFormatter.formatPaise(product.purchasePricePaise)} • GST ${MoneyFormatter.formatBpsPercent(product.gstRateBps)}",
                style = MaterialTheme.typography.labelSmall,
                color = semantic.secondaryText,
              )
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdPrimaryButton(
              text = "Adjust Stock",
              onClick = { showAdjustDialog = true },
              testTag = "adjust_stock_btn",
              modifier = Modifier.weight(1f),
            )
            if (product.isDeleted) {
              DkdOutlinedButton(
                text = "Restore Item",
                onClick = { viewModel.restoreProduct(product.id) },
                testTag = "restore_product_btn",
                modifier = Modifier.weight(1f),
              )
            } else {
              DkdOutlinedButton(
                text = "Delete",
                onClick = { showDeleteDialog = true },
                testTag = "delete_product_btn",
                modifier = Modifier.weight(1f),
              )
            }
          }
        }

        // Price Tiers
        if (uiState.selectedPrices.isNotEmpty()) {
          DkdSectionCard {
            Text("Price Tiers", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            uiState.selectedPrices.forEach { tier ->
              Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(tier.priceTier.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                  MoneyFormatter.formatPaise(tier.pricePaise),
                  style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                )
              }
            }
          }
        }

        // Multi-Barcodes
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Barcodes (${uiState.selectedBarcodes.size})", style = MaterialTheme.typography.titleMedium)
            IconButton(
              onClick = { showAddBarcodeDialog = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("add_barcode_btn"),
            ) {
              Icon(Icons.Outlined.Add, contentDescription = "Add barcode")
            }
          }
          if (uiState.selectedBarcodes.isEmpty() && !product.barcode.isNullOrBlank()) {
            Text("Primary: ${product.barcode}", style = MaterialTheme.typography.bodySmall)
          }
          uiState.selectedBarcodes.forEach { bc ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(bc.barcode, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily))
                if (!bc.label.isNullOrBlank() || bc.isPrimary) {
                  Text(
                    listOfNotNull(if (bc.isPrimary) "Primary" else null, bc.label).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Row {
                if (!bc.isPrimary) {
                  IconButton(onClick = { viewModel.setPrimaryBarcode(product.id, bc.id) }) {
                    Icon(Icons.Outlined.Star, contentDescription = "Set primary barcode")
                  }
                }
                IconButton(onClick = { viewModel.deleteBarcode(product.id, bc.id) }) {
                  Icon(Icons.Outlined.Delete, contentDescription = "Delete barcode")
                }
              }
            }
          }
        }

        // Batches & Expiry
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Batches (${uiState.selectedBatches.size})", style = MaterialTheme.typography.titleMedium)
            IconButton(
              onClick = { showAddBatchDialog = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("add_batch_btn"),
            ) {
              Icon(Icons.Outlined.Add, contentDescription = "Add batch")
            }
          }
          if (uiState.selectedBatches.isEmpty()) {
            Text("No batches recorded.", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          } else {
            uiState.selectedBatches.forEach { b ->
              Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                  Text("Batch ${b.batchNumber}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                  Text(
                    "Exp: ${b.expiryDateMillis?.let { DateTimeHelper.formatDateIst(it) } ?: "N/A"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.secondaryText,
                  )
                }
                Text(
                  "Qty: ${MoneyFormatter.formatMilliQty(b.availableQtyMilli)}",
                  style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                )
              }
            }
          }
        }

        // Unit Conversions
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Unit Conversions (${uiState.selectedConversions.size})", style = MaterialTheme.typography.titleMedium)
            IconButton(
              onClick = { showAddConversionDialog = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("add_unit_conversion_btn"),
            ) {
              Icon(Icons.Outlined.Add, contentDescription = "Add unit conversion")
            }
          }
          if (uiState.selectedConversions.isEmpty()) {
            Text("No custom pack conversions configured.", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          } else {
            uiState.selectedConversions.forEach { conv ->
              val fromName = unitMap[conv.fromUnitId]?.shortName ?: conv.fromUnitId.toString()
              val toName = unitMap[conv.toUnitId]?.shortName ?: conv.toUnitId.toString()
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("1 $fromName = ${MoneyFormatter.formatMilliQty(conv.conversionFactorMilli)} $toName")
                IconButton(onClick = { viewModel.deleteUnitConversion(product.id, conv.id) }) {
                  Icon(Icons.Outlined.Delete, contentDescription = "Remove conversion")
                }
              }
            }
          }
        }

        // Stock Movement Ledger for this Product
        DkdSectionCard {
          Text("Recent Stock Movements", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          if (uiState.selectedMovements.isEmpty()) {
            Text("No stock ledger entries yet.", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          } else {
            uiState.selectedMovements.take(20).forEach { mv ->
              Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${mv.movementType.name} • ${mv.referenceNumber ?: mv.notes ?: "-"}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                  Text(DateTimeHelper.formatDateTimeIst(mv.movementDateMillis), style = MaterialTheme.typography.labelSmall, color = semantic.secondaryText)
                }
                Text(
                  text = "${MoneyFormatter.formatMilliQty(mv.quantityMilli)} -> ${MoneyFormatter.formatMilliQty(mv.newStockMilli)}",
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                )
              }
            }
          }
        }
      }
    }
  }

  if (showAdjustDialog && product != null) {
    var selectedType by remember { mutableStateOf(StockMovementType.STOCK_IN) }
    var qtyStr by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAdjustDialog = false },
      title = { Text("Adjust Stock") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
              StockMovementType.STOCK_IN to "Stock In",
              StockMovementType.STOCK_OUT to "Stock Out",
              StockMovementType.DAMAGED_STOCK to "Damaged",
            ).forEach { (type, label) ->
              FilterChip(
                selected = selectedType == type,
                onClick = { selectedType = type },
                label = { Text(label) },
              )
            }
          }
          DkdTextField(
            value = qtyStr,
            onValueChange = { qtyStr = it },
            label = "Quantity",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            testTag = "adjust_qty_input",
          )
          DkdTextField(
            value = reason,
            onValueChange = { reason = it },
            label = "Reason / Note",
            testTag = "adjust_reason_input",
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val qty = MoneyFormatter.parseQtyToMilli(qtyStr)
            if (qty != null && qty > 0L) {
              viewModel.adjustStock(product.id, selectedType, qty, reason)
              showAdjustDialog = false
            }
          },
          modifier = Modifier.testTag("confirm_adjust_stock_btn"),
        ) {
          Text("Save")
        }
      },
      dismissButton = { TextButton(onClick = { showAdjustDialog = false }) { Text("Cancel") } },
    )
  }

  if (showAddBarcodeDialog && product != null) {
    var code by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddBarcodeDialog = false },
      title = { Text("Add Product Barcode") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdTextField(value = code, onValueChange = { code = it }, label = "Barcode Value")
          DkdTextField(value = label, onValueChange = { label = it }, label = "Label (e.g. Box / Carton)")
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (code.isNotBlank()) {
            viewModel.addBarcode(product.id, code, label, isPrimary = false)
            showAddBarcodeDialog = false
          }
        }) { Text("Add") }
      },
      dismissButton = { TextButton(onClick = { showAddBarcodeDialog = false }) { Text("Cancel") } },
    )
  }

  if (showAddBatchDialog && product != null) {
    var batchNo by remember { mutableStateOf("") }
    var qtyStr by remember { mutableStateOf("10") }
    var daysStr by remember { mutableStateOf("90") }
    AlertDialog(
      onDismissRequest = { showAddBatchDialog = false },
      title = { Text("Add Batch") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdTextField(value = batchNo, onValueChange = { batchNo = it }, label = "Batch Number *")
          DkdTextField(value = qtyStr, onValueChange = { qtyStr = it }, label = "Batch Qty", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
          DkdTextField(value = daysStr, onValueChange = { daysStr = it }, label = "Expires in Days (Optional)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val qty = MoneyFormatter.parseQtyToMilli(qtyStr) ?: 0L
          val expMillis = daysStr.toIntOrNull()?.let { DateTimeHelper.addDaysIst(System.currentTimeMillis(), it) }
          if (batchNo.isNotBlank()) {
            viewModel.addBatch(product.id, batchNo, expMillis, qty, product.sellingPricePaise)
            showAddBatchDialog = false
          }
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAddBatchDialog = false }) { Text("Cancel") } },
    )
  }

  if (showAddConversionDialog && product != null && uiState.units.size >= 2) {
    var fromId by remember { mutableStateOf(uiState.units.first().id) }
    var toId by remember { mutableStateOf(product.unitId ?: uiState.units.last().id) }
    var factorStr by remember { mutableStateOf("12") }
    AlertDialog(
      onDismissRequest = { showAddConversionDialog = false },
      title = { Text("Add Unit Conversion") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          Text("From Unit", style = MaterialTheme.typography.labelMedium)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            uiState.units.take(4).forEach { u ->
              FilterChip(selected = fromId == u.id, onClick = { fromId = u.id }, label = { Text(u.shortName) })
            }
          }
          DkdTextField(
            value = factorStr,
            onValueChange = { factorStr = it },
            label = "Contains how many ${unitMap[toId]?.shortName ?: "base units"}?",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          )
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val factorMilli = MoneyFormatter.parseQtyToMilli(factorStr)
          if (factorMilli != null && factorMilli > 0L) {
            viewModel.addUnitConversion(product.id, fromId, toId, factorMilli)
            showAddConversionDialog = false
          }
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAddConversionDialog = false }) { Text("Cancel") } },
    )
  }

  if (showDeleteDialog && product != null) {
    ReasonPromptDialog(
      title = "Delete Product",
      label = "Reason for deletion",
      confirmLabel = "Delete",
      onConfirm = { reason ->
        viewModel.deleteProduct(product.id, reason, onDeleted = onNavigateBack)
        showDeleteDialog = false
      },
      onDismiss = { showDeleteDialog = false },
    )
  }
}

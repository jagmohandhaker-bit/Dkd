package com.example.features.inventory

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
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.domain.models.StockMovementType
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiStatCard
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun InventoryScreen(
  container: AppContainer,
  onOpenProducts: () -> Unit,
  onOpenAddProduct: () -> Unit,
  onOpenProductDetail: (Long) -> Unit,
  onOpenCategories: () -> Unit,
  onOpenUnits: () -> Unit,
  onOpenBarcodeStudio: () -> Unit,
  onOpenScanner: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val viewModel: InventoryViewModel =
    viewModel(
      factory = InventoryViewModel.Factory(container.productRepository, container.inventoryRepository)
    )
  LaunchedEffect(Unit) { viewModel.refresh() }

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  var selectedTab by remember { mutableIntStateOf(0) }
  val productMap = remember(uiState.allProducts) { uiState.allProducts.associateBy { it.id } }

  Column(modifier = modifier.fillMaxSize().testTag("inventory_screen")) {
    DkdTopBar(
      title = "Inventory",
      subtitle = "${uiState.allProducts.size} SKUs • Valuation & Alerts",
      actions = {
        IconButton(
          onClick = onOpenScanner,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("inventory_scan_btn"),
        ) {
          Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan barcode")
        }
        IconButton(
          onClick = onOpenBarcodeStudio,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("inventory_barcode_studio_btn"),
        ) {
          Icon(Icons.Outlined.QrCode2, contentDescription = "Barcode studio")
        }
      },
    )

    val tabs = listOf("Overview", "Alerts (${uiState.lowAndOutProducts.size})", "Expiring (${uiState.expiringBatches.size})", "Movements")
    TabRow(selectedTabIndex = selectedTab) {
      tabs.forEachIndexed { idx, label ->
        Tab(
          selected = selectedTab == idx,
          onClick = { selectedTab = idx },
          text = { Text(label, maxLines = 1) },
          modifier = Modifier.testTag("inventory_tab_$idx"),
        )
      }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
        if (!uiState.statusMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.statusMessage!!,
            containerColor = semantic.successContainer,
            contentColor = semantic.success,
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        }

        when (selectedTab) {
          0 -> {
            LazyColumn(
              contentPadding = PaddingValues(bottom = 24.dp),
              verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
            ) {
              item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
                  KpiStatCard(
                    title = "Stock Cost Value",
                    value = MoneyFormatter.formatPaise(uiState.totalCostValuationPaise),
                    icon = Icons.Outlined.Inventory2,
                    modifier = Modifier.weight(1f),
                  )
                  KpiStatCard(
                    title = "Selling Valuation",
                    value = MoneyFormatter.formatPaise(uiState.totalSellingValuationPaise),
                    icon = Icons.Outlined.Inventory2,
                    accentColor = semantic.success,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
              item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
                  KpiStatCard(
                    title = "Low / Out Alerts",
                    value = uiState.lowAndOutProducts.size.toString(),
                    icon = Icons.Outlined.WarningAmber,
                    accentColor = MaterialTheme.colorScheme.error,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f),
                  )
                  KpiStatCard(
                    title = "Expiring Batches",
                    value = uiState.expiringBatches.size.toString(),
                    icon = Icons.Outlined.WarningAmber,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier.weight(1f),
                  )
                }
              }
              item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
                  DkdPrimaryButton(
                    text = "All Products (${uiState.allProducts.size})",
                    onClick = onOpenProducts,
                    testTag = "open_products_catalog_btn",
                    modifier = Modifier.weight(1f),
                  )
                  DkdOutlinedButton(
                    text = "Add New Item",
                    onClick = onOpenAddProduct,
                    testTag = "inventory_add_product_btn",
                    modifier = Modifier.weight(1f),
                  )
                }
              }
              item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
                  DkdOutlinedButton(
                    text = "Categories",
                    onClick = onOpenCategories,
                    testTag = "inventory_categories_btn",
                    modifier = Modifier.weight(1f),
                  )
                  DkdOutlinedButton(
                    text = "Units (${uiState.units.size})",
                    onClick = onOpenUnits,
                    testTag = "inventory_units_btn",
                    modifier = Modifier.weight(1f),
                  )
                }
              }
              item {
                Text("Top Items in Stock", style = MaterialTheme.typography.titleMedium)
              }
              items(uiState.allProducts.take(15), key = { it.id }) { p ->
                DkdSectionCard {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(p.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                      Text(
                        "Stock: ${MoneyFormatter.formatMilliQty(p.currentStockMilli)} • Rate: ${MoneyFormatter.formatPaise(p.sellingPricePaise)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.secondaryText,
                      )
                    }
                    TextButton(onClick = { onOpenProductDetail(p.id) }) { Text("Manage") }
                  }
                }
              }
            }
          }

          1 -> {
            if (uiState.lowAndOutProducts.isEmpty()) {
              EmptyStatePanel(
                icon = Icons.Outlined.Check,
                title = "No Stock Alerts",
                message = "All tracked products are safely above their minimum stock threshold.",
              )
            } else {
              LazyColumn(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
                items(uiState.lowAndOutProducts, key = { it.id }) { prod ->
                  val suggestedReorder = (prod.minimumStockMilli * 2 - prod.currentStockMilli).coerceAtLeast(1000L)
                  DkdSectionCard {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(prod.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                          "Current: ${MoneyFormatter.formatMilliQty(prod.currentStockMilli)} • Min: ${MoneyFormatter.formatMilliQty(prod.minimumStockMilli)} • Reorder: +${MoneyFormatter.formatMilliQty(suggestedReorder)}",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.error,
                        )
                      }
                      Row {
                        TextButton(onClick = { viewModel.markLowStockReviewed(prod.id) }) {
                          Text("Reviewed")
                        }
                        TextButton(onClick = { onOpenProductDetail(prod.id) }) {
                          Text("Restock")
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          2 -> {
            if (uiState.expiringBatches.isEmpty()) {
              EmptyStatePanel(
                icon = Icons.Outlined.Inventory2,
                title = "No Expiring Batches",
                message = "No tracked batches expire within the next 30 days.",
              )
            } else {
              LazyColumn(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
                items(uiState.expiringBatches, key = { it.id }) { b ->
                  val prodName = productMap[b.productId]?.productName ?: "Product #${b.productId}"
                  DkdSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text("$prodName • Batch ${b.batchNumber}", style = MaterialTheme.typography.titleSmall)
                        Text(
                          "Expiry: ${b.expiryDateMillis?.let { DateTimeHelper.formatDateIst(it) } ?: "-"}",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.error,
                        )
                      }
                      Text("Qty: ${MoneyFormatter.formatMilliQty(b.availableQtyMilli)}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily))
                    }
                  }
                }
              }
            }
          }

          else -> {
            Column(modifier = Modifier.fillMaxSize()) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                FilterChip(
                  selected = uiState.movementFilter == null,
                  onClick = { viewModel.setMovementFilter(null) },
                  label = { Text("All") },
                )
                StockMovementType.entries.forEach { t ->
                  FilterChip(
                    selected = uiState.movementFilter == t,
                    onClick = { viewModel.setMovementFilter(t) },
                    label = { Text(t.name) },
                  )
                }
              }
              Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
              if (uiState.stockMovements.isEmpty()) {
                EmptyStatePanel(
                  icon = Icons.Outlined.Inventory2,
                  title = "No Stock Movements",
                  message = "Purchases, sales, returns, and adjustments appear in this immutable stock audit trail.",
                )
              } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
                  items(uiState.stockMovements, key = { it.id }) { mv ->
                    val prodName = productMap[mv.productId]?.productName ?: "Item #${mv.productId}"
                    DkdSectionCard {
                      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text("$prodName (${mv.movementType.name})", style = MaterialTheme.typography.titleSmall)
                          Text(
                            "${mv.referenceNumber ?: mv.notes ?: "-"} • ${DateTimeHelper.formatDateTimeIst(mv.movementDateMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.secondaryText,
                          )
                        }
                        Text(
                          "${MoneyFormatter.formatMilliQty(mv.previousStockMilli)} -> ${MoneyFormatter.formatMilliQty(mv.newStockMilli)}",
                          style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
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
}

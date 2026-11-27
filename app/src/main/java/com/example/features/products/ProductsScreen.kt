package com.example.features.products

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.Product
import com.example.domain.models.ProductSortOrder
import com.example.domain.models.ProductStockFilter
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ProductsScreen(
  container: AppContainer,
  scannedBarcode: String? = null,
  onClearScannedBarcode: () -> Unit = {},
  onNavigateBack: () -> Unit,
  onAddProduct: () -> Unit,
  onOpenProductDetail: (Long) -> Unit,
  onOpenCategories: () -> Unit,
  onOpenScanner: () -> Unit,
) {
  val viewModel: ProductsViewModel =
    viewModel(
      factory = ProductsViewModel.Factory(container.productRepository, container.inventoryRepository)
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current
  var showSortMenu by remember { mutableStateOf(false) }

  LaunchedEffect(scannedBarcode) {
    if (!scannedBarcode.isNullOrBlank()) {
      viewModel.setSearchQuery(scannedBarcode)
      onClearScannedBarcode()
    }
  }

  LaunchedEffect(Unit) { viewModel.refreshProducts() }

  val unitMap = remember(uiState.units) { uiState.units.associateBy { it.id } }
  val catMap = remember(uiState.categories) { uiState.categories.associateBy { it.id } }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(
        onClick = onAddProduct,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("add_product_fab"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "Add product")
      }
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("products_screen")
    ) {
      DkdTopBar(
        title = "Products (${uiState.products.size})",
        subtitle = "Catalog, Pricing & Stock",
        onNavigateBack = onNavigateBack,
        actions = {
          IconButton(
            onClick = onOpenCategories,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("products_categories_btn"),
          ) {
            Icon(Icons.Outlined.Category, contentDescription = "Categories")
          }
          Box {
            IconButton(
              onClick = { showSortMenu = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("products_sort_btn"),
            ) {
              Icon(Icons.Outlined.Sort, contentDescription = "Sort products")
            }
            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
              ProductSortOrder.entries.forEach { order ->
                DropdownMenuItem(
                  text = { Text(order.label) },
                  onClick = {
                    viewModel.setSortOrder(order)
                    showSortMenu = false
                  },
                )
              }
            }
          }
        },
      )

      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
          modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(horizontal = AppDimensions.SpaceMd)
        ) {
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          DkdSearchBar(
            query = uiState.searchQuery,
            onQueryChange = { viewModel.setSearchQuery(it) },
            placeholder = "Search name, SKU, barcode or HSN...",
            testTag = "product_search_input",
            trailingAction = {
              IconButton(
                onClick = onOpenScanner,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("product_scan_search_btn"),
              ) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan barcode")
              }
            },
          )

          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ProductStockFilter.entries.forEach { filter ->
              FilterChip(
                selected = uiState.stockFilter == filter,
                onClick = { viewModel.setStockFilter(filter) },
                label = { Text(filter.label) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("stock_filter_${filter.name.lowercase()}"),
              )
            }
          }

          if (uiState.categories.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FilterChip(
                selected = uiState.selectedCategoryId == null,
                onClick = { viewModel.setCategoryFilter(null) },
                label = { Text("All Categories") },
                modifier = Modifier.minimumInteractiveComponentSize(),
              )
              uiState.categories.forEach { cat ->
                FilterChip(
                  selected = uiState.selectedCategoryId == cat.id,
                  onClick = { viewModel.setCategoryFilter(cat.id) },
                  label = { Text(cat.name) },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          if (uiState.products.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Outlined.Inventory2,
              title = "No matching products",
              message = "Add your first product or clear the active search/filter criteria.",
              actionLabel = "Add Product",
              onAction = onAddProduct,
            )
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(bottom = 84.dp),
              verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
            ) {
              items(uiState.products, key = { it.id }) { prod ->
                ProductRowCard(
                  product = prod,
                  unitShort = prod.unitId?.let { unitMap[it]?.shortName } ?: "PCS",
                  categoryName = prod.categoryId?.let { catMap[it]?.name },
                  onClick = { onOpenProductDetail(prod.id) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProductRowCard(
  product: Product,
  unitShort: String,
  categoryName: String?,
  onClick: () -> Unit,
) {
  val semantic = LocalDkdSemanticColors.current
  val isOut = product.trackInventory && product.currentStockMilli <= 0L
  val isLow = product.trackInventory && !isOut && product.currentStockMilli <= product.minimumStockMilli

  Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("product_card_${product.id}"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(AppDimensions.CardStrokeWidth, semantic.cardBorder),
  ) {
    Column(modifier = Modifier.padding(AppDimensions.SpaceSm)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(product.productName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
          val meta =
            listOfNotNull(
              categoryName,
              product.sku?.let { "SKU: $it" },
              product.barcode?.let { "Code: $it" },
            ).joinToString(" • ")
          if (meta.isNotBlank()) {
            Text(meta, style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          }
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = MoneyFormatter.formatPaise(product.sellingPricePaise),
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          if (product.mrpPaise > product.sellingPricePaise) {
            Text(
              text = "MRP ${MoneyFormatter.formatPaise(product.mrpPaise)}",
              style = MaterialTheme.typography.labelSmall,
              color = semantic.secondaryText,
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          val stockLabel =
            if (!product.trackInventory) "Service / Untracked"
            else "Stock: ${MoneyFormatter.formatMilliQty(product.currentStockMilli)} $unitShort"
          DkdStatusBadge(
            text = stockLabel,
            containerColor =
              when {
                isOut -> MaterialTheme.colorScheme.errorContainer
                isLow -> semantic.warningContainer
                else -> semantic.successContainer
              },
            contentColor =
              when {
                isOut -> MaterialTheme.colorScheme.error
                isLow -> MaterialTheme.colorScheme.onSurface
                else -> semantic.success
              },
          )
          DkdStatusBadge(text = "GST ${MoneyFormatter.formatBpsPercent(product.gstRateBps)}")
          if (product.isDeleted) {
            DkdStatusBadge(
              text = "Deleted",
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    }
  }
}

package com.example.features.products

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.ProductCategory
import com.example.domain.models.ProductUnit
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun CategoriesScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  val viewModel: ProductsViewModel =
    viewModel(
      factory = ProductsViewModel.Factory(container.productRepository, container.inventoryRepository)
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  LaunchedEffect(Unit) { viewModel.refreshCategoryStats() }

  var editingCategory by remember { mutableStateOf<ProductCategory?>(null) }
  var showAddDialog by remember { mutableStateOf(false) }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddDialog = true },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("add_category_fab"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "Add category")
      }
    }
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("categories_screen")) {
      DkdTopBar(
        title = "Categories (${uiState.categoryStats.size})",
        subtitle = "Stock counts & category valuation",
        onNavigateBack = onNavigateBack,
      )

      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
          if (!uiState.errorMessage.isNullOrBlank()) {
            DkdStatusBadge(
              text = uiState.errorMessage!!,
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          }
          if (uiState.categoryStats.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Outlined.Category,
              title = "No categories yet",
              message = "Organize products into categories for faster billing and category-wise sales reports.",
              actionLabel = "Create Category",
              onAction = { showAddDialog = true },
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(bottom = 84.dp),
              verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
            ) {
              items(uiState.categoryStats, key = { it.category.id }) { stat ->
                DkdSectionCard(modifier = Modifier.testTag("category_card_${stat.category.id}")) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(stat.category.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                      if (!stat.category.description.isNullOrBlank()) {
                        Text(stat.category.description, style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
                      }
                      Spacer(modifier = Modifier.height(4.dp))
                      Text(
                        "${stat.productCount} products • Stock: ${MoneyFormatter.formatMilliQty(stat.totalStockMilli)} • Value: ${MoneyFormatter.formatPaise(stat.totalStockValuePaise)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                    Row {
                      IconButton(
                        onClick = { editingCategory = stat.category },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                      ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit category")
                      }
                      IconButton(
                        onClick = { viewModel.deleteCategory(stat.category.id, reassignToId = null) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                      ) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete category")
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

  if (showAddDialog || editingCategory != null) {
    val current = editingCategory
    var name by remember(current) { mutableStateOf(current?.name.orEmpty()) }
    var desc by remember(current) { mutableStateOf(current?.description.orEmpty()) }
    AlertDialog(
      onDismissRequest = {
        showAddDialog = false
        editingCategory = null
      },
      title = { Text(if (current == null) "Add Category" else "Edit Category") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdTextField(value = name, onValueChange = { name = it }, label = "Category Name *", testTag = "category_name_input")
          DkdTextField(value = desc, onValueChange = { desc = it }, label = "Description (Optional)", testTag = "category_desc_input")
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (name.isNotBlank()) {
              if (current == null) viewModel.createCategory(name, desc.takeIf { it.isNotBlank() })
              else viewModel.updateCategory(current.id, name, desc.takeIf { it.isNotBlank() })
              showAddDialog = false
              editingCategory = null
            }
          },
          modifier = Modifier.testTag("save_category_btn"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddDialog = false; editingCategory = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun UnitsScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  val viewModel: ProductsViewModel =
    viewModel(
      factory = ProductsViewModel.Factory(container.productRepository, container.inventoryRepository)
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var showAddDialog by remember { mutableStateOf(false) }
  var editingUnit by remember { mutableStateOf<ProductUnit?>(null) }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddDialog = true },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("add_unit_fab"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "Add custom unit")
      }
    }
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("units_screen")) {
      DkdTopBar(
        title = "Units of Measure (${uiState.units.size})",
        subtitle = "Standard Indian retail & wholesale units",
        onNavigateBack = onNavigateBack,
      )
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
          if (!uiState.errorMessage.isNullOrBlank()) {
            DkdStatusBadge(
              text = uiState.errorMessage!!,
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          }
          if (uiState.units.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Outlined.Straighten,
              title = "No units found",
              message = "Add units such as PCS, KG, LTR, BOX.",
              actionLabel = "Add Unit",
              onAction = { showAddDialog = true },
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(bottom = 84.dp),
              verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
            ) {
              items(uiState.units, key = { it.id }) { unit ->
                DkdSectionCard(modifier = Modifier.testTag("unit_card_${unit.shortName.lowercase()}")) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${unit.name} (${unit.shortName})", style = MaterialTheme.typography.titleMedium)
                      Text(
                        if (unit.isCustom) "Custom Unit" else "Default System Unit",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.secondaryText,
                      )
                    }
                    if (unit.isCustom) {
                      Row {
                        IconButton(onClick = { editingUnit = unit }) {
                          Icon(Icons.Outlined.Edit, contentDescription = "Edit unit")
                        }
                        IconButton(onClick = { viewModel.deleteCustomUnit(unit.id) }) {
                          Icon(Icons.Outlined.Delete, contentDescription = "Delete unit")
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

  if (showAddDialog || editingUnit != null) {
    val current = editingUnit
    var name by remember(current) { mutableStateOf(current?.name.orEmpty()) }
    var shortName by remember(current) { mutableStateOf(current?.shortName.orEmpty()) }
    AlertDialog(
      onDismissRequest = {
        showAddDialog = false
        editingUnit = null
      },
      title = { Text(if (current == null) "Add Custom Unit" else "Edit Unit") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdTextField(value = name, onValueChange = { name = it }, label = "Unit Name (e.g. Tin) *", testTag = "unit_name_input")
          DkdTextField(value = shortName, onValueChange = { shortName = it.uppercase() }, label = "Short Code (e.g. TIN) *", testTag = "unit_short_input")
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (name.isNotBlank() && shortName.isNotBlank()) {
              if (current == null) viewModel.createUnit(name, shortName)
              else viewModel.updateUnit(current.id, name, shortName)
              showAddDialog = false
              editingUnit = null
            }
          },
          modifier = Modifier.testTag("save_unit_btn"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddDialog = false; editingUnit = null }) { Text("Cancel") }
      },
    )
  }
}

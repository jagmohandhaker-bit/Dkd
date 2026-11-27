package com.example.features.expenses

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
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.Expense
import com.example.domain.models.PaymentMethodType
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiStatCard
import com.example.ui.components.PaymentMethodChipRow
import com.example.ui.components.ReasonPromptDialog
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ExpensesScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  val viewModel: ExpensesViewModel =
    viewModel(factory = ExpensesViewModel.Factory(container.expenseRepository))
  LaunchedEffect(Unit) { viewModel.refresh() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var query by remember { mutableStateOf("") }
  var showAddExpense by remember { mutableStateOf(false) }
  var editingExpense by remember { mutableStateOf<Expense?>(null) }
  var showAddCategory by remember { mutableStateOf(false) }
  var deleteTarget by remember { mutableStateOf<Expense?>(null) }

  Scaffold(
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddExpense = true },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("add_expense_fab"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = "Add expense")
      }
    }
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("expenses_screen")) {
      DkdTopBar(
        title = "Expenses (${uiState.expenses.size})",
        subtitle = "Shop Rent, Electricity, Staff & Operations",
        onNavigateBack = onNavigateBack,
        actions = {
          IconButton(
            onClick = { showAddCategory = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("add_expense_category_btn"),
          ) {
            Icon(Icons.Outlined.Category, contentDescription = "Add expense category")
          }
        },
      )

      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().padding(AppDimensions.SpaceMd)) {
          if (!uiState.statusMessage.isNullOrBlank()) {
            DkdStatusBadge(text = uiState.statusMessage!!, containerColor = semantic.successContainer, contentColor = semantic.success)
            Spacer(modifier = Modifier.height(6.dp))
          }
          KpiStatCard(
            title = "Total Recorded Expenses",
            value = MoneyFormatter.formatPaise(uiState.totalPaise),
            icon = Icons.Outlined.Receipt,
            accentColor = MaterialTheme.colorScheme.error,
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          if (uiState.categorySummary.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              uiState.categorySummary.forEach { (cat, amt) ->
                DkdStatusBadge(text = "$cat: ${MoneyFormatter.formatPaise(amt)}")
              }
            }
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          }
          DkdSearchBar(
            query = query,
            onQueryChange = {
              query = it
              viewModel.refresh(it)
            },
            placeholder = "Search expenses...",
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          if (uiState.expenses.isEmpty()) {
            EmptyStatePanel(
              icon = Icons.Outlined.Receipt,
              title = "No Expenses Recorded",
              message = "Track rent, transport, utilities and other shop expenses.",
              actionLabel = "Record Expense",
              onAction = { showAddExpense = true },
            )
          } else {
            LazyColumn(
              contentPadding = PaddingValues(bottom = 84.dp),
              verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
            ) {
              items(uiState.expenses, key = { it.id }) { exp ->
                DkdSectionCard {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(exp.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                      Text(
                        "${exp.categoryName} • ${exp.paymentMethod.displayName} • ${DateTimeHelper.formatDateIst(exp.expenseDateMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.secondaryText,
                      )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        MoneyFormatter.formatPaise(exp.amountPaise),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.error,
                      )
                      IconButton(onClick = { editingExpense = exp }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit expense")
                      }
                      IconButton(onClick = { deleteTarget = exp }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete expense")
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

  if (showAddExpense || editingExpense != null) {
    val cur = editingExpense
    var title by remember(cur) { mutableStateOf(cur?.title.orEmpty()) }
    var amtStr by remember(cur) {
      mutableStateOf(cur?.let { MoneyFormatter.formatPaise(it.amountPaise, false).replace(",", "") }.orEmpty())
    }
    var selectedCat by remember(cur, uiState.categories) {
      mutableStateOf(
        uiState.categories.firstOrNull { it.id == cur?.categoryId } ?: uiState.categories.firstOrNull()
      )
    }
    var method by remember(cur) { mutableStateOf(cur?.paymentMethod ?: PaymentMethodType.CASH) }
    var notes by remember(cur) { mutableStateOf(cur?.notes.orEmpty()) }

    AlertDialog(
      onDismissRequest = { showAddExpense = false; editingExpense = null },
      title = { Text(if (cur == null) "Record Expense" else "Edit Expense") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdTextField(value = title, onValueChange = { title = it }, label = "Title (e.g. Shop Rent) *", testTag = "expense_title_input")
          DkdTextField(value = amtStr, onValueChange = { amtStr = it }, label = "Amount (₹) *", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), testTag = "expense_amount_input")
          if (uiState.categories.isNotEmpty()) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              uiState.categories.forEach { c ->
                FilterChip(selected = selectedCat?.id == c.id, onClick = { selectedCat = c }, label = { Text(c.name) })
              }
            }
          }
          PaymentMethodChipRow(selected = method, onSelect = { method = it }, includeCredit = false)
          DkdTextField(value = notes, onValueChange = { notes = it }, label = "Notes (Optional)")
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val paise = MoneyFormatter.parseRupeesToPaise(amtStr)
            if (title.isNotBlank() && paise != null && paise > 0L) {
              viewModel.saveExpense(
                existingId = cur?.id,
                title = title,
                categoryId = selectedCat?.id,
                categoryName = selectedCat?.name ?: "General",
                amountPaise = paise,
                method = method,
                notes = notes,
              )
              showAddExpense = false
              editingExpense = null
            }
          },
          modifier = Modifier.testTag("save_expense_btn"),
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAddExpense = false; editingExpense = null }) { Text("Cancel") } },
    )
  }

  if (showAddCategory) {
    var catName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddCategory = false },
      title = { Text("Add Expense Category") },
      text = { DkdTextField(value = catName, onValueChange = { catName = it }, label = "Category Name *") },
      confirmButton = {
        TextButton(onClick = {
          if (catName.isNotBlank()) {
            viewModel.createCategory(catName.trim())
            showAddCategory = false
          }
        }) { Text("Add") }
      },
      dismissButton = { TextButton(onClick = { showAddCategory = false }) { Text("Cancel") } },
    )
  }

  deleteTarget?.let { target ->
    ReasonPromptDialog(
      title = "Delete '${target.title}'",
      label = "Reason",
      onConfirm = { reason ->
        viewModel.deleteExpense(target.id, reason)
        deleteTarget = null
      },
      onDismiss = { deleteTarget = null },
    )
  }
}

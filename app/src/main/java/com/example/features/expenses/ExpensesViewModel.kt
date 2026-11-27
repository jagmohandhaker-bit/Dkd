package com.example.features.expenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.PageRequest
import com.example.domain.models.DateRangePreset
import com.example.domain.models.Expense
import com.example.domain.models.ExpenseCategory
import com.example.domain.models.PaymentMethodType
import com.example.domain.repositories.ExpenseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExpensesUiState(
  val isLoading: Boolean = false,
  val expenses: List<Expense> = emptyList(),
  val categories: List<ExpenseCategory> = emptyList(),
  val categorySummary: List<Pair<String, Long>> = emptyList(),
  val totalPaise: Long = 0L,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class ExpensesViewModel(
  private val expenseRepository: ExpenseRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ExpensesUiState())
  val uiState: StateFlow<ExpensesUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      expenseRepository.observeCategories().collectLatest { cats ->
        _uiState.update { it.copy(categories = cats) }
      }
    }
    refresh()
  }

  fun refresh(query: String = "") {
    viewModelScope.launch {
      val res = expenseRepository.searchExpenses(PageRequest(query = query, pageSize = 150))
      val range = DateTimeHelper.rangeForPreset(DateRangePreset.THIS_MONTH)
      val sumRes = expenseRepository.getExpensesByCategorySummary(range.startMillis, range.endMillis)
      val list = (res as? AppResult.Success)?.data?.items.orEmpty()
      _uiState.update {
        it.copy(
          expenses = list,
          categorySummary = (sumRes as? AppResult.Success)?.data.orEmpty(),
          totalPaise = list.sumOf { e -> e.amountPaise },
        )
      }
    }
  }

  fun createCategory(name: String) {
    viewModelScope.launch {
      when (val res = expenseRepository.createCategory(name)) {
        is AppResult.Success -> _uiState.update { it.copy(statusMessage = "Category '$name' added") }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun saveExpense(
    existingId: Long?,
    title: String,
    categoryId: Long?,
    categoryName: String,
    amountPaise: Long,
    method: PaymentMethodType,
    notes: String?,
  ) {
    viewModelScope.launch {
      val exp =
        Expense(
          id = existingId ?: 0L,
          title = title.trim(),
          categoryId = categoryId,
          categoryName = categoryName,
          amountPaise = amountPaise,
          paymentMethod = method,
          expenseDateMillis = System.currentTimeMillis(),
          notes = notes?.takeIf { it.isNotBlank() },
        )
      val res =
        if (existingId != null && existingId > 0L) expenseRepository.updateExpense(exp)
        else expenseRepository.recordExpense(exp)
      when (res) {
        is AppResult.Success -> {
          refresh()
          _uiState.update { it.copy(statusMessage = "Expense saved") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun deleteExpense(expenseId: Long, reason: String) {
    viewModelScope.launch {
      when (val res = expenseRepository.deleteExpense(expenseId, reason)) {
        is AppResult.Success -> {
          refresh()
          _uiState.update { it.copy(statusMessage = "Expense deleted & cashbook adjusted") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  class Factory(private val expenseRepository: ExpenseRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return ExpensesViewModel(expenseRepository) as T
    }
  }
}

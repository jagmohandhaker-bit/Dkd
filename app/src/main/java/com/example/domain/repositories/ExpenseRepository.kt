package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.Expense
import com.example.domain.models.ExpenseCategory
import kotlinx.coroutines.flow.Flow

interface ExpenseRepository {
  suspend fun createCategory(name: String, description: String? = null): AppResult<ExpenseCategory>

  fun observeCategories(): Flow<List<ExpenseCategory>>

  suspend fun recordExpense(expense: Expense): AppResult<Expense>

  suspend fun updateExpense(expense: Expense): AppResult<Expense>

  suspend fun getExpenseById(expenseId: Long): AppResult<Expense?>

  suspend fun searchExpenses(request: PageRequest): AppResult<PagedResult<Expense>>

  suspend fun deleteExpense(expenseId: Long, reason: String? = null): AppResult<Unit>

  suspend fun getExpensesByCategorySummary(
    fromDateMillis: Long,
    toDateMillis: Long,
  ): AppResult<List<Pair<String, Long>>>
}

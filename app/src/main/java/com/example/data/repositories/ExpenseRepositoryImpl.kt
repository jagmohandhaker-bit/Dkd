package com.example.data.repositories

import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.CashbookEntryEntity
import com.example.data.database.entities.DaybookEntryEntity
import com.example.data.database.entities.ExpenseCategoryEntity
import com.example.data.database.entities.ExpenseEntity
import com.example.data.services.AuditService
import com.example.data.services.DatabaseService
import com.example.domain.models.Expense
import com.example.domain.models.ExpenseCategory
import com.example.domain.models.PaymentMethodType
import com.example.domain.repositories.ExpenseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ExpenseRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val auditService: AuditService,
) : ExpenseRepository {

  private val expenseDao = database.purchaseAndPaymentDao()
  private val inventoryDao = database.inventoryAndSystemDao()
  private val reportsDao = database.reportsDao()

  override suspend fun createCategory(
    name: String,
    description: String?,
  ): AppResult<ExpenseCategory> {
    val clean = name.trim()
    if (clean.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Expense category name is required"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        ExpenseCategoryEntity(
          name = clean,
          description = description?.trim()?.takeIf { it.isNotEmpty() },
          isActive = true,
          createdAt = now,
        )
      val id = expenseDao.insertExpenseCategory(entity)
      ExpenseCategory(id, clean, entity.description, true, now)
    }
  }

  override fun observeCategories(): Flow<List<ExpenseCategory>> {
    return expenseDao.observeExpenseCategories().map { list ->
      list.map { ExpenseCategory(it.id, it.name, it.description, it.isActive, it.createdAt) }
    }
  }

  override suspend fun recordExpense(expense: Expense): AppResult<Expense> {
    val cleanTitle = expense.title.trim()
    if (cleanTitle.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Expense title is required", "title"))
    }
    if (expense.amountPaise <= 0L) {
      return AppResult.Failure(AppError.ValidationError("Expense amount must be positive"))
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        ExpenseEntity(
          title = cleanTitle,
          categoryId = expense.categoryId,
          categoryName = expense.categoryName.trim().ifEmpty { "General" },
          amountPaise = expense.amountPaise,
          paymentMethod = expense.paymentMethod.code,
          expenseDate = expense.expenseDateMillis,
          notes = expense.notes?.trim()?.takeIf { it.isNotEmpty() },
          isDeleted = false,
          createdAt = now,
        )
      val id = expenseDao.insertExpense(entity)

      inventoryDao.insertCashbookEntry(
        CashbookEntryEntity(
          entryDate = expense.expenseDateMillis,
          entryType = "EXPENSE",
          direction = "OUT",
          amountPaise = expense.amountPaise,
          paymentMethod = expense.paymentMethod.code,
          referenceType = "EXPENSE",
          referenceId = id,
          referenceNumber = "EXP-$id",
          notes = cleanTitle,
          createdAt = now,
        )
      )

      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = expense.expenseDateMillis,
          voucherType = "EXPENSE",
          voucherNumber = "EXP-$id",
          partyName = entity.categoryName,
          debitPaise = expense.amountPaise,
          creditPaise = 0L,
          referenceType = "EXPENSE",
          referenceId = id,
          createdAt = now,
        )
      )

      auditService.log(
        entityType = "expenses",
        entityId = id,
        operationType = "CREATE_EXPENSE",
        newValue = "$cleanTitle:${expense.amountPaise}",
        summary = "Recorded expense '$cleanTitle'",
        timestampMillis = now,
      )

      entity.copy(id = id).toDomain()
    }
  }

  override suspend fun updateExpense(expense: Expense): AppResult<Expense> {
    val cleanTitle = expense.title.trim()
    if (cleanTitle.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Expense title is required", "title"))
    }
    if (expense.amountPaise <= 0L) {
      return AppResult.Failure(AppError.ValidationError("Expense amount must be positive"))
    }
    return databaseService.runInTransaction {
      val existing =
        expenseDao.getExpenseById(expense.id)
          ?: throw IllegalArgumentException("Expense not found (id=${expense.id})")
      val now = System.currentTimeMillis()
      val updated =
        existing.copy(
          title = cleanTitle,
          categoryId = expense.categoryId,
          categoryName = expense.categoryName.trim().ifEmpty { "General" },
          amountPaise = expense.amountPaise,
          paymentMethod = expense.paymentMethod.code,
          expenseDate = expense.expenseDateMillis,
          notes = expense.notes?.trim()?.takeIf { it.isNotEmpty() },
        )
      expenseDao.updateExpense(updated)

      val delta = updated.amountPaise - existing.amountPaise
      if (delta != 0L) {
        inventoryDao.insertCashbookEntry(
          CashbookEntryEntity(
            entryDate = updated.expenseDate,
            entryType = "EXPENSE_ADJUSTMENT",
            direction = if (delta > 0L) "OUT" else "IN",
            amountPaise = kotlin.math.abs(delta),
            paymentMethod = updated.paymentMethod,
            referenceType = "EXPENSE",
            referenceId = updated.id,
            referenceNumber = "EXP-${updated.id}",
            notes = "Adjustment on editing '$cleanTitle'",
            createdAt = now,
          )
        )
      }

      auditService.log(
        entityType = "expenses",
        entityId = updated.id,
        operationType = "UPDATE_EXPENSE",
        previousValue = "${existing.title}:${existing.amountPaise}",
        newValue = "${updated.title}:${updated.amountPaise}",
        summary = "Updated expense '$cleanTitle'",
        timestampMillis = now,
      )
      updated.toDomain()
    }
  }

  override suspend fun getExpenseById(expenseId: Long): AppResult<Expense?> {
    return runDatabaseSafely { expenseDao.getExpenseById(expenseId)?.toDomain() }
  }

  override suspend fun searchExpenses(request: PageRequest): AppResult<PagedResult<Expense>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val rows =
        expenseDao.searchExpensesPaged(
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        expenseDao.countExpenses(cleanQuery, request.fromDateMillis, request.toDateMillis)
      PagedResult(
        items = rows.map { it.toDomain() },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun deleteExpense(expenseId: Long, reason: String?): AppResult<Unit> {
    val existing =
      expenseDao.getExpenseById(expenseId)
        ?: return AppResult.Failure(AppError.ValidationError("Expense not found"))
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      expenseDao.softDeleteExpense(expenseId)
      inventoryDao.insertCashbookEntry(
        CashbookEntryEntity(
          entryDate = now,
          entryType = "EXPENSE_REVERSAL",
          direction = "IN",
          amountPaise = existing.amountPaise,
          paymentMethod = existing.paymentMethod,
          referenceType = "EXPENSE",
          referenceId = expenseId,
          referenceNumber = "EXP-$expenseId",
          notes = "Reversed deleted expense '${existing.title}'",
          createdAt = now,
        )
      )
      auditService.recordSoftDelete(
        entityType = "expenses",
        entityId = expenseId,
        snapshotJson = "{\"id\":$expenseId,\"title\":\"${existing.title.replace("\"", "'")}\"}",
        reason = reason,
        deletedAtMillis = now,
      )
      auditService.log(
        entityType = "expenses",
        entityId = expenseId,
        operationType = "DELETE_EXPENSE",
        previousValue = existing.title,
        summary = "Soft-deleted expense '${existing.title}'",
        timestampMillis = now,
      )
    }
  }

  override suspend fun getExpensesByCategorySummary(
    fromDateMillis: Long,
    toDateMillis: Long,
  ): AppResult<List<Pair<String, Long>>> {
    return runDatabaseSafely {
      reportsDao.getExpensesByCategory(fromDateMillis, toDateMillis).map {
        it.categoryName to it.totalAmountPaise
      }
    }
  }

  private fun ExpenseEntity.toDomain(): Expense {
    return Expense(
      id = id,
      title = title,
      categoryId = categoryId,
      categoryName = categoryName,
      amountPaise = amountPaise,
      paymentMethod = PaymentMethodType.fromCode(paymentMethod),
      expenseDateMillis = expenseDate,
      notes = notes,
      isDeleted = isDeleted,
      createdAtMillis = createdAt,
    )
  }
}

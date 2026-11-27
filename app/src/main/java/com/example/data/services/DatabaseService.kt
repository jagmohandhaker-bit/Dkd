package com.example.data.services

import androidx.room.withTransaction
import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.logging.AppLogger
import com.example.core.storage.LocalPreferencesDataSource
import com.example.data.database.DkdDatabase
import com.example.domain.repositories.DatabaseDiagnostics
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class DatabaseIntegrityReport(
  val isIntegrityOk: Boolean,
  val integrityMessage: String,
  val foreignKeyViolationCount: Int,
  val tableCount: Int,
)

/**
 * Centralized SQLite database service providing synchronized lifecycle safety,
 * atomic transactions, integrity checks, and schema diagnostics.
 */
class DatabaseService(
  val database: DkdDatabase,
  private val localPreferences: LocalPreferencesDataSource,
) {
  private val initMutex = Mutex()
  @Volatile private var initialized = false

  suspend fun ensureInitialized(): AppResult<Unit> {
    if (initialized) return AppResult.Success(Unit)
    return initMutex.withLock {
      if (initialized) return@withLock AppResult.Success(Unit)
      try {
        database.databaseHealthDao().getUserTableCount()
        initialized = true
        AppResult.Success(Unit)
      } catch (t: Throwable) {
        AppLogger.e(TAG, "Database initialization check failed", t)
        AppResult.Failure(AppError.DatabaseError(cause = t))
      }
    }
  }

  suspend fun <T> runInTransaction(block: suspend () -> T): AppResult<T> {
    return try {
      val result = database.withTransaction { block() }
      AppResult.Success(result)
    } catch (e: IllegalArgumentException) {
      AppResult.Failure(AppError.ValidationError(e.message ?: "Invalid financial or inventory input"))
    } catch (e: IllegalStateException) {
      AppResult.Failure(AppError.DatabaseError(e.message ?: "Database state prevented operation", e))
    } catch (t: Throwable) {
      AppLogger.e(TAG, "Transaction rolled back due to failure", t)
      AppResult.Failure(AppError.DatabaseError("Transaction rolled back safely.", t))
    }
  }

  suspend fun verifyIntegrity(): AppResult<DatabaseIntegrityReport> {
    return try {
      val sqliteDb = database.openHelper.writableDatabase
      var integrityMessage = "ok"
      sqliteDb.query("PRAGMA integrity_check;").use { cursor ->
        if (cursor.moveToFirst()) {
          integrityMessage = cursor.getString(0) ?: "unknown"
        }
      }

      var fkViolations = 0
      sqliteDb.query("PRAGMA foreign_key_check;").use { cursor ->
        while (cursor.moveToNext()) {
          fkViolations++
        }
      }

      val tableCount = database.databaseHealthDao().getUserTableCount()
      AppResult.Success(
        DatabaseIntegrityReport(
          isIntegrityOk = integrityMessage.equals("ok", ignoreCase = true) && fkViolations == 0,
          integrityMessage = integrityMessage,
          foreignKeyViolationCount = fkViolations,
          tableCount = tableCount,
        )
      )
    } catch (t: Throwable) {
      AppLogger.e(TAG, "Integrity verification failed", t)
      AppResult.Failure(AppError.DatabaseError(cause = t))
    }
  }

  suspend fun getDiagnostics(): AppResult<DatabaseDiagnostics> {
    return try {
      val tableCount = database.databaseHealthDao().getUserTableCount()
      val profileCount = database.databaseHealthDao().getBusinessProfileCount()
      val dbPath = localPreferences.getDatabaseFilePath()
      AppResult.Success(
        DatabaseDiagnostics(
          databaseVersion = AppConstants.DATABASE_VERSION,
          tableCount = tableCount,
          hasBusinessProfile = profileCount > 0,
          databaseFilePath = dbPath,
        )
      )
    } catch (t: Throwable) {
      AppLogger.e(TAG, "Diagnostics query failed", t)
      AppResult.Failure(AppError.DatabaseError(cause = t))
    }
  }

  companion object {
    private const val TAG = "DatabaseService"
  }
}

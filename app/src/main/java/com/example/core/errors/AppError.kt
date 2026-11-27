package com.example.core.errors

sealed class AppError(
  open val userMessage: String,
  open val cause: Throwable? = null,
) {
  data class DatabaseError(
    override val userMessage: String = "Unable to read or save local business records.",
    override val cause: Throwable? = null,
  ) : AppError(userMessage, cause)

  data class StorageError(
    override val userMessage: String = "Unable to access local application storage.",
    override val cause: Throwable? = null,
  ) : AppError(userMessage, cause)

  data class ValidationError(
    override val userMessage: String,
    val field: String? = null,
  ) : AppError(userMessage, null)

  data class SecurityError(
    override val userMessage: String = "Security verification failed.",
    override val cause: Throwable? = null,
  ) : AppError(userMessage, cause)

  data class UnexpectedError(
    override val userMessage: String = "Something went wrong. Please try again.",
    override val cause: Throwable? = null,
  ) : AppError(userMessage, cause)
}

sealed interface AppResult<out T> {
  data class Success<T>(val data: T) : AppResult<T>

  data class Failure(val error: AppError) : AppResult<Nothing>
}

inline fun <T> runDatabaseSafely(block: () -> T): AppResult<T> {
  return try {
    AppResult.Success(block())
  } catch (t: Throwable) {
    AppResult.Failure(AppError.DatabaseError(cause = t))
  }
}

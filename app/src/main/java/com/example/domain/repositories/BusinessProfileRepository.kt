package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.domain.models.BusinessProfile
import kotlinx.coroutines.flow.Flow

interface BusinessProfileRepository {
  fun observeProfile(): Flow<BusinessProfile?>

  suspend fun getProfileOnce(): AppResult<BusinessProfile?>

  suspend fun saveProfile(profile: BusinessProfile): AppResult<Unit>

  suspend fun getDatabaseDiagnostics(): AppResult<DatabaseDiagnostics>
}

data class DatabaseDiagnostics(
  val databaseVersion: Int,
  val tableCount: Int,
  val hasBusinessProfile: Boolean,
  val databaseFilePath: String,
)

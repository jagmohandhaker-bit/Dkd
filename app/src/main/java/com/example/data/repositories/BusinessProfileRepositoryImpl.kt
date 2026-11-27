package com.example.data.repositories

import androidx.room.withTransaction
import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.logging.AppLogger
import com.example.core.storage.LocalPreferencesDataSource
import com.example.core.finance.TaxCalculationService
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.BusinessProfileEntity
import com.example.data.database.entities.BusinessTaxSettingsEntity
import com.example.domain.models.BusinessProfile
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.DatabaseDiagnostics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BusinessProfileRepositoryImpl(
  private val database: DkdDatabase,
  private val localPreferences: LocalPreferencesDataSource,
  private val taxCalculationService: TaxCalculationService = TaxCalculationService(),
) : BusinessProfileRepository {

  override fun observeProfile(): Flow<BusinessProfile?> {
    return database.businessProfileDao().observeProfile().map { entity -> entity?.toDomain() }
  }

  override suspend fun getProfileOnce(): AppResult<BusinessProfile?> {
    return try {
      val profile = database.businessProfileDao().getProfileOnce()?.toDomain()
      AppResult.Success(profile)
    } catch (t: Throwable) {
      AppLogger.e(TAG, "Failed to read business profile", t)
      AppResult.Failure(AppError.DatabaseError(cause = t))
    }
  }

  override suspend fun saveProfile(profile: BusinessProfile): AppResult<Unit> {
    return try {
      val existing = database.businessProfileDao().getProfileOnce()
      val now = System.currentTimeMillis()
      val normalizedGstin = profile.gstin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
      val entity =
        BusinessProfileEntity(
          id = AppConstants.SINGLE_BUSINESS_ID,
          businessName = profile.businessName.trim(),
          ownerName = profile.ownerName.trim(),
          phone = profile.phone.trim(),
          address = profile.address.trim(),
          isGstRegistered = profile.isGstRegistered,
          gstin = normalizedGstin,
          email = profile.email?.trim()?.takeIf { it.isNotEmpty() },
          logoUri = profile.logoUri?.trim()?.takeIf { it.isNotEmpty() } ?: existing?.logoUri,
          currencyCode = profile.currencyCode,
          currencySymbol = profile.currencySymbol,
          country = profile.country,
          timezone = profile.timezone,
          createdAt = existing?.createdAt ?: profile.createdAtMillis,
          updatedAt = now,
        )

      val existingTax = database.businessProfileDao().getBusinessTaxSettings()
      val taxEntity =
        (existingTax ?: BusinessTaxSettingsEntity(updatedAt = now)).copy(
          id = AppConstants.SINGLE_BUSINESS_ID,
          isGstRegistered = profile.isGstRegistered,
          gstin = normalizedGstin,
          stateCode = taxCalculationService.extractStateCode(normalizedGstin) ?: existingTax?.stateCode,
          updatedAt = now,
        )

      database.withTransaction {
        database.businessProfileDao().upsertProfile(entity)
        database.businessProfileDao().upsertBusinessTaxSettings(taxEntity)
        database.auditLogDao().insert(
          AuditLogEntity(
            entityType = "businesses",
            entityId = AppConstants.SINGLE_BUSINESS_ID,
            operationType = if (existing == null) "CREATE_BUSINESS_PROFILE" else "UPDATE_BUSINESS_PROFILE",
            previousValue = existing?.businessName,
            newValue = entity.businessName,
            summary = if (existing == null) "Initial business profile configured" else "Business profile updated",
            createdAt = now,
          )
        )
      }

      AppLogger.d(TAG, "Business profile persisted successfully in SQLite transaction")
      AppResult.Success(Unit)
    } catch (t: Throwable) {
      AppLogger.e(TAG, "Failed to save business profile", t)
      AppResult.Failure(AppError.DatabaseError("Unable to save business profile to local database.", t))
    }
  }

  override suspend fun getDatabaseDiagnostics(): AppResult<DatabaseDiagnostics> {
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
      AppLogger.e(TAG, "Failed to query database diagnostics", t)
      AppResult.Failure(AppError.DatabaseError(cause = t))
    }
  }

  private fun BusinessProfileEntity.toDomain(): BusinessProfile {
    return BusinessProfile(
      id = id,
      businessName = businessName,
      ownerName = ownerName,
      phone = phone,
      address = address,
      isGstRegistered = isGstRegistered,
      gstin = gstin,
      email = email,
      logoUri = logoUri,
      currencyCode = currencyCode,
      currencySymbol = currencySymbol,
      country = country,
      timezone = timezone,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )
  }

  companion object {
    private const val TAG = "BusinessProfileRepo"
  }
}

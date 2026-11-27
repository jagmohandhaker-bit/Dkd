package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.core.constants.AppConstants
import com.example.data.database.entities.AppSettingEntity
import com.example.data.database.entities.BusinessProfileEntity
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.BusinessTaxSettingsEntity
import com.example.data.database.entities.InvoiceSettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BusinessProfileDao {
  @Query("SELECT * FROM businesses WHERE id = :id LIMIT 1")
  fun observeProfile(id: Long = AppConstants.SINGLE_BUSINESS_ID): Flow<BusinessProfileEntity?>

  @Query("SELECT * FROM businesses WHERE id = :id LIMIT 1")
  suspend fun getProfileOnce(id: Long = AppConstants.SINGLE_BUSINESS_ID): BusinessProfileEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfile(profile: BusinessProfileEntity)

  @Query("SELECT * FROM business_settings WHERE id = :id LIMIT 1")
  suspend fun getBusinessSettings(id: Long = AppConstants.SINGLE_BUSINESS_ID): BusinessSettingsEntity?

  @Query("SELECT * FROM business_settings WHERE id = :id LIMIT 1")
  fun observeBusinessSettings(
    id: Long = AppConstants.SINGLE_BUSINESS_ID
  ): Flow<BusinessSettingsEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBusinessSettings(settings: BusinessSettingsEntity)

  @Query("SELECT * FROM business_tax_settings WHERE id = :id LIMIT 1")
  suspend fun getBusinessTaxSettings(
    id: Long = AppConstants.SINGLE_BUSINESS_ID
  ): BusinessTaxSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBusinessTaxSettings(settings: BusinessTaxSettingsEntity)

  @Query("SELECT * FROM invoice_settings WHERE id = :id LIMIT 1")
  suspend fun getInvoiceSettings(id: Long = AppConstants.SINGLE_BUSINESS_ID): InvoiceSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertInvoiceSettings(settings: InvoiceSettingsEntity)

  @Query("SELECT * FROM app_settings ORDER BY setting_key ASC")
  suspend fun getAllAppSettings(): List<AppSettingEntity>

  @Query("SELECT * FROM app_settings WHERE setting_key = :key LIMIT 1")
  suspend fun getAppSetting(key: String): AppSettingEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAppSetting(setting: AppSettingEntity)
}

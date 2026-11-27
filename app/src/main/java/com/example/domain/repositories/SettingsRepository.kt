package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.AuditLogEntry
import com.example.domain.models.BusinessSettings
import com.example.domain.models.BusinessTaxSettings
import com.example.domain.models.DeletedRecordSnapshot
import com.example.domain.models.InvoiceSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
  fun observeBusinessSettings(): Flow<BusinessSettings>

  suspend fun getBusinessSettings(): AppResult<BusinessSettings>

  suspend fun updateBusinessSettings(settings: BusinessSettings): AppResult<Unit>

  suspend fun getBusinessTaxSettings(): AppResult<BusinessTaxSettings>

  suspend fun updateBusinessTaxSettings(settings: BusinessTaxSettings): AppResult<Unit>

  suspend fun getInvoiceSettings(): AppResult<InvoiceSettings>

  suspend fun updateInvoiceSettings(settings: InvoiceSettings): AppResult<Unit>

  suspend fun getAppSetting(key: String): AppResult<String?>

  suspend fun getAllAppSettings(): AppResult<Map<String, String>>

  suspend fun setAppSetting(key: String, value: String): AppResult<Unit>

  suspend fun setAppSettingsBatch(values: Map<String, String>): AppResult<Unit>

  suspend fun searchAuditLogs(request: PageRequest): AppResult<PagedResult<AuditLogEntry>>

  suspend fun getDeletedRecords(request: PageRequest): AppResult<PagedResult<DeletedRecordSnapshot>>
}

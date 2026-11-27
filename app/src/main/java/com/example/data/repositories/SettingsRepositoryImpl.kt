package com.example.data.repositories

import com.example.core.constants.AppConstants
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.AppSettingEntity
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.BusinessTaxSettingsEntity
import com.example.data.database.entities.InvoiceSettingsEntity
import com.example.data.services.AuditService
import com.example.data.services.DatabaseService
import com.example.domain.models.AuditLogEntry
import com.example.domain.models.BusinessSettings
import com.example.domain.models.BusinessTaxSettings
import com.example.domain.models.DeletedRecordSnapshot
import com.example.domain.models.InvoiceSettings
import com.example.domain.repositories.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val auditService: AuditService,
) : SettingsRepository {

  private val dao = database.businessProfileDao()
  private val auditDao = database.auditLogDao()
  private val inventoryDao = database.inventoryAndSystemDao()

  override fun observeBusinessSettings(): Flow<BusinessSettings> {
    return dao.observeBusinessSettings().map { entity ->
      entity?.toDomain() ?: BusinessSettings()
    }
  }

  override suspend fun getBusinessSettings(): AppResult<BusinessSettings> {
    return runDatabaseSafely { dao.getBusinessSettings()?.toDomain() ?: BusinessSettings() }
  }

  override suspend fun updateBusinessSettings(settings: BusinessSettings): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      dao.upsertBusinessSettings(
        BusinessSettingsEntity(
          id = AppConstants.SINGLE_BUSINESS_ID,
          allowNegativeStock = settings.allowNegativeStock,
          defaultGstInclusive = settings.defaultGstInclusive,
          lowStockAlertEnabled = settings.lowStockAlertEnabled,
          enableRoundOff = settings.enableRoundOff,
          currencyCode = settings.currencyCode,
          timezone = settings.timezone,
          updatedAt = now,
        )
      )
      auditService.log(
        entityType = "business_settings",
        entityId = AppConstants.SINGLE_BUSINESS_ID,
        operationType = "UPDATE_BUSINESS_SETTINGS",
        newValue = "allowNegativeStock=${settings.allowNegativeStock}",
        summary = "Updated business settings",
        timestampMillis = now,
      )
    }
  }

  override suspend fun getBusinessTaxSettings(): AppResult<BusinessTaxSettings> {
    return runDatabaseSafely { dao.getBusinessTaxSettings()?.toDomain() ?: BusinessTaxSettings() }
  }

  override suspend fun updateBusinessTaxSettings(settings: BusinessTaxSettings): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      dao.upsertBusinessTaxSettings(
        BusinessTaxSettingsEntity(
          id = AppConstants.SINGLE_BUSINESS_ID,
          isGstRegistered = settings.isGstRegistered,
          gstin = settings.gstin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
          stateCode = settings.stateCode?.trim()?.takeIf { it.isNotEmpty() },
          stateName = settings.stateName?.trim()?.takeIf { it.isNotEmpty() },
          compositionScheme = settings.compositionScheme,
          cessEnabled = settings.cessEnabled,
          updatedAt = now,
        )
      )
      auditService.log(
        entityType = "business_tax_settings",
        entityId = AppConstants.SINGLE_BUSINESS_ID,
        operationType = "UPDATE_TAX_SETTINGS",
        summary = "Updated business tax settings",
        timestampMillis = now,
      )
    }
  }

  override suspend fun getInvoiceSettings(): AppResult<InvoiceSettings> {
    return runDatabaseSafely { dao.getInvoiceSettings()?.toDomain() ?: InvoiceSettings() }
  }

  override suspend fun updateInvoiceSettings(settings: InvoiceSettings): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      dao.upsertInvoiceSettings(
        InvoiceSettingsEntity(
          id = AppConstants.SINGLE_BUSINESS_ID,
          invoicePrefix = settings.invoicePrefix,
          nextInvoiceNumber = settings.nextInvoiceNumber,
          quotationPrefix = settings.quotationPrefix,
          nextQuotationNumber = settings.nextQuotationNumber,
          purchasePrefix = settings.purchasePrefix,
          nextPurchaseNumber = settings.nextPurchaseNumber,
          defaultTerms = settings.defaultTerms,
          defaultNotes = settings.defaultNotes,
          showHsnColumn = settings.showHsnColumn,
          updatedAt = now,
        )
      )
      auditService.log(
        entityType = "invoice_settings",
        entityId = AppConstants.SINGLE_BUSINESS_ID,
        operationType = "UPDATE_INVOICE_SETTINGS",
        summary = "Updated invoice settings",
        timestampMillis = now,
      )
    }
  }

  override suspend fun getAppSetting(key: String): AppResult<String?> {
    return runDatabaseSafely { dao.getAppSetting(key)?.value }
  }

  override suspend fun getAllAppSettings(): AppResult<Map<String, String>> {
    return runDatabaseSafely { dao.getAllAppSettings().associate { it.key to it.value } }
  }

  override suspend fun setAppSetting(key: String, value: String): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      dao.upsertAppSetting(AppSettingEntity(key = key, value = value, updatedAt = now))
    }
  }

  override suspend fun setAppSettingsBatch(values: Map<String, String>): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      values.forEach { (k, v) ->
        dao.upsertAppSetting(AppSettingEntity(key = k, value = v, updatedAt = now))
      }
      auditService.log(
        entityType = "app_settings",
        entityId = null,
        operationType = "BATCH_UPDATE_APP_SETTINGS",
        newValue = "${values.size} keys",
        summary = "Updated ${values.size} admin settings",
        timestampMillis = now,
      )
    }
  }

  override suspend fun searchAuditLogs(request: PageRequest): AppResult<PagedResult<AuditLogEntry>> {
    return runDatabaseSafely {
      val clean = request.query.trim()
      val rows = auditDao.searchAuditLogsPaged(clean, request.pageSize, request.offset)
      val total = auditDao.countAuditLogs(clean)
      PagedResult(
        items =
          rows.map {
            AuditLogEntry(
              id = it.id,
              entityType = it.entityType,
              entityId = it.entityId,
              operationType = it.operationType,
              previousValue = it.previousValue,
              newValue = it.newValue,
              summary = it.summary,
              createdAtMillis = it.createdAt,
            )
          },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getDeletedRecords(
    request: PageRequest
  ): AppResult<PagedResult<DeletedRecordSnapshot>> {
    return runDatabaseSafely {
      val rows = inventoryDao.getDeletedRecordsPaged(request.pageSize, request.offset)
      PagedResult(
        items =
          rows.map {
            DeletedRecordSnapshot(
              id = it.id,
              entityType = it.entityType,
              entityId = it.entityId,
              snapshotJson = it.snapshotJson,
              reason = it.reason,
              deletedAtMillis = it.deletedAt,
            )
          },
        totalCount = rows.size,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  private fun BusinessSettingsEntity.toDomain(): BusinessSettings {
    return BusinessSettings(
      id = id,
      allowNegativeStock = allowNegativeStock,
      defaultGstInclusive = defaultGstInclusive,
      lowStockAlertEnabled = lowStockAlertEnabled,
      enableRoundOff = enableRoundOff,
      currencyCode = currencyCode,
      timezone = timezone,
      updatedAtMillis = updatedAt,
    )
  }

  private fun BusinessTaxSettingsEntity.toDomain(): BusinessTaxSettings {
    return BusinessTaxSettings(
      id = id,
      isGstRegistered = isGstRegistered,
      gstin = gstin,
      stateCode = stateCode,
      stateName = stateName,
      compositionScheme = compositionScheme,
      cessEnabled = cessEnabled,
      updatedAtMillis = updatedAt,
    )
  }

  private fun InvoiceSettingsEntity.toDomain(): InvoiceSettings {
    return InvoiceSettings(
      id = id,
      invoicePrefix = invoicePrefix,
      nextInvoiceNumber = nextInvoiceNumber,
      quotationPrefix = quotationPrefix,
      nextQuotationNumber = nextQuotationNumber,
      purchasePrefix = purchasePrefix,
      nextPurchaseNumber = nextPurchaseNumber,
      defaultTerms = defaultTerms,
      defaultNotes = defaultNotes,
      showHsnColumn = showHsnColumn,
      updatedAtMillis = updatedAt,
    )
  }
}

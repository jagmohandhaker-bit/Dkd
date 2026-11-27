package com.example.features.transfer

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.security.AdminConfigRegistry
import com.example.core.security.AppSecurityManager
import com.example.core.transfer.BackupArchiveSummary
import com.example.core.transfer.BackupPreview
import com.example.core.transfer.BackupRestoreMode
import com.example.core.transfer.BackupRestoreResult
import com.example.core.transfer.BackupAndTransferService
import com.example.core.transfer.ExportFileFormat
import com.example.core.transfer.ModuleImportSummary
import com.example.core.transfer.TransferModule
import com.example.core.utils.PageRequest
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.BackupHistoryEntity
import com.example.domain.models.AuditLogEntry
import com.example.domain.models.DeletedRecordSnapshot
import com.example.domain.models.DuplicateHandlingStrategy
import com.example.domain.repositories.CustomerRepository
import com.example.domain.repositories.ProductRepository
import com.example.domain.repositories.SettingsRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TransferAndAdminUiState(
  val isBusy: Boolean = false,
  val exportedFile: File? = null,
  val importSummary: ModuleImportSummary? = null,
  val backupHistory: List<BackupHistoryEntity> = emptyList(),
  val createdBackup: BackupArchiveSummary? = null,
  val inspectedPreview: BackupPreview? = null,
  val restoreResult: BackupRestoreResult? = null,
  val adminSettings: Map<String, String> = AdminConfigRegistry.defaultMap(),
  val auditLogs: List<AuditLogEntry> = emptyList(),
  val deletedRecords: List<DeletedRecordSnapshot> = emptyList(),
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class TransferAndAdminViewModel(
  private val appContext: Context,
  private val database: DkdDatabase,
  private val transferService: BackupAndTransferService,
  private val settingsRepo: SettingsRepository,
  private val productRepo: ProductRepository,
  private val customerRepo: CustomerRepository,
  private val securityManager: AppSecurityManager,
) : ViewModel() {

  private val _uiState = MutableStateFlow(TransferAndAdminUiState())
  val uiState: StateFlow<TransferAndAdminUiState> = _uiState.asStateFlow()

  init {
    refreshBackupHistory()
    loadAdminPanel()
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun exportModule(module: TransferModule, format: ExportFileFormat) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      val res = withContext(Dispatchers.IO) { transferService.exportModule(module, format) }
      when (res) {
        is AppResult.Success ->
          _uiState.update {
            it.copy(
              isBusy = false,
              exportedFile = res.data,
              statusMessage = "Exported ${module.label} to ${res.data.name}",
            )
          }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun importFromUri(
    uri: Uri,
    module: TransferModule,
    format: ExportFileFormat,
    strategy: DuplicateHandlingStrategy,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      val res =
        withContext(Dispatchers.IO) {
          val stream = appContext.contentResolver.openInputStream(uri)
          if (stream == null) {
            AppResult.Failure(com.example.core.errors.AppError.StorageError("Cannot open selected file"))
          } else {
            stream.use { transferService.importModule(module, it, format, strategy) }
          }
        }
      when (res) {
        is AppResult.Success -> {
          val s = res.data
          _uiState.update {
            it.copy(
              isBusy = false,
              importSummary = s,
              statusMessage = "Import finished: ${s.importedCount} added, ${s.updatedCount} updated, ${s.skippedCount} skipped",
            )
          }
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun createBackup(passphrase: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      val res = withContext(Dispatchers.IO) { transferService.createEncryptedBackup(passphrase) }
      when (res) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(
              isBusy = false,
              createdBackup = res.data,
              statusMessage = "Created encrypted backup ${res.data.file.name} (${res.data.preview.totalRecords} records)",
            )
          }
          refreshBackupHistory()
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun inspectBackupUri(uri: Uri, passphrase: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null, inspectedPreview = null) }
      val res =
        withContext(Dispatchers.IO) {
          val stream = appContext.contentResolver.openInputStream(uri)
          if (stream == null) {
            AppResult.Failure(com.example.core.errors.AppError.StorageError("Cannot open backup archive"))
          } else {
            stream.use { transferService.inspectBackupArchive(it, passphrase) }
          }
        }
      when (res) {
        is AppResult.Success ->
          _uiState.update {
            it.copy(
              isBusy = false,
              inspectedPreview = res.data,
              statusMessage = "Verified AES-256 backup archive (${res.data.totalRecords} records)",
            )
          }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun restoreBackupUri(uri: Uri, passphrase: String, mode: BackupRestoreMode) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      val res =
        withContext(Dispatchers.IO) {
          val stream = appContext.contentResolver.openInputStream(uri)
          if (stream == null) {
            AppResult.Failure(com.example.core.errors.AppError.StorageError("Cannot open backup archive"))
          } else {
            stream.use { transferService.restoreBackupArchive(it, passphrase, mode) }
          }
        }
      when (res) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(
              isBusy = false,
              restoreResult = res.data,
              statusMessage = "Restored ${res.data.rowsRestored} records across ${res.data.tablesRestored} tables",
            )
          }
          refreshBackupHistory()
          loadAdminPanel()
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun refreshBackupHistory() {
    viewModelScope.launch {
      val hist = (transferService.getBackupHistory() as? AppResult.Success)?.data.orEmpty()
      _uiState.update { it.copy(backupHistory = hist) }
    }
  }

  fun loadAdminPanel() {
    viewModelScope.launch {
      val saved = (settingsRepo.getAllAppSettings() as? AppResult.Success)?.data.orEmpty()
      val merged = AdminConfigRegistry.defaultMap() + saved
      val logs = (settingsRepo.searchAuditLogs(PageRequest(pageSize = 100)) as? AppResult.Success)?.data?.items.orEmpty()
      val deleted = (settingsRepo.getDeletedRecords(PageRequest(pageSize = 100)) as? AppResult.Success)?.data?.items.orEmpty()
      _uiState.update {
        it.copy(adminSettings = merged, auditLogs = logs, deletedRecords = deleted)
      }
    }
  }

  fun updateAdminSetting(key: String, value: String) {
    _uiState.update { it.copy(adminSettings = it.adminSettings + (key to value)) }
    viewModelScope.launch {
      settingsRepo.setAppSetting(key, value)
    }
  }

  fun saveAllAdminDefaultsReset() {
    val defaults = AdminConfigRegistry.defaultMap()
    _uiState.update { it.copy(adminSettings = defaults) }
    viewModelScope.launch {
      settingsRepo.setAppSettingsBatch(defaults)
      _uiState.update { it.copy(statusMessage = "Reset all 64 Admin Controls to defaults") }
      loadAdminPanel()
    }
  }

  fun restoreDeletedRecord(snapshot: DeletedRecordSnapshot) {
    viewModelScope.launch {
      val res =
        when (snapshot.entityType) {
          "products" -> {
            when (val r = productRepo.restoreDeletedProduct(snapshot.entityId)) {
              is AppResult.Success -> AppResult.Success(Unit)
              is AppResult.Failure -> r
            }
          }
          "customers" -> customerRepo.restoreCustomer(snapshot.entityId)
          else -> AppResult.Failure(com.example.core.errors.AppError.ValidationError("Restore available for products & customers"))
        }
      when (res) {
        is AppResult.Success -> {
          _uiState.update { it.copy(statusMessage = "Restored ${snapshot.entityType} #${snapshot.entityId}") }
          loadAdminPanel()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun vacuumDatabase() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val res = withContext(Dispatchers.IO) { securityManager.vacuumDatabase(database) }
      when (res) {
        is AppResult.Success ->
          _uiState.update {
            it.copy(
              isBusy = false,
              statusMessage = "SQLite VACUUM complete (${res.data / 1024} KB)",
            )
          }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
      loadAdminPanel()
    }
  }

  class Factory(
    private val appContext: Context,
    private val database: DkdDatabase,
    private val transferService: BackupAndTransferService,
    private val settingsRepo: SettingsRepository,
    private val productRepo: ProductRepository,
    private val customerRepo: CustomerRepository,
    private val securityManager: AppSecurityManager,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return TransferAndAdminViewModel(
        appContext = appContext,
        database = database,
        transferService = transferService,
        settingsRepo = settingsRepo,
        productRepo = productRepo,
        customerRepo = customerRepo,
        securityManager = securityManager,
      ) as T
    }
  }
}

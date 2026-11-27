package com.example.features.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.security.SecurityFoundation
import com.example.core.security.SecurityStatus
import com.example.core.storage.AppPreferencesState
import com.example.core.storage.LocalPreferencesDataSource
import com.example.domain.models.BusinessProfile
import com.example.domain.models.ThemeMode
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.DatabaseDiagnostics
import com.example.domain.usecases.ObserveBusinessProfileUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
  val businessProfile: BusinessProfile? = null,
  val preferences: AppPreferencesState = AppPreferencesState(),
  val diagnostics: DatabaseDiagnostics? = null,
  val securityStatus: SecurityStatus =
    SecurityStatus(
      isPinLockConfigured = false,
      isPinLockEnabled = false,
      isDatabaseEncryptionActive = false,
      isBackupEncryptionReady = true,
    ),
  val statusMessage: String? = null,
)

class SettingsViewModel(
  observeBusinessProfileUseCase: ObserveBusinessProfileUseCase,
  private val repository: BusinessProfileRepository,
  private val localPreferences: LocalPreferencesDataSource,
  private val securityFoundation: SecurityFoundation,
) : ViewModel() {

  private val diagnosticsFlow = MutableStateFlow<DatabaseDiagnostics?>(null)
  private val statusMessageFlow = MutableStateFlow<String?>(null)

  val uiState: StateFlow<SettingsUiState> =
    combine(
        observeBusinessProfileUseCase(),
        localPreferences.preferencesFlow,
        diagnosticsFlow,
        statusMessageFlow,
      ) { profile, prefs, diagnostics, message ->
        SettingsUiState(
          businessProfile = profile,
          preferences = prefs,
          diagnostics = diagnostics,
          securityStatus =
            securityFoundation.currentStatus(
              pinConfigured = prefs.isPinConfigured,
              pinEnabled = prefs.pinLockEnabled,
            ),
          statusMessage = message,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState(),
      )

  init {
    refreshDiagnostics()
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch {
      when (val result = localPreferences.setThemeMode(mode)) {
        is AppResult.Success -> statusMessageFlow.value = "Theme updated to ${mode.label}"
        is AppResult.Failure -> statusMessageFlow.value = result.error.userMessage
      }
    }
  }

  fun refreshDiagnostics() {
    viewModelScope.launch {
      when (val result = repository.getDatabaseDiagnostics()) {
        is AppResult.Success -> diagnosticsFlow.value = result.data
        is AppResult.Failure -> statusMessageFlow.value = result.error.userMessage
      }
    }
  }

  class Factory(
    private val observeBusinessProfileUseCase: ObserveBusinessProfileUseCase,
    private val repository: BusinessProfileRepository,
    private val localPreferences: LocalPreferencesDataSource,
    private val securityFoundation: SecurityFoundation,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return SettingsViewModel(
        observeBusinessProfileUseCase = observeBusinessProfileUseCase,
        repository = repository,
        localPreferences = localPreferences,
        securityFoundation = securityFoundation,
      ) as T
    }
  }
}

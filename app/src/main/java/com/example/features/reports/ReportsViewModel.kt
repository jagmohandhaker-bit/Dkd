package com.example.features.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.utils.DateTimeHelper
import com.example.domain.models.AdvancedBusinessAnalytics
import com.example.domain.models.BusinessProfile
import com.example.domain.models.DateRangePreset
import com.example.domain.models.GeneratedReport
import com.example.domain.models.ReportKind
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.ReportsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportsUiState(
  val isLoading: Boolean = false,
  val preset: DateRangePreset = DateRangePreset.THIS_MONTH,
  val startMillis: Long = DateTimeHelper.rangeForPreset(DateRangePreset.THIS_MONTH).startMillis,
  val endMillis: Long = DateTimeHelper.rangeForPreset(DateRangePreset.THIS_MONTH).endMillis,
  val analytics: AdvancedBusinessAnalytics? = null,
  val currentReport: GeneratedReport? = null,
  val businessProfile: BusinessProfile? = null,
  val errorMessage: String? = null,
)

class ReportsViewModel(
  private val reportsRepo: ReportsRepository,
  private val businessRepo: BusinessProfileRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ReportsUiState())
  val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      val profile = (businessRepo.getProfileOnce() as? AppResult.Success)?.data
      _uiState.update { it.copy(businessProfile = profile) }
    }
    loadAnalytics()
  }

  fun setDatePreset(
    preset: DateRangePreset,
    customStart: Long? = null,
    customEnd: Long? = null,
    reloadKind: ReportKind? = null,
  ) {
    val range =
      if (preset == DateRangePreset.CUSTOM && customStart != null && customEnd != null) {
        com.example.core.utils.EpochRange(customStart, customEnd)
      } else {
        DateTimeHelper.rangeForPreset(preset)
      }
    _uiState.update {
      it.copy(
        preset = preset,
        startMillis = range.startMillis,
        endMillis = range.endMillis,
      )
    }
    if (reloadKind != null) {
      loadReport(reloadKind)
    } else {
      loadAnalytics()
    }
  }

  fun loadAnalytics() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val s = _uiState.value
      when (val res = reportsRepo.getAdvancedAnalytics(s.startMillis, s.endMillis)) {
        is AppResult.Success -> _uiState.update { it.copy(isLoading = false, analytics = res.data) }
        is AppResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun loadReport(kind: ReportKind) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val s = _uiState.value
      when (val res = reportsRepo.generateReport(kind, s.startMillis, s.endMillis)) {
        is AppResult.Success -> _uiState.update { it.copy(isLoading = false, currentReport = res.data) }
        is AppResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  class Factory(
    private val reportsRepo: ReportsRepository,
    private val businessRepo: BusinessProfileRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return ReportsViewModel(reportsRepo, businessRepo) as T
    }
  }
}

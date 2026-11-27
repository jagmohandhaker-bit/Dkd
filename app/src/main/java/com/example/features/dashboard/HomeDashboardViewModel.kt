package com.example.features.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.domain.repositories.DatabaseDiagnostics
import com.example.domain.models.BusinessProfile
import com.example.domain.models.DashboardSummary
import com.example.domain.models.Product
import com.example.domain.models.ProductBatch
import com.example.domain.models.SalesInvoice
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.DashboardRepository
import com.example.domain.repositories.InvoiceRepository
import com.example.domain.repositories.ProductRepository
import com.example.domain.repositories.SettingsRepository
import com.example.domain.usecases.ObserveBusinessProfileUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeDashboardUiState(
  val isLoading: Boolean = true,
  val businessProfile: BusinessProfile? = null,
  val summary: DashboardSummary? = null,
  val diagnostics: DatabaseDiagnostics? = null,
  val maskProfitOnHome: Boolean = false,
  val lowStockAlerts: List<Product> = emptyList(),
  val expiringBatches: List<ProductBatch> = emptyList(),
  val overdueInvoices: List<SalesInvoice> = emptyList(),
  val errorMessage: String? = null,
)

class HomeDashboardViewModel(
  private val observeBusinessProfileUseCase: ObserveBusinessProfileUseCase,
  private val businessProfileRepository: BusinessProfileRepository,
  private val dashboardRepository: DashboardRepository,
  private val productRepository: ProductRepository,
  private val invoiceRepository: InvoiceRepository,
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(HomeDashboardUiState())
  val uiState: StateFlow<HomeDashboardUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      observeBusinessProfileUseCase().collectLatest { profile ->
        _uiState.update { it.copy(businessProfile = profile) }
      }
    }
    refreshDashboard()
  }

  fun refreshDashboard() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val summaryRes = dashboardRepository.getDashboardSummary()
      val diagRes = businessProfileRepository.getDatabaseDiagnostics()
      val maskRes = settingsRepository.getAppSetting("sec.mask_profit_on_home")
      val lowRes = productRepository.getLowAndOutOfStockProducts()
      val expRes = productRepository.getExpiringBatches(30)
      val invRes =
        invoiceRepository.searchInvoicesFiltered(
          request = com.example.core.utils.PageRequest(pageSize = 100),
          status = com.example.domain.models.DocumentStatus.FINALIZED,
        )

      val now = System.currentTimeMillis()
      val overdueList =
        (invRes as? AppResult.Success)?.data?.items?.filter {
          it.dueAmountPaise > 0L && it.dueDateMillis != null && it.dueDateMillis < now
        }.orEmpty()

      _uiState.update { state ->
        state.copy(
          isLoading = false,
          summary = (summaryRes as? AppResult.Success)?.data ?: state.summary,
          diagnostics = (diagRes as? AppResult.Success)?.data ?: state.diagnostics,
          maskProfitOnHome = (maskRes as? AppResult.Success)?.data == "true",
          lowStockAlerts = (lowRes as? AppResult.Success)?.data.orEmpty(),
          expiringBatches = (expRes as? AppResult.Success)?.data.orEmpty(),
          overdueInvoices = overdueList,
          errorMessage = (summaryRes as? AppResult.Failure)?.error?.userMessage,
        )
      }
    }
  }

  class Factory(
    private val observeBusinessProfileUseCase: ObserveBusinessProfileUseCase,
    private val businessProfileRepository: BusinessProfileRepository,
    private val dashboardRepository: DashboardRepository,
    private val productRepository: ProductRepository,
    private val invoiceRepository: InvoiceRepository,
    private val settingsRepository: SettingsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return HomeDashboardViewModel(
        observeBusinessProfileUseCase = observeBusinessProfileUseCase,
        businessProfileRepository = businessProfileRepository,
        dashboardRepository = dashboardRepository,
        productRepository = productRepository,
        invoiceRepository = invoiceRepository,
        settingsRepository = settingsRepository,
      ) as T
    }
  }
}

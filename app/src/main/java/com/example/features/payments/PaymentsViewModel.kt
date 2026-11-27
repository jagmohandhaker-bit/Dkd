package com.example.features.payments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.domain.models.BusinessProfile
import com.example.domain.models.CashbookEntry
import com.example.domain.models.Customer
import com.example.domain.models.DaybookEntry
import com.example.domain.models.Payment
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.Supplier
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.CashbookSummary
import com.example.domain.repositories.CustomerRepository
import com.example.domain.repositories.LedgerRepository
import com.example.domain.repositories.PaymentRepository
import com.example.domain.repositories.RecordPaymentRequest
import com.example.domain.repositories.RecordRefundRequest
import com.example.domain.repositories.SupplierRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PaymentsUiState(
  val isLoading: Boolean = false,
  val payments: List<Payment> = emptyList(),
  val customers: List<Customer> = emptyList(),
  val suppliers: List<Supplier> = emptyList(),
  val cashbookEntries: List<CashbookEntry> = emptyList(),
  val cashbookSummary: CashbookSummary? = null,
  val daybookEntries: List<DaybookEntry> = emptyList(),
  val businessProfile: BusinessProfile? = null,
  val directionFilter: PaymentDirection? = null,
  val cashbookMethodFilter: PaymentMethodType? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class PaymentsViewModel(
  private val paymentRepository: PaymentRepository,
  private val customerRepository: CustomerRepository,
  private val supplierRepository: SupplierRepository,
  private val ledgerRepository: LedgerRepository,
  private val businessProfileRepository: BusinessProfileRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(PaymentsUiState())
  val uiState: StateFlow<PaymentsUiState> = _uiState.asStateFlow()

  init {
    refreshPayments()
    refreshCashbookAndDaybook()
  }

  fun setDirectionFilter(direction: PaymentDirection?) {
    _uiState.update { it.copy(directionFilter = direction) }
    refreshPayments()
  }

  fun setCashbookMethodFilter(method: PaymentMethodType?) {
    _uiState.update { it.copy(cashbookMethodFilter = method) }
    refreshCashbookAndDaybook()
  }

  fun refreshPayments(query: String = "") {
    val dir = _uiState.value.directionFilter
    viewModelScope.launch {
      val payRes = paymentRepository.searchPaymentsFiltered(PageRequest(query = query, pageSize = 150), dir)
      val custRes = customerRepository.getAllCustomers()
      val supRes = supplierRepository.getAllSuppliers()
      val bizRes = businessProfileRepository.getProfileOnce()
      _uiState.update {
        it.copy(
          payments = (payRes as? AppResult.Success)?.data?.items.orEmpty(),
          customers = (custRes as? AppResult.Success)?.data.orEmpty(),
          suppliers = (supRes as? AppResult.Success)?.data.orEmpty(),
          businessProfile = (bizRes as? AppResult.Success)?.data,
        )
      }
    }
  }

  fun refreshCashbookAndDaybook() {
    val method = _uiState.value.cashbookMethodFilter
    viewModelScope.launch {
      val cbEntries = ledgerRepository.getCashbookEntries(PageRequest(pageSize = 150), method)
      val cbSum = ledgerRepository.getCashbookSummary(null, null, method)
      val dbEntries = ledgerRepository.getDaybookEntries(PageRequest(pageSize = 150))
      _uiState.update {
        it.copy(
          cashbookEntries = (cbEntries as? AppResult.Success)?.data?.items.orEmpty(),
          cashbookSummary = (cbSum as? AppResult.Success)?.data,
          daybookEntries = (dbEntries as? AppResult.Success)?.data?.items.orEmpty(),
        )
      }
    }
  }

  fun recordPayment(
    direction: PaymentDirection,
    customerId: Long?,
    supplierId: Long?,
    amountPaise: Long,
    method: PaymentMethodType,
    reference: String?,
    notes: String?,
  ) {
    viewModelScope.launch {
      when (
        val res =
          paymentRepository.recordPayment(
            RecordPaymentRequest(
              amountPaise = amountPaise,
              paymentDirection = direction,
              paymentMethod = method,
              customerId = customerId,
              supplierId = supplierId,
              transactionReference = reference?.takeIf { it.isNotBlank() },
              notes = notes?.takeIf { it.isNotBlank() },
            )
          )
      ) {
        is AppResult.Success -> {
          refreshPayments()
          refreshCashbookAndDaybook()
          _uiState.update { it.copy(statusMessage = "Recorded ${res.data.paymentNumber}") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun recordRefund(customerId: Long?, amountPaise: Long, method: PaymentMethodType, notes: String?) {
    viewModelScope.launch {
      when (
        val res =
          paymentRepository.recordRefund(
            RecordRefundRequest(
              amountPaise = amountPaise,
              paymentMethod = method,
              customerId = customerId,
              notes = notes,
            )
          )
      ) {
        is AppResult.Success -> {
          refreshPayments()
          refreshCashbookAndDaybook()
          _uiState.update { it.copy(statusMessage = "Refund ${res.data.paymentNumber} recorded") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun reversePayment(paymentId: Long, reason: String) {
    viewModelScope.launch {
      when (val res = paymentRepository.reversePayment(paymentId, reason)) {
        is AppResult.Success -> {
          refreshPayments()
          refreshCashbookAndDaybook()
          _uiState.update { it.copy(statusMessage = "Payment reversed") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  class Factory(
    private val paymentRepository: PaymentRepository,
    private val customerRepository: CustomerRepository,
    private val supplierRepository: SupplierRepository,
    private val ledgerRepository: LedgerRepository,
    private val businessProfileRepository: BusinessProfileRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return PaymentsViewModel(
        paymentRepository,
        customerRepository,
        supplierRepository,
        ledgerRepository,
        businessProfileRepository,
      ) as T
    }
  }
}
